-- MovieHouse Library (mh-lib, Cloudflare account 3): the cinefreak index the app plays from (2026-10-09).
-- One title = one WordPress post of the source. `num` = 2,000,000,000 + post id: stable, 32-bit, never reused.
CREATE TABLE IF NOT EXISTS lib_titles (
  num INTEGER PRIMARY KEY,
  slug TEXT NOT NULL UNIQUE,
  type INTEGER NOT NULL,            -- 1 film, 2 series
  title TEXT NOT NULL,
  year INTEGER,
  poster TEXT,
  overview TEXT,
  genres TEXT,                      -- "Comedy, Romance"
  language TEXT,                    -- "Bengali", "Hindi & English (Dual Audio)"
  country TEXT,
  rating REAL,
  release_date TEXT,                -- YYYY-MM-DD
  runtime INTEGER,                  -- minutes
  tmdb_id INTEGER,
  imdb_id TEXT,
  status TEXT,                      -- a series: "All Episodes Added" / "Ongoing"
  cats TEXT,                        -- the source's categories, comma-joined (card badges)
  ott TEXT,                         -- the platform(s) the source names: "Chorki", "Hoichoi"
  published TEXT,
  modified TEXT,
  hash TEXT NOT NULL,               -- the crawler's page hash: same hash = nothing to write
  files_n INTEGER NOT NULL DEFAULT 0,
  playable INTEGER NOT NULL DEFAULT 0,   -- 1 when at least one file has a direct URL
  adult INTEGER NOT NULL DEFAULT 0,
  first_seen INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  aka TEXT                          -- the post's other name: "Nilar Baba - Deiva Thirumagal" -> title Nilar Baba, aka Deiva Thirumagal
);
CREATE INDEX IF NOT EXISTS lib_titles_new ON lib_titles(playable, adult, first_seen DESC);
CREATE INDEX IF NOT EXISTS lib_titles_year ON lib_titles(type, year);

-- name search: FTS5 over title + slug words + aka, kept in step by the triggers below
CREATE VIRTUAL TABLE IF NOT EXISTS lib_fts USING fts5(title, words, content='lib_titles', content_rowid='num', tokenize='unicode61 remove_diacritics 2');
CREATE TRIGGER IF NOT EXISTS lib_titles_ai AFTER INSERT ON lib_titles BEGIN
  INSERT INTO lib_fts(rowid, title, words) VALUES (new.num, new.title, trim(replace(new.slug, '-', ' ') || ' ' || coalesce(new.aka, '')));
END;
CREATE TRIGGER IF NOT EXISTS lib_titles_ad AFTER DELETE ON lib_titles BEGIN
  INSERT INTO lib_fts(lib_fts, rowid, title, words) VALUES ('delete', old.num, old.title, trim(replace(old.slug, '-', ' ') || ' ' || coalesce(old.aka, '')));
END;
CREATE TRIGGER IF NOT EXISTS lib_titles_au AFTER UPDATE OF title, slug, aka ON lib_titles BEGIN
  INSERT INTO lib_fts(lib_fts, rowid, title, words) VALUES ('delete', old.num, old.title, trim(replace(old.slug, '-', ' ') || ' ' || coalesce(old.aka, '')));
  INSERT INTO lib_fts(rowid, title, words) VALUES (new.num, new.title, trim(replace(new.slug, '-', ' ') || ' ' || coalesce(new.aka, '')));
END;

CREATE TABLE IF NOT EXISTS lib_episodes (
  num INTEGER NOT NULL,
  season INTEGER NOT NULL,
  ep INTEGER NOT NULL,
  name TEXT,
  aired TEXT,
  runtime INTEGER,
  lang TEXT,
  PRIMARY KEY (num, season, ep)
);

CREATE TABLE IF NOT EXISTS lib_files (
  fid TEXT PRIMARY KEY,             -- the host's file id
  num INTEGER NOT NULL,
  season INTEGER,                   -- NULL for a film
  ep_from INTEGER,
  ep_to INTEGER,                    -- an episode pack spans ep_from..ep_to
  quality INTEGER,                  -- 480 / 720 / 1080 / 2160
  hevc INTEGER NOT NULL DEFAULT 0,
  size_mb REAL,
  label TEXT,
  lang TEXT,
  host TEXT,                        -- 'r2' (direct, ranged), 'gd' (Google Drive page, no direct link), 'unknown'
  url TEXT,                         -- the direct file, when host = 'r2'
  sub_url TEXT,                     -- an English SRT the source attached, when any
  bytes INTEGER,
  start_ms INTEGER NOT NULL DEFAULT 0   -- where the film begins past the uploader's spoken advert (crawler-measured)
);
CREATE INDEX IF NOT EXISTS lib_files_num ON lib_files(num, season, ep_from);

CREATE TABLE IF NOT EXISTS lib_meta (k TEXT PRIMARY KEY, v TEXT);

-- small public files (the platform logos of the Home row): k = "logo/chorki.png"
CREATE TABLE IF NOT EXISTS lib_assets (k TEXT PRIMARY KEY, mime TEXT NOT NULL, b64 TEXT NOT NULL, updated_at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS lib_titles_seen ON lib_titles(first_seen DESC);

-- Shelf flags (2026-10-12, owner: "শুধু যেগুলো Moviebox এ নাই শুধু সেগুলোই ক্যাটাগরিগুলোতে ঢুকবে"). Written by the matcher
-- (moviehouse-lib-index/mbmatch.py), never by ingest, and kept apart from lib_titles so a flag costs one row and no
-- search-table rewrite. mb = 1: MovieBox plays the same work in this copy's language (by the app's own LibMerge rule),
-- so the copy stays out of the Home shelf, the platform grids and the counts, and is still found by search and offered
-- as "Watch from Library". dup_of = the num of a better copy of the same work in the Library itself: hidden everywhere.
CREATE TABLE IF NOT EXISTS lib_flags (
  num INTEGER PRIMARY KEY,
  mb INTEGER NOT NULL DEFAULT 0,
  dup_of INTEGER,
  mb_hit TEXT,                      -- the MovieBox title that covers it (for the audit)
  checked INTEGER NOT NULL DEFAULT 0
);
-- a series' main card lists the seasons of every post pointing at it (2026-10-12): one index probe per title page
CREATE INDEX IF NOT EXISTS lib_flags_dup ON lib_flags(dup_of);
