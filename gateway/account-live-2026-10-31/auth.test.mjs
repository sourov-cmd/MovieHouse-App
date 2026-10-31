/**
 * Local end-to-end test for gateway/auth.js — D1 replaced by node:sqlite,
 * Brevo replaced by a fetch stub that captures the OTP out of the email body.
 * Run:  node --experimental-sqlite auth.test.mjs
 */
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import { authRoute, mhSessionCheck } from "./auth.js";
import { mhConfigResetCache } from "./config.js";

/* ---- D1 shim ------------------------------------------------------------ */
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

/* ---- Brevo stub --------------------------------------------------------- */
/* 2026-10-31: the live worker asks GET /v3/account for the remaining free sends before every mail
 * (quota-aware failover, 2026-10-27). This stub counted that probe as a delivered mail, so the very
 * first assertion ("request-code 200 + মেইল গেছে", mails === 1) failed against the live code even
 * though exactly one mail went out. Only /v3/smtp/email is a send. */
let lastCode = null, mails = 0;
globalThis.fetch = async (url, init) => {
  const u = String(url);
  if (u.includes("api.brevo.com/v3/account")) {
    return new Response(JSON.stringify({ plan: [{ creditsType: "sendLimit", credits: 300 }] }), { status: 200 });
  }
  if (u.includes("api.brevo.com")) {
    mails++;
    lastCode = (JSON.parse(init.body).textContent.match(/\b(\d{6})\b/) || [])[1];
    return new Response(JSON.stringify({ messageId: "x" }), { status: 201 });
  }
  throw new Error("unexpected fetch " + url);
};

const env = {
  USE_AUTH: "1", AUTH_SALT: "test-salt-0123456789", BREVO_API_KEY: "k",
  MAIL_FROM: "no-reply@sourovstore.dev", MAIL_FROM_NAME: "MovieHouse", STORE,
};

