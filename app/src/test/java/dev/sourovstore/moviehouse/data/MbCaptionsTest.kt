package dev.sourovstore.moviehouse.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * অরিজিন লাইব্রেরির সাবটাইটেল — ফাঁকা placeholder বাদ, আসলগুলোই রাখা।
 * =============================================================================
 * মালিকের রিপোর্ট, ২০২৬-০৯-১৫: *"অনেক ভিডিওর কিন্তু Subtitle পাওয়া যাচ্ছে না যেখানে নাকি
 * Moviebox নিজেও Subtitle দেয় আর আমাদেরও আলাদা করে Api দিয়ে Subtitle এর সিস্টেম আছে"*।
 *
 * ওই দিনই লাইভ এন্ডপয়েন্টে মেপে দেখা গেছে দুটো জিনিস:
 *
 *  ১. তাদের প্রতিটা উত্তরে একটা ৩৪ বাইটের `.srt` থাকে — পুরো লাইব্রেরিতে একই ফাইল
 *     (…/aa348f2541d13ffe1a8ea6f9e14f3ed5.srt), ভেতরে একটাই cue, কোনো লেখা নেই। এটাকে
 *     "English" বলে দেখালে দর্শক সাবটাইটেল চালু করেও কিছুই দেখতেন না।
 *  ২. একই subject ও একই resourceId-তে একবার ১০টা আসল ট্র্যাক আসে, একবার শুধু ওই
 *     placeholder — তাই একবার জিজ্ঞেস করাই যথেষ্ট নয় (retry MovieBoxMobile.captions-এ)।
 *
 * এখানে (১)-এর হিসাবটা যাচাই হয়: কোনটা placeholder আর কোনটা আসল।
 */
@RunWith(RobolectricTestRunner::class)
class MbCaptionsTest {

    private val placeholder =
        "https://pacdn.aoneroom.com/other/2024/09/18/aa348f2541d13ffe1a8ea6f9e14f3ed5.srt"

    @Test
    fun `their global placeholder is never a subtitle`() {
        // মাপা: url একই, size 34, lan "en", lanName "IN" — কোনো ভাষার নামই নয়।
        assertTrue(MovieBoxMobile.placeholderCaption(placeholder, 34L))
        // নাম বদলে দিলেও ৩৪ বাইট এখনো ফাঁকা।
        assertTrue(MovieBoxMobile.placeholderCaption("https://x/y/other.srt", 34L))
        // আসল ট্র্যাকের সবচেয়ে ছোটটা মাপা হয়েছিল ৯৩,৫৯৮ বাইট।
        assertFalse(MovieBoxMobile.placeholderCaption("https://x/y/en.srt", 93_598L))
        // size না বললে ফাইলটাকে সন্দেহ করা হয় না — নাম দেখেই ছাঁটা হয় শুধু।
        assertFalse(MovieBoxMobile.placeholderCaption("https://x/y/en.srt", 0L))
    }

    @Test
    fun `a real answer keeps its languages, in their own names, without duplicates`() {
        val arr = JSONArray(
            """[
              ${row(placeholder, "34", "en", "IN")},
              ${row("https://cdn/1/en.srt", "110446", "en", "English")},
              ${row("https://cdn/1/es.srt", "98806", "es", "Español")},
              ${row("https://cdn/1/hi.srt", "167770", "hi", "हिन्दी")},
              ${row("https://cdn/1/hi.srt?token=2", "167770", "hi", "हिन्दी")},
              ${row("", "120000", "bn", "বাংলা")},
              ${row("ftp://cdn/1/bn.srt", "120000", "bn", "বাংলা")}
            ]"""
        )
        val tracks = MovieBoxMobile.tracksOf(arr)
        assertEquals(listOf("English", "Español", "हिन्दी"), tracks.map { it.label })
        assertEquals(listOf("en", "es", "hi"), tracks.map { it.language })
    }

    @Test
    fun `an answer of nothing but the placeholder is an answer of nothing`() {
        val only = JSONArray("""[${row(placeholder, "34", "en", "IN")}]""")
        assertTrue(MovieBoxMobile.tracksOf(only).isEmpty())
        assertTrue(MovieBoxMobile.tracksOf(null).isEmpty())
        assertTrue(MovieBoxMobile.tracksOf(JSONArray("[]")).isEmpty())
    }

    @Test
    fun `a track with no language name still carries its code`() {
        val arr = JSONArray("""[${row("https://cdn/1/x.srt", "90000", "ta", "")}]""")
        val tracks = MovieBoxMobile.tracksOf(arr)
        assertEquals("TA", tracks.single().label)
        assertEquals("ta", tracks.single().language)
    }

    /** তাদের উত্তরের একটা সারি, ঠিক যেভাবে তারে পাঠায় (মাপা shape)। */
    private fun row(url: String, size: String, lan: String, lanName: String) =
        """{"url":"$url","size":"$size","lan":"$lan","lanName":"$lanName","delay":0}"""
}
