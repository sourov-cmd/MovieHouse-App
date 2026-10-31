/**
 * MovieHouse — অ্যাডমিন প্যানেলের "Signups & Abuse" পাতা (২০২৬-১০-১৩)
 * =============================================================================
 * মালিকের প্রশ্ন (২০২৬-১০-১২): "এতো ইউজার সত্যিই আসতেছে নাকি কেউ abuse করতেছে?"
 * এই পাতা সেই প্রশ্নের উত্তর সংখ্যা দিয়ে দেয়, প্রতিদিন:
 *
 *   • নতুন অ্যাকাউন্ট → কয়টা ইমেইল যাচাই করেছে → কয়টা ফোনে বসেছে → কয়টা আসলে কিছু দেখেছে / অন্য দিনে ফিরে এসেছে।
 *     আসল মানুষ দেখে; বট অ্যাকাউন্ট বানায় কিন্তু কিছু দেখে না। "দেখেছে"-র ভাগটাই আসল মাপ।
 *   • temp-mail / বানান-ভুল ডোমেইন, এক IP থেকে অনেক ইমেইল, এক ফোনে অনেক অ্যাকাউন্ট,
 *     এক অ্যাকাউন্টে অনেক ফোন।
 *   • api.sourovstore.dev-এ অ্যাকাউন্ট ছাড়া / ভুল টোকেন / স্পিড-লিমিটে আটকানো রিকোয়েস্ট
 *     (gateway-র `gw_seen` টেবিল, প্রতি ঘণ্টায় IP + User-Agent ধরে)।
 *   • Brevo-তে আজ কয়টা মেইল বাকি (প্রতি অ্যাকাউন্ট আলাদা) — শেষ হলে কেউ লগইন করতে পারে না।
 *   • IP ব্লক / আনব্লক (gateway `app_config.blocked_ips` পড়ে, ৩০ সেকেন্ডের মধ্যে কার্যকর)।
 *
 * খরচ: শুধু অ্যাডমিন ডাকলে চলে; উত্তর ৬০ সেকেন্ড isolate-এ রাখা হয়, Brevo-র উত্তর ১০ মিনিট।
 * ওয়েবসাইটের সার্ভার (Cloudflare-এর নিজের IP) কখনো "সন্দেহজনক" বা ব্লকযোগ্য নয়।
 */
import { mhConfig, mhConfigSet } from "./config.js";
import { mhSecret } from "./secrets.js";
import { acDays, acTzMin } from "./activity.js";
import { mhEmailFlags, mhBrevoKeys } from "./auth.js";
import { adIsCloudflareIp } from "./admin.js";

const HOUR = 3600_000;
const DAY = 24 * HOUR;
const J = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });

let cache = { at: 0, body: null };
let brevoCache = { at: 0, body: null };

/** IP দেখতে IP-র মতো কি না (v4 বা v6)। ব্লক লিস্টে আজেবাজে লেখা ঢোকে না। */
export function abValidIp(ip) {
  const s = String(ip || "").trim().toLowerCase();
  if (/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.test(s)) return s.split(".").every((x) => Number(x) <= 255) ? s : null;
  if (/^[0-9a-f:]{2,45}$/.test(s) && s.includes(":") && (s.match(/::/g) || []).length <= 1) return s;
  return null;
}

/** Brevo প্রতিটা কী-র আজকের বাকি ক্রেডিট। কী কখনো উত্তরে যায় না, শুধু শেষের ৪ অক্ষর। */
export async function abBrevo(env, now = Date.now()) {
  if (brevoCache.body && now - brevoCache.at < 10 * 60_000) return brevoCache.body;
  const keys = await mhBrevoKeys(env);
  const out = [];
  for (const k of keys) {
    const row = { slot: k.slot, from: k.from, key: "…" + k.key.slice(-4), ok: false };
    try {
      const r = await fetch("https://api.brevo.com/v3/account", { headers: { "api-key": k.key, accept: "application/json" } });
      if (r.ok) {
        const b = await r.json();
        const plans = Array.isArray(b.plan) ? b.plan : [];
        const p = plans.find((x) => x && x.creditsType === "sendLimit") || plans[0] || {};
        row.ok = true;
        row.plan = p.type || null;
        row.creditsLeft = typeof p.credits === "number" ? p.credits : null;
        row.account = b.email ? String(b.email).replace(/^(.).*(@.*)$/, "$1…$2") : null;
      } else row.error = "brevo_" + r.status;
    } catch {
      row.error = "unreachable";
    }
    out.push(row);
  }
  const body = {
    accounts: out,
    creditsLeft: out.reduce((s, r) => s + (r.creditsLeft || 0), 0),
    dailyLimit: 300 * out.length,           // Brevo free = 300/day per account
  };
  brevoCache = { at: now, body };
  return body;
}

