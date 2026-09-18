package dev.sourovstore.moviehouse.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * THE FOUR POSTERS THE WIDGET SHOWS, AND WHERE THEY COME FROM
 * =============================================================================
 * THE OWNER, 2026-09-18: *“এখানে যে Widget আছে সেখানে আপনি Moviebox এর মতো রিয়েল অ্যাপের
 * স্ক্রিনশট বসিয়ে দিয়ে প্রফেশনাল ডিজাইনে করতে পারেন না Moviebox এর মতো”* — with his own mock of
 * what it should look like: our mark, a search line, and four real posters with their names.
 *
 * A widget lives in the launcher's process and may be drawn while the app is not running, so
 * it cannot ask our gateway for anything. It draws what the app last saw instead: whenever
 * home loads, the app writes four titles here ([publish]) and the pictures are fetched once
 * and kept as small rounded bitmaps on this phone. The widget then costs no network at all,
 * works offline, and shows titles this viewer has actually been shown.
 *
 * Everything that decides anything is a pure function ([encode], [decode], [pick]), so the
 * widget's behaviour is tested without a launcher.
 */
object WidgetTiles {

    /** One poster on the widget: what it is, what it is called, where its picture is. */
    data class Tile(val type: String, val id: Int, val title: String, val file: String)

    /** How many the layout has room for. Their own widget shows four; so does ours. */
    const val COUNT = 4

    private const val CACHE = "widget"
    private const val INDEX = "tiles.json"

    /** Pure: the tiles as one line of JSON. */
    fun encode(tiles: List<Tile>): String {
        val arr = JSONArray()
        for (t in tiles) {
            arr.put(
                JSONObject()
                    .put("type", t.type).put("id", t.id)
                    .put("title", t.title).put("file", t.file)
            )
        }
        return arr.toString()
    }

    /** Pure: tiles back out of that line, skipping anything that is not whole. */
    fun decode(text: String?): List<Tile> {
        if (text.isNullOrBlank()) return emptyList()
        val arr = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<Tile>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = o.optString("type")
            val id = o.optInt("id", 0)
            val title = o.optString("title")
            val file = o.optString("file")
            if (type.isBlank() || id <= 0 || title.isBlank() || file.isBlank()) continue
            out.add(Tile(type, id, title, file))
        }
        return out
    }

    /**
     * Pure: which of the app's cards belong on the widget — the first four that have both a
     * name and a picture, never the same title twice.
     */
    fun pick(cards: List<Triple<String, Int, Pair<String, String?>>>): List<Triple<String, Int, Pair<String, String>>> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<Triple<String, Int, Pair<String, String>>>()
        for ((type, id, nameAndArt) in cards) {
            val (name, art) = nameAndArt
            if (id <= 0 || name.isBlank() || art.isNullOrBlank()) continue
            if (!seen.add("$type:$id")) continue
            out.add(Triple(type, id, name to art))
            if (out.size >= COUNT) break
        }
        return out
    }

    /** What the widget draws right now. Empty until the app has been opened once. */
    fun load(context: Context): List<Tile> {
        val index = File(context.filesDir, "$CACHE/$INDEX")
        if (!index.exists()) return emptyList()
        return decode(runCatching { index.readText() }.getOrNull())
            .filter { File(it.file).exists() }
    }

    /**
     * The app saw these titles: keep them for the widget, fetch any picture that is not here
     * yet, and redraw. Runs on a plain thread — a home page must never wait for a widget.
     */
    fun publish(context: Context, cards: List<Triple<String, Int, Pair<String, String?>>>) {
        val wanted = pick(cards)
        if (wanted.isEmpty()) return
        Thread {
            runCatching {
                val dir = File(context.filesDir, CACHE).apply { mkdirs() }
                val tiles = mutableListOf<Tile>()
                for ((i, w) in wanted.withIndex()) {
                    val (type, id, nameAndArt) = w
                    val (name, art) = nameAndArt
                    val file = File(dir, "p$i.png")
                    val stamp = File(dir, "p$i.src")
                    val had = runCatching { stamp.readText() }.getOrNull()
                    if (had != art || !file.exists()) {
                        val bmp = fetch(art) ?: continue
                        val rounded = round(bmp, 10f * (context.resources.displayMetrics.density))
                        file.outputStream().use { rounded.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        stamp.writeText(art)
                    }
                    tiles.add(Tile(type, id, name, file.absolutePath))
                }
                if (tiles.isEmpty()) return@runCatching
                File(dir, INDEX).writeText(encode(tiles))
                MhWidget.refreshAll(context)
            }
        }.apply { isDaemon = true; start() }
    }

    /** One poster, small enough for a widget's own memory budget. */
    private fun fetch(url: String): Bitmap? = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 12000
            setRequestProperty("User-Agent", "MovieHouse-Android")
        }
        c.inputStream.use { input ->
            // Our gateway serves posters at w342, which is already a widget-sized picture:
            // downsampling it again made the tiles soft. Decoded as it arrives.
            val bytes = input.readBytes()
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }.getOrNull()

    /**
     * A RemoteViews ImageView cannot clip its own corners, so the corners are drawn into the
     * bitmap itself. Without this the posters are hard-edged rectangles and the widget stops
     * looking like the app.
     */
    internal fun round(src: Bitmap, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, src.width.toFloat(), src.height.toFloat())
        canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, Rect(0, 0, src.width, src.height), rect, paint)
        return out
    }
}
