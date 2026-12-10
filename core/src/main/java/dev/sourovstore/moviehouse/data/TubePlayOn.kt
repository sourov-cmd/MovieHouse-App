package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — PLAY ON ANOTHER DEVICE, the link (owner, 2026-12-10 — queue
 * step 5, play-on screen, first piece)
 * =============================================================================
 * Flow's PlayOn drives a linked device over its Sync pairing (a live LAN
 * session, a 6-digit check, remote control). MH Tube has no linked devices
 * yet — that pairing is the Sync screen's next piece — so this first piece
 * hands the video over the way that works today on any device: a plain
 * YouTube watch link carrying the place the viewer has reached, shown as a
 * QR code to scan with the other device's camera and offered through the
 * share sheet and the clipboard. The other device opens the video at the
 * same place; nothing here pretends to remote-control it.
 *
 * Pure logic, no Android: the sheet draws the QR and the tests check the
 * link itself.
 */
object TubePlayOn {

    /**
     * The watch link for [videoId], starting at [positionMs] when the
     * viewer has actually got somewhere (under a second in, the plain
     * link is the honest one — a start time of 0 says nothing).
     */
    fun watchUrl(videoId: String, positionMs: Long): String {
        val base = "https://www.youtube.com/watch?v=$videoId"
        val seconds = (positionMs / 1000).coerceAtLeast(0)
        return if (seconds > 0) "$base&t=${seconds}s" else base
    }

    /** "12:34" / "1:02:03" — the place the link starts at, for the sheet. */
    fun formatPosition(positionMs: Long): String {
        val s = (positionMs / 1000).coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }
}
