package dev.sourovstore.moviehouse.ui.home

import androidx.compose.runtime.mutableStateMapOf
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.Row

/**
 * What the main page has already loaded, kept OUTSIDE composition.
 * =============================================================================
 * The owner's report: open a poster from the main page, come back, and the page
 * is at the beginning again instead of where his finger left it.
 *
 * The vertical position itself was never the bug — `rememberLazyListState()`
 * lives inside `SaveableStateProvider("shell:HOME")`, so the number was always
 * restored. What was lost is everything the page had *fetched*:
 *
 *   • the rows from `feed.more`, which arrive one by one as you scroll down.
 *     They were held in `remember { mutableStateMapOf() }`, so leaving the
 *     screen dropped them; on the way back every one of them turned into a
 *     short placeholder again and refilled over the network. Restoring "item
 *     12, offset 340" against a list whose items had all changed height puts
 *     the reader somewhere else — usually far higher up.
 *
 *   • every extra page a shelf had appended while scrolling sideways. A shelf
 *     that had grown to 60 posters shrank back to 20, while its own saved
 *     LazyRow position (say poster 43) no longer existed, so the shelf snapped
 *     back to the first poster.
 *
 * Composition-scoped memory cannot survive a screen change, so this memory sits
 * next to it in a plain object: process-wide, cleared only when Family mode
 * changes what a shelf is allowed to contain. Nothing here is persisted to disk
 * — a fresh app start still fetches a fresh main page, exactly as before.
 */
internal object HomeMemory {

    /** Rows from `feed.more` that have already arrived, by row id. */
    val extraRows = mutableStateMapOf<String, Row>()

    /** Pages a shelf appended *after* page one, by row id. Page one is always the fresh feed's. */
    private val extraPages = mutableMapOf<String, List<List<Card>>>()

    /** The page number a shelf should ask for next, or null once the shelf has ended. */
    private val nextPage = mutableMapOf<String, Int?>()

    private var familyMode: Boolean? = null

    /**
     * Which page the main tab is showing, and whether the category list is open.
     * =========================================================================
     * The owner's report, 2026-09-14: *"Category এর ওইখান থেকে কোনো ক্যাটাগরি সিলেক্ট করে
     * Back করলে সরাসরি Homepage এ নিয়ে যায় এটা কোনো কথা হলো"* — pick a category, press
     * Back, and the app jumps to the front page instead of to the list of categories.
     *
     * Two separate causes, both fixed by moving the state here.
     *
     *  1. It was not restored. `mode` was `remember { }` inside HomeScreen, and only the
     *     top of the screen stack is composed, so opening a title unmounted HomeScreen
     *     and destroyed it. `SaveableStateProvider` restores `rememberSaveable` only, and
     *     a Mode carries a whole recipe row, so it was never saveable. Coming back from a
     *     film therefore always landed on `Mode.Rails` — the front page.
     *
     *  2. Back did not know the category page existed. The only BackHandler in the app is
     *     the global one in MainActivity, which pops the screen *stack*; a category page
     *     is not on that stack, so Back skipped straight past it — and on the Home tab
     *     with nothing else stacked, `pop()` falls through to `finish()`, closing the app.
     *
     * Kept here rather than persisted: a fresh start still opens on the front page.
     */
    var browseMode: Mode? = null
    var categoriesOpen: Boolean = false

    /** Pages of [row] beyond its first — empty for a shelf nobody has scrolled yet. */
    fun extraPagesOf(rowId: String): List<List<Card>> = extraPages[rowId] ?: emptyList()

    /** Where [row] had got to, falling back to what the feed just said. */
    fun nextPageOf(row: Row): Int? =
        if (nextPage.containsKey(row.id)) nextPage[row.id] else row.nextPage

    fun remember(rowId: String, pages: List<List<Card>>, next: Int?) {
        extraPages[rowId] = pages
        nextPage[rowId] = next
    }

    /**
     * Family mode decides which titles a shelf may contain, so when it flips the
     * memory is worthless and is thrown away; the page then refills from the
     * gateway under the new rule.
     */
    fun syncFamilyMode(on: Boolean) {
        if (familyMode != null && familyMode != on) clear()
        familyMode = on
    }

    fun clear() {
        extraRows.clear()
        extraPages.clear()
        nextPage.clear()
        // Family Mode decides which categories may exist at all, so a page the viewer was
        // on under the old rule must not be restored under the new one.
        browseMode = null
        categoriesOpen = false
    }
}
