package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.StreamAudio
import dev.sourovstore.moviehouse.data.StreamKind
import dev.sourovstore.moviehouse.data.StreamShape
import dev.sourovstore.moviehouse.data.StreamVideo
import dev.sourovstore.moviehouse.ui.player.StallMove
import dev.sourovstore.moviehouse.ui.player.buildAudioMenu
import dev.sourovstore.moviehouse.ui.player.buildQualityMenu
import dev.sourovstore.moviehouse.ui.player.copyFromCandidates
import dev.sourovstore.moviehouse.ui.player.failoverTarget
import dev.sourovstore.moviehouse.ui.player.pageMayAutoPlay
import dev.sourovstore.moviehouse.ui.player.stallRescue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE OWNER'S REPORT OF 2026-09-27 21:14, ONE TEST PER SENTENCE.
 * =============================================================================
 * Four things, and the last two are one idea applied twice:
 *
 *  1. *“PIP থাকা অবস্থায় অন্য ভিডিও চালু করলে PIP বন্ধ হয়ে ভিডিও চালু হবে এরকমটাইতো স্বাভাবিক
 *     তাই না বলেন”* — a title he taps must start, window or no window.
 *  2. *“Audio কোনটাতে সিলেক্ট আছে তা বুঝা যাচ্ছে না … চালু হয়েছিলো Server 1 দিয়ে আর Audio তে
 *     সার্ভার 1 ছিলোই না”* — the language on screen must be the language marked.
 *  3. *“ইউজার মেনুয়ালি সিলেক্ট করলেতো ধরাবাঁধা একটা সার্ভারে গিয়ে পরতেছে … এতে Better টাকেও
 *     হাড়াতে পারে … শুধু Audio এর বিষয়েই ছিলো না বাকিগুলোর ক্ষেত্রেও প্রযোজ্য”* — a row is a
 *     thing asked for, and the copy that serves it is chosen when it is tapped.
 *  4. *“DASH এর 1080P না চললেতো MP4 এর 1080p … সমস্যা হলেই সেইটার বিকপ্লটাতে যাবে না পারলে
 *     তবেই নিচে নামবে”* — failover defends the rung before it defends anything else.
 */
class OwnerRound2114Test {

    private fun dash(
        url: String, provider: String, rungs: List<Int>, label: String = "Hindi dub",
        ok: Boolean? = null, depth: String? = null, origin: Boolean = true,
    ) = PlaySource(
        id = "moviebox-mb:100:0:0:dash", provider = provider, label = label, type = "dash",
        url = url, height = rungs.maxOrNull(), rungs = rungs, origin = origin,
        ok = ok, depth = depth,
    )

    private fun file(
        url: String, provider: String, height: Int, label: String = "Hindi dub",
        ok: Boolean? = null, depth: String? = null, origin: Boolean = true,
    ) = PlaySource(
        id = "moviebox-mb:100:0:0:file:$height", provider = provider, label = label, type = "mp4",
        url = url, height = height, origin = origin, ok = ok, depth = depth,
    )

    // ------------------------------------------------------------------ 1. the window

    @Test
    fun `a title the viewer taps starts even while the floating window is up`() {
        // His exact move: Don't Be Shy is in the window, he taps another poster.
        assertTrue(
            pageMayAutoPlay(
                floatingLive = true, floatingId = 11, pageId = 22, openedByViewer = true,
            )
        )
    }

    @Test
    fun `a page uncovered by Back still starts nothing`() {
        // The 2026-09-21 loop must stay fixed: Back must not restart the page beneath.
        assertFalse(
            pageMayAutoPlay(
                floatingLive = true, floatingId = 11, pageId = 22, openedByViewer = false,
            )
        )
    }

    @Test
    fun `the page that owns the window's own film is never blocked either way`() {
        assertTrue(pageMayAutoPlay(floatingLive = true, floatingId = 22, pageId = 22))
    }

    // ------------------------------------------------------------------ 2. what is on air

