-- index ix_auth_codes_email
CREATE INDEX ix_auth_codes_email   ON auth_codes(email, created);

-- index ix_auth_codes_expires
CREATE INDEX ix_auth_codes_expires ON auth_codes(expires);

-- index ix_devices_push
CREATE INDEX ix_devices_push ON devices(push_token) WHERE push_token IS NOT NULL;

-- index ix_devices_user
CREATE INDEX ix_devices_user ON devices(user_id, revoked);

-- index ix_downloads_user
CREATE INDEX ix_downloads_user ON downloads(user_id, status);

-- index ix_payments_user
CREATE INDEX ix_payments_user ON payments(user_id, created);

-- index ix_progress_recent
CREATE INDEX ix_progress_recent ON watch_progress(user_id, updated);

-- index ix_sessions_expires
CREATE INDEX ix_sessions_expires ON sessions(expires);

-- index ix_sessions_user
CREATE INDEX ix_sessions_user    ON sessions(user_id, revoked);

-- index ix_subs_expiry
CREATE INDEX ix_subs_expiry ON subscriptions(status, expires);

-- index ix_subs_user
CREATE INDEX ix_subs_user   ON subscriptions(user_id, status, expires);

-- index ix_users_created
CREATE INDEX ix_users_created    ON users(created);

-- index kv_exp
CREATE INDEX kv_exp ON kv(exp);

-- index ux_payments_tran
CREATE UNIQUE INDEX ux_payments_tran ON payments(tran_id);

-- index ux_users_email
CREATE UNIQUE INDEX ux_users_email      ON users(email);

-- index ux_users_google_sub
CREATE UNIQUE INDEX ux_users_google_sub ON users(google_sub) WHERE google_sub IS NOT NULL;

-- table _cf_KV
CREATE TABLE _cf_KV (
        key TEXT PRIMARY KEY,
        value BLOB
      ) WITHOUT ROWID;

-- table admin_audit
CREATE TABLE admin_audit (
       id TEXT PRIMARY KEY, at INTEGER NOT NULL, email TEXT NOT NULL,
       action TEXT NOT NULL, target TEXT, detail TEXT, ip TEXT);

-- table admin_sessions
CREATE TABLE admin_sessions (
       token_hash TEXT PRIMARY KEY, email TEXT NOT NULL, ip TEXT,
       created INTEGER NOT NULL, last_seen INTEGER NOT NULL,
       expires INTEGER NOT NULL, revoked INTEGER NOT NULL DEFAULT 0);

-- table app_config
CREATE TABLE app_config (k TEXT PRIMARY KEY, v TEXT NOT NULL, updated_at INTEGER NOT NULL);

-- table app_secrets
CREATE TABLE app_secrets (k TEXT PRIMARY KEY, v TEXT NOT NULL, updated_at INTEGER NOT NULL);

-- table auth_codes
CREATE TABLE auth_codes (
  id         TEXT    PRIMARY KEY,
  email      TEXT    NOT NULL,
  code_hash  TEXT    NOT NULL,                     
  purpose    TEXT    NOT NULL DEFAULT 'login',     
  attempts   INTEGER NOT NULL DEFAULT 0,
  used       INTEGER NOT NULL DEFAULT 0,
  ip         TEXT,
  created    INTEGER NOT NULL,
  expires    INTEGER NOT NULL                      
);

-- table devices
CREATE TABLE devices (
  id          TEXT    PRIMARY KEY,                 
  user_id     TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  name        TEXT,                                
  platform    TEXT    NOT NULL DEFAULT 'android',
  app_version INTEGER,
  push_token  TEXT,                                
  first_seen  INTEGER NOT NULL,
  last_seen   INTEGER NOT NULL,
  revoked     INTEGER NOT NULL DEFAULT 0
);

