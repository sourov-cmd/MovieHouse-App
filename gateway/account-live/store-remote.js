/**
 * Failover store (2026-10-13). When CF2's D1 is over its free daily limit, sign-in and sign-up stop.
 * The `store_mode` key in the APK KV namespace then decides where SQL goes:
 *   missing / "local"  -> env.STORE (the normal D1, nothing changes)
 *   "remote"           -> the copy of the accounts database in the CF5 account (Clipnetpro), through mh-store-bridge
 * All logic and secrets (AUTH_SALT, signing keys) stay in this worker; only the SQL travels.
 * The object below behaves like a D1 binding for what this worker uses: prepare().bind().first()/all()/run(),
 * and batch() (one transaction on the other side).
 */

const RS_URL = "https://mh-store-bridge.clipnetpro.workers.dev/q";
const RS_MODE_TTL_MS = 20_000;
let rsMode = "local";
let rsModeAt = 0;
let rsStore = null; // one per isolate, so per-store "table ready" caches keep working

class RemoteError extends Error {}

function rsCheck(params) {
  for (const v of params) {
    if (v === undefined) throw new RemoteError("D1_TYPE_ERROR: Type 'undefined' not supported for value 'undefined'");
  }
  return params;
}

class RemoteStmt {
  constructor(db, sql, params = []) { this.db = db; this.sql = sql; this.params = params; }
  bind(...a) { return new RemoteStmt(this.db, this.sql, rsCheck(a)); }
  _wire() { return { sql: this.sql, params: this.params }; }
  async all() { return this.db._one(this._wire()); }
  async run() { return this.db._one(this._wire()); }
  async first(col) {
    const r = await this.db._one(this._wire());
    const row = (r.results && r.results[0]) || null;
    if (!row) return null;
    if (col === undefined) return row;
    if (!(col in row)) throw new RemoteError("D1_COLUMN_NOTFOUND: Column not found: " + col);
    return row[col];
  }
  async raw() {
    const r = await this.db._one(this._wire());
    return (r.results || []).map((x) => Object.values(x));
  }
}

class RemoteD1 {
  constructor(url, key) { this.url = url; this.key = key; }
  prepare(sql) { return new RemoteStmt(this, sql); }
  async batch(stmts) {
    const j = await this._post({ batch: stmts.map((s) => s._wire()) });
    return j.results;
  }
  async _one(w) { return (await this._post(w)).result; }
  async _post(body) {
    let r;
    try {
      r = await fetch(this.url, {
        method: "POST",
        headers: { "content-type": "application/json", "x-bridge-key": this.key },
        body: JSON.stringify(body),
        signal: AbortSignal.timeout(15_000),
      });
    } catch (e) {
      throw new RemoteError("D1_ERROR: failover store unreachable: " + String(e?.message || e));
    }
    const j = await r.json().catch(() => null);
    if (!j) throw new RemoteError("D1_ERROR: failover store HTTP " + r.status);
    if (!j.ok) throw new RemoteError(String(j.error || "D1_ERROR: failover store error"));
    return j;
  }
}

/** The env this request runs with: the same object, or a view of it whose STORE is the failover copy. */
export async function mhStoreEnv(env) {
  const now = Date.now();
  if (now >= rsModeAt) {
    rsModeAt = now + RS_MODE_TTL_MS;
    try {
      const v = env.APK ? await env.APK.get("store_mode") : null;
      rsMode = String(v || "local").trim().toLowerCase() === "remote" ? "remote" : "local";
    } catch {
      /* KV unreadable: keep the last known mode */
    }
  }
  if (rsMode !== "remote" || !env.BRIDGE_KEY) return env;
  if (!rsStore) rsStore = new RemoteD1(RS_URL, env.BRIDGE_KEY);
  return new Proxy(env, { get: (t, k) => (k === "STORE" ? rsStore : t[k]) });
}

export const mhStoreModeNow = () => rsMode;