    @Test
    fun `the language playing is marked even when it is another server that carries it`() {
        /*
         * His screenshot: the film is running on Server 1 (the Hindi DASH), its tracks have
         * not been read, and the sheet offered Hindi as if it were somewhere else and marked
         * nothing at all. Hindi is on air; Hindi is marked; and there is nothing to move to.
         */
        val playing = dash("https://a/index.mpd", "Server 1", listOf(1080, 720, 480))
        val hindiFile = file("https://a/1080.mp4", "Server 2", 1080)
        val english = file("https://b/1080.mp4", "Server 8", 1080, label = "English dub")
        val rows = buildAudioMenu(
            audios = emptyList(),
            sources = listOf(playing, hindiFile, english),
            shapes = emptyMap(),
            currentUrl = playing.url,
            editionName = "Hindi",
            playingLanguage = "Hindi dub",
        )
        assertEquals(listOf("Hindi", "English"), rows.map { it.label })
        assertTrue(rows[0].selected)
        assertFalse(rows[1].selected)
        // Nothing to move to: the copy on screen already is this language.
        assertEquals("", rows[0].sourceUrl)
        // But every Hindi copy is behind the row, for the moment one is needed.
        assertTrue(rows[0].candidates.contains(playing.url))
        assertTrue(rows[0].candidates.contains(hindiFile.url))
    }

    @Test
    fun `exactly one language row is marked`() {
        val playing = dash("https://a/index.mpd", "Server 1", listOf(1080))
        val tamil = file("https://b/1.mp4", "Server 5", 720, label = "Tamil dub")
        val rows = buildAudioMenu(
            audios = emptyList(),
            sources = listOf(playing, tamil),
            shapes = emptyMap(),
            currentUrl = playing.url,
            playingLanguage = "Hindi dub",
        )
        assertEquals(1, rows.count { it.selected })
        assertEquals("Hindi", rows.first { it.selected }.label)
    }

    // ------------------------------------------------------------------ 3. the best copy

    @Test
    fun `picking a language takes the best copy of it, not the first one listed`() {
        /*
         * Three Hindi copies. The one listed first is unchecked and 480; the one listed last
         * was proven down to real video bytes at 1080. His *“Better টাকেও হাড়াতে পারে”* is
         * exactly the first being taken, so the last is what must be taken.
         */
        val playing = file("https://x/eng.mp4", "Server 9", 1080, label = "English dub")
        val poor = file("https://a/480.mp4", "Server 2", 480)
        val mid = file("https://b/720.mp4", "Server 3", 720, ok = true)
        val best = dash("https://c/index.mpd", "Server 4", listOf(1080, 720, 480),
            ok = true, depth = "segment")
        val rows = buildAudioMenu(
            audios = emptyList(),
            sources = listOf(playing, poor, mid, best),
            shapes = emptyMap(),
            currentUrl = playing.url,
            playingLanguage = "English dub",
        )
        val hindi = rows.first { it.label == "Hindi" }
        assertFalse(hindi.selected)
        assertEquals(best.url, hindi.sourceUrl)
        val picked = copyFromCandidates(
            hindi.candidates, listOf(playing, poor, mid, best), 1080, playing.url,
        )
        assertEquals(best.url, picked?.url)
    }

    @Test
    fun `the copy taken for a language is the one that has the rung being watched`() {
        // The viewer is on 480 and asks for Hindi: the proven 480 is nearer than a 1080
        // that has never been checked.
        val playing = file("https://x/eng.mp4", "Server 9", 480, label = "English dub")
        val hindi1080 = file("https://a/1080.mp4", "Server 2", 1080)
        val hindi480 = file("https://b/480.mp4", "Server 3", 480, ok = true, depth = "media")
        val picked = copyFromCandidates(
            listOf(hindi1080.url, hindi480.url),
            listOf(playing, hindi1080, hindi480), 480, playing.url,
        )
        assertEquals(hindi480.url, picked?.url)
    }

    @Test
    fun `a rung is offered once and every copy of it stands behind the row`() {
        // No adaptive stream here, so the rungs are the files: two different 1080 copies
        // must still be ONE row, with both urls behind it.
        val a = file("https://a/1080.mp4", "Server 2", 1080)
        val b = file("https://b/1080.mp4", "Server 6", 1080, ok = true, depth = "segment")
        val c = file("https://c/480.mp4", "Server 7", 480)
        val rows = buildQualityMenu(
            inStreamHeights = emptyList(), sources = listOf(a, b, c), current = a, cap = 0,
        )
        assertEquals(listOf("480P", "1080P"), rows.map { it.label })
        val top = rows.first { it.height == 1080 }
        assertEquals(setOf(a.url, b.url), top.candidates.toSet())
        // The proven copy leads the row even though it was listed second.
        assertEquals(b.url, top.candidates.first())
    }

