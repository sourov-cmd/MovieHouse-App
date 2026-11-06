/**
 * Local tests for gateway/admin.js — D1 via node:sqlite, Brevo stubbed.
 * Run:  node --experimental-sqlite admin.test.mjs
 */
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import { adminRoute } from "./admin.js";
import { authRoute, mhPwHash } from "./auth.js";

const db = new DatabaseSync(":memory:");
db.exec(readFileSync(new URL("./migrations/0001_accounts_entitlement.sql", import.meta.url), "utf8"));
const STORE = {
  prepare(sql) {
    let args = [];
    const api = {
      bind(...a) { args = a; return api; },
      first() { return db.prepare(sql).get(...args) ?? null; },
      all() { return { results: db.prepare(sql).all(...args) }; },
      run() { return db.prepare(sql).run(...args); },
    };
    return api;
  },
};

let lastMail = null, mails = 0;
globalThis.fetch = async (url, init) => {
  const u = String(url);
  if (u.includes("api.brevo.com/v3/smtp/email")) {
    lastMail = JSON.parse(init.body); mails++;
    return new Response("{}", { status: 201 });
  }
  if (u.includes("api.brevo.com/v3/account")) return new Response("{}", { status: 200 });
  throw new Error("unexpected fetch " + u);
};

const env = {
  STORE,
  AUTH_SALT: "salt-for-tests-0123456789",
  USE_ADMIN: "1",
  USE_AUTH: "1",
  BREVO_API_KEY: "xkeysib-test",
  MAIL_FROM: "no-reply@sourovstore.dev",
  MAIL_FROM_NAME: "MovieHouse",
  ADMIN_EMAILS: "thesourovbd@gmail.com, sales@sourovstore.tech, support@sourovstore.dev",
  /* প্যানেলের পাসওয়ার্ড কোডে বা D1-তে নয় — শুধু এই হ্যাশটাই থাকে (লাইভে Worker secret) */
  ADMIN_PASSWORD_HASH: await mhPwHash("Panel#Test-1"),
};

const req = (path, { method = "GET", body, token, ip = "1.2.3.4" } = {}) =>
  new Request("https://account.sourovstore.dev" + path, {
    method,
    headers: {
      "content-type": "application/json",
      "cf-connecting-ip": ip,
      ...(token ? { authorization: "Bearer " + token } : {}),
    },
    ...(body ? { body: JSON.stringify(body) } : {}),
  });

const admin = (path, opts) => adminRoute(req(path, opts), env, {}, new URL("https://x" + path).pathname);
const auth = (path, opts) => authRoute(req(path, opts), env, {}, new URL("https://x" + path).pathname);

let pass = 0, fail = 0;
const check = (n, c, extra = "") => { c ? pass++ : fail++; console.log(`${c ? "✅" : "❌"} ${n}${extra ? "  — " + extra : ""}`); };
const lastCode = (email) =>
  db.prepare("SELECT * FROM auth_codes WHERE email=? ORDER BY created DESC LIMIT 1").get(email);

/* ------------------------------------------------------------ off switch */
check("USE_ADMIN ছাড়া 404", (await adminRoute(req("/v1/admin/overview"), { ...env, USE_ADMIN: "0" }, {}, "/v1/admin/overview")).status === 404);

/* ------------------------------------------------------------ login flow */
check("টোকেন ছাড়া overview 401", (await admin("/v1/admin/overview")).status === 401);

const outsider = await admin("/v1/admin/login/request", { method: "POST", body: { email: "hacker@evil.com" } });
check("বাইরের ইমেইলেও উত্তর একই (ok)", outsider.status === 200 && (await outsider.json()).ok === true);
check("বাইরের ইমেইলে কোনো কোড তৈরি হয়নি", !lastCode("hacker@evil.com"));
check("বাইরের ইমেইলে কোনো মেইল যায়নি", lastMail === null);

const r1 = await admin("/v1/admin/login/request", { method: "POST", body: { email: "TheSourovBD@gmail.com" } });
check("অ্যাডমিন ইমেইলে কোড যায়", r1.status === 200);
check("মেইলের বিষয় ইংরেজি ও admin", !!lastMail && /admin sign-in code/i.test(lastMail.subject), lastMail?.subject);
check("মেইলে বাংলা অক্ষর নেই", !!lastMail && !/[\u0980-\u09FF]/.test(lastMail.htmlContent + lastMail.subject + lastMail.textContent));