const call = async (method, path, body, token) =>
  authRoute(new Request("https://api.sourovstore.dev" + path, {
    method,
    headers: { "content-type": "application/json", ...(token ? { authorization: "Bearer " + token } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  }), env, {}, path);

let pass = 0, fail = 0;
const check = (name, cond, extra = "") => {
  (cond ? pass++ : fail++);
  console.log(`${cond ? "✅" : "❌"} ${name}${extra ? "  " + extra : ""}`);
};

/* ---- tests -------------------------------------------------------------- */
// off-by-default
const off = await authRoute(new Request("https://x/v1/auth/me"), { ...env, USE_AUTH: "0" }, {}, "/v1/auth/me");
check("USE_AUTH ছাড়া 404", off.status === 404);

check("bad email 400", (await call("POST", "/v1/auth/request-code", { email: "nope" })).status === 400);

let r = await call("POST", "/v1/auth/request-code", { email: "Sourov@Example.com" });
check("request-code 200 + মেইল গেছে", r.status === 200 && mails === 1, "code=" + lastCode);

check("৬০s-এর মধ্যে আবার চাইলে 429", (await call("POST", "/v1/auth/request-code", { email: "sourov@example.com" })).status === 429);

r = await call("POST", "/v1/auth/verify", { email: "sourov@example.com", code: "000000" });
check("ভুল কোড 400", r.status === 400);

r = await call("POST", "/v1/auth/verify", { email: "sourov@example.com", code: lastCode, device: { id: "dev-1", name: "Redmi 12" } });
let j = await r.json();
check("সঠিক কোডে লগইন + টোকেন", r.status === 200 && j.ok && /^[a-f0-9]{64}$/.test(j.token));
check("নতুন ইউজার free প্ল্যান পায় (launch: ৩ ডিভাইস, ad নেই)", j.entitlement.plan === "free" && j.entitlement.max_devices === 3 && j.entitlement.maxDevices === 3);
// অ্যাপের `Entitlement` ক্লাস boolean চায়; সংখ্যা এলে kotlinx পুরো উত্তরটাই ফেলে
// দেয় আর সফল লগইন "নেটওয়ার্ক নেই" হয়ে দেখা দেয়। তাই ধরনটা পাহারা দেওয়া হচ্ছে।
check("entitlement-এর ads/background/pip সত্যিকারের boolean", typeof j.entitlement.ads === "boolean" && typeof j.entitlement.background === "boolean" && typeof j.entitlement.pip === "boolean");
check("entitlement-এ camelCase কোয়ালিটি ও ডাউনলোড আছে", typeof j.entitlement.maxQuality === "string" && typeof j.entitlement.downloads === "number");
check("নতুন ইউজারে isNew=true", j.isNew === true);
check("ইমেইল lowercase-এ সেভ", j.user.email === "sourov@example.com");
const token = j.token;

// মোবাইল নেটে OkHttp একই POST নিজে থেকেই আবার পাঠাতে পারে: প্রথমটা সফল,
// দ্বিতীয়টা আগে "code_expired" পেত — ফলে ইউজার সঠিক কোড হাতে নিয়েও আটকে যেত।
// এখন ১০ মিনিটের ভেতরে একই কোড আবার দিলে সেশন ফেরত আসে, নতুন ডিভাইস খরচ হয় না।
{
  const devBefore = db.prepare("SELECT COUNT(*) n FROM devices").get().n;
  const again = await call("POST", "/v1/auth/verify", { email: "sourov@example.com", code: lastCode });
  const aj = await again.json();
  const devAfter = db.prepare("SELECT COUNT(*) n FROM devices").get().n;
  check("ব্যবহৃত কোড ১০ মিনিটে আবার চলে (retry নিরাপদ)", again.status === 200 && aj.ok === true && /^[a-f0-9]{64}$/.test(aj.token));
  check("retry-তে নতুন ডিভাইস স্লট খরচ হয় না", devAfter === devBefore, `${devBefore} -> ${devAfter}`);
}

r = await call("GET", "/v1/auth/me", null, token);
j = await r.json();
check("/me টোকেন দিয়ে কাজ করে", r.status === 200 && j.user.email === "sourov@example.com");
check("/me টোকেন ছাড়া 401", (await call("GET", "/v1/auth/me")).status === 401);
check("ভুয়া টোকেন 401", (await call("GET", "/v1/auth/me", null, "a".repeat(64))).status === 401);

// device limit: launch free = 3 devices → ৪র্থটা আটকাবে
const login = async (devId) => {
  db.prepare("UPDATE auth_codes SET created = created - 200000").run();
  await call("POST", "/v1/auth/request-code", { email: "sourov@example.com" });
  return call("POST", "/v1/auth/verify", { email: "sourov@example.com", code: lastCode, device: { id: devId } });
};
r = await login("dev-2"); check("২য় ডিভাইস ঢোকে", r.status === 200);
r = await login("dev-3"); check("৩য় ডিভাইস ঢোকে", r.status === 200);
r = await login("dev-4"); j = await r.json();
check("৪র্থ ডিভাইস আটকায় (409)", r.status === 409 && j.error === "device_limit");
r = await login("dev-1"); check("পুরনো ডিভাইস আবার লগইন করতে পারে", r.status === 200);

// abuse guards
check("disposable ইমেইল ব্লক", (await call("POST", "/v1/auth/request-code", { email: "x@mailinator.com" })).status === 400);
db.prepare("DELETE FROM auth_codes").run();
await call("POST", "/v1/auth/request-code", { email: "a.b+promo@gmail.com" });
const normed = db.prepare("SELECT email FROM auth_codes ORDER BY created DESC LIMIT 1").get().email;
check("gmail dot/+alias নরমালাইজ হয়", normed === "ab@gmail.com", normed);

// upgrade to premium -> 4 devices
const uid = db.prepare("SELECT id FROM users WHERE email='sourov@example.com'").get().id;
const now = Date.now();
db.prepare("INSERT INTO subscriptions (id,user_id,plan,status,started,expires,created,updated) VALUES ('s1',?,'premium','active',?,?,?,?)")
  .run(uid, now, now + 30 * 86400000, now, now);
r = await login("dev-4");
j = await r.json();
check("premium-এ ৪র্থ ডিভাইস ঢোকে", r.status === 200 && j.entitlement.plan === "premium" && j.entitlement.max_devices === 4);
const token2 = j.token;

r = await call("GET", "/v1/auth/devices", null, token2);
j = await r.json();
check("ডিভাইস তালিকা ৪টা", j.devices.length === 4);

check("logout 200", (await call("POST", "/v1/auth/logout", null, token)).status === 200);
check("logout-এর পর টোকেন মৃত", (await call("GET", "/v1/auth/me", null, token)).status === 401);

await call("POST", "/v1/auth/devices/revoke", { deviceId: "dev-4" }, token2);
check("revoke করলে ঐ ডিভাইসের সেশনও মরে", (await call("GET", "/v1/auth/me", null, token2)).status === 401);

// hourly limit (5 sent codes / hour / e-mail) — rows placed directly, spaced past the progressive wait
db.prepare("DELETE FROM auth_codes").run();
for (let i = 0; i < 5; i++) {
  db.prepare("INSERT INTO auth_codes (id,email,code_hash,purpose,attempts,used,ip,created,expires,status) VALUES (?,?,?,?,0,0,?,?,?,'sent')")
    .run("h" + i, "flood@example.com", "x", "login", "9.9.9." + i, Date.now() - (55 - i * 11) * 60000, Date.now());
}
{ const rr = await call("POST", "/v1/auth/request-code", { email: "flood@example.com" }); const jj = await rr.json();
  check("ঘণ্টায় ৫টার বেশি কোড নয়", rr.status === 429 && jj.errorCode === "rate_limited" && jj.retryInMs > 0, `${rr.status} ${jj.errorCode}`); }
// progressive resend wait (2026-10-31): 1st resend 60 s, 2nd 3 min, then 10 min
db.prepare("DELETE FROM auth_codes").run();
let pw = [];
for (let i = 0; i < 3; i++) {
  await call("POST", "/v1/auth/request-code", { email: "prog@example.com" });
  db.prepare("UPDATE auth_codes SET created = created - 70000").run();
  const rr = await call("POST", "/v1/auth/request-code", { email: "prog@example.com" });
  pw.push(rr.status);
  db.prepare("UPDATE auth_codes SET created = created - 700000").run();
}
check("progressive wait: 2nd ok after 60s, 3rd needs 3 min", pw[0] === 200 && pw[1] === 429, JSON.stringify(pw));

/* ---- ফোনে বসানো অ্যাপ যে শব্দগুলো চেনে ----------------------------------
 * v1..v6 অ্যাপ শুধু invalid_email / disposable / cooldown / too_many /
 * bad_code / expired / too_many_attempts / device_limit / banned চেনে। অন্য কিছু
 * এলে সে "Could not reach MovieHouse. Check your connection." দেখায় — সার্ভারের
 * আসল কারণ ইউজার কখনো জানতে পারে না। তাই প্রতিটা শব্দ এখানে পাহারা দেওয়া হচ্ছে।
 */
db.prepare("DELETE FROM auth_codes").run();
{
  const bad = await (await call("POST", "/v1/auth/request-code", { email: "nope" })).json();
  check("ভুল ইমেইল → invalid_email", bad.error === "invalid_email" && bad.errorCode === "bad_email");

  const dis = await (await call("POST", "/v1/auth/request-code", { email: "x@mailinator.com" })).json();
  check("temp mail → disposable", dis.error === "disposable" && dis.errorCode === "disposable_email");

  await call("POST", "/v1/auth/request-code", { email: "words@example.com" });
  const soon = await (await call("POST", "/v1/auth/request-code", { email: "words@example.com" })).json();
  check("৬০s-এর ভেতরে → cooldown + retryInMs", soon.error === "cooldown" && soon.retryInMs > 0);

  const wrong = await (await call("POST", "/v1/auth/verify", { email: "words@example.com", code: "000000" })).json();
  check("ভুল কোড → bad_code", wrong.error === "bad_code" && wrong.errorCode === "wrong_code" && typeof wrong.left === "number");

  db.prepare("UPDATE auth_codes SET expires = 1 WHERE email = 'words@example.com'").run();
  const gone = await (await call("POST", "/v1/auth/verify", { email: "words@example.com", code: lastCode })).json();
  check("মেয়াদ শেষ → expired", gone.error === "expired" && gone.errorCode === "code_expired");
}

/* ---- পুরনো কোডও চলে (মানুষ প্রায়ই আগের মেইলটা খোলে) ------------------- */
db.prepare("DELETE FROM auth_codes").run();
{
  await call("POST", "/v1/auth/request-code", { email: "two@example.com" });
  const first = lastCode;
  db.prepare("UPDATE auth_codes SET created = created - 70000").run();
  await call("POST", "/v1/auth/request-code", { email: "two@example.com" });
  check("দুটো বৈধ কোডের মধ্যে পুরনোটাও চলে", first !== lastCode &&
    (await call("POST", "/v1/auth/verify", { email: "two@example.com", code: first, device: { id: "two-dev" } })).status === 200);
}

/* ==========================================================================
 * পাসওয়ার্ড সিস্টেম (v7) — এক পর্দা: ইমেইল → সার্ভারই বলে এরপর কী
 * ========================================================================== */
let liveToken = null;
const PW = "Sourov#12";          // নিয়ম মানে: বড় হাতের, ছোট হাতের, সংখ্যা, চিহ্ন, ৬+
db.prepare("DELETE FROM auth_codes").run();

/* ---- ১. নিয়মগুলো সার্ভারেও একইভাবে খাটে ------------------------------- */
{
  const weak = async (pw) =>
    (await (await call("POST", "/v1/auth/password/signup", { email: "new1@example.com", password: pw })).json());
  const shortPw = await weak("Ab#1");
  check("৬ অক্ষরের কম → weak_password + কোন নিয়ম ভাঙল তা বলে",
    shortPw.error === "weak_password" && shortPw.rules.includes("length"));
  check("বড় হাতের অক্ষর নেই → upper", (await weak("sourov#12")).rules.includes("upper"));
  check("সংখ্যা নেই → digit", (await weak("Sourov#ab")).rules.includes("digit"));
  check("বিশেষ চিহ্ন নেই → symbol", (await weak("Sourov123")).rules.includes("symbol"));
  check("স্পেস থাকলে আটকায় → space", (await weak("Sourov #12")).rules.includes("space"));
}

/* ---- ২. নতুন ইমেইল: create → পাসওয়ার্ড → একটাই কোড → ভেতরে ------------- */
let start = await (await call("POST", "/v1/auth/start", { email: "New1@Example.com" })).json();
check("অজানা ইমেইল → next=create", start.ok && start.next === "create" && start.exists === false);

const mailsBeforeSignup = mails;
let r2 = await call("POST", "/v1/auth/password/signup", { email: "new1@example.com", password: PW });
check("সাইন-আপে ঠিক একটাই মেইল যায়", r2.status === 200 && mails === mailsBeforeSignup + 1);
{
  const row = db.prepare("SELECT email_verified, password_hash FROM users WHERE email='new1@example.com'").get();
  check("পাসওয়ার্ড hash হয়ে জমা (plain text কোথাও নেই)",
    row.password_hash.startsWith("pbkdf2$sha256$") && !row.password_hash.includes(PW));
  check("কোড দেওয়ার আগে অ্যাকাউন্ট অসম্পূর্ণ (email_verified=0)", row.email_verified === 0);
}
{
  const half = await (await call("POST", "/v1/auth/start", { email: "new1@example.com" })).json();
  check("কোড না দিয়ে ফিরে এলে আবার create (অন্যের ইমেইল দখল করা যায় না)", half.next === "create");
  const sneak = await (await call("POST", "/v1/auth/password/login", { email: "new1@example.com", password: PW })).json();
  check("ইমেইল প্রমাণের আগে পাসওয়ার্ডে ঢোকা যায় না", sneak.errorCode === "otp_required");
}
r2 = await call("POST", "/v1/auth/verify", { email: "new1@example.com", code: lastCode, device: { id: "new1-dev" } });
let j2 = await r2.json();
check("কোড দিলেই সেশন + hasPassword=true", r2.status === 200 && j2.ok && j2.user.hasPassword === true);
check("সাইন-আপ শেষে isNew=true", j2.isNew === true);
const newToken = j2.token;

/* ---- ৩. এরপর শুধু পাসওয়ার্ড, কোনো মেইল নয় ----------------------------- */
start = await (await call("POST", "/v1/auth/start", { email: "new1@example.com" })).json();
check("পাসওয়ার্ড বসানো ইমেইল → next=password", start.next === "password" && start.hasPassword === true);
{
  const before = mails;
  const ok = await call("POST", "/v1/auth/password/login", { email: "new1@example.com", password: PW, device: { id: "new1-dev" } });
  const oj = await ok.json();
  check("পাসওয়ার্ড দিয়ে লগইন হয় — একটাও মেইল যায় না",
    ok.status === 200 && /^[a-f0-9]{64}$/.test(oj.token) && mails === before);
  check("লগইনের উত্তরে entitlement ও hasPassword দুটোই আছে",
    oj.entitlement.plan === "free" && oj.user.hasPassword === true);
  const bad = await call("POST", "/v1/auth/password/login", { email: "new1@example.com", password: "Wrong#12" });
  const bj = await bad.json();
  check("ভুল পাসওয়ার্ড 401 + কত চেষ্টা বাকি", bad.status === 401 && bj.errorCode === "bad_password" && typeof bj.left === "number");
}
{
  /* অনুমান করে পাসওয়ার্ড বের করা ঠেকে: ১০ বার ভুল = ১৫ মিনিট বন্ধ */
  let locked = null;
  for (let i = 0; i < 12 && !locked; i++) {
    const t = await call("POST", "/v1/auth/password/login", { email: "new1@example.com", password: "Nope#123" });
    if (t.status === 429) locked = await t.json();
  }
  check("বারবার ভুল দিলে সাময়িকভাবে বন্ধ হয়", !!locked && locked.retryInMs > 0);
  db.prepare("DELETE FROM pw_guard").run();
  const back = await call("POST", "/v1/auth/password/login", { email: "new1@example.com", password: PW, device: { id: "new1-dev" } });
  check("লাগাম ছাড়লে আবার ঢোকা যায়", back.status === 200);
}

/* ---- ৪. পুরনো ইউজার (পাসওয়ার্ড নেই): মেইল ছাড়াই পাসওয়ার্ড বসায় -------- */
{
  const now = Date.now();
  db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,country,created,last_seen) VALUES ('old-1','old@example.com',1,'email','BD',?,?)").run(now, now);
  db.prepare("INSERT INTO devices (id,user_id,name,platform,app_version,first_seen,last_seen,revoked) VALUES ('old-phone','old-1','Redmi','android',6,?,?,0)").run(now, now);

  const st = await (await call("POST", "/v1/auth/start", { email: "old@example.com" })).json();
  check("পুরনো ইউজার → next=set (আগে থেকেই আছে, পাসওয়ার্ড নেই)",
    st.next === "set" && st.exists === true && st.hasPassword === false);

  const stranger = await (await call("POST", "/v1/auth/password/set", { email: "old@example.com", password: PW, device: { id: "someone-else" } })).json();
  check("অচেনা ফোন থেকে অন্যের ইমেইলে পাসওয়ার্ড বসানো যায় না", stranger.errorCode === "otp_required");

  const before = mails;
  const own = await call("POST", "/v1/auth/password/set", { email: "old@example.com", password: PW, device: { id: "old-phone" } });
  const oj = await own.json();
  check("নিজের চেনা ফোনে পাসওয়ার্ড বসে + সাথেই সেশন — শূন্য মেইল",
    own.status === 200 && oj.ok && /^[a-f0-9]{64}$/.test(oj.token) && mails === before);
  check("বসানোর পর hasPassword=true", oj.user.hasPassword === true);

  const twice = await (await call("POST", "/v1/auth/password/set", { email: "old@example.com", password: "Other#99" })).json();
  check("একবার পাসওয়ার্ড থাকলে সেশন ছাড়া বদলানো যায় না", twice.errorCode === "has_password" && twice.next === "password");
}

/* ---- ৫. সেশন দিয়ে পাসওয়ার্ড বদলানো ------------------------------------ */
{
  const noCur = await (await call("POST", "/v1/auth/password/set", { password: "Other#99" }, newToken)).json();
  check("পুরনো পাসওয়ার্ড না দিলে বদলানো যায় না", noCur.errorCode === "bad_password");
  const okSet = await call("POST", "/v1/auth/password/set", { password: "Other#99", current: PW }, newToken);
  check("পুরনোটা দিলে নতুন পাসওয়ার্ড বসে", okSet.status === 200);
  const withNew = await call("POST", "/v1/auth/password/login", { email: "new1@example.com", password: "Other#99", device: { id: "new1-dev" } });
  check("নতুন পাসওয়ার্ডেই ঢোকা যায়", withNew.status === 200);
  const withOld = await call("POST", "/v1/auth/password/login", { email: "new1@example.com", password: PW });
  check("পুরনো পাসওয়ার্ড আর চলে না", withOld.status === 401);
  db.prepare("DELETE FROM pw_guard").run();
}

/* ---- ৬. পাসওয়ার্ড ভুলে গেলে — কোড → নতুন পাসওয়ার্ড -------------------- */
{
  db.prepare("DELETE FROM auth_codes").run();
  const before = mails;
  const f = await call("POST", "/v1/auth/password/forgot", { email: "new1@example.com" });
  check("forgot → ঠিক একটা কোড যায়", f.status === 200 && mails === before + 1);
  const purpose = db.prepare("SELECT purpose FROM auth_codes ORDER BY created DESC LIMIT 1").get().purpose;
  check("কোডটা reset-এর জন্যই লেখা থাকে", purpose === "reset");

  const wrong = await (await call("POST", "/v1/auth/password/reset", { email: "new1@example.com", code: "000000", password: "Fresh#12" })).json();
  check("রিসেটে ভুল কোড আটকায়", wrong.errorCode === "wrong_code");

  const uid1 = db.prepare("SELECT id FROM users WHERE email='new1@example.com'").get().id;
  const sessionsBefore = db.prepare("SELECT COUNT(*) n FROM sessions WHERE revoked = 0 AND user_id = ?").get(uid1).n;
  const res = await call("POST", "/v1/auth/password/reset", { email: "new1@example.com", code: lastCode, password: "Fresh#12", device: { id: "new1-dev" } });
  const rj = await res.json();
  check("সঠিক কোডে নতুন পাসওয়ার্ড + সাথেই সেশন", res.status === 200 && /^[a-f0-9]{64}$/.test(rj.token));
  const live = db.prepare("SELECT COUNT(*) n FROM sessions WHERE revoked = 0 AND user_id = ?").get(uid1).n;
  check("রিসেটের পর আগের সব সেশন বাতিল (শুধু এই ফোনটা থাকে)", live === 1 && sessionsBefore >= 1, `${sessionsBefore} -> ${live}`);
  const relog = await call("POST", "/v1/auth/password/login", { email: "new1@example.com", password: "Fresh#12", device: { id: "new1-dev" } });
  check("নতুন পাসওয়ার্ডে লগইন হয়", relog.status === 200);
  liveToken = (await relog.json()).token;   // রিসেটে আগের টোকেন মরে গেছে — এটাই এখন চালু
  const unknown = await call("POST", "/v1/auth/password/forgot", { email: "nobody@example.com" });
  check("অজানা ইমেইলেও একই উত্তর (কে আছে ফাঁস হয় না)", unknown.status === 200);
}

/* ---- ৭. /me — অ্যাপ এখান থেকেই জানে পাসওয়ার্ড বসাতে বলতে হবে কি না ----- */
{
  const meRes = await call("GET", "/v1/auth/me", null, liveToken);
  const mj = await meRes.json();
  check("/me-তে hasPassword ও passwordRequired দুটোই আছে",
    mj.ok && mj.hasPassword === true && typeof mj.passwordRequired === "boolean");
}

/* ---- ৮. ব্যান করা অ্যাকাউন্ট কোনো পথেই ঢোকে না ------------------------- */
{
  db.prepare("UPDATE users SET status='banned' WHERE email='old@example.com'").run();
  const st = await (await call("POST", "/v1/auth/start", { email: "old@example.com" })).json();
  check("ব্যান করা ইমেইল start-এই আটকায়", st.error === "banned");
  const li = await call("POST", "/v1/auth/password/login", { email: "old@example.com", password: PW });
  check("ব্যান করা ইমেইল পাসওয়ার্ড দিয়েও ঢোকে না", li.status === 403);
  db.prepare("UPDATE users SET status='active' WHERE email='old@example.com'").run();
}


/* ==========================================================================
 * v8 — ডিভাইস স্লট, দুই পাতার ফ্লো, আর মেইল-ছাড়া অ্যাক্সেস
 * ==========================================================================
 * মালিকের অভিযোগ ছিল সোজা: সঠিক পাসওয়ার্ড দিয়েও "already on 3 devices" —
 * অথচ ফোন একটাই। কারণ ছিল অ্যাপের random device id, যা প্রতি রি-ইনস্টলে বদলাত।
 */

/* ---- ৯. একই ফোন রি-ইনস্টল করলে নতুন স্লট খায় না (স্থায়ী device.key) ---- */
{
  const seed = Date.now();
  db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,password_hash,created,last_seen) VALUES ('k-1','keyed@example.com',1,'email','x',?,?)").run(seed, seed);
  db.prepare("UPDATE users SET password_hash = NULL WHERE id='k-1'").run();
  db.prepare("INSERT INTO devices (id,user_id,name,platform,app_version,device_key,first_seen,last_seen,revoked) VALUES ('phone-a','k-1','samsung SM-A207F','android',8,'key-aaa',?,?,0)").run(seed, seed);

  const set = await call("POST", "/v1/auth/password/set", {
    email: "keyed@example.com", password: PW,
    device: { id: "phone-a", name: "samsung SM-A207F", key: "key-aaa" },
  });
  check("key সহ চেনা ফোনে পাসওয়ার্ড বসে", set.status === 200);

  /* অ্যাপ আনইনস্টল → নতুন random id, কিন্তু ANDROID_ID একই, তাই key একই */
  for (let i = 0; i < 4; i++) {
    const rr = await call("POST", "/v1/auth/password/login", {
      email: "keyed@example.com", password: PW,
      device: { id: "phone-a-reinstall-" + i, name: "samsung SM-A207F", key: "key-aaa" },
    });
    check("রি-ইনস্টল #" + (i + 1) + " লগইন হয় (কোটা ফুরোয় না)", rr.status === 200);
  }
  const live = db.prepare("SELECT COUNT(*) n FROM devices WHERE user_id='k-1' AND revoked=0").get().n;
  check("৫ বার ইনস্টলের পরেও ডিভাইস মাত্র ১টা", live === 1, "live=" + live);
}

