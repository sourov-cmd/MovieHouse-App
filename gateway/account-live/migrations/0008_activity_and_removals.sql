-- MovieHouse D1 — migration 0008: activity (who is in the app, how long) + watch-history removal tombstones
-- Target DB: moviehouse-store (6a263e22-4ffe-4f5c-829f-da371f0aefec), Cloudflare account 2
-- Additive; IF NOT EXISTS; the worker creates both tables lazily too (activity.js, progress.js),
-- so this file documents the schema rather than gating the deploy.

CREATE TABLE IF NOT EXISTS activity_days (
  user_id   TEXT    NOT NULL,
  day       TEXT    NOT NULL,                 -- local day (app_config.activity_tz_min, default Asia/Dhaka)
  platform  TEXT    NOT NULL DEFAULT 'android',
  device_id TEXT    NOT NULL DEFAULT '',
  seconds   INTEGER NOT NULL DEFAULT 0,       -- foreground seconds that day on that device
  opens     INTEGER NOT NULL DEFAULT 0,       -- times the app came to the foreground
  first_at  INTEGER NOT NULL,
  last_at   INTEGER NOT NULL,                 -- last beat; within 15 min = "live now"
  app_version INTEGER,
  hours     TEXT    NOT NULL DEFAULT '000000000000000000000000', -- 24-char mask of local hours used
  PRIMARY KEY (user_id, day, platform, device_id)
);

CREATE TABLE IF NOT EXISTS watch_removed (
  user_id TEXT    NOT NULL,
  k       TEXT    NOT NULL,                   -- 'type:tmdb_id:season:episode', or '*' = clear-all
  removed INTEGER NOT NULL,
  PRIMARY KEY (user_id, k)
);

INSERT OR IGNORE INTO schema_migrations (version, name, applied_at)
VALUES (8, '0008_activity_and_removals', CAST(strftime('%s','now') AS INTEGER) * 1000);
