-- MovieHouse D1 — migration 0001: accounts + entitlement (Phase 4 & 6)
-- Target DB: moviehouse-store (6a263e22-4ffe-4f5c-829f-da371f0aefec), Cloudflare account 2
--
-- RULES HONOURED (owner sourov, RESUME-HERE-MOVIEBOX.md):
--   * সম্পূর্ণ additive. বিদ্যমান `kv` (5160 rows) ও `searches` (328 rows) টেবিলে
--     একটা লাইনও পরিবর্তন হয় না, ড্রপ হয় না।
--   * সব CREATE-এ IF NOT EXISTS — দুইবার চালালেও কিছু ভাঙবে না (idempotent)।
--   * প্রয়োগের আগে verify: `SELECT name FROM sqlite_master WHERE type='table'`
--   * এখনো APPLY করা হয়নি — owner-এর অনুমোদনের অপেক্ষায়।
--
-- প্ল্যানের মান /v1/config লাইভ রেসপন্স থেকে নেওয়া (free/plus/premium,
-- devices 1/2/4, downloadQuality 480p/1080p/max) — অনুমান নয়।

-- ---------------------------------------------------------------- migrations
CREATE TABLE IF NOT EXISTS schema_migrations (
  version    INTEGER PRIMARY KEY,
  name       TEXT    NOT NULL,
  applied_at INTEGER NOT NULL
);