/* ---- ১০. পুরনো (key ছাড়া) সারি — একই মডেল হলে স্লট ফিরিয়ে নেওয়া হয় ----- */
{
  const seed = Date.now();
  db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,password_hash,created,last_seen) VALUES ('k-2','legacydev@example.com',1,'email',NULL,?,?)").run(seed, seed);
  for (const [i, ver] of [2, 4, 6].entries())
    db.prepare("INSERT INTO devices (id,user_id,name,platform,app_version,first_seen,last_seen,revoked) VALUES (?,'k-2','samsung SM-A207F','android',?,?,?,0)")
      .run("old-" + ver, ver, seed - 1000 * (3 - i), seed - 1000 * (3 - i));
  db.prepare("UPDATE users SET otp_exempt = 1 WHERE id='k-2'").run();   // কোডের ধাপটা এখানে দেখা হচ্ছে না, স্লটের হিসাবটা দেখা হচ্ছে
  const before = db.prepare("SELECT COUNT(*) n FROM devices WHERE user_id='k-2' AND revoked=0").get().n;

  const r10 = await call("POST", "/v1/auth/password/set", {
    email: "legacydev@example.com", password: PW,
    device: { id: "new-install", name: "samsung SM-A207F", key: "key-bbb" },
  });
  check("৩ স্লট ভরা থাকলেও একই মডেলের পুরনো সারি ছেড়ে দিয়ে ঢুকতে দেয়",
    before === 3 && r10.status === 200);
  const after = db.prepare("SELECT COUNT(*) n FROM devices WHERE user_id='k-2' AND revoked=0").get().n;
  check("স্লট সংখ্যা সীমার ভেতরেই থাকে", after === 3, `${before} -> ${after}`);
}