    // ------------------------------------------------------------------ 4. keeping the rung

    @Test
    fun `a rung that stalls moves to the same rung in the other container`() {
        /*
         * *“DASH এর 1080P না চললেতো MP4 এর 1080p এটাইতো ঠিক আছে কারন ইউজার চাইলো একটা নামিয়ে
         * দিলো আরেকটা এটা কোনো কথা হলো বলেন”*.
         */
        val playing = dash("https://a/index.mpd", "Server 1", listOf(1080, 720, 480))
        val mp4_1080 = file("https://b/1080.mp4", "Server 2", 1080)
        val mp4_480 = file("https://c/480.mp4", "Server 3", 480)
        val move = stallRescue(
            listOf(playing, mp4_1080, mp4_480), playing, playingRung = 1080,
            ladderHasLowerRung = true,
        )
        assertTrue(move is StallMove.MoveTo)
        assertEquals(mp4_1080.url, (move as StallMove.MoveTo).source.url)
    }

    @Test
    fun `with nobody else on that rung an adaptive stream is left to step down by itself`() {
        // Stepping down inside one manifest costs no reload at all, which is how 92 of
        // MovieBox's 100 titles survive a bad minute (measured 2026-09-27).
        val playing = dash("https://a/index.mpd", "Server 1", listOf(1080, 720, 480))
        val mp4_480 = file("https://c/480.mp4", "Server 3", 480)
        val move = stallRescue(
            listOf(playing, mp4_480), playing, playingRung = 1080, ladderHasLowerRung = true,
        )
        assertEquals(StallMove.LetTheLadderAdapt, move)
    }

    @Test
    fun `only when the ladder has run out does the picture come down`() {
        val playing = dash("https://a/index.mpd", "Server 1", listOf(480))
        val mp4_360 = file("https://c/360.mp4", "Server 3", 360)
        val move = stallRescue(
            listOf(playing, mp4_360), playing, playingRung = 480, ladderHasLowerRung = false,
        )
        assertTrue(move is StallMove.MoveTo)
        assertEquals(mp4_360.url, (move as StallMove.MoveTo).source.url)
    }

    @Test
    fun `a stall with nowhere at all to go changes nothing`() {
        val playing = file("https://a/1080.mp4", "Server 1", 1080)
        val move = stallRescue(listOf(playing), playing, 1080, ladderHasLowerRung = false)
        assertEquals(StallMove.NothingLeft, move)
    }

    @Test
    fun `an error never answers a 1080 with a 480 while another 1080 exists`() {
        /*
         * The old rule was "the next row in the sheet", and the sheet's order is whatever
         * the resolver returned — so the 480 two rows down used to win.
         */
        val playing = dash("https://a/index.mpd", "Server 1", listOf(1080, 720, 480))
        val small = file("https://b/480.mp4", "Server 2", 480)
        val big = file("https://c/1080.mp4", "Server 3", 1080)
        val next = failoverTarget(
            listOf(playing, small, big), playing, playingRung = 1080,
            avoid = setOf(playing.url),
        )
        assertEquals(big.url, next?.url)
    }

    @Test
    fun `a copy that already errored is never returned to`() {
        val playing = dash("https://a/index.mpd", "Server 1", listOf(1080))
        val dead = file("https://b/1080.mp4", "Server 2", 1080)
        val alive = file("https://c/720.mp4", "Server 3", 720)
        val next = failoverTarget(
            listOf(playing, dead, alive), playing, 1080, avoid = setOf(playing.url, dead.url),
        )
        assertEquals(alive.url, next?.url)
    }

    @Test
    fun `failover stays inside the rung before it looks at the container`() {
        // A DASH 720 and an MP4 720 are equally right for a 720; neither may lose to a
        // 1080 or a 480 of the other kind.
        val playing = file("https://a/720.mp4", "Server 1", 720)
        val other720 = dash("https://b/index.mpd", "Server 2", listOf(720))
        val big = file("https://c/1080.mp4", "Server 3", 1080, ok = true, depth = "segment")
        val next = failoverTarget(
            listOf(playing, other720, big), playing, 720, avoid = setOf(playing.url),
        )
        assertEquals(other720.url, next?.url)
    }