-- -------------------------------------------------------------------- users
CREATE TABLE IF NOT EXISTS users (
  id             TEXT    PRIMARY KEY,              -- uuid v4
  email          TEXT    NOT NULL,                 -- always stored lowercase
  email_verified INTEGER NOT NULL DEFAULT 0,       -- 0/1
  name           TEXT,
  avatar         TEXT,
  auth_provider  TEXT    NOT NULL DEFAULT 'email', -- 'email' | 'google'
  google_sub     TEXT,                             -- Phase 9, NULL until then
  password_hash  TEXT,                             -- unused with OTP; kept for future
  country        TEXT,
  family_mode    INTEGER NOT NULL DEFAULT 0,
  status         TEXT    NOT NULL DEFAULT 'active',-- 'active'|'banned'|'deleted'
  created        INTEGER NOT NULL,                 -- epoch ms
  last_seen      INTEGER
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_users_email      ON users(email);
CREATE UNIQUE INDEX IF NOT EXISTS ux_users_google_sub ON users(google_sub) WHERE google_sub IS NOT NULL;
CREATE INDEX        IF NOT EXISTS ix_users_created    ON users(created);

-- --------------------------------------------------- email OTP / login codes
-- Brevo দিয়ে পাঠানো কোড। কোড কখনো plaintext-এ রাখা হয় না — শুধু hash।
CREATE TABLE IF NOT EXISTS auth_codes (
  id         TEXT    PRIMARY KEY,
  email      TEXT    NOT NULL,
  code_hash  TEXT    NOT NULL,                     -- sha256(code + salt)
  purpose    TEXT    NOT NULL DEFAULT 'login',     -- 'login'|'verify'|'delete'
  attempts   INTEGER NOT NULL DEFAULT 0,
  used       INTEGER NOT NULL DEFAULT 0,
  ip         TEXT,
  created    INTEGER NOT NULL,
  expires    INTEGER NOT NULL                      -- created + 10 min
);
CREATE INDEX IF NOT EXISTS ix_auth_codes_email   ON auth_codes(email, created);
CREATE INDEX IF NOT EXISTS ix_auth_codes_expires ON auth_codes(expires);

-- ------------------------------------------------------------------ devices
CREATE TABLE IF NOT EXISTS devices (
  id          TEXT    PRIMARY KEY,                 -- app-generated install id
  user_id     TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  name        TEXT,                                -- "Redmi Note 12"
  platform    TEXT    NOT NULL DEFAULT 'android',
  app_version INTEGER,
  push_token  TEXT,                                -- Phase 8 (FCM)
  first_seen  INTEGER NOT NULL,
  last_seen   INTEGER NOT NULL,
  revoked     INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS ix_devices_user ON devices(user_id, revoked);
CREATE INDEX IF NOT EXISTS ix_devices_push ON devices(push_token) WHERE push_token IS NOT NULL;

-- ----------------------------------------------------------------- sessions
CREATE TABLE IF NOT EXISTS sessions (
  token_hash TEXT    PRIMARY KEY,                  -- sha256 of bearer token
  user_id    TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  device_id  TEXT,
  created    INTEGER NOT NULL,
  last_seen  INTEGER NOT NULL,
  expires    INTEGER NOT NULL,
  revoked    INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS ix_sessions_user    ON sessions(user_id, revoked);
CREATE INDEX IF NOT EXISTS ix_sessions_expires ON sessions(expires);

-- ------------------------------------------------------------------- plans
CREATE TABLE IF NOT EXISTS plans (
  code             TEXT    PRIMARY KEY,            -- 'free'|'plus'|'premium'
  label            TEXT    NOT NULL,
  price_bdt        INTEGER NOT NULL DEFAULT 0,
  period_days      INTEGER NOT NULL DEFAULT 30,
  max_devices      INTEGER NOT NULL,
  download_quality TEXT    NOT NULL,               -- '480p'|'1080p'|'max'
  stream_quality   TEXT    NOT NULL DEFAULT 'max',
  ads              INTEGER NOT NULL DEFAULT 0,
  background       INTEGER NOT NULL DEFAULT 0,
  pip              INTEGER NOT NULL DEFAULT 0,
  max_downloads    INTEGER NOT NULL DEFAULT 0,     -- 0 = unlimited
  active           INTEGER NOT NULL DEFAULT 1,
  sort             INTEGER NOT NULL DEFAULT 0
);
-- LAUNCH PHASE (owner সিদ্ধান্ত, 2026-09-06): কোনো plan নেই, কোনো ad নেই।
-- সবাই 'free' পায় কিন্তু free-কে উদার করা হয়েছে — ৩ ডিভাইস, সর্বোচ্চ কোয়ালিটি,
-- বিজ্ঞাপন বন্ধ, ২০টা ডাউনলোড। plus/premium সারি রাখা আছে কিন্তু active=0,
-- তাই অ্যাপে কোনো প্ল্যান দেখাবে না; পরে দাম বসিয়ে active=1 করলেই চালু।
INSERT OR IGNORE INTO plans
  (code,label,price_bdt,period_days,max_devices,download_quality,stream_quality,ads,background,pip,max_downloads,active,sort)
VALUES
  ('free',   'Free',      0, 3650, 3, 'max',   'max', 0, 1, 1, 20, 1, 0),
  ('plus',   'Plus',      0,   30, 2, '1080p', 'max', 0, 1, 1, 25, 0, 1),
  ('premium','Premium',   0,   30, 4, 'max',   'max', 0, 1, 1, 0,  0, 2);
-- launch-এ দাম নেই (0)। মনিটাইজেশনের সময় UPDATE plans SET price_bdt=…, active=1।

-- ----------------------------------------------------------- subscriptions
CREATE TABLE IF NOT EXISTS subscriptions (
  id         TEXT    PRIMARY KEY,
  user_id    TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  plan       TEXT    NOT NULL REFERENCES plans(code),
  status     TEXT    NOT NULL DEFAULT 'pending',   -- 'pending'|'active'|'expired'|'cancelled'
  source     TEXT    NOT NULL DEFAULT 'sslcommerz',-- 'sslcommerz'|'manual'|'promo'
  started    INTEGER,
  expires    INTEGER,
  auto_renew INTEGER NOT NULL DEFAULT 0,
  created    INTEGER NOT NULL,
  updated    INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_subs_user   ON subscriptions(user_id, status, expires);
CREATE INDEX IF NOT EXISTS ix_subs_expiry ON subscriptions(status, expires);

-- ----------------------------------------------------------------- payments
CREATE TABLE IF NOT EXISTS payments (
  id              TEXT    PRIMARY KEY,
  user_id         TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  subscription_id TEXT    REFERENCES subscriptions(id),
  gateway         TEXT    NOT NULL DEFAULT 'sslcommerz',
  tran_id         TEXT    NOT NULL,                -- our id sent to SSLCommerz
  val_id          TEXT,                            -- SSLCommerz validation id
  amount          INTEGER NOT NULL,                -- poisha/BDT integer, no floats
  currency        TEXT    NOT NULL DEFAULT 'BDT',
  status          TEXT    NOT NULL DEFAULT 'initiated', -- initiated|success|failed|refunded
  raw             TEXT,                            -- gateway callback JSON
  created         INTEGER NOT NULL,
  updated         INTEGER NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_payments_tran ON payments(tran_id);
CREATE INDEX        IF NOT EXISTS ix_payments_user ON payments(user_id, created);

-- ---------------------------------------------------------------- downloads
CREATE TABLE IF NOT EXISTS downloads (
  id         TEXT    PRIMARY KEY,
  user_id    TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  device_id  TEXT,
  type       TEXT    NOT NULL,                     -- 'movie'|'tv'
  tmdb_id    INTEGER NOT NULL,
  season     INTEGER,
  episode    INTEGER,
  quality    TEXT,
  size_bytes INTEGER,
  status     TEXT    NOT NULL DEFAULT 'active',    -- 'active'|'expired'|'deleted'
  created    INTEGER NOT NULL,
  expires    INTEGER
);
CREATE INDEX IF NOT EXISTS ix_downloads_user ON downloads(user_id, status);

-- ----------------------------------------------------------- watch progress
CREATE TABLE IF NOT EXISTS watch_progress (
  user_id     TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  type        TEXT    NOT NULL,
  tmdb_id     INTEGER NOT NULL,
  season      INTEGER NOT NULL DEFAULT 0,
  episode     INTEGER NOT NULL DEFAULT 0,
  position_ms INTEGER NOT NULL DEFAULT 0,
  duration_ms INTEGER NOT NULL DEFAULT 0,
  updated     INTEGER NOT NULL,
  PRIMARY KEY (user_id, type, tmdb_id, season, episode)
);
CREATE INDEX IF NOT EXISTS ix_progress_recent ON watch_progress(user_id, updated);

-- --------------------------------------------------- effective entitlement
-- এক কোয়েরিতে "এই ইউজার এখন কী পায়" — worker প্রতি request-এ এটাই পড়বে।
-- কোনো active subscription না থাকলে স্বয়ংক্রিয়ভাবে free.
CREATE VIEW IF NOT EXISTS v_entitlement AS
SELECT
  u.id                                   AS user_id,
  COALESCE(s.plan, 'free')               AS plan,
  p.max_devices,
  p.download_quality,
  p.stream_quality,
  p.ads,
  p.background,
  p.pip,
  p.max_downloads,
  s.expires                              AS plan_expires
FROM users u
LEFT JOIN subscriptions s
  ON s.user_id = u.id
 AND s.status  = 'active'
 AND (s.expires IS NULL OR s.expires > CAST(strftime('%s','now') AS INTEGER) * 1000)
LEFT JOIN plans p
  ON p.code = COALESCE(s.plan, 'free');

INSERT OR IGNORE INTO schema_migrations (version, name, applied_at)
VALUES (1, 'accounts_entitlement', CAST(strftime('%s','now') AS INTEGER) * 1000);
