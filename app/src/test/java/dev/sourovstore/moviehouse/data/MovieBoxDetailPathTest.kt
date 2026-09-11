package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A MovieBox card must keep its detail path, whichever tier described it.
 *
 * The web tier published `detailPath`. The app tier — the only one still serving
 * video — publishes a full `detailUrl` and no `detailPath` at all; verified against
 * the live API on 2026-09-12, where every search row carried detailUrl and none
 * carried detailPath. While only the old name was read, the path was blank on every
 * MovieBox row, MbRegistry.put dropped the card, and the player had nothing left to
 * retry with: the viewer got "Could not reach MovieHouse" on a title MovieBox had
 * just offered. These vectors are taken verbatim from that live answer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MovieBoxDetailPathTest {

    private fun pathOf(json: String) = MovieBoxClient.detailPathOf(JSONObject(json))

    @Test
    fun `the app tier's full detail url becomes a path`() {
        assertEquals(
            "/detail/fight-club-hindi-sWQMJ5qh7H9",
            pathOf("""{"detailUrl":"https://movie-box.co/detail/fight-club-hindi-sWQMJ5qh7H9"}"""),
        )
        assertEquals(
            "/detail/sister-in-law-f-cked-gOlnmeg1rr6",
            pathOf("""{"detailUrl":"https://movie-box.co/detail/sister-in-law-f-cked-gOlnmeg1rr6"}"""),
        )
    }

    @Test
    fun `the web tier's own field still wins when it is there`() {
        assertEquals(
            "/detail/old-style",
            pathOf("""{"detailPath":"/detail/old-style","detailUrl":"https://movie-box.co/detail/new"}"""),
        )
    }

    @Test
    fun `a row with neither field yields nothing rather than a broken path`() {
        assertEquals("", pathOf("""{"subjectId":"1"}"""))
        assertEquals("", pathOf("""{"detailUrl":""}"""))
        assertEquals("", pathOf("""{"detailUrl":"https://movie-box.co"}"""))
    }

    @Test
    fun `a bare path arrives intact and is always rooted`() {
        assertEquals("/detail/x", pathOf("""{"detailUrl":"/detail/x"}"""))
        assertEquals("/detail/x", pathOf("""{"detailUrl":"detail/x"}"""))
    }
}