/* ---- ১১. সত্যিকারের ৪র্থ ফোন এখনো আটকায়, আর তালিকাটা ফেরত আসে -------- */
{
  const seed = Date.now();
  db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('k-3','full@example.com',1,'email',?,?)").run(seed, seed);
  db.prepare("UPDATE users SET password_hash = NULL, otp_exempt = 1 WHERE id='k-3'").run();
  for (const n of ["Redmi 12", "Pixel 7", "iPhone 13"])
    db.prepare("INSERT INTO devices (id,user_id,name,platform,app_version,device_key,first_seen,last_seen,revoked) VALUES (?,'k-3',?,'android',8,?,?,?,0)")
      .run("dv-" + n, n, "key-" + n, seed, seed);

  const blocked = await call("POST", "/v1/auth/password/set", {
    email: "full@example.com", password: PW,
    device: { id: "dv-4th", name: "Galaxy A50", key: "key-4th" },
  });
  const bj = await blocked.json();
  check("আলাদা ৪টি ফোন হলে ৪র্থটা এখনো আটকায়", blocked.status === 409 && bj.error === "device_limit");
  check("পুরনো অ্যাপের জন্য devices এখনো id-র তালিকা", Array.isArray(bj.devices) && typeof bj.devices[0] === "string");
  check("নতুন অ্যাপের জন্য deviceList-এ নাম ও শেষ ব্যবহারের সময় থাকে",
    Array.isArray(bj.deviceList) && bj.deviceList.length === 3 &&
    typeof bj.deviceList[0].name === "string" && typeof bj.deviceList[0].lastSeen === "number");

  /* সাইন-ইনের পর্দা থেকেই একটা ফোন সরানো — পাসওয়ার্ডই প্রমাণ, মেইল লাগে না */
  db.prepare("UPDATE users SET password_hash = (SELECT password_hash FROM users WHERE email='keyed@example.com') WHERE id='k-3'").run();
  const wrongPw = await call("POST", "/v1/auth/devices/release", { email: "full@example.com", password: "Nope#123", deviceId: "dv-Pixel 7" });
  check("ভুল পাসওয়ার্ডে ডিভাইস সরানো যায় না", wrongPw.status === 401);
  db.prepare("DELETE FROM pw_guard").run();
  const mailsBefore = mails;
  const rel = await call("POST", "/v1/auth/devices/release", { email: "full@example.com", password: PW, deviceId: "dv-Pixel 7" });
  const relJ = await rel.json();
  check("পাসওয়ার্ড দিয়ে একটা ডিভাইস সরে + কোনো মেইল যায় না",
    rel.status === 200 && relJ.devices === 2 && mails === mailsBefore);
  const nowIn = await call("POST", "/v1/auth/password/login", {
    email: "full@example.com", password: PW, device: { id: "dv-4th", name: "Galaxy A50", key: "key-4th" },
  });
  check("সরানোর পর নতুন ফোন ঢোকে", nowIn.status === 200);
}

