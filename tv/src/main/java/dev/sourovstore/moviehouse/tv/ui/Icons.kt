package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The TV app's icons, as vectors. Drawn, never emoji (owner's rule).
 *
 * Player icons are filled (Material Symbols path data, Apache 2.0). Everything in the menus,
 * the category tiles and the pages is a LINE icon drawn for MovieHouse TV in v1.1 on one
 * 24-unit grid with one 1.8-unit round stroke, so the whole set reads as one family.
 * The MovieHouse brand mark itself is never redrawn: it is the app's own R.drawable.mh_glyph.
 */
object TvIcons {
    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { addPath(pathData = addPathNodes(it), fill = SolidColor(Color.White)) }
        }.build()

    /** One line icon: every path stroked, nothing filled. */
    private fun line(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    pathData = addPathNodes(it), fill = null, stroke = SolidColor(Color.White),
                    strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    // ---- menu (line) -------------------------------------------------------------------
    val NavSearch = line("nav-search", "M11,4.5a6.5,6.5 0 1,0 0,13a6.5,6.5 0 1,0 0,-13z", "M16,16L20.5,20.5")
    val NavHome = line("nav-home", "M3.5,10.5L12,4l8.5,6.5", "M5.5,9v11h4.5v-6h4v6h4.5V9")
    val NavMovies = line("nav-movies", "M3.5,6.5h17v13h-17z", "M3.5,10h17", "M7,6.5l2,3.5", "M11.5,6.5l2,3.5", "M16,6.5l2,3.5")
    val NavSeries = line("nav-series", "M3.5,7h17v11.5h-17z", "M8,21h8", "M9,3.5l3,3.5l3,-3.5")
    val NavCategories = line("nav-categories", "M4,4h6.5v6.5h-6.5z", "M13.5,4h6.5v6.5h-6.5z", "M4,13.5h6.5v6.5h-6.5z", "M13.5,13.5h6.5v6.5h-6.5z")
    val NavClips = line(
        "nav-clips",
        "M7.5,3h9a1.5,1.5 0 0,1 1.5,1.5v15a1.5,1.5 0 0,1 -1.5,1.5h-9a1.5,1.5 0 0,1 -1.5,-1.5v-15a1.5,1.5 0 0,1 1.5,-1.5z",
        "M10.5,9.5v5l4,-2.5z",
    )
    val NavMusic = line(
        "nav-music",
        "M9,18a2.5,2.5 0 1,1 -5,0a2.5,2.5 0 1,1 5,0z", "M9,18V5.8l11,-2.3V15.5",
        "M20,15.5a2.5,2.5 0 1,1 -5,0a2.5,2.5 0 1,1 5,0z", "M9,9.3l11,-2.3",
    )
    val NavList = line("nav-list", "M6.5,3.5h11v17l-5.5,-4l-5.5,4z")
    val NavLibrary = line("nav-library", "M12,3.5L3.8,7.8h16.4z", "M6.2,10.3v7", "M10,10.3v7", "M14,10.3v7", "M17.8,10.3v7", "M4,20.5h16.5")
    val NavHistory = line("nav-history", "M4.2,13a8,8 0 1,0 2.2,-6.7", "M4.5,4v4h4", "M12,8v4.5l3,2")
    val NavNew = line("nav-new", "M6,16.5V11a6,6 0 0,1 12,0v5.5l1.5,1.5h-15z", "M10,20.5a2,2 0 0,0 4,0")
    val NavLive = line("nav-live", "M12,12.1v0.1", "M9.4,14.6a3.6,3.6 0 0,1 0,-5.2", "M14.6,9.4a3.6,3.6 0 0,1 0,5.2", "M7,17a7.4,7.4 0 0,1 0,-10", "M17,7a7.4,7.4 0 0,1 0,10")
    val NavSettings = line(
        "nav-settings",
        "M4,7h9", "M17,7h3", "M15,4.8v4.4", "M4,17h3", "M11,17h9", "M9,14.8v4.4", "M4,12h5", "M13,12h7", "M11,9.8v4.4",
    )

    // ---- page (line) -------------------------------------------------------------------
    // ---- other screens / legal (2026-10-03) — the website's device glyphs, on this grid ----------
    val Tv = line("tv", "M4.5,4h15a2,2 0 0,1 2,2v9a2,2 0 0,1 -2,2h-15a2,2 0 0,1 -2,-2v-9a2,2 0 0,1 2,-2z", "M8,21h8", "M12,17v4")
    val Android = line("android", "M5,16.5a7,7 0 0,1 14,0z", "M7,7.5l-1.5,-2.5", "M17,7.5l1.5,-2.5", "M9.5,12.6v0.8", "M14.5,12.6v0.8")
    val Apple = line("apple", "M15.5,7.6c-1.6,0 -2.3,0.8 -3.4,0.8s-2,-0.8 -3.4,-0.8C6.8,7.6 5,9.4 5,12.6c0,3.3 2.4,7.4 4.1,7.4c1,0 1.5,-0.7 2.9,-0.7s1.8,0.7 2.9,0.7c1.8,0 4.1,-4.2 4.1,-5.7c-2.6,-1.2 -2.8,-5.1 0.5,-6.2c-0.8,-1.3 -2.3,-1.6 -4,-1.5z", "M12.2,7c-0.2,-1.9 1.3,-3.6 3,-3.8c0.2,1.9 -1.4,3.7 -3,3.8z")
    val Windows = line("windows", "M3.5,5.5L11,4.5v7H3.5z", "M12.5,4.3L20.5,3v8.5h-8z", "M3.5,12.5H11v7l-7.5,-1z", "M12.5,12.5h8V21l-8,-1.3z")
    val Linux = line("linux", "M12,3c-2.6,0 -4,2.2 -4,5c0,1.4 -0.6,2.3 -1.5,3.6C5.5,13 5,14.6 5,16c0,0.9 0.6,1.3 1.3,1.3c0.5,1.8 1.9,3.2 3.3,3.2h4.8c1.4,0 2.8,-1.4 3.3,-3.2c0.7,0 1.3,-0.4 1.3,-1.3c0,-1.4 -0.5,-3 -1.5,-4.4C16.6,10.3 16,9.4 16,8c0,-2.8 -1.4,-5 -4,-5z", "M10,8.5h0.01", "M14,8.5h0.01", "M10.5,11.5h3")
    val Desktop = line("desktop", "M6,5h12a2,2 0 0,1 2,2v7a2,2 0 0,1 -2,2h-12a2,2 0 0,1 -2,-2v-7a2,2 0 0,1 2,-2z", "M2,19h20")
    val Shield = line("shield", "M12,3L5,6v5.5c0,4.2 3,7.6 7,8.5c4,-0.9 7,-4.3 7,-8.5V6z", "M9.2,12l2,2l3.8,-4")
    val Screens = line("screens", "M3,6h12a1.5,1.5 0 0,1 1.5,1.5v7a1.5,1.5 0 0,1 -1.5,1.5H3a1.5,1.5 0 0,1 -1.5,-1.5v-7A1.5,1.5 0 0,1 3,6z", "M19,9h2.5a1,1 0 0,1 1,1v9a1,1 0 0,1 -1,1H19a1,1 0 0,1 -1,-1v-9a1,1 0 0,1 1,-1z", "M6,20h6")

    /** The glyph `platforms.json` names, or the globe for one this build does not know. */
    fun forPlatform(name: String): ImageVector = when (name) {
        "tv" -> Tv; "android" -> Android; "apple" -> Apple; "windows" -> Windows
        "linux" -> Linux; "desktop" -> Desktop; "phone" -> Phone
        else -> Globe
    }

    val Info = line("info", "M12,3.5a8.5,8.5 0 1,0 0,17a8.5,8.5 0 1,0 0,-17z", "M12,11v5.5", "M12,7.7v0.1")
    val Plus = line("plus", "M12,5v14", "M5,12h14")
    val Tick = line("tick", "M5,12.5l4.5,4.5l9.5,-10")
    val Lock = line("lock", "M6.5,10.5h11v9.5h-11z", "M8.5,10.5V8a3.5,3.5 0 0,1 7,0v2.5", "M12,14.5v2")
    val Moon = line("moon", "M19,14.5A7.5,7.5 0 1,1 9.5,5a6,6 0 0,0 9.5,9.5z")
    val ChevronUp = line("up", "M6,15l6,-6l6,6")
    val ChevronDown = line("down", "M6,9l6,6l6,-6")
    val ChevronRight = line("right", "M9,6l6,6l-6,6")
    val Trash = line("trash", "M4.5,6.5h15", "M9,6.5V4.5h6v2", "M6.5,6.5l1,13.5h9l1,-13.5", "M10.5,10.5v6", "M13.5,10.5v6")
    val Sparkle = line("sparkle", "M12,3l1.9,6.1L20,11l-6.1,1.9L12,19l-1.9,-6.1L4,11l6.1,-1.9z")
    val Globe = line(
        "globe", "M12,3.5a8.5,8.5 0 1,0 0,17a8.5,8.5 0 1,0 0,-17z", "M3.5,12h17",
        "M12,3.5c2.5,2.5 3.5,5.5 3.5,8.5s-1,6 -3.5,8.5", "M12,3.5c-2.5,2.5 -3.5,5.5 -3.5,8.5s1,6 3.5,8.5",
    )
    val Balloon = line(
        "balloon", "M12,3.5c3,0 5.5,2.6 5.5,6c0,3.7 -3,6.5 -5.5,6.5s-5.5,-2.8 -5.5,-6.5c0,-3.4 2.5,-6 5.5,-6z",
        "M11,17.6h2", "M12,17.6c0,1.6 -1.6,1.8 -1.6,3.2",
    )
    val Cap = line("cap", "M2.5,9.5L12,5l9.5,4.5L12,14z", "M6.5,11.5v4.5c3,2.5 8,2.5 11,0v-4.5", "M21.5,9.5v5")
    val Cricket = line("cricket", "M14.5,3.5l3,3l-9,9l-3,-3z", "M5.5,15.5l-2,2l3,3l2,-2", "M18,15.5a2,2 0 1,0 0.01,0z")
    val Football = line(
        "football", "M12,3.5a8.5,8.5 0 1,0 0,17a8.5,8.5 0 1,0 0,-17z", "M12,8.5l3,2.2l-1.1,3.5h-3.8l-1.1,-3.5z",
        "M12,8.5V3.6", "M15,10.7l4.3,-1.6", "M13.9,14.2l2.6,3.9", "M10.1,14.2l-2.6,3.9", "M9,10.7l-4.3,-1.6",
    )
    val Glove = line(
        "glove", "M7,10V7a3,3 0 0,1 3,-3h4a4,4 0 0,1 4,4v4a5,5 0 0,1 -5,5h-2a4,4 0 0,1 -4,-4z",
        "M7,12.5h4a2,2 0 0,0 0,-4H7", "M8,17v3.5h7V17",
    )
    val Trophy = line(
        "trophy", "M7.5,4h9v5a4.5,4.5 0 0,1 -9,0z", "M7.5,6h-3a3,3 0 0,0 3,4", "M16.5,6h3a3,3 0 0,1 -3,4",
        "M12,13.5V17", "M8.5,20h7l-1,-3h-5z",
    )
    val Gamepad = line(
        "gamepad", "M7,8h10a4,4 0 0,1 4,4l0.5,4a2,2 0 0,1 -3.5,1.5l-2,-2.5h-8l-2,2.5a2,2 0 0,1 -3.5,-1.5L3,12a4,4 0 0,1 4,-4z",
        "M7.5,10.5v3", "M6,12h3", "M15.5,11.3v0.1", "M17.5,13v0.1",
    )
    val Phone = line("phone", "M8,3h8a1.5,1.5 0 0,1 1.5,1.5v15a1.5,1.5 0 0,1 -1.5,1.5h-8a1.5,1.5 0 0,1 -1.5,-1.5v-15a1.5,1.5 0 0,1 1.5,-1.5z", "M11,18h2")
    val Remote = line(
        "remote", "M9,2.5h6a1.5,1.5 0 0,1 1.5,1.5v16a1.5,1.5 0 0,1 -1.5,1.5h-6a1.5,1.5 0 0,1 -1.5,-1.5v-16a1.5,1.5 0 0,1 1.5,-1.5z",
        "M12,6a2,2 0 1,0 0.01,0z", "M10.5,12h3", "M10.5,15h3",
    )
    // Search keyboard (v1.2)
    val Backspace = line("backspace", "M9,5.5h11.5v13H9l-5.5,-6.5z", "M12.5,9.5l5,5", "M17.5,9.5l-5,5")
    val Mic = line("mic", "M12,3.5a3,3 0 0,1 3,3v5a3,3 0 0,1 -6,0v-5a3,3 0 0,1 3,-3z", "M6,11a6,6 0 0,0 12,0", "M12,17v3.5", "M9,20.5h6")
    val Keyboard = line(
        "keyboard", "M3,6.5h18v11h-18z",
        "M6.5,10h0.6", "M9.5,10h0.6", "M12.5,10h0.6", "M15.5,10h0.6", "M17.5,10h0.1", "M8,14h8",
    )
    val Speaker = line("speaker", "M4,9.5h3.5L12,5.5v13l-4.5,-4H4z", "M15.5,9a4,4 0 0,1 0,6", "M18,6.5a7.5,7.5 0 0,1 0,11")
    val Captions = line("captions", "M3.5,5.5h17v13h-17z", "M7,12.5h3", "M12,12.5h5", "M7,15.5h7")
    /** Clips' Like (v1.2): outline, and filled once liked. */
    val Heart = line("heart", "M12,20.5l-1.3,-1.2C6,15 3,12.3 3,8.9C3,6.2 5.1,4 7.8,4c1.5,0 3,0.7 4.2,1.9C13.2,4.7 14.7,4 16.2,4C18.9,4 21,6.2 21,8.9c0,3.4 -3,6.1 -7.7,10.4z")
    val HeartFilled = icon("heart-filled", "M12,20.5l-1.3,-1.2C6,15 3,12.3 3,8.9C3,6.2 5.1,4 7.8,4c1.5,0 3,0.7 4.2,1.9C13.2,4.7 14.7,4 16.2,4C18.9,4 21,6.2 21,8.9c0,3.4 -3,6.1 -7.7,10.4z")
    val Star = icon("star", "M12,3.5l2.6,5.4l5.9,0.8l-4.3,4.1l1,5.9l-5.2,-2.8l-5.2,2.8l1,-5.9l-4.3,-4.1l5.9,-0.8z")

    val Home = icon("home", "M10,20v-6h4v6h5v-8h3L12,3 2,12h3v8z")
    val Search = icon(
        "search",
        "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z",
    )
    val Bookmark = icon("list", "M17,3H7c-1.1,0 -1.99,0.9 -1.99,2L5,21l7,-3 7,3V5c0,-1.1 -0.9,-2 -2,-2z")
    val Person = icon(
        "account",
        "M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4zM12,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z",
    )
    val Play = icon("play", "M8,5v14l11,-7z")
    val Pause = icon("pause", "M6,19h4V5H6v14zM14,5v14h4V5h-4z")
    val Add = icon("add", "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")
    val Check = icon("check", "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    val Next = icon("next", "M6,18l8.5,-6L6,6v12zM16,6v12h2V6h-2z")
    val Prev = icon("prev", "M18,18L9.5,12L18,6v12zM6,6v12h2V6h-2z")
    val Restart = icon(
        "restart",
        "M12,5V1L7,6l5,5V7c3.31,0 6,2.69 6,6s-2.69,6 -6,6 -6,-2.69 -6,-6H4c0,4.42 3.58,8 8,8s8,-3.58 8,-8 -3.58,-8 -8,-8z",
    )
    val Subtitles = icon(
        "subtitles",
        "M20,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2zM4,12h4v2H4v-2zM14,18H4v-2h10v2zM20,18h-4v-2h4v2zM20,14H10v-2h10v2z",
    )
}
