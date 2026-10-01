-- MovieHouse — 0005: ডাউনলোড তালিকা এক অ্যাকাউন্টের সব ফোনে মেলানোর জন্য
-- =============================================================================
-- আগের কলামগুলো ছোঁয়া হয় না, কোনো সারি মোছা হয় না — শুধু নতুন কলাম যোগ।
-- title/poster: অন্য ফোনের ডাউনলোড দেখানোর সময় ওই ফোনের নাম-ছবি দরকার, আর
-- সেটা এখানে না রাখলে প্রতিবার TMDB/গেটওয়ে ডাকতে হতো।
-- container: dash/hls/mkv — কোন ধরনের ফাইল, শুধু দেখানোর জন্য।
-- completed: ডাউনলোড শেষ হওয়ার সময় (created = শুরুর সময়)।
ALTER TABLE downloads ADD COLUMN title     TEXT;
ALTER TABLE downloads ADD COLUMN poster    TEXT;
ALTER TABLE downloads ADD COLUMN container TEXT;
ALTER TABLE downloads ADD COLUMN completed INTEGER;
CREATE INDEX IF NOT EXISTS ix_downloads_shelf ON downloads(user_id, status, expires);
