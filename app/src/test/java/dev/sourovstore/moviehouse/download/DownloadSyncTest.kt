package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * এক অ্যাকাউন্ট, একাধিক ফোন — শেল্ফ মেলানোর নিয়মগুলো মেপে দেখা।
 * =============================================================================
 * ফাইল কখনো এক ফোন থেকে আরেক ফোনে যায় না; যায় শুধু তালিকা। তাই এখানে যা পরীক্ষা
 * করা হচ্ছে তা হলো: কোনটা \"অন্য ফোনে আছে\" বলে দেখানো উচিত, কোনটা নয়, আর সার্ভারে
 * পাঠানো/দেখানো লেখাগুলো ঠিক আছে কি না।
 */
class DownloadSyncTest {

    private fun row(
        type: String = "movie",
        id: Int = 1,
        season: Int? = null,
        episode: Int? = null,
        mine: Boolean = false,
        completed: Long = 1_000,
        device: String? = "Samsung A15",
        title: String? = "A Film",
        quality: String? = "1080p",
        size: Long? = 1_400_000_000,
    ) = ShelfRow(
        id = "r$id-${season ?: 0}-${episode ?: 0}-${if (mine) "m" else "o"}",
        type = type, tmdb_id = id, season = season, episode = episode,
        title = title, quality = quality, size_bytes = size,
        completed = completed, device_name = device, mine = mine,
    )

    @Test
    fun `the same film is the same row on any phone`() {
        assertEquals(SyncRules.key("movie", 155, null, null), SyncRules.key("movie", 155, 0, 0))
        assertEquals("tv:1396:2:4", SyncRules.key("TV", 1396, 2, 4))
        assertTrue(SyncRules.key("tv", 1396, 2, 4) != SyncRules.key("tv", 1396, 2, 5))
    }

    @Test
    fun `what is already here is never offered again`() {
        val rows = listOf(row(id = 155), row(id = 200, mine = true), row(id = 300))
        val local = setOf(SyncRules.key("movie", 300, null, null))
        val out = SyncRules.elsewhere(rows, local)
        assertEquals(listOf(155), out.map { it.tmdb_id })
    }

    @Test
    fun `one film on two other phones is one offer, the newest one`() {
        val rows = listOf(
            row(id = 155, completed = 100, device = "Redmi Note 12", quality = "720p"),
            row(id = 155, completed = 900, device = "Samsung A15", quality = "1080p"),
        )
        val out = SyncRules.elsewhere(rows, emptySet())
        assertEquals(1, out.size)
        assertEquals("1080p", out[0].quality)
        assertEquals("On Samsung A15", SyncRules.whereText(out[0]))
    }

    @Test
    fun `rows of this phone, and rows without an id, are not offers`() {
        val rows = listOf(row(id = 0), row(id = 12, mine = true))
        assertTrue(SyncRules.elsewhere(rows, emptySet()).isEmpty())
    }

    @Test
    fun `episodes are offered one by one`() {
        val rows = listOf(
            row(type = "tv", id = 1396, season = 2, episode = 4, title = "Breaking Bad"),
            row(type = "tv", id = 1396, season = 2, episode = 5, title = "Breaking Bad"),
        )
        val out = SyncRules.elsewhere(rows, setOf(SyncRules.key("tv", 1396, 2, 4)))
        assertEquals(1, out.size)
        assertEquals("Breaking Bad · S2E5", SyncRules.titleText(out[0]))
    }

    @Test
    fun `an unknown phone name still reads as a sentence`() {
        assertEquals("On your other phone", SyncRules.whereText(row(device = null)))
        assertEquals("On your other phone", SyncRules.whereText(row(device = "  ")))
    }

    @Test
    fun `nothing unknown is written on the row`() {
        assertEquals("1080p  ·  1.3 GB", SyncRules.detailText(row()))
        assertEquals("1080p", SyncRules.detailText(row(size = null)))
        assertEquals("", SyncRules.detailText(row(quality = null, size = 0)))
        assertEquals("Title 77", SyncRules.titleText(row(id = 77, title = null)))
    }

    @Test
    fun `the size reads the way the rest of the shelf reads`() {
        assertEquals("1.4 GB", sizeText(1_500_000_000L))
        assertEquals("381 MB", sizeText(400_000_000L))
    }

    @Test
    fun `the list sent to the server has the shape the server expects`() {
        val body = SyncRules.registerBody(
            listOf(
                SyncRules.Sent("movie", 155, null, null, "The \"Dark\" Knight", "/p.jpg", "1080p", "dash", 1_500_000_000, 42),
                SyncRules.Sent("tv", 1396, 2, 4, "Breaking Bad", null, null, "hls", 400_000_000, 43),
            )
        )
        assertTrue(body.startsWith("{\"items\":["))
        assertTrue(body.contains("\"type\":\"movie\",\"id\":155"))
        assertTrue(body.contains("\"season\":2,\"episode\":4"))
        assertTrue(body.contains("\\\"Dark\\\""))          // উদ্ধৃতি চিহ্ন পালানো হয়েছে
        assertTrue(body.contains("\"poster\":null"))
        assertFalse(body.contains("\"season\":null"))      // অজানা মানে পাঠানোই হয় না
        assertTrue(body.endsWith("]}"))
    }

    @Test
    fun `never more than two hundred rows in one call`() {
        val many = (1..250).map { SyncRules.Sent("movie", it, null, null, "F$it", null, null, null, 1, 1) }
        val body = SyncRules.registerBody(many)
        assertEquals(200, body.split("\"type\":\"movie\"").size - 1)
    }

    @Test
    fun `a delete tells the server only what it needs`() {
        assertEquals(
            "{\"type\":\"tv\",\"id\":1396,\"season\":2,\"episode\":4,\"allDevices\":false}",
            SyncRules.forgetBody("tv", 1396, 2, 4, false)
        )
        assertEquals(
            "{\"type\":\"movie\",\"id\":155,\"allDevices\":true}",
            SyncRules.forgetBody("movie", 155, null, null, true)
        )
    }
}