const row = lastCode("thesourovbd@gmail.com");
check("কোড purpose='admin'", row?.purpose === "admin");

const wrong = await admin("/v1/admin/login/verify", { method: "POST", body: { email: "thesourovbd@gmail.com", code: "000000" } });
check("ভুল কোডে 400", wrong.status === 400);

/* সঠিক কোড বের করতে হ্যাশ মিলিয়ে ব্রুট-ফোর্স নয় — টেস্টে সরাসরি হ্যাশ বসাই */
const crypto_ = globalThis.crypto;
const sha = async (t) => {
  const b = await crypto_.subtle.digest("SHA-256", new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
};
db.prepare("UPDATE auth_codes SET code_hash=?, attempts=0 WHERE id=?").run(await sha("424242" + env.AUTH_SALT), row.id);

const okRes = await admin("/v1/admin/login/verify", { method: "POST", body: { email: "thesourovbd@gmail.com", code: "424242" } });
const okJson = await okRes.json();
check("সঠিক কোডে টোকেন", okRes.status === 200 && /^[a-f0-9]{64}$/.test(okJson.token || ""));
const TOK = okJson.token;

check("অ্যাপ-সেশন টোকেন দিয়ে অ্যাডমিন API খোলে না", (await admin("/v1/admin/overview", { token: "a".repeat(64) })).status === 401);

/* --------------------------------------------------------------- reading */
const ov = await (await admin("/v1/admin/overview", { token: TOK })).json();
check("overview কাজ করে", ov.ok === true && typeof ov.stats.users === "number");
check("overview-এ কনফিগ আসে", ov.config && ov.config.maintenance === "0");

/* একটা সাধারণ ইউজার বানাই (আসল auth ফ্লো দিয়ে) */
await auth("/v1/auth/request-code", { method: "POST", body: { email: "viewer@example.com" }, ip: "9.9.9.9" });
const vRow = lastCode("viewer@example.com");
db.prepare("UPDATE auth_codes SET code_hash=? WHERE id=?").run(await sha("111111" + env.AUTH_SALT), vRow.id);
const vJson = await (await auth("/v1/auth/verify", {
  method: "POST",
  body: { email: "viewer@example.com", code: "111111", device: { id: "dev-1", name: "Redmi", appVersion: 1 } },
  ip: "9.9.9.9",
})).json();
check("সাধারণ ইউজার লগইন হয়", vJson.ok === true, vJson.error || "");
check("সাধারণ ইউজারের admin=false", vJson.user.admin === false);

const users = await (await admin("/v1/admin/users?q=viewer", { token: TOK })).json();
check("ইউজার সার্চ কাজ করে", users.ok && users.users.length === 1);
const UID = users.users[0].id;

const det = await (await admin("/v1/admin/users/" + UID, { token: TOK })).json();
check("ইউজার ডিটেইলে ডিভাইস দেখায়", det.ok && det.devices.length === 1 && det.activeSessions === 1);

/* --------------------------------------------------------------- actions */
await admin("/v1/admin/users/" + UID + "/action", { method: "POST", token: TOK, body: { action: "ban" } });
check("ব্যান কাজ করে", db.prepare("SELECT status FROM users WHERE id=?").get(UID).status === "banned");
check("ব্যান করলে সেশনও বাতিল", db.prepare("SELECT COUNT(*) n FROM sessions WHERE user_id=? AND revoked=0").get(UID).n === 0);
check("ব্যান হলে /me 401", (await auth("/v1/auth/me", { token: vJson.token })).status === 401);

await admin("/v1/admin/users/" + UID + "/action", { method: "POST", token: TOK, body: { action: "unban" } });
check("আনব্যান কাজ করে", db.prepare("SELECT status FROM users WHERE id=?").get(UID).status === "active");

await admin("/v1/admin/users/" + UID + "/action", { method: "POST", token: TOK, body: { action: "plan", plan: "premium", days: 30 } });
check("ম্যানুয়াল প্ল্যান বসে", db.prepare("SELECT plan,status FROM subscriptions WHERE user_id=?").get(UID)?.plan === "premium");
check("অজানা প্ল্যান রিজেক্ট", (await admin("/v1/admin/users/" + UID + "/action", { method: "POST", token: TOK, body: { action: "plan", plan: "gold" } })).status === 400);

/* অ্যাডমিন অ্যাকাউন্ট সুরক্ষিত */
db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created) VALUES ('admin-u','thesourovbd@gmail.com',1,'email',?)").run(Date.now());
check("অ্যাডমিন অ্যাকাউন্ট ব্যান করা যায় না",
  (await admin("/v1/admin/users/admin-u/action", { method: "POST", token: TOK, body: { action: "ban" } })).status === 403);