export async function abOverview(env, now = Date.now()) {
  if (cache.body && now - cache.at < 60_000) return { ...cache.body, cached: true };
  const db = env.STORE;
  const all = async (sql, ...a) => {
    try { return (await db.prepare(sql).bind(...a).all()).results || []; } catch { return []; }
  };
  const tz = acTzMin(await mhConfig(env));
  const days = acDays(now, tz, 14);
  const midnight = (d) => Date.parse(d + "T00:00:00Z") - tz * 60_000;
  const since = midnight(days[0]);
  const hourNow = Math.floor(now / HOUR);

  const [users, devCount, watched, opened, ipSignups, sharedDevices, manyDevices, gwKinds, gwTop, cfg] = await Promise.all([
    all("SELECT id, email, email_verified, status, created FROM users WHERE created >= ? AND status != 'deleted'", since),
    all("SELECT user_id, COUNT(*) AS n FROM devices WHERE revoked = 0 AND user_id IN (SELECT id FROM users WHERE created >= ?) GROUP BY user_id", since),
    all("SELECT DISTINCT user_id FROM watch_progress WHERE user_id IN (SELECT id FROM users WHERE created >= ?)", since),
    all("SELECT user_id, COUNT(DISTINCT day) AS d FROM activity_days WHERE user_id IN (SELECT id FROM users WHERE created >= ?) GROUP BY user_id", since),
    all("SELECT ip, COUNT(DISTINCT email) AS emails, COUNT(*) AS codes, SUM(used) AS used FROM auth_codes WHERE created > ? AND ip IS NOT NULL GROUP BY ip HAVING emails >= 3 ORDER BY emails DESC LIMIT 20", now - DAY),
    all("SELECT device_key, COUNT(DISTINCT user_id) AS accounts, GROUP_CONCAT(DISTINCT user_id) AS users FROM devices WHERE device_key IS NOT NULL AND device_key != '' GROUP BY device_key HAVING accounts >= 3 ORDER BY accounts DESC LIMIT 15"),
    all("SELECT d.user_id, u.email, COUNT(*) AS devices FROM devices d JOIN users u ON u.id = d.user_id WHERE d.revoked = 0 GROUP BY d.user_id HAVING devices >= 4 ORDER BY devices DESC LIMIT 15"),
    all("SELECT kind, SUM(n) AS n FROM gw_seen WHERE hour >= ? GROUP BY kind", hourNow - 23),
    all("SELECT ip, ua, kind, SUM(n) AS n FROM gw_seen WHERE hour >= ? GROUP BY ip, ua, kind ORDER BY n DESC LIMIT 25", hourNow - 23),
    mhConfig(env, true),
  ]);

  const devBy = new Map(devCount.map((r) => [r.user_id, r.n]));
  const watchSet = new Set(watched.map((r) => r.user_id));
  const daysBy = new Map(opened.map((r) => [r.user_id, Number(r.d) || 0]));
  const byDay = new Map(days.map((d) => [d, { day: d, signups: 0, verified: 0, device: 0, watched: 0, returned: 0, active: 0, disposable: 0, typo: 0 }]));
  const domains = new Map();
  for (const u of users) {
    const d = new Date(u.created + tz * 60_000).toISOString().slice(0, 10);
    const row = byDay.get(d);
    if (!row) continue;
    const f = mhEmailFlags(u.email);
    row.signups++;
    if (u.email_verified) row.verified++;
    if (devBy.get(u.id)) row.device++;
    if (watchSet.has(u.id)) row.watched++;
    const back = (daysBy.get(u.id) || 0) >= 2;
    if (back) row.returned++;
    if (back || watchSet.has(u.id)) row.active++;
    if (f.disposable) row.disposable++;
    if (f.typo) row.typo++;
    const dom = f.domain;
    if (dom && dom !== "gmail.com") {
      const e = domains.get(dom) || { domain: dom, n: 0, disposable: f.disposable, typo: !!f.typo };
      e.n++;
      domains.set(dom, e);
    }
  }
  const series = [...byDay.values()];
  const last7 = series.slice(-7).reduce((a, r) => {
    for (const k of Object.keys(a)) a[k] += r[k];
    return a;
  }, { signups: 0, verified: 0, device: 0, watched: 0, returned: 0, active: 0, disposable: 0, typo: 0 });
  // "Real" = watched something, or opened the app on 2+ different days. (1.2.43 rarely reports seconds,
  // measured 2026-10-13: 2 of 155 rows on 10-12 had 5+ minutes, so time-in-app cannot be the test yet.)
  const realShare = last7.signups ? Math.round((100 * last7.active) / last7.signups) : null;

  const kinds = Object.fromEntries(gwKinds.map((r) => [r.kind, Number(r.n) || 0]));
  const blocked = String(cfg.blocked_ips || "").split(/[\s,]+/).filter(Boolean);
  const verdict =
    realShare === null ? "No sign-ups in the last 7 days."
    : realShare >= 50 ? `Mostly real: ${realShare}% of the last 7 days' new accounts watched something or came back on another day.`
    : realShare >= 25 ? `Mixed: only ${realShare}% of the last 7 days' new accounts really used the app. Check the domains and IPs below.`
    : `Suspicious: only ${realShare}% of the last 7 days' new accounts did anything. Look at the IPs and domains below.`;

  const body = {
    ok: true,
    verdict,
    realShare,
    last7,
    series,
    domains: [...domains.values()].sort((a, b) => b.n - a.n).slice(0, 25),
    signupIps: ipSignups.map((r) => ({ ...r, via: adIsCloudflareIp(r.ip) ? "web" : null })),
    sharedDevices: sharedDevices.map((r) => ({ device: String(r.device_key).slice(0, 10) + "…", accounts: r.accounts, users: String(r.users || "").split(",").slice(0, 10) })),
    manyDevices,
    gateway: {
      mode: cfg.api_auth || "off",
      last24h: { noAccount: kinds.none || 0, badToken: kinds.bad || 0, blocked: kinds.blocked || 0,
        limited: Object.entries(kinds).filter(([k]) => k.startsWith("limited")).reduce((s, [, n]) => s + n, 0) },
      top: gwTop.map((r) => ({ ...r, via: adIsCloudflareIp(r.ip) ? "web" : null, isBlocked: blocked.includes(String(r.ip).toLowerCase()) })),
    },
    blockedIps: blocked,
    brevo: await abBrevo(env, now),
    time: new Date(now).toISOString(),
  };
  cache = { at: now, body };
  return body;
}

/** POST /v1/admin/abuse/block {ip, block: true|false} */
export async function abBlock(env, b) {
  const ip = abValidIp(b && b.ip);
  if (!ip) return { ok: false, error: "bad_ip", status: 400 };
  if (adIsCloudflareIp(ip)) return { ok: false, error: "cloudflare_ip", detail: "That is our own website server (Cloudflare). Blocking it would break the website.", status: 400 };
  const cfg = await mhConfig(env, true);
  const list = new Set(String(cfg.blocked_ips || "").split(/[\s,]+/).map((x) => x.toLowerCase()).filter(Boolean));
  const block = b.block !== false;
  if (block) list.add(ip); else list.delete(ip);
  const v = [...list].join(",");
  if (v.length > 500) return { ok: false, error: "list_full", detail: "The block list holds about 30 addresses; remove one first.", status: 400 };
  await mhConfigSet(env, "blocked_ips", v);
  cache = { at: 0, body: null };
  return { ok: true, ip, blocked: block, blockedIps: [...list] };
}

export function abResetCache() {
  cache = { at: 0, body: null };
  brevoCache = { at: 0, body: null };
}
