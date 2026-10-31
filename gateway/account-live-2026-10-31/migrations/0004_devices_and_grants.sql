-- MovieHouse — migration 0004: ডিভাইস স্লট আর মেইল-ছাড়া অ্যাক্সেস (v8, 2026-09-08)
-- =============================================================================
-- কেন দরকার হলো: অ্যাপের device id ছিল random UUID, শুধু ফোনের ভেতরে জমা। অ্যাপ
-- আনইনস্টল/ডেটা ক্লিয়ার করলেই নতুন id — একই ফোন বারবার নতুন ডিভাইস হয়ে ফ্রি
-- প্ল্যানের ৩টা স্লট খেয়ে ফেলত, আর মালিক নিজের অ্যাকাউন্টেই "already on 3
-- devices" পেয়ে আটকে যাচ্ছিলেন।
--
--   devices.device_key  → ANDROID_ID থেকে বানানো স্থায়ী পরিচয় (রি-ইনস্টলেও এক)।
--                          একই key-র পুরনো সারি মানে একই ফোন, তাই স্লট খায় না।
--   users.otp_exempt    → অ্যাডমিন কাউকে ছাড় দিলে সে যেকোনো ফোন থেকে কোড ছাড়াই
--                          পাসওয়ার্ড বসাতে পারবে (মেইলের কোটা বাঁচাতে)।
--
-- worker চালু হলে এই দুটো কলাম নিজেই যোগ করে নেয় (`ahEnsure`), তাই ফাইলটা মূলত
-- রেকর্ড — নতুন D1-এ হাতে চালানোর জন্যও রাখা।

ALTER TABLE devices ADD COLUMN device_key TEXT;
ALTER TABLE users   ADD COLUMN otp_exempt INTEGER NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_devices_user_key ON devices (user_id, device_key);

-- একই ফোনের পুরনো ডুপ্লিকেট সারিগুলো ছেড়ে দেওয়া (নাম ও প্ল্যাটফর্ম এক, সবচেয়ে
-- নতুনটা থাকে)। ২০২৬-০৯-০৮-এ লাইভে চালানো হয়েছে: ১৮৫ → ১৭০ সক্রিয় ডিভাইস।
-- UPDATE devices SET revoked = 1 WHERE revoked = 0 AND EXISTS (
--   SELECT 1 FROM devices e WHERE e.user_id = devices.user_id AND e.revoked = 0
--     AND IFNULL(e.name,'') = IFNULL(devices.name,'')
--     AND IFNULL(e.platform,'') = IFNULL(devices.platform,'')
--     AND (e.last_seen > devices.last_seen
--          OR (e.last_seen = devices.last_seen AND e.id > devices.id)));