/* ---------------------------------------------------------------- config */
const cfg = await (await admin("/v1/admin/config", { method: "POST", token: TOK, body: { maintenance: "1", notice: "Back at 2 AM" } })).json();
check("কনফিগ সেভ হয়", cfg.ok && cfg.config.maintenance === "1");
check("অজানা কী রিজেক্ট", (await admin("/v1/admin/config", { method: "POST", token: TOK, body: { hack: "1" } })).status === 400);

const maint = await auth("/v1/auth/request-code", { method: "POST", body: { email: "viewer@example.com" } });
check("maintenance-এ সাধারণ লগইন বন্ধ (503)", maint.status === 503);
// অন্য একটা অ্যাডমিন ঠিকানা — একই ইমেইলে ৬০s কুলডাউন যাতে ফলাফল ঘোলা না করে
const maintAdmin = await auth("/v1/auth/request-code", { method: "POST", body: { email: "support@sourovstore.dev" } });
check("maintenance-এও অ্যাডমিন ঢুকতে পারে", maintAdmin.status === 200, String(maintAdmin.status));
await admin("/v1/admin/config", { method: "POST", token: TOK, body: { maintenance: "0", signups_open: "0" } });
const newbie = await auth("/v1/auth/request-code", { method: "POST", body: { email: "brand-new@example.com" } });
check("signups বন্ধ থাকলে নতুন ইমেইল 403", newbie.status === 403);
await admin("/v1/admin/config", { method: "POST", token: TOK, body: { signups_open: "1" } });

/* ----------------------------------------------------------- audit/logout */
const audit = await (await admin("/v1/admin/audit", { token: TOK })).json();
check("অডিট লগে কাজগুলো আছে", audit.ok && audit.audit.some((a) => a.action === "user_ban") && audit.audit.some((a) => a.action === "config"));
check("অডিটে অ্যাডমিনের ইমেইল আছে", audit.audit.some((a) => a.email === "thesourovbd@gmail.com"));

const sec = await (await admin("/v1/admin/security", { token: TOK })).json();
check("সিকিউরিটি ভিউ কাজ করে", sec.ok && Array.isArray(sec.recent));

/* ------------------------------------------- ২০২৬-১০-০৯: প্যানেলের সারির আসল তথ্য */
{
  const t0 = Date.now();
  for (const e of ["w1@x.com", "w2@x.com", "w3@x.com"])
    db.prepare("INSERT INTO auth_codes (id, email, code_hash, purpose, created, expires, ip) VALUES (?, ?, 'h', 'login', ?, ?, '2a06:98c0:3600::103')").run('ac-' + e, e, t0, t0 + 600000);
  const sec2 = await (await admin("/v1/admin/security", { token: TOK })).json();
  check("Cloudflare-এর নিজের ঠিকানা (ওয়েব সাইন-ইন) সন্দেহজনক তালিকায় নয়", !sec2.suspicious.some((x) => x.ip === "2a06:98c0:3600::103"));
  check("ওই সারিগুলো via:web বলে", sec2.recent.some((x) => x.ip === "2a06:98c0:3600::103" && x.via === "web"));

  const list = await (await admin("/v1/admin/users?limit=5", { token: TOK })).json();
  const u = list.users[0];
  check("users তালিকায় hasPassword/devices/lastOpen আছে (আর অ্যাপকে ধরে নিতে হয় না)",
    list.ok && typeof u.hasPassword === "boolean" && typeof u.devices === "number" && "lastOpen" in u && typeof list.total === "number");

  try { db.exec("ALTER TABLE downloads ADD COLUMN title TEXT"); db.exec("ALTER TABLE downloads ADD COLUMN poster TEXT"); } catch {}
  db.prepare("INSERT INTO downloads (id,user_id,type,tmdb_id,quality,status,created,title,poster) VALUES ('dl-t','admin-u','movie',345,'720p','active',?, 'Khalifa', 'https://p/x.jpg')").run(t0);
  const dl = await (await admin("/v1/admin/downloads", { token: TOK })).json();
  check("downloads তালিকায় নাম ও পোস্টার যায়", dl.ok && dl.downloads.some((d) => d.id === "dl-t" && d.title === "Khalifa" && d.poster));
}

