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
db.exec(readFileSync(new URL("../migrations/0001_accounts_entitlement.sql", import.meta.url), "utf8"));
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
check("নতুন ইউজার free প্ল্যান পায় (launch: ৩ ডিভাইস, ad নেই)", j.entitlement.plan === "free" && j.entitlement.max_devices === 3 && j.entitlement.ads === 0);
check("নতুন ইউজারে isNew=true", j.isNew === true);
check("ইমেইল lowercase-এ সেভ", j.user.email === "sourov@example.com");
const token = j.token;

check("ব্যবহৃত কোড দ্বিতীয়বার চলে না", (await call("POST", "/v1/auth/verify", { email: "sourov@example.com", code: lastCode })).status === 400);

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

check("অজানা রুট 404", (await call("GET", "/v1/auth/nope")).status === 404);

console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
