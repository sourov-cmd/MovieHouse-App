package dev.sourovstore.moviehouse.ui.player

import dev.sourovstore.moviehouse.data.PlaySource

/**
 * WHAT THE VIEWER ASKS FOR IS A THING, NOT A SERVER
 * =============================================================================
 * THE OWNER, 2026-09-27: *“এখানে Audio নির্দিষ্ট একটা সার্ভার ধরিয়ে দেওয়া হচ্ছে কেনো ফলে যখন
 * অন্য সার্ভার দিয়ে চালু হচ্ছে তখন Audio তে সিলেক্ট দেখায় না … ইউজার মেনুয়ালি সিলেক্ট করলেতো
 * ধরাবাঁধা একটা সার্ভারে গিয়ে পরতেছে … এতে Better টাকেও হাড়াতে পারে … শুধু Audio এর বিষয়েই ছিলো
 * না বাকিগুলোর ক্ষেত্রেও প্রযোজ্য.”*
 *
 * He is right, and the cause was the same in both menus: a row was built by finding the
 * FIRST copy that happened to carry the thing, and that copy's url was frozen into the row.
 * So Hindi meant "Server 2" for the whole of that playback even when Server 1 — the copy
 * already playing — was Hindi as well, and even when Server 5 was a better Hindi.
 *
 * WHY THE REFERENCE APP NEVER SHOWS A SERVER, MEASURED 2026-09-27
 * -----------------------------------------------------------------------------
 * `/work/temp/mb_audio_survey.py`, 80 subjects and every language edition of each:
 * **290 signed manifests parsed, every single one with exactly ONE audio AdaptationSet**
 * (71 of the titles themselves, 219 of their editions; not one manifest anywhere in the
 * sample carried two). Their other languages are separate subjects listed in `dubs`
 * (72 of 80 titles have some, up to nine) — so in their catalogue one language is one
 * copy, there is nothing to choose between, and a server name would be meaningless.
 *
 * Our sheet holds the origin's DASH ladder AND its whole-file rungs AND every language
 * edition of the film side by side, so one language really does have several copies. The
 * viewer must not be made to care: they name the language, and the app picks the copy.
 * That is what this file is — one place that answers "which copy is best for this ask",
 * used by the Audio menu, the Quality menu and by failover, so the three can never
 * disagree with each other again.
 */

private val ADAPTIVE = setOf("dash", "hls", "m3u8", "mpd")

/** True for a copy that carries a whole ladder inside one url. */
fun isAdaptive(s: PlaySource): Boolean = s.type.lowercase() in ADAPTIVE

/**
 * Every picture size this one copy can really deliver.
 *
 * A whole file IS one rung, whatever ladder the catalogue printed beside it — the
 * declared list belongs to the title, not to the file (measured 2026-09-27: the declared
 * string disagreed with the real manifest on 5 of 94 titles, in both directions).
 */
fun rungsOf(s: PlaySource): List<Int> {
    val list = if (isAdaptive(s)) s.rungs.ifEmpty { listOfNotNull(s.height) }
    else listOfNotNull(s.height)
    return list.filter { it > 0 }.distinct().sortedDescending()
}

/** True when this copy can play exactly the rung asked for. Rung 0 means "no preference". */
fun carriesRung(s: PlaySource, rung: Int): Boolean =
    rung <= 0 || rungsOf(s).any { it == rung }

/**
 * How far this copy is from the rung asked for. Exact is 0; a rung BELOW the ask is
 * nearer than one above it by the same amount, because a smaller picture is a smaller
 * disappointment than a bigger file on a line that just failed to carry one.
 */
internal fun rungDistance(s: PlaySource, rung: Int): Int {
    if (rung <= 0) return 0
    val rs = rungsOf(s)
    if (rs.isEmpty()) return 10_000
    if (rs.contains(rung)) return 0
    val below = rs.filter { it < rung }.maxOrNull()
    val above = rs.filter { it > rung }.minOrNull()
    val dBelow = below?.let { rung - it } ?: Int.MAX_VALUE
    val dAbove = above?.let { (it - rung) + 1_000 } ?: Int.MAX_VALUE
    return minOf(dBelow, dAbove)
}

/**
 * The copies that could serve this ask, best first.
 *
 * The order, and why each step is where it is:
 *  1. the rung asked for, when one was asked for — his rule, 2026-09-27: *“DASH এর 1080P না
 *     চললেতো MP4 এর 1080p এটাইতো ঠিক আছে … ইউজার চাইলো একটা নামিয়ে দিলো আরেকটা এটা কোনো কথা
 *     হলো”*. Format is never the question; the picture the viewer asked for is.
 *  2. proven down to real video bytes, then merely answered, then not yet checked. A copy
 *     the probe already refused is not in the list at all.
 *  3. the origin's own copy over a re-publisher's: one hop instead of three (measured
 *     2026-09-13, ~100 ms against 12-24 s).
 *  4. a ladder over a single file: a ladder answers a bad minute by stepping down instead
 *     of stopping, which is how 92 of their 100 titles survive one.
 *  5. the higher top rung, then the order the resolver gave them.
 */