check("ADMIN_EMAILS থেকে বাদ দিলে সেশন অচল",
  (await adminRoute(req("/v1/admin/overview", { token: TOK }), { ...env, ADMIN_EMAILS: "other@x.com" }, {}, "/v1/admin/overview")).status === 401);

await admin("/v1/admin/logout", { method: "POST", token: TOK });
check("লগআউটের পর টোকেন অচল", (await admin("/v1/admin/overview", { token: TOK })).status === 401);

/* ------------------- অ্যাডমিন প্যানেল: সেশন একা যথেষ্ট নয় (step-up) --------
 * আগে অ্যাপের সেশন টোকেনই পুরো প্যানেল খুলে দিত। অর্থাৎ একটা টোকেন চুরি হলেই
 * ব্যান/পাসওয়ার্ড/প্ল্যান/কনফিগ সব কারো হাতে। ২০২৬-০৯-০৯ থেকে ঐ পথটা বন্ধ:
 * প্যানেলে ঢুকতে প্যানেলের নিজের পাসওয়ার্ড লাগে (মেইল তখনো খরচ হয় না)।
 */
{
  db.prepare("UPDATE auth_codes SET created = created - 200000").run();
  await auth("/v1/auth/request-code", { method: "POST", body: { email: "thesourovbd@gmail.com" }, ip: "5.5.5.5" });
  const row = lastCode("thesourovbd@gmail.com");
  db.prepare("UPDATE auth_codes SET code_hash=? WHERE id=?").run(await sha("222222" + env.AUTH_SALT), row.id);
  const owner = await (await auth("/v1/auth/verify", {
    method: "POST", body: { email: "thesourovbd@gmail.com", code: "222222", device: { id: "owner-phone" } }, ip: "5.5.5.5",
  })).json();
  check("মালিক অ্যাপে সাইন-ইন করতে পারে", owner.ok === true && owner.user.admin === true, owner.error || "");

  const mailBefore = JSON.stringify(lastMail);
  const elevatedRes = await admin("/v1/admin/login/session", { method: "POST", token: owner.token });
  const elevated = await elevatedRes.json();
  check("অ্যাডমিন হলেও শুধু অ্যাপ-সেশনে প্যানেল খোলে না",
    elevatedRes.status === 401 && elevated.ok === false && elevated.error === "password_required",
    JSON.stringify(elevated));
  check("কোনো অ্যাডমিন টোকেনও দেওয়া হয় না", !elevated.token);
  check("এতে কোনো ইমেইল খরচ হয় না", JSON.stringify(lastMail) === mailBefore);
  check("চেষ্টাটা অডিটে লেখা থাকে",
    !!db.prepare("SELECT 1 FROM admin_audit WHERE action = 'admin_login_session_blocked'").get());

  /* একই মালিক প্যানেলের পাসওয়ার্ড দিলে ঢোকে — এটাই এখন একমাত্র সহজ পথ */
  const stepUp = await (await admin("/v1/admin/login/password", {
    method: "POST", body: { password: "Panel#Test-1" }, token: owner.token,
  })).json();
  check("প্যানেল-পাসওয়ার্ড দিলে ঐ অ্যাডমিনই ঢোকে", stepUp.ok === true && /^[a-f0-9]{64}$/.test(stepUp.token || ""), stepUp.error || "");
  check("অ্যাডমিন সেশন ৩০ দিন টেকে", stepUp.expiresAt - Date.now() > 29 * 24 * 3600 * 1000);
  check("ঐ টোকেনে overview খোলে", (await admin("/v1/admin/overview", { token: stepUp.token })).status === 200);

  db.prepare("UPDATE auth_codes SET created = created - 200000").run();
  await auth("/v1/auth/request-code", { method: "POST", body: { email: "nobody@example.com" }, ip: "6.6.6.6" });
  const nrow = lastCode("nobody@example.com");
  db.prepare("UPDATE auth_codes SET code_hash=? WHERE id=?").run(await sha("333333" + env.AUTH_SALT), nrow.id);
  const nonAdmin = await (await auth("/v1/auth/verify", {
    method: "POST", body: { email: "nobody@example.com", code: "333333", device: { id: "someone" } }, ip: "6.6.6.6",
  })).json();
  check("সাধারণ ইউজার অ্যাডমিন হতে পারে না",
    nonAdmin.ok === true &&
    (await admin("/v1/admin/login/session", { method: "POST", token: nonAdmin.token })).status === 401 &&
    (await admin("/v1/admin/login/password", { method: "POST", body: { password: "Panel#Test-1" }, token: nonAdmin.token })).status === 401);
}