    @Test
    fun `nothing is ever moved to a copy the probe refused`() {
        val playing = dash("https://a/index.mpd", "Server 1", listOf(1080))
        val refused = file("https://b/1080.mp4", "Server 2", 1080).copy(ok = false)
        val next = failoverTarget(
            listOf(playing, refused), playing, 1080, avoid = setOf(playing.url),
        )
        assertNull(next)
    }

    // ------------------------------------------------------------------ 5. duplicates

    @Test
    fun `the same file signed twice is one row, not two`() {
        /*
         * *“ভুল করে ডুপ্লিকেটও থাকতে পারে”*. His sheet held `Server 2 · 1080p · MP4` twice
         * and `Server 3 · 480p · MP4` twice while the DASH row appeared once — because the
         * watch page and the full screen each resolved the title and the two lists were
         * merged on the url. A DASH folder's url is fixed; a progressive file is handed
         * out freshly signed, so the same file came back looking new.
         */
        val first = PlaySource(
            id = "moviebox-mb:100:0:0:file:abc", provider = "Server 2", type = "mp4",
            url = "https://cdn/abc.mp4?sig=FIRST", height = 1080, origin = true,
        )
        val second = first.copy(url = "https://cdn/abc.mp4?sig=SECOND")
        val dash = PlaySource(
            id = "moviebox-mb:100:0:0:dash", provider = "Server 1", type = "dash",
            url = "https://cdn/f/index.mpd", height = 1080, origin = true,
        )
        val merged = listOf(dash, first, second).distinctBy { it.copyKey }
        assertEquals(2, merged.size)
        assertEquals(listOf("Server 1", "Server 2"), merged.map { it.provider })
        // And the url alone would have kept all three, which is the bug he photographed.
        assertEquals(3, listOf(dash, first, second).distinctBy { it.url }.size)
    }

    @Test
    fun `an edition the catalogue named is not listed twice under its manifest's tag`() {
        /*
         * Seen on the lab handset, 2026-09-27: `Modha Rathiri [Hindi]`'s `Original Audio`
         * edition declares `eng` in its own manifest, so the sheet grew a seventh row
         * (`English`) pointing at the same file as `Original`. The catalogue's name wins:
         * over 219 editions measured the same day the tag agreed 129 times, said `und` 57
         * times and contradicted the name 6 times.
         */
        val playing = dash("https://a/index.mpd", "Server 1", listOf(1080), label = "Hindi dub")
        val original = dash(
            "https://b/index.mpd", "Server 5", listOf(1080), label = "Original Audio",
        )
        val rows = buildAudioMenu(
            audios = emptyList(),
            sources = listOf(playing, original),
            shapes = mapOf(original.url to StreamShape(
                kind = StreamKind.DASH,
                audio = listOf(StreamAudio(lang = "eng")),
                video = listOf(StreamVideo(height = 1080, bitrate = 1_000_000)),
                durationSec = 9000,
            )),
            currentUrl = playing.url,
            playingLanguage = "Hindi dub",
        )
        assertEquals(listOf("Hindi", "Original"), rows.map { it.label })
    }

    @Test
    fun `a stream that really carries two languages still offers both`() {
        // The other kind, measured 2026-09-09: one master playlist with LANGUAGE="hi" and
        // LANGUAGE="en" side by side. There the tags ARE the only thing telling them apart.
        val playing = dash("https://a/index.mpd", "Server 1", listOf(1080), label = "Hindi dub")
        val both = dash("https://b/master.m3u8", "Server 4", listOf(1080), label = "Original Audio")
        val rows = buildAudioMenu(
            audios = emptyList(),
            sources = listOf(playing, both),
            shapes = mapOf(both.url to StreamShape(
                kind = StreamKind.DASH,
                audio = listOf(StreamAudio(lang = "hin"), StreamAudio(lang = "eng")),
                video = listOf(StreamVideo(height = 1080, bitrate = 1_000_000)),
                durationSec = 9000,
            )),
            currentUrl = playing.url,
            playingLanguage = "Hindi dub",
        )
        assertTrue(rows.any { it.label == "Original" })
        assertTrue(rows.any { it.label == "English" })
    }
}