fun rankCopies(
    candidates: List<PlaySource>,
    wantRung: Int = 0,
    avoid: Set<String> = emptySet(),
): List<PlaySource> {
    val usable = candidates.filter {
        it.url.isNotBlank() && it.ok != false && it.url !in avoid
    }
    return usable.sortedWith(
        compareBy<PlaySource> { rungDistance(it, wantRung) }
            .thenBy { if (it.proven) 0 else if (it.ok == true) 1 else 2 }
            .thenBy { if (it.origin) 0 else 1 }
            .thenBy { if (isAdaptive(it)) 0 else 1 }
            .thenByDescending { rungsOf(it).maxOrNull() ?: 0 }
            .thenBy { usable.indexOf(it) }
    )
}

/** The one copy to move to, or null when nothing here can serve the ask. */
fun bestCopy(
    candidates: List<PlaySource>,
    wantRung: Int = 0,
    avoid: Set<String> = emptySet(),
): PlaySource? = rankCopies(candidates, wantRung, avoid).firstOrNull()

/**
 * The copy a menu row moves the film to, decided at the moment the row is TAPPED.
 *
 * The row carries every url that can serve it; this re-ranks them against the sheet as it
 * stands now — probes that finished since the sheet was drawn, the rung the viewer is
 * watching — and hands back the best one that is not already playing. Null means the row
 * is already satisfied by the running copy and nothing needs to move.
 */
fun copyFromCandidates(
    candidates: List<String>,
    sources: List<PlaySource>,
    wantRung: Int = 0,
    notUrl: String? = null,
): PlaySource? {
    if (candidates.isEmpty()) return null
    val wanted = candidates.toSet()
    val pool = sources.filter { it.url in wanted && it.url != notUrl }
    return bestCopy(pool, wantRung)
}

/**
 * WHERE FAILOVER GOES WHEN A COPY WILL NOT PLAY
 * =============================================================================
 * THE OWNER, 2026-09-27: *“সমস্যা হলেই সেইটার বিকল্পটাতে যাবে না পারলে তবেই নিচে নামবে”*.
 *
 * So the first question is never "what is next in the list" — it is "who else has the
 * picture the viewer is watching". Only when nobody has it does the rung come down, and
 * then by one step, to the nearest rung below.
 *
 * [current] is never returned, nor is anything in [avoid] (the copies that already
 * raised an error this playback), nor another language edition — that lock is applied by
 * the caller, which is the only thing that knows which edition is playing.
 */
fun failoverTarget(
    siblings: List<PlaySource>,
    current: PlaySource?,
    playingRung: Int,
    avoid: Set<String> = emptySet(),
): PlaySource? {
    val pool = siblings.filter { it.url != current?.url }
    // Same rung first, in any container. Then, and only then, the nearest one below.
    return bestCopy(pool.filter { carriesRung(it, playingRung) }, playingRung, avoid)
        ?: bestCopy(pool, playingRung, avoid)
}

/** What to do about a copy that keeps stopping. */
sealed class StallMove {
    /** Go here, at the same second, for the same picture size. */
    data class MoveTo(val source: PlaySource) : StallMove()

    /** Do nothing: this stream can answer a bad line by stepping down a rung itself. */
    object LetTheLadderAdapt : StallMove()

    /** There is nowhere better to be. */
    object NothingLeft : StallMove()
}

/**
 * THE NET UNDER A COPY THAT KEEPS STOPPING — HIS RULE, NOT A GUESS
 * =============================================================================
 * THE OWNER, 2026-09-27: *“আরে ভাই DASH এর 1080P না চললেতো MP4 এর 1080p এটাইতো ঠিক আছে কারন
 * ইউজার চাইলো একটা নামিয়ে দিলো আরেকটা এটা কোনো কথা হলো বলেন … DASH এই হোক বা MP4 এই হোক সমস্যা
 * হলেই সেইটার বিকল্পটাতে যাবে না পারলে তবেই নিচে নামবে.”*
 *
 * Exactly the order below, and it replaces two earlier rules that were both wrong in his
 * eyes and in the measurements:
 *
 *   - 1.2.29 abandoned an adaptive copy for the BIGGEST single file there is after two
 *     dips, on a line that had just proven it could not carry the top rung;
 *   - the round-4 gate only let it happen at the bottom of the ladder, which meant a
 *     1080 that would not play simply stayed a 1080 that would not play.
 *
 * Now the picture the viewer is on is the thing that is defended. Another copy of the same
 * rung — MP4 for DASH, DASH for MP4, it makes no difference — is taken first. Only when no
 * copy anywhere has that rung does the size come down, and an adaptive stream is allowed to
 * do that by itself, because stepping down inside one stream costs no reload at all (92 of
 * their 100 titles survive a bad minute that way and never change file).
 */
fun stallRescue(
    siblings: List<PlaySource>,
    current: PlaySource?,
    playingRung: Int,
    /** True while the running stream still has a Representation below the one on screen. */
    ladderHasLowerRung: Boolean,
    avoid: Set<String> = emptySet(),
): StallMove {
    val pool = siblings.filter { it.url != current?.url && it.url !in avoid }
    if (playingRung > 0) {
        val sameRung = bestCopy(pool.filter { carriesRung(it, playingRung) }, playingRung)
        if (sameRung != null) return StallMove.MoveTo(sameRung)
    }
    if (ladderHasLowerRung) return StallMove.LetTheLadderAdapt
    val lower = if (playingRung > 0) {
        bestCopy(pool.filter { s -> rungsOf(s).any { it < playingRung } }, playingRung)
    } else {
        bestCopy(pool, playingRung)
    }
    return lower?.let { StallMove.MoveTo(it) } ?: StallMove.NothingLeft
}