/* ================= প্যানেলের পাসওয়ার্ড — শূন্য মেইলে ঢোকা ================= */
{
  const before = mails;
  const wrong = await admin("/v1/admin/login/password", { method: "POST", body: { email: "thesourovbd@gmail.com", password: "Nope#1234" } });
  check("ভুল প্যানেল-পাসওয়ার্ড 401", wrong.status === 401 && (await wrong.json()).error === "bad_password");

  const outsider = await admin("/v1/admin/login/password", { method: "POST", body: { email: "someone@example.com", password: "Panel#Test-1" } });
  check("ADMIN_EMAILS-এর বাইরে কেউ প্যানেলে ঢুকতে পারে না", outsider.status === 401);

  const ok = await admin("/v1/admin/login/password", { method: "POST", body: { email: "thesourovbd@gmail.com", password: "Panel#Test-1" } });
  const oj = await ok.json();
  check("সঠিক পাসওয়ার্ডে অ্যাডমিন টোকেন — একটাও মেইল যায় না",
    ok.status === 200 && /^[a-f0-9]{64}$/.test(oj.token) && mails === before);
  check("প্যানেল সেশন ৩০ দিনের", oj.expiresAt - Date.now() > 29 * 24 * 60 * 60 * 1000);
  const ov = await admin("/v1/admin/overview", { token: oj.token });
  check("ঐ টোকেনেই প্যানেল খোলে", ov.status === 200);

  const audit = db.prepare("SELECT action, detail FROM admin_audit ORDER BY at DESC LIMIT 1").get();
  check("অডিটে লেখা থাকে যে মেইল ছাড়াই ঢোকা হয়েছে",
    audit.action === "admin_login_password" && String(audit.detail).includes("no email"));

  for (let i = 0; i < 8; i++) await admin("/v1/admin/login/password", { method: "POST", body: { email: "sales@sourovstore.tech", password: "Wrong#123" } });
  const locked = await admin("/v1/admin/login/password", { method: "POST", body: { email: "sales@sourovstore.tech", password: "Panel#Test-1" } });
  check("বারবার ভুল দিলে প্যানেল সাময়িকভাবে বন্ধ", locked.status === 429);
  db.prepare("DELETE FROM pw_guard").run();

  const noHash = await adminRoute(req("/v1/admin/login/password", { method: "POST", body: { email: "thesourovbd@gmail.com", password: "x" } }),
    { ...env, ADMIN_PASSWORD_HASH: "" }, {}, "/v1/admin/login/password");
  check("পাসওয়ার্ড সেট করা না থাকলে স্পষ্ট বলে (not_configured)", noHash.status === 503);
}


