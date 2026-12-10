package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — NOTIFICATIONS (owner, 2026-12-10 — queue step 5, notifications screen)
 * =============================================================================
 * New uploads from the channels the viewer follows, grouped by channel —
 * Flow's NotificationScreen groups its notifications the same way. This is
 * a LOCAL list, in the same SharedPreferences + Compose-state style as
 * [TubeHistoryStore]: MH Tube signs into no YouTube account, so there is no
 * YouTube-side notification feed to call — YouTube's notifications feed
 * needs a signed-in account, and the visitor client has none.
 *
 * How a video becomes a notification: whenever a followed channel's first
 * page is fetched — the Subscriptions tab's load, a per-channel Retry, or
 * the Notifications screen's own refresh — [noteVideos] compares that
 * page's videos against the ids already seen ([knownIds]). A video never
 * seen before becomes a notification, newest first, capped at [MAX].
 * Continuation pages are never noted: they hold older videos, not new
 * uploads. A notification is never made twice: clearing the list leaves
 * [knownIds] alone, so the same videos do not come back as new.
 *
 * The first time a channel is checked, its whole first page is seeded
 * silently — no notifications — because without a baseline there is no
 * honest way to tell which of those videos are new to the viewer. The
 * screen says so plainly. From the second check on, only videos that
 * appear above the seen ones are new. [seededChannelIds] remembers which
 * channels have had their first check, so turning notices off and on
 * again does not flood the list either.
 *
 * [lastOpenedAt] marks when the Notifications screen last finished a
 * refresh; [unreadCount] is the notifications newer than that moment —
 * the number on the shell's bell. Opening the screen marks them read
 * once the refresh has landed, so a notification the viewer is looking
 * at never stays unread.
 *
 * One stored notification is eight fields joined by [SEP] (a separator no
 * title, channel name or URL carries): video id, title, channel id,
 * channel name, channel avatar URL, thumbnail URL, published text,
 * notified-at epoch millis. The entries are the [notifications] state, so
 * the screen and the shell's bell recompose the moment one arrives, is
 * read or is cleared.
 */
data class TubeNotification(
    val videoId: String,
    val title: String,
    val channelId: String,
    val channelName: String,
    val channelAvatarUrl: String?,
    val thumbnailUrl: String?,
    val publishedText: String?,
    val notifiedAt: Long,
) {
    /** As a feed video, so the screen's rows can reuse the feed's row shape. */
    fun toVideo(): TubeVideo = TubeVideo(
        videoId = videoId,
        title = title,
        channelName = channelName,
        channelId = channelId,
        thumbnailUrl = thumbnailUrl,
        durationText = null,
        viewCountText = null,
        publishedText = publishedText,
    )
}

object TubeNotificationStore {
    private lateinit var sp: SharedPreferences

    /** The notifications, newest first, as Compose state. */
    var notifications: List<TubeNotification> by mutableStateOf(emptyList())
        private set

    /** When the Notifications screen last finished a refresh. */
    var lastOpenedAt: Long by mutableLongStateOf(0L)
        private set

    /** The notifications newer than the last opened moment — the bell's number. */
    val unreadCount: Int
        get() = notifications.count { it.notifiedAt > lastOpenedAt }

    /** Video ids already seen in a channel's first page, oldest first. */
    private var knownIds: List<String> = emptyList()

