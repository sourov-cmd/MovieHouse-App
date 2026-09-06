/**
 * MovieHouse — সিক্রেট রিডার
 * =============================================================================
 * Brevo ও Turnstile-এর চাবি worker binding-এ থাকতে পারে, অথবা মালিকের নিজের
 * D1-তে AES-GCM দিয়ে এনক্রিপ্ট করা অবস্থায়। এই ফাইল শুধু সেটা পড়ে।
 *
 * (আগে যে এককালীন সেটআপ পেজ দিয়ে চাবি বসানো হয়েছিল, সেটা কাজ শেষে সরিয়ে
 *  দেওয়া হয়েছে — অ্যাপের বাইরে আর কোনো ওয়েব পেজ নেই। চাবি বদলাতে হলে
 *  Cloudflare-এ binding বসালেই সেটা D1-র কপিকে ছাপিয়ে যাবে।)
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

/** env-এ থাকলে সেটা, নইলে D1-তে জমা এনক্রিপ্টেড কপি। */
export async function mhSecret(env, name) {
  if (env[name]) return env[name];
  try {
    const row = await env.STORE.prepare("SELECT v FROM app_secrets WHERE k = ?").bind(name).first();
    if (row && row.v) return await suDecrypt(env, row.v);
  } catch {
    /* টেবিল এখনো নেই — কিছুই সেট করা হয়নি */
  }
  return null;
}


export default { mhSecret };
