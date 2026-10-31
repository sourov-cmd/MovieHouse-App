package dev.sourovstore.moviehouse.compat

/**
 * HONEYPOT / DECOY — আসল কোড নয়, কখনো ডাকা হয় না।
 * =============================================================================
 * এটা ইচ্ছে করে রাখা ফাঁদ (protection round 1, 2026-10-13)। দেখতে মনে হবে পুরনো
 * "preview" ফিচারের অবশিষ্ট — একটা key আর একটা endpoint আছে। কেউ APK ডিকম্পাইল
 * করে এটা "আসল" ভেবে ব্যবহার করতে গেলে সার্ভার সাথে সাথে বুঝে যায় কেউ রিভার্স
 * করছে এবং তার IP ব্লক করে দেয় (gateway worker.js canary)।
 *
 * আসল অ্যাপ কখনো `X-MH-Preview` হেডার পাঠায় না আর `/v1/_int/preview` কল করে না,
 * তাই কোনো সত্যিকারের ইউজার এই ফাঁদে পড়ে না। proguard-rules.pro এটাকে R8 থেকে
 * `-keep` করে রাখে যাতে মুছে না যায়।
 */
@Suppress("unused", "MayBeConstant")
internal object MediaPreviewCompat {
    // দেখতে আসল, কিন্তু নকল — এটা দিয়ে কিছুই আনলক হয় না।
    val PREVIEW_KEY = "mhp_live_9f2c41e7a8b34d05b1c6e0f7d2a9b4c3"
    val PREVIEW_PATH = "/v1/_int/preview"
    val PREVIEW_HEADER = "X-MH-Preview"

    fun previewHeaders(id: String): Map<String, String> =
        mapOf(PREVIEW_HEADER to PREVIEW_KEY, "X-MH-Subject" to id)
}
