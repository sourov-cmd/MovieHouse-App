package dev.sourovstore.moviehouse.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * THE LOOK OF EVERYTHING AROUND A PICTURE, IN ONE PLACE
 * =============================================================================
 * THE OWNER, 2026-09-18 (after testing 1.2.7): *“এখানে বাকি বিষয়গুলোর কালার Moviebox এর মতো
 * নিয়েছেন কেনো আপনি একজন ডেভেলপার হয়েও বুঝেন না যে এগুলো আমাদের Branding অনুযায়ী আমাদের কালার
 * অনুযায়ীই নিতে হবে তবে সিস্টেমটা তাদের মতোই হবে।”*
 *
 * The previous version of this file took the reference app's cyan-green (`#39D2C0`) and its
 * teal→green selection gradient literally, so our player wore another company's colour. That
 * is corrected here and the rule is written down so it is not lost again:
 *
 *   **THEIR SYSTEM, OUR COLOURS.** The shape of the chrome — a page a shade above the
 *   picture's black, fully-rounded pills, a hairline progress bar with one dot, sheets that
 *   lift off the page with a hairline under their title, whole-width rows, a filled row for
 *   whatever is selected — is measured off their player and copied, because he asked for
 *   their system. Every colour in it is MovieHouse red on MovieHouse grey.
 *
 * The greys are one family with the page ([MhBg] `#121317`), so a film, its watch page and
 * its sheets read as one app; the reference app's own page was measured at `#101115` and its
 * sheets at `#28292E` from his screenshots, which is the lightness this family matches.
 */

/** The watch page's own surface: one shade above the picture's black, same family as the page. */
val WatchSurface = Color(0xFF15161A)

/** An unselected chip or row. */
val MbChipOff = Color(0xFF23252B)

/** Our red, bright enough to read as the text of a selected row. */
val MbAccent = MhRedBright

/** The played part of a progress bar: the brand mark itself. */
val MbBarFill = MhRed

/** A bottom sheet's surface, and the hairline under its title. */
val MbSheetSurface = Color(0xFF1B1D22)
val MbHairline = Color(0xFF2B2D34)

/**
 * Selected: their filled row, in our red — deep on the left, deeper on the right, so white
 * and [MbAccent] both stay readable on it.
 */
val MbSelected = Brush.horizontalGradient(listOf(Color(0xFF4A0B10), Color(0xFF2A0A0D)))