/* ---- ১২. অ্যাডমিন ইমেইলে ডিভাইস সীমা খাটে না (মালিককে টেস্ট করতে হয়) -- */
{
  const seed = Date.now();
  db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('k-4','boss@example.com',1,'email',?,?)").run(seed, seed);
  db.prepare("UPDATE users SET password_hash = (SELECT password_hash FROM users WHERE email='keyed@example.com') WHERE id='k-4'").run();
  for (const n of ["A", "B", "C"])
    db.prepare("INSERT INTO devices (id,user_id,name,platform,app_version,device_key,first_seen,last_seen,revoked) VALUES (?,'k-4',?,'android',8,?,?,?,0)")
      .run("boss-" + n, "Phone " + n, "bk-" + n, seed, seed);
  env.ADMIN_EMAILS = "boss@example.com";
  const r12 = await call("POST", "/v1/auth/password/login", {
    email: "boss@example.com", password: PW, device: { id: "boss-D", name: "Phone D", key: "bk-D" },
  });
  check("অ্যাডমিনের ৪র্থ ফোনও ঢোকে", r12.status === 200);
  delete env.ADMIN_EMAILS;
}

/* ---- ১৩. দুই পাতার সেট: আগে পাসওয়ার্ড, তারপর কোড ---------------------- */
{
  db.prepare("DELETE FROM auth_codes").run();
  const seed = Date.now();
  db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('k-5','twostep@example.com',1,'email',?,?)").run(seed, seed);

  const noCode = await (await call("POST", "/v1/auth/password/set", {
    email: "twostep@example.com", password: PW, device: { id: "ts-phone", key: "ts-key" },
  })).json();
  check("অচেনা ফোনে কোড ছাড়া সেট হয় না → otp_required, next=code",
    noCode.errorCode === "otp_required" && noCode.next === "code");

  const before = mails;
  const sent = await call("POST", "/v1/auth/password/set/code", { email: "twostep@example.com" });
  check("পাসওয়ার্ড লেখার পরেই ঠিক একটা কোড যায়", sent.status === 200 && mails === before + 1);
  const purpose = db.prepare("SELECT purpose FROM auth_codes ORDER BY created DESC LIMIT 1").get().purpose;
  check("কোডটা set-এর জন্যই লেখা থাকে", purpose === "set");

  const wrong = await (await call("POST", "/v1/auth/password/set", {
    email: "twostep@example.com", password: PW, code: "000000", device: { id: "ts-phone", key: "ts-key" },
  })).json();
  check("ভুল কোডে সেট হয় না", wrong.errorCode === "wrong_code");

  const done = await call("POST", "/v1/auth/password/set", {
    email: "twostep@example.com", password: PW, code: lastCode, device: { id: "ts-phone", key: "ts-key" },
  });
  const dj = await done.json();
  check("সঠিক কোডে পাসওয়ার্ড বসে + সাথেই সেশন", done.status === 200 && /^[a-f0-9]{64}$/.test(dj.token));

  /* অ্যাডমিন ছাড় দিলে (otp_exempt) কোডও লাগে না — মেইল কোটা বাঁচানোর পথ */
  db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('k-6','exempt@example.com',1,'email',?,?)").run(seed, seed);
  db.prepare("UPDATE users SET otp_exempt = 1 WHERE id='k-6'").run();
  const mailsB = mails;
  const ex = await call("POST", "/v1/auth/password/set", {
    email: "exempt@example.com", password: PW, device: { id: "ex-phone", key: "ex-key" },
  });
  check("otp_exempt ইউজার যেকোনো ফোনে কোড ছাড়াই সেট করে — শূন্য মেইল",
    ex.status === 200 && mails === mailsB);
}

