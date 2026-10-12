-- MovieHouse — 0009 (2026-10-13): MovieBox titles on the "on your other phones" shelf.
-- A MovieBox-only title has a negative placeholder id that is the same on every phone (FNV hash of its
-- subject id), but another phone cannot OPEN it from the id alone: it needs the subject id and detail
-- path. mb_ref = "<subjectId>|<detailPath>", written by 1.2.49 when it registers a download.
ALTER TABLE downloads ADD COLUMN mb_ref TEXT;
