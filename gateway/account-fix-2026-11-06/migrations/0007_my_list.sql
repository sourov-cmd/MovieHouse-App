-- MovieHouse — অ্যাকাউন্টের "My List" (মালিক, ২০২৬-০৯-২৯)। list.js নিজেও প্রথম কলে এটা
-- চালায় (CREATE IF NOT EXISTS), তাই আলাদা করে চালানো বাধ্যতামূলক নয়; যতবার খুশি চালানো যায়।
CREATE TABLE IF NOT EXISTS my_list (
  user_id TEXT NOT NULL,
  k       TEXT NOT NULL,
  type    TEXT NOT NULL,
  tmdb_id INTEGER NOT NULL DEFAULT 0,
  mb_id   TEXT,
  card    TEXT NOT NULL,
  updated INTEGER NOT NULL,
  removed INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (user_id, k)
);
CREATE INDEX IF NOT EXISTS ix_my_list_recent ON my_list(user_id, updated);