/* ---- ১৪. কোড যাচাই খরচ না করে (দুই পাতার forgot-এর প্রথম পাতা) -------- */
{
  db.prepare("DELETE FROM auth_codes").run();
  await call("POST", "/v1/auth/password/forgot", { email: "new1@example.com" });
  const codeNow = lastCode;
  const bad = await call("POST", "/v1/auth/code/check", { email: "new1@example.com", code: "000000", purpose: "reset" });
  check("code/check ভুল কোড ধরে ফেলে (পাসওয়ার্ড লেখার আগেই)", bad.status === 400);
  const good = await call("POST", "/v1/auth/code/check", { email: "new1@example.com", code: codeNow, purpose: "reset" });
  check("code/check সঠিক কোডে 200", good.status === 200);
  const usedRow = db.prepare("SELECT used FROM auth_codes WHERE email='new1@example.com' ORDER BY created DESC LIMIT 1").get();
  check("যাচাই করলেও কোড খরচ হয় না", usedRow.used === 0);
  const reset = await call("POST", "/v1/auth/password/reset", {
    email: "new1@example.com", code: codeNow, password: "Second#12", device: { id: "new1-dev" },
  });
  check("একই কোড দিয়েই পরের পাতায় পাসওয়ার্ড বদলানো যায়", reset.status === 200);
}

