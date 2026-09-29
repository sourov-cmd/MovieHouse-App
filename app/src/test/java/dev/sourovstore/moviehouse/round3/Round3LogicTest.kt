package dev.sourovstore.moviehouse.round3

import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.notify.NewEpisodes
import dev.sourovstore.moviehouse.notify.PromoNotice
import dev.sourovstore.moviehouse.ui.search.SearchHints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pure rules behind My List sync, the rotating search hint and the promo notification. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Round3LogicTest {

    private fun card(id: Int, mb: String? = null, type: String = "movie", poster: String? = "p$id") =
        Card(id = id, type = type, title = "T$id", poster = poster, mbId = mb)

    @Test fun `a title has one identity, origin id first`() {
        assertEquals("mb:123", MyList.keyOf("movie", 5, "123"))
        assertEquals("tv:5", MyList.keyOf("tv", 5, null))
        assertEquals("movie:5", MyList.keyOf("movie", 5, ""))
    }

    @Test fun `the newer change wins on either side`() {
        val a = card(1, "a")
        val local = listOf(MyList.Entry("mb:a", a, at = 100))
        val remoteNewerRemoval = listOf(MyList.Entry("mb:a", a, at = 200, gone = true))
        assertTrue(MyList.merge(local, remoteNewerRemoval).single().gone)
        val remoteOlderRemoval = listOf(MyList.Entry("mb:a", a, at = 50, gone = true))
        assertFalse(MyList.merge(local, remoteOlderRemoval).single().gone)
    }

    @Test fun `merge keeps both phones' titles newest first and one row each`() {
        val l = listOf(MyList.Entry("mb:a", card(1, "a"), 100), MyList.Entry("mb:b", card(2, "b"), 300))
        val r = listOf(MyList.Entry("mb:c", card(3, "c"), 200), MyList.Entry("mb:a", card(1, "a"), 100))
        assertEquals(listOf("mb:b", "mb:c", "mb:a"), MyList.merge(l, r).map { it.key })
    }

    @Test fun `server rows are read and bad rows skipped`() {
        val text = """{"items":[
          {"key":"mb:a","updated":10,"removed":0,"card":"{\"id\":1,\"title\":\"A\"}"},
          {"key":"mb:b","updated":20,"removed":1,"card":"{\"id\":2,\"title\":\"B\"}"},
          {"key":"","updated":30,"card":"{\"id\":3}"},
          {"key":"mb:d","updated":0,"card":"{\"id\":4}"},
          {"key":"mb:e","updated":40,"card":"not json"}]}"""
        val rows = MyList.rowsOf(text)
        assertEquals(listOf("mb:a", "mb:b"), rows.map { it.key })
        assertTrue(rows[1].gone)
        assertTrue(MyList.read("garbage").isEmpty())
        assertTrue(MyList.read(null).isEmpty())
    }

    @Test fun `the hint never shows edition tags`() {
        assertEquals("Toxic", SearchHints.clean("Toxic [Hindi]"))
        assertEquals("Spider-Man: Brand New Day", SearchHints.clean("Spider-Man: Brand New Day[Hindi][CAM]"))
        assertEquals("Naruto: Shippuden", SearchHints.clean("  Naruto:   Shippuden "))
    }

    @Test fun `the notification alternates film and series and skips titles it cannot open`() {
        val films = listOf(card(1, "f1"), card(2, "f2"), card(3, null), card(4, "f4", poster = null))
        val series = listOf(card(11, "s1", "tv"), card(12, "f1", "tv"))
        val got = PromoNotice.pick(emptyList(), films, series)
        assertEquals(listOf("f1", "s1", "f2"), got.map { it.mbId })
        val many = (1..30).map { card(it, "m$it") }
        assertEquals(10, PromoNotice.pick(emptyList(), many, emptyList()).size)
    }

    @Test fun `a new episode is told once, a new season too, nothing when nothing changed`() {
        assertEquals(1 to 7, NewEpisodes.newest(mapOf(1 to 6), mapOf(1 to 7)))
        assertEquals(2 to 1, NewEpisodes.newest(mapOf(1 to 8), mapOf(1 to 8, 2 to 1)))
        assertEquals(null, NewEpisodes.newest(mapOf(1 to 8), mapOf(1 to 8)))
        assertEquals(null, NewEpisodes.newest(mapOf(1 to 8), emptyMap()))
        assertEquals(mapOf(1 to 8, 2 to 3), NewEpisodes.countsOf("""{"1":8,"2":3}"""))
    }
}
