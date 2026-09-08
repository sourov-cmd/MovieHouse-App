-- MovieHouse — migration 0003: আসল অ্যাকাউন্ট পাসওয়ার্ড (v7, 2026-09-08)
-- =============================================================================
-- `users.password_hash` কলামটা 0001-এই ছিল, শুধু ব্যবহার হতো না। এখন সেটাই
-- ব্যবহার হচ্ছে — ফরম্যাট: pbkdf2$sha256$<rounds>$<salt hex>$<hash hex>
-- (PBKDF2-HMAC-SHA256, ২৫,০০০ রাউন্ড, প্রতি ইউজারের আলাদা salt)
--
-- নতুন যা লাগে সেটা শুধু একটা লাগামের টেবিল। worker চালু হলে নিজেই বানিয়ে নেয়
-- (`ahEnsure`), তাই এই ফাইলটা রেকর্ড — আলাদা করে চালানো বাধ্যতামূলক নয়।

CREATE TABLE IF NOT EXISTS pw_guard (
  k     TEXT    PRIMARY KEY,          -- "login:<email>" | "set:<email>" | "start:<ip>" | "adminpw:<email>"
  n     INTEGER NOT NULL DEFAULT 0,   -- এই জানালায় কতবার চেষ্টা হয়েছে
  first INTEGER NOT NULL,             -- জানালা শুরু (ms)
  last  INTEGER NOT NULL,             -- সর্বশেষ চেষ্টা (ms)
  until INTEGER NOT NULL DEFAULT 0    -- এই সময় পর্যন্ত বন্ধ (ms; 0 = খোলা)
);

-- ভুলে যাওয়া সারি পরিষ্কার রাখতে (ঐচ্ছিক, cron ছাড়াই চলবে):
-- DELETE FROM pw_guard WHERE until < unixepoch()*1000 AND last < unixepoch()*1000 - 86400000;