/* ==========================================================================
 * v8 — প্যানেল থেকে মেইল ছাড়াই কাউকে ঢোকানো (মালিকের চাওয়া)
 * ==========================================================================
 * Brevo-র ফ্রি কোটা শেষ হলেও অ্যাডমিন যেন আটকে না যান: পাসওয়ার্ড বসিয়ে দেওয়া,
 * ইমেইল প্রমাণিত ধরা, কোড ছাড়াই সেট করার ছাড়, আর একটামাত্র ডিভাইস সরানো।
 */
{
  const tok = (await (await admin("/v1/admin/login/password", {
    method: "POST", body: { email: "thesourovbd@gmail.com", password: "Panel#Test-1" },
  })).json()).token;

  const mailsBefore = mails;
  const made = await admin("/v1/admin/users/create", {
    method: "POST", token: tok, body: { email: "Handmade@Example.com", password: "Made#1234" },
  });
  const mj = await made.json();
  check("প্যানেল থেকে অ্যাকাউন্ট তৈরি হয় — একটাও মেইল যায় না",
    made.status === 200 && mj.ok && mails === mailsBefore);
  const row = db.prepare("SELECT id,email,email_verified,password_hash FROM users WHERE email='handmade@example.com'").get();
  check("ইমেইল lowercase + প্রমাণিত ধরা হয়", !!row && row.email_verified === 1);
  check("পাসওয়ার্ড শুধু হ্যাশ হয়ে থাকে", row.password_hash.startsWith("pbkdf2$sha256$"));

  const loginNow = await auth("/v1/auth/password/login", {
    method: "POST", body: { email: "handmade@example.com", password: "Made#1234", device: { id: "hm-1", name: "Redmi", key: "hm-key" } },
  });
  check("ইউজার সাথে সাথেই ঐ পাসওয়ার্ডে অ্যাপে ঢোকে", loginNow.status === 200);

  const weak = await admin("/v1/admin/users/create", { method: "POST", token: tok, body: { email: "weak@example.com", password: "abc" } });
  check("দুর্বল পাসওয়ার্ড প্যানেলেও আটকায়", weak.status === 400);

  /* কারো পাসওয়ার্ড বদলে দেওয়া */
  const setPw = await admin(`/v1/admin/users/${row.id}/action`, {
    method: "POST", token: tok, body: { action: "set_password", password: "Reset#5678" },
  });
  check("অ্যাডমিন কারো পাসওয়ার্ড বসিয়ে দিতে পারেন", setPw.status === 200);
  const withNew = await auth("/v1/auth/password/login", {
    method: "POST", body: { email: "handmade@example.com", password: "Reset#5678", device: { id: "hm-1", key: "hm-key" } },
  });
  check("নতুন পাসওয়ার্ডেই ঢোকা যায়", withNew.status === 200);
  const auditRow = db.prepare("SELECT detail FROM admin_audit WHERE action='user_set_password' ORDER BY at DESC LIMIT 1").get();
  check("অডিটে পাসওয়ার্ড লেখা হয় না", !String(auditRow.detail).includes("Reset#5678"));

  /* কোড ছাড়াই পাসওয়ার্ড বসানোর ছাড় */
  const ex = await admin(`/v1/admin/users/${row.id}/action`, { method: "POST", token: tok, body: { action: "otp_exempt", on: true } });
  check("otp_exempt চালু করা যায়", ex.status === 200 &&
    db.prepare("SELECT otp_exempt FROM users WHERE id=?").get(row.id).otp_exempt === 1);
  const off = await admin(`/v1/admin/users/${row.id}/action`, { method: "POST", token: tok, body: { action: "otp_exempt", on: false } });
  check("আবার বন্ধও করা যায়", off.status === 200 &&
    db.prepare("SELECT otp_exempt FROM users WHERE id=?").get(row.id).otp_exempt === 0);

  /* একটামাত্র ডিভাইস সরানো — device_limit-এ আটকে যাওয়া ইউজারকে ছাড়ানোর পথ */
  const rmv = await admin(`/v1/admin/users/${row.id}/action`, {
    method: "POST", token: tok, body: { action: "revoke_device", deviceId: "hm-1" },
  });
  check("প্যানেল থেকে একটা ডিভাইস সরানো যায়", rmv.status === 200 &&
    db.prepare("SELECT revoked FROM devices WHERE id='hm-1'").get().revoked === 1);

  const detail = await (await admin(`/v1/admin/users/${row.id}`, { token: tok })).json();
  check("ইউজারের পাতায় otp_exempt ও ডিভাইসের key দেখা যায়",
    detail.ok && "otp_exempt" in detail.user && detail.devices.length > 0 && "device_key" in detail.devices[0]);

  const clear = await admin(`/v1/admin/users/${row.id}/action`, { method: "POST", token: tok, body: { action: "clear_password" } });
  check("পাসওয়ার্ড মুছে দেওয়া যায় (ইউজার আবার নিজে বসাবে)", clear.status === 200 &&
    db.prepare("SELECT password_hash FROM users WHERE id=?").get(row.id).password_hash === null);
}

/* ----------------------------------------------------- no website anymore */
const ui = await admin("/admin");
check("ব্রাউজারের জন্য কোনো প্যানেল নেই (404)", ui.status === 404);

console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