/* ---- ১৫. কোডের purpose আলাদা — একটার কোড অন্যটায় চলে না --------------- */
{
  db.prepare("DELETE FROM auth_codes").run();
  db.prepare("DELETE FROM pw_guard").run();
  await call("POST", "/v1/auth/request-code", { email: "new1@example.com" });   // purpose=login
  const loginCode = lastCode;
  const asReset = await (await call("POST", "/v1/auth/password/reset", {
    email: "new1@example.com", code: loginCode, password: "Third#123",
  })).json();
  check("সাইন-ইনের কোড দিয়ে পাসওয়ার্ড রিসেট হয় না", asReset.ok !== true);

  db.prepare("DELETE FROM auth_codes").run();
  db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('k-7','purpose@example.com',1,'email',?,?)").run(Date.now(), Date.now());
  await call("POST", "/v1/auth/password/set/code", { email: "purpose@example.com" });   // purpose=set
  const setCode = lastCode;
  const asVerify = await (await call("POST", "/v1/auth/verify", { email: "purpose@example.com", code: setCode })).json();
  check("পাসওয়ার্ড সেটের কোড দিয়ে সাইন-ইন হয় না", asVerify.ok !== true);
}

/* ---- /v1/internal/session-check — api worker-এর একটাই প্রশ্ন ------------- */
{
  /* একটা সত্যিকারের সেশন বানাই: ইমেইল → কোড → verify */
  db.prepare("DELETE FROM auth_codes").run();
  db.prepare("DELETE FROM pw_guard").run();
  await call("POST", "/v1/auth/request-code", { email: "checker@example.com" });
  const sess = await (await call("POST", "/v1/auth/verify", {
    email: "checker@example.com", code: lastCode, device: { id: "check-phone" },
  })).json();
  check("যাচাইয়ের জন্য একটা সেশন পাওয়া গেল", sess.ok === true && !!sess.token, sess.error || "");

  const sc = (token) =>
    mhSessionCheck(new Request("https://account.sourovstore.dev/v1/internal/session-check", {
      method: "POST",
      headers: token ? { authorization: "Bearer " + token } : {},
    }), env);

  const good = await sc(sess.token);
  const goodBody = await good.json();
  check("সত্যিকারের টোকেন → 200 + userId", good.status === 200 && goodBody.ok === true && !!goodBody.userId);
  check("টোকেনটা উত্তরে ফেরত আসে না", !JSON.stringify(goodBody).includes(sess.token));
  check("বানানো টোকেন → 401", (await sc("c".repeat(64))).status === 401);
  check("টোকেন ছাড়া → 401", (await sc(null)).status === 401);
  check("GET চলবে না (POST-only)",
    (await mhSessionCheck(new Request("https://account.sourovstore.dev/v1/internal/session-check", {
      headers: { authorization: "Bearer " + sess.token },
    }), env)).status === 405);

  db.prepare("UPDATE users SET status = 'banned' WHERE email = 'checker@example.com'").run();
  check("ব্যান করা ইউজারের টোকেনে api-ও খোলে না", (await sc(sess.token)).status === 403);
  db.prepare("UPDATE users SET status = 'active' WHERE email = 'checker@example.com'").run();

  await call("POST", "/v1/auth/logout", {}, sess.token);
  check("লগআউটের পর ঐ টোকেনে আর কিছুই খোলে না", (await sc(sess.token)).status === 401);
}