    /** Channels whose first page has been seeded (never notified in bulk). */
    private var seededChannelIds: Set<String> = emptySet()

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        notifications = readNotifications()
        lastOpenedAt = sp.getLong(K_LAST_OPENED, 0L)
        knownIds = sp.getString(K_KNOWN, "")
            ?.split(SEP)
            ?.filter { it.isNotBlank() }
            ?.takeLast(KNOWN_MAX)
            .orEmpty()
        seededChannelIds = sp.getStringSet(K_SEEDED, emptySet())?.toSet().orEmpty()
    }

    /**
     * Notes a channel's first page: the first check of a channel seeds its
     * videos silently; later checks notify the videos never seen before.
     * A caller gates this on [TubeSettingsStore.notifyUploads] — the store
     * itself does not read settings, so a test can drive it directly.
     */
    fun noteVideos(channel: TubeChannel, videos: List<TubeVideo>) {
        val ids = videos.map { it.videoId }.filter { it.isNotBlank() }
        if (ids.isEmpty()) return
        if (channel.channelId !in seededChannelIds) {
            // First check of this channel: seed, never notify in bulk.
            seededChannelIds = seededChannelIds + channel.channelId
            knownIds = (knownIds + ids).distinct().takeLast(KNOWN_MAX)
            persist()
            return
        }
        val known = knownIds.toSet()
        val now = System.currentTimeMillis()
        val fresh = videos.filter { it.videoId !in known }
        if (fresh.isNotEmpty()) {
            val made = fresh.map { video ->
                TubeNotification(
                    videoId = video.videoId,
                    title = video.title.ifBlank { "Untitled video" },
                    channelId = channel.channelId,
                    channelName = channel.name.ifBlank { video.channelName },
                    channelAvatarUrl = channel.thumbnailUrl?.takeIf { it.isNotBlank() },
                    thumbnailUrl = video.thumbnailUrl?.takeIf { it.isNotBlank() },
                    publishedText = video.publishedText?.takeIf { it.isNotBlank() },
                    notifiedAt = now,
                )
            }
            notifications = (made + notifications).take(MAX)
        }
        knownIds = (knownIds + ids).distinct().takeLast(KNOWN_MAX)
        persist()
    }

    /** Marks the list read as of now — the Notifications screen calls this after a refresh. */
    fun markOpened() {
        lastOpenedAt = System.currentTimeMillis()
        if (::sp.isInitialized) sp.edit().putLong(K_LAST_OPENED, lastOpenedAt).apply()
    }

    /** Clears the list. Seen ids stay, so the same videos never re-notify. */
    fun clear() {
        if (notifications.isEmpty()) return
        notifications = emptyList()
        persist()
    }

    private fun readNotifications(): List<TubeNotification> =
        sp.getStringSet(K_ENTRIES, emptySet()).orEmpty()
            .mapNotNull { decode(it) }
            .sortedByDescending { it.notifiedAt }
            .take(MAX)

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit()
                .putStringSet(K_ENTRIES, notifications.map { encode(it) }.toSet())
                .putString(K_KNOWN, knownIds.joinToString(SEP))
                .putStringSet(K_SEEDED, seededChannelIds)
                .apply()
        }
    }

    private fun encode(n: TubeNotification): String =
        listOf(
            n.videoId,
            n.title,
            n.channelId,
            n.channelName,
            n.channelAvatarUrl ?: "",
            n.thumbnailUrl ?: "",
            n.publishedText ?: "",
            n.notifiedAt.toString(),
        ).joinToString(SEP)

    private fun decode(raw: String): TubeNotification? {
        val parts = raw.split(SEP)
        if (parts.size != 8) return null
        val at = parts[7].toLongOrNull() ?: return null
        return TubeNotification(
            videoId = parts[0],
            title = parts[1],
            channelId = parts[2],
            channelName = parts[3],
            channelAvatarUrl = parts[4].takeIf { it.isNotBlank() },
            thumbnailUrl = parts[5].takeIf { it.isNotBlank() },
            publishedText = parts[6].takeIf { it.isNotBlank() },
            notifiedAt = at,
        )
    }

    private const val PREF = "mh_tube_notifications"
    private const val K_ENTRIES = "notification_entries"
    private const val K_KNOWN = "known_video_ids"
    private const val K_SEEDED = "seeded_channels"
    private const val K_LAST_OPENED = "last_opened_at"
    private const val MAX = 100
    private const val KNOWN_MAX = 500
    /** A separator no title, channel name or URL carries, between the fields of one entry. */
    private const val SEP = "\u0001"
}
