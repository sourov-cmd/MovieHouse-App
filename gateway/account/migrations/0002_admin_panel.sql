-- MovieHouse D1 — migration 0002: admin panel (hidden control room)
-- Target DB: moviehouse-store (6a263e22-4ffe-4f5c-829f-da371f0aefec), Cloudflare account 2
--
-- RULES HONOURED (owner sourov, RESUME-HERE-MOVIEBOX.md):
--   * সম্পূর্ণ additive — 0001-এর কোনো টেবিল ছোঁয়া হয় না।
--   * সব CREATE-এ IF NOT EXISTS — বারবার চালালেও কিছু ভাঙে না।
--   * worker নিজেও এই টেবিলগুলো lazily তৈরি করে, তাই মাইগ্রেশন না চালালেও
--     প্যানেল কাজ করে; ফাইলটা রাখা হচ্ছে যাতে স্কিমা repo-তেও লেখা থাকে (Rule 4)।

-- অ্যাডমিন সেশন — অ্যাপের `sessions` টেবিল থেকে সম্পূর্ণ আলাদা।
-- অ্যাপের টোকেন দিয়ে কখনোই /v1/admin/* ছোঁয়া যায় না।
CREATE TABLE IF NOT EXISTS admin_sessions (
  token_hash TEXT PRIMARY KEY,          -- sha256(token + AUTH_SALT)
  email      TEXT NOT NULL,             -- অবশ্যই ADMIN_EMAILS-এর একটা
  ip         TEXT,
  created    INTEGER NOT NULL,
  last_seen  INTEGER NOT NULL,
  expires    INTEGER NOT NULL,          -- created + ১২ ঘণ্টা
  revoked    INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS ix_admin_sessions_exp ON admin_sessions(expires);

-- অ্যাডমিন যা যা করলো তার স্থায়ী রেকর্ড (কে, কখন, কী, কোন IP)
CREATE TABLE IF NOT EXISTS admin_audit (
  id     TEXT PRIMARY KEY,
  at     INTEGER NOT NULL,
  email  TEXT NOT NULL,
  action TEXT NOT NULL,                 -- user_ban / config / download_revoke / admin_login ...
  target TEXT,
  detail TEXT,
  ip     TEXT
);
CREATE INDEX IF NOT EXISTS ix_admin_audit_at ON admin_audit(at);

-- রানটাইম সুইচ — প্যানেল থেকে বদলানো যায়, worker রিডিপ্লয় লাগে না
CREATE TABLE IF NOT EXISTS app_config (
  k          TEXT PRIMARY KEY,
  v          TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);

INSERT OR IGNORE INTO schema_migrations (version, name, applied_at)
VALUES (2, '0002_admin_panel', CAST(strftime('%s','now') AS INTEGER) * 1000);