-- table downloads
CREATE TABLE downloads (
  id         TEXT    PRIMARY KEY,
  user_id    TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  device_id  TEXT,
  type       TEXT    NOT NULL,                     
  tmdb_id    INTEGER NOT NULL,
  season     INTEGER,
  episode    INTEGER,
  quality    TEXT,
  size_bytes INTEGER,
  status     TEXT    NOT NULL DEFAULT 'active',    
  created    INTEGER NOT NULL,
  expires    INTEGER
);

-- table kv
CREATE TABLE kv (k TEXT PRIMARY KEY, v TEXT NOT NULL, exp INTEGER);

-- table payments
CREATE TABLE payments (
  id              TEXT    PRIMARY KEY,
  user_id         TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  subscription_id TEXT    REFERENCES subscriptions(id),
  gateway         TEXT    NOT NULL DEFAULT 'sslcommerz',
  tran_id         TEXT    NOT NULL,                
  val_id          TEXT,                            
  amount          INTEGER NOT NULL,                
  currency        TEXT    NOT NULL DEFAULT 'BDT',
  status          TEXT    NOT NULL DEFAULT 'initiated', 
  raw             TEXT,                            
  created         INTEGER NOT NULL,
  updated         INTEGER NOT NULL
);

-- table plans
CREATE TABLE plans (
  code             TEXT    PRIMARY KEY,            
  label            TEXT    NOT NULL,
  price_bdt        INTEGER NOT NULL DEFAULT 0,
  period_days      INTEGER NOT NULL DEFAULT 30,
  max_devices      INTEGER NOT NULL,
  download_quality TEXT    NOT NULL,               
  stream_quality   TEXT    NOT NULL DEFAULT 'max',
  ads              INTEGER NOT NULL DEFAULT 0,
  background       INTEGER NOT NULL DEFAULT 0,
  pip              INTEGER NOT NULL DEFAULT 0,
  max_downloads    INTEGER NOT NULL DEFAULT 0,     
  active           INTEGER NOT NULL DEFAULT 1,
  sort             INTEGER NOT NULL DEFAULT 0
);

-- table schema_migrations
CREATE TABLE schema_migrations (
  version    INTEGER PRIMARY KEY,
  name       TEXT    NOT NULL,
  applied_at INTEGER NOT NULL
);

-- table searches
CREATE TABLE searches (q TEXT PRIMARY KEY, label TEXT, n INTEGER NOT NULL DEFAULT 0, last INTEGER NOT NULL DEFAULT 0);

-- table sessions
CREATE TABLE sessions (
  token_hash TEXT    PRIMARY KEY,                  
  user_id    TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  device_id  TEXT,
  created    INTEGER NOT NULL,
  last_seen  INTEGER NOT NULL,
  expires    INTEGER NOT NULL,
  revoked    INTEGER NOT NULL DEFAULT 0
);

-- table subscriptions
CREATE TABLE subscriptions (
  id         TEXT    PRIMARY KEY,
  user_id    TEXT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  plan       TEXT    NOT NULL REFERENCES plans(code),
  status     TEXT    NOT NULL DEFAULT 'pending',   
  source     TEXT    NOT NULL DEFAULT 'sslcommerz',
  started    INTEGER,
  expires    INTEGER,
  auto_renew INTEGER NOT NULL DEFAULT 0,
  created    INTEGER NOT NULL,
  updated    INTEGER NOT NULL
);

-- table users
CREATE TABLE users (
  id             TEXT    PRIMARY KEY,              
  email          TEXT    NOT NULL,                 
  email_verified INTEGER NOT NULL DEFAULT 0,       
  name           TEXT,
  avatar         TEXT,
  auth_provider  TEXT    NOT NULL DEFAULT 'email', 
  google_sub     TEXT,                             
  password_hash  TEXT,                             
  country        TEXT,
  family_mode    INTEGER NOT NULL DEFAULT 0,
  status         TEXT    NOT NULL DEFAULT 'active',
  created        INTEGER NOT NULL,                 
  last_seen      INTEGER
);

-- table watch_progress
CREATE TABLE watch_progress (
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

-- view v_entitlement
CREATE VIEW v_entitlement AS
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