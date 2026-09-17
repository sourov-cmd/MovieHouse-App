package dev.sourovstore.moviehouse.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * THE LOOK OF EVERYTHING AROUND A PICTURE, IN ONE PLACE
 * =============================================================================
 * THE OWNER, 2026-09-18: *“আমাদের যে বড় পর্দার স্ক্রিনটা আছে সেটাকেও Moviebox এর মতোই করেন
 * এটাকে আবার আগেরমতোই রাখছেন কেনো।”* — the watch page had been rebuilt to the reference
 * app's look and the full screen player had been left on the old red chrome, so the two
 * halves of the same film looked like two different apps.
 *
 * Every value here is read off the reference screenshots he sent (2026-09-18, four frames
 * of their watch page and their two bottom sheets), so both players now share one set:
 *
 *   - the page sits a shade above the picture's black, never on pure black, which is what
 *     stopped the letterbox bars and the page from merging into one flat slab;
 *   - the accent is their cyan-green, not our red — red stays the brand mark on the home
 *     page (the MH logo, the tab underline) and does not belong inside a film;
 *   - anything selected is a teal→green gradient with cyan text on it;
 *   - a sheet is a slightly lifted surface with a hairline under its title and full-width
 *     rows, exactly as their "Select language" and "4 seasons" sheets are drawn.
 *
 * No value here is invented and none is a house style of mine: when one of their sheets
 * changes, this file is the one place to change.
 */

/** The watch page's own surface: one shade above the picture's black. */
val WatchSurface = Color(0xFF101013)

/** An unselected chip or row. */
val MbChipOff = Color(0xFF232327)

/** Their cyan-green: the colour of text on anything selected, and of a filled bar. */
val MbAccent = Color(0xFF39D2C0)

/** The played part of a progress bar. */
val MbBarFill = Color(0xFF2BD6C4)

/** A bottom sheet's surface, and the hairline under its title. */
val MbSheetSurface = Color(0xFF17171A)
val MbHairline = Color(0xFF262629)

/** Selected: teal on the left, green on the right, the way their chips and rows are. */
val MbSelected = Brush.horizontalGradient(listOf(Color(0xFF103C4C), Color(0xFF11492F)))
