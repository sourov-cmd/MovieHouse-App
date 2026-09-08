/**
 * Local end-to-end test for gateway/auth.js — D1 replaced by node:sqlite,
 * Brevo replaced by a fetch stub that captures the OTP out of the email body.
 * Run:  node --experimental-sqlite auth.test.mjs
 */
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import { authRoute } from "./auth.js";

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
let lastCode = null, mails = 0;
globalThis.fetch = async (url, init) => {
  if (String(url).includes("api.brevo.com")) {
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

// hourly limit
db.prepare("DELETE FROM auth_codes").run();
let codes429 = 0;
for (let i = 0; i < 7; i++) {
  const rr = await call("POST", "/v1/auth/request-code", { email: "flood@example.com" });
  if (rr.status === 429) codes429++;
  db.prepare("UPDATE auth_codes SET created = created - 70000").run(); // ৬০s কুলডাউন পার
}
check("ঘণ্টায় ৫টার বেশি কোড নয়", codes429 === 2, `429 count=${codes429}`);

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

check("অজানা রুট 404", (await call("GET", "/v1/auth/nope")).status === 404);

console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
