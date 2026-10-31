-- One-time migration of the live D1 moviehouse-lib (2026-10-12): aka column, FTS triggers that index it, lib_flags.
ALTER TABLE lib_titles ADD COLUMN aka TEXT;
DROP TRIGGER IF EXISTS lib_titles_ad;
DROP TRIGGER IF EXISTS lib_titles_au;
CREATE TRIGGER lib_titles_ad AFTER DELETE ON lib_titles BEGIN
  INSERT INTO lib_fts(lib_fts, rowid, title, words) VALUES ('delete', old.num, old.title, trim(replace(old.slug, '-', ' ') || ' ' || coalesce(old.aka, '')));
END;
CREATE TRIGGER lib_titles_au AFTER UPDATE OF title, slug, aka ON lib_titles BEGIN
  INSERT INTO lib_fts(lib_fts, rowid, title, words) VALUES ('delete', old.num, old.title, trim(replace(old.slug, '-', ' ') || ' ' || coalesce(old.aka, '')));
  INSERT INTO lib_fts(rowid, title, words) VALUES (new.num, new.title, trim(replace(new.slug, '-', ' ') || ' ' || coalesce(new.aka, '')));
END;
DROP TRIGGER IF EXISTS lib_titles_ai;
CREATE TRIGGER lib_titles_ai AFTER INSERT ON lib_titles BEGIN
  INSERT INTO lib_fts(rowid, title, words) VALUES (new.num, new.title, trim(replace(new.slug, '-', ' ') || ' ' || coalesce(new.aka, '')));
END;
CREATE TABLE IF NOT EXISTS lib_flags (num INTEGER PRIMARY KEY, mb INTEGER NOT NULL DEFAULT 0, dup_of INTEGER, mb_hit TEXT, checked INTEGER NOT NULL DEFAULT 0);
