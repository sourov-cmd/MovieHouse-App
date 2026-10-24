/**
 * Focused test for the 2026-10-25 write-budget fix in auth.js ahMe:
 * /v1/auth/me must refresh sessions.last_seen ONLY when the stored value is
 * older than 15 minutes. Before the fix every /me call rewrote the row (row +
 * indexes ≈ 3 rows written per call), which with the fleet's daily /me traffic
 * pushed the free D1 write budget past 100k rows/day and broke sign-ins with
 * the quota "busy" 503.
 * Run:  node --test me_last_seen.test.mjs   (needs migrations/ + node:sqlite)
 */
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import { createHash } from "node:crypto";
import { authRoute } from "./auth.js";

const db = new DatabaseSync(":memory:");
db.exec(readFileSync(new URL("./migrations/0001_accounts_entitlement.sql", import.meta.url), "utf8"));

let writes = 0, written = [];
const STORE = {
  prepare(sql) {
    let args = [];
    const api = {
      bind(...a) { args = a; return api; },
      first() { return db.prepare(sql).get(...args) ?? null; },
      all() { return { results: db.prepare(sql).all(...args) }; },
      run() {
        if (/^(UPDATE|INSERT|DELETE)/i.test(sql.trim())) { writes++; written.push(sql.slice(0, 60)); }
        return db.prepare(sql).run(...args);
      },
    };
    return api;
  },
};

const env = {
  USE_AUTH: "1", AUTH_SALT: "test-salt-0123456789", STORE,
  MAIL_FROM: "no-reply@sourovstore.dev", MAIL_FROM_NAME: "MovieHouse",
  ADMIN_EMAILS: "", OPS_TOKEN: "opstoken", SETUP_TOKEN: "setuptoken",
};

const sha = (t) => createHash("sha256").update(t + env.AUTH_SALT).digest("hex");
const now = Date.now();
const TOKEN = "a".repeat(64);

db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('u-1','me@example.com',1,'email',?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,app_version,first_seen,last_seen,revoked) VALUES ('dev-1','u-1','Redmi','android',8,?,?,0)").run(now, now);
for (const col of ["ALTER TABLE sessions ADD COLUMN sign_key TEXT", "ALTER TABLE sessions ADD COLUMN sign_key_version INTEGER DEFAULT 1"]) {
  try { db.exec(col); } catch { /* already there */ }
}
db.prepare("INSERT INTO sessions (token_hash,user_id,device_id,created,last_seen,expires,revoked,sign_key,sign_key_version) VALUES (?,?,?,?,?,?,0,'sk',1)")
  .run(sha(TOKEN), "u-1", "dev-1", now, now, now + 30 * 86400000);

const me = () => authRoute(new Request("https://api.sourovstore.dev/v1/auth/me", {
  method: "GET",
  headers: { authorization: "Bearer " + TOKEN },
}), env, {}, "/v1/auth/me");
const seen = () => db.prepare("SELECT last_seen FROM sessions WHERE token_hash = ?").get(sha(TOKEN)).last_seen;

let pass = 0, fail = 0;
const check = (name, cond, extra = "") => {
  (cond ? pass++ : fail++);
  console.log(`${cond ? "PASS" : "FAIL"} ${name}${extra ? "  " + extra : ""}`);
};

// 1. Stale last_seen (2h old) → the row IS refreshed.
writes = 0; written = [];
db.prepare("UPDATE sessions SET last_seen = ? WHERE token_hash = ?").run(now - 2 * 3600000, sha(TOKEN));
const before = seen();
const r1 = await me();
const after = seen();
check("stale last_seen: /me answers 200", r1.status === 200, "status=" + r1.status);
check("stale last_seen: row refreshed", Number(after) > Number(before), `${before} -> ${after}`);
check("stale last_seen: exactly 1 session write", written.filter(w => w.includes("sessions")).length === 1, JSON.stringify(written));

// 2. Fresh last_seen (just seen) → NO write, same value kept.
writes = 0; written = [];
const fresh = seen();
const r2 = await me();
check("fresh last_seen: /me answers 200", r2.status === 200);
check("fresh last_seen: value unchanged", Number(seen()) === Number(fresh), `${fresh} vs ${seen()}`);
check("fresh last_seen: zero writes", writes === 0, JSON.stringify(written));

// 3. 16 minutes stale → refreshed again.
writes = 0; written = [];
db.prepare("UPDATE sessions SET last_seen = ? WHERE token_hash = ?").run(Date.now() - 16 * 60000, sha(TOKEN));
const r3 = await me();
check("16m stale: refreshed", Number(seen()) > Date.now() - 61000, "seen=" + seen());
check("16m stale: exactly 1 session write", written.filter(w => w.includes("sessions")).length === 1, JSON.stringify(written));

// 4. 5 minutes stale (inside the window) → NOT refreshed.
writes = 0; written = [];
db.prepare("UPDATE sessions SET last_seen = ? WHERE token_hash = ?").run(Date.now() - 5 * 60000, sha(TOKEN));
const keep = seen();
await me();
check("5m stale: value kept", Number(seen()) === Number(keep));
check("5m stale: zero writes", writes === 0, "writes=" + writes + " -> " + JSON.stringify(written));

console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