check("অজানা রুট 404", (await call("GET", "/v1/auth/nope")).status === 404);

// /me = অ্যাপ খোলার ছাপ (beat না-পাঠানো পুরনো অ্যাপের জন্য) + ডিভাইসের ভার্সন হালনাগাদ
{
  const callV = (v, tok) => authRoute(new Request("https://api.sourovstore.dev/v1/auth/me", {
    headers: { authorization: "Bearer " + tok, "x-app-version": String(v) },
  }), env, {}, "/v1/auth/me");
  const sess = (await (await call("POST", "/v1/auth/verify", { email: "sourov@example.com", code: lastCode, device: { id: "open-dev", name: "Old phone", platform: "android", appVersion: 61 } })).json());
  if (!sess.token) { await call("POST", "/v1/auth/request-code", { email: "sourov@example.com" }); }
  const tok2 = sess.token || (await (await call("POST", "/v1/auth/verify", { email: "sourov@example.com", code: lastCode, device: { id: "open-dev", name: "Old phone", platform: "android", appVersion: 61 } })).json()).token;
  db.exec("DELETE FROM activity_days");
  check("পুরনো অ্যাপের /me = activity_days-এ একটা খোলা", (await callV(65, tok2)).status === 200
    && db.prepare("SELECT opens, seconds, app_version FROM activity_days WHERE device_id = 'open-dev'").get()?.opens === 1);
  await callV(65, tok2);
  check("১০ মিনিটের মধ্যে আবার /me = আর লেখা নয় (opens থাকে 1)",
    db.prepare("SELECT opens FROM activity_days WHERE device_id = 'open-dev'").get().opens === 1);
  check("/me-র হেডার থেকে ডিভাইসের app_version হালনাগাদ (61 → 65)",
    db.prepare("SELECT app_version FROM devices WHERE id = 'open-dev'").get().app_version === 65);
  db.exec("DELETE FROM activity_days");
  await callV(66, tok2);
  check("beat-পাঠানো অ্যাপ (66+) /me-তে খোলা লেখে না (beat নিজেই লেখে)",
    (db.prepare("SELECT COUNT(*) n FROM activity_days").get().n === 0)
    && db.prepare("SELECT app_version FROM devices WHERE id = 'open-dev'").get().app_version === 66);
}

/* ---- 2026-10-31: the owner's three questions, pinned as tests -------------- */
{
  /* (ক) a paused sign-up must say WHEN it reopens, in English, with a countdown the app can tick */
  const cfgRow = db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='app_config'").get();
  if (cfgRow) {
    db.exec("INSERT OR REPLACE INTO app_config (k, v, updated_at) VALUES ('signups_open','0',0)");
    mhConfigResetCache();   // mhConfig caches for 15 s; the test must see the row it just wrote
    const r2 = await call("POST", "/v1/auth/password/signup", { email: "newbie@example.com", password: "TestPass12345!" });
    const j2 = await r2.json();
    check("signups_closed → 403 + retryInMs + retryAtMs (countdown-able)",
      r2.status === 403 && j2.error === "signups_closed" && j2.retryInMs > 0 && j2.retryAtMs > Date.now());
    check("signups_closed → English, no blame, no Bangla",
      typeof j2.message === "string" && /paused|try again/i.test(j2.message) && !/[\u0980-\u09FF]/.test(j2.message));
    db.exec("INSERT OR REPLACE INTO app_config (k, v, updated_at) VALUES ('signups_open','1',0)");
    mhConfigResetCache();
  }

  /* (খ) a mail we could not send must not burn the user's hourly quota */
  const before = db.prepare("SELECT COUNT(*) n FROM auth_codes WHERE email='quota@example.com'").get().n;
  db.prepare("INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires,status) VALUES (?,?,?,?,?,?,?,'failed')")
    .run("q1", "quota@example.com", "h", "login", null, Date.now(), Date.now() + 600000);
  const r3 = await call("POST", "/v1/auth/request-code", { email: "quota@example.com" });
  check("failed row does not block the retry (status='sent' only)", r3.status === 200);
  const after = db.prepare("SELECT COUNT(*) n FROM auth_codes WHERE email='quota@example.com'").get().n;
  check("retry actually wrote a new row", after === before + 2);
}

  /* (গ) the 2026-10-31 outage: every account low but not empty must still send */
  {
    const { ahSendCode, mhBrevoReset } = await import("./auth.js");
    const realFetch = globalThis.fetch;
    mhBrevoReset();
    globalThis.fetch = async (url, init) => {
      const u = String(url);
      if (u.includes("/v3/account")) {
        return new Response(JSON.stringify({ plan: [{ creditsType: "sendLimit", credits: 6 }] }), { status: 200 });
      }
      if (u.includes("/v3/smtp/email")) return new Response(JSON.stringify({ messageId: "x" }), { status: 201 });
      throw new Error("unexpected " + u);
    };
    const sent = await ahSendCode({ ...env, BREVO_API_KEY_2: "k2", MAIL_FROM_2: "b@x.dev" }, "low@example.com", "123456");
    check("6 credits left still sends (reserve must not block a deliverable mail)", sent.ok === true);
    mhBrevoReset();
    globalThis.fetch = realFetch;
  }

console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
