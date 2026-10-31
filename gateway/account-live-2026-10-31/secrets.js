/**
 * MovieHouse \u2014 \u09b8\u09bf\u0995\u09cd\u09b0\u09c7\u099f \u09b0\u09bf\u09a1\u09be\u09b0
 * =============================================================================
 * Brevo \u0993 Turnstile-\u098f\u09b0 \u099a\u09be\u09ac\u09bf worker binding-\u098f \u09a5\u09be\u0995\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7, \u0985\u09a5\u09ac\u09be \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0
 * D1-\u09a4\u09c7 AES-GCM \u09a6\u09bf\u09af\u09bc\u09c7 \u098f\u09a8\u0995\u09cd\u09b0\u09bf\u09aa\u09cd\u099f \u0995\u09b0\u09be \u0985\u09ac\u09b8\u09cd\u09a5\u09be\u09af\u09bc\u0964 \u098f\u0987 \u09ab\u09be\u0987\u09b2 \u09b6\u09c1\u09a7\u09c1 \u09b8\u09c7\u099f\u09be \u09aa\u09a1\u09bc\u09c7\u0964
 *
 * (\u0986\u0997\u09c7 \u09af\u09c7 \u098f\u0995\u0995\u09be\u09b2\u09c0\u09a8 \u09b8\u09c7\u099f\u0986\u09aa \u09aa\u09c7\u099c \u09a6\u09bf\u09af\u09bc\u09c7 \u099a\u09be\u09ac\u09bf \u09ac\u09b8\u09be\u09a8\u09cb \u09b9\u09af\u09bc\u09c7\u099b\u09bf\u09b2, \u09b8\u09c7\u099f\u09be \u0995\u09be\u099c \u09b6\u09c7\u09b7\u09c7 \u09b8\u09b0\u09bf\u09af\u09bc\u09c7
 *  \u09a6\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09c7 \u2014 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09ac\u09be\u0987\u09b0\u09c7 \u0986\u09b0 \u0995\u09cb\u09a8\u09cb \u0993\u09af\u09bc\u09c7\u09ac \u09aa\u09c7\u099c \u09a8\u09c7\u0987\u0964 \u099a\u09be\u09ac\u09bf \u09ac\u09a6\u09b2\u09be\u09a4\u09c7 \u09b9\u09b2\u09c7
 *  Cloudflare-\u098f binding \u09ac\u09b8\u09be\u09b2\u09c7\u0987 \u09b8\u09c7\u099f\u09be D1-\u09b0 \u0995\u09aa\u09bf\u0995\u09c7 \u099b\u09be\u09aa\u09bf\u09af\u09bc\u09c7 \u09af\u09be\u09ac\u09c7\u0964)
 */

const SECRET_TABLE =
  "CREATE TABLE IF NOT EXISTS app_secrets (k TEXT PRIMARY KEY, v TEXT NOT NULL, updated_at INTEGER NOT NULL)";

/* ------------------------------------------------------------ crypto utils */
async function suKey(env) {
  const salt = env.AUTH_SALT || "mh-fallback-salt";
  const raw = await crypto.subtle.digest("SHA-256", new TextEncoder().encode("mhsec:" + salt));
  return crypto.subtle.importKey("raw", raw, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
}
function suB64(buf) {
  let s = "";
  const b = new Uint8Array(buf);
  for (let i = 0; i < b.length; i++) s += String.fromCharCode(b[i]);
  return btoa(s);
}
function suUnB64(str) {
  const bin = atob(str);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}
async function suEncrypt(env, plain) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv },
    await suKey(env),
    new TextEncoder().encode(plain)
  );
  return "v1:" + suB64(iv) + ":" + suB64(ct);
}
async function suDecrypt(env, blob) {
  const parts = String(blob).split(":");
  if (parts.length !== 3 || parts[0] !== "v1") return null;
  try {
    const pt = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv: suUnB64(parts[1]) },
      await suKey(env),
      suUnB64(parts[2])
    );
    return new TextDecoder().decode(pt);
  } catch {
    return null;
  }
}

/** env-\u098f \u09a5\u09be\u0995\u09b2\u09c7 \u09b8\u09c7\u099f\u09be, \u09a8\u0987\u09b2\u09c7 D1-\u09a4\u09c7 \u099c\u09ae\u09be \u098f\u09a8\u0995\u09cd\u09b0\u09bf\u09aa\u09cd\u099f\u09c7\u09a1 \u0995\u09aa\u09bf\u0964 */
export async function mhSecret(env, name) {
  if (env[name]) return env[name];
  try {
    const row = await env.STORE.prepare("SELECT v FROM app_secrets WHERE k = ?").bind(name).first();
    if (row && row.v) return await suDecrypt(env, row.v);
  } catch {
    /* \u099f\u09c7\u09ac\u09bf\u09b2 \u098f\u0996\u09a8\u09cb \u09a8\u09c7\u0987 \u2014 \u0995\u09bf\u099b\u09c1\u0987 \u09b8\u09c7\u099f \u0995\u09b0\u09be \u09b9\u09af\u09bc\u09a8\u09bf */
  }
  return null;
}


/** 2026-10-31 (Viktor): owner adds/replaces a Brevo account from the admin panel (no deploy, no Cloudflare
 * dashboard). Stored AES-GCM encrypted like every other app secret; value null deletes it. */
export async function mhSecretSet(env, name, value) {
  await env.STORE.prepare(SECRET_TABLE).run();
  if (value == null || value === "") {
    await env.STORE.prepare("DELETE FROM app_secrets WHERE k = ?").bind(name).run();
    return;
  }
  await env.STORE.prepare(
    "INSERT INTO app_secrets (k, v, updated_at) VALUES (?, ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, updated_at = excluded.updated_at"
  ).bind(name, await suEncrypt(env, String(value)), Date.now()).run();
}
export default { mhSecret, mhSecretSet };