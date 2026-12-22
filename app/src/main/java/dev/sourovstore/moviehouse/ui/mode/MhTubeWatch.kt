package dev.sourovstore.moviehouse.ui.mode

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import android.content.pm.ActivityInfo
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.MoreTime
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.common.MimeTypes
import androidx.media3.common.text.CueGroup
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeArtworkMatch
import dev.sourovstore.moviehouse.data.TubeCaptionTrack
import dev.sourovstore.moviehouse.data.TubeChapter
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeComment
import dev.sourovstore.moviehouse.data.TubeCommentSortOption
import dev.sourovstore.moviehouse.data.TubeDescriptionChannel
import dev.sourovstore.moviehouse.data.TubeDescriptionDisclosure
import dev.sourovstore.moviehouse.data.TubeDescriptionFactoid
import dev.sourovstore.moviehouse.data.TubeDescriptionMusic
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeEqStore
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeHiddenRows
import dev.sourovstore.moviehouse.data.TubeLyricLine
import dev.sourovstore.moviehouse.data.TubeHiddenStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeNoteKind
import dev.sourovstore.moviehouse.data.TubeNoteStore
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeNoteSubject
import dev.sourovstore.moviehouse.data.TubePlayback
import dev.sourovstore.moviehouse.data.TubeReaction
import dev.sourovstore.moviehouse.data.TubePlaylist
import dev.sourovstore.moviehouse.data.TubeRelatedCollection
import dev.sourovstore.moviehouse.data.tubePlaylistBadgeText
import dev.sourovstore.moviehouse.data.TubeReactionStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSponsorBlock
import dev.sourovstore.moviehouse.data.TubeSponsorSegment
import dev.sourovstore.moviehouse.data.TubeShortsVisibility
import dev.sourovstore.moviehouse.data.TubeTranslation
import dev.sourovstore.moviehouse.data.TubeTranslationResult
import dev.sourovstore.moviehouse.data.TubeTitledTranslation
import dev.sourovstore.moviehouse.data.splitTitle
import dev.sourovstore.moviehouse.data.tubeTitledText
import dev.sourovstore.moviehouse.data.tubeTranslateText
import dev.sourovstore.moviehouse.data.TubeWatchLaterCleanup
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.TubeStream
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.data.tubeLikeCountText
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.TubeDecoderCheck
import dev.sourovstore.moviehouse.download.TubeDownloads
import dev.sourovstore.moviehouse.ui.common.PauseWhenAway
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * MH TUBE — WATCH PAGE (owner, 2026-12-10 — queue step 5, second screen)
 * =============================================================================
 * The player call ([TubeClient.player]) + the related videos
 * ([TubeClient.watchNext]), on the step-4 client. A tap on a Home feed row
 * opens this page; a tap on a related row opens the next video on top of it,
 * and Back walks back through the videos to the shell.
 *
 * Playback is this page's own small ExoPlayer on a SurfaceView — the same
 * surface pattern the MovieHouse full screen player uses, but a separate
 * player: the MovieHouse player ([PlaybackHost]/PlayerScreen) is built around
 * MovieBox titles (type/id/season/episode, server lists, subtitles) and its
 * design is not to be touched, so the Tube page does not thread through it.
 * The player lives only while this page is showing: leaving the page stops
 * it. Background play and PiP land here (night queue 1): Home while a video
 * plays shrinks the app into the same floating window the film uses
 * ([Pip.Frontmost.tube], the Tube's own PiP switch), and with Background
 * play on, leaving the app keeps the sound going under a media session
 * ([TubeBackgroundPlay]) — with it off, the page pauses when the app
 * leaves the screen, as a video page should.
 *
 * Which stream plays: the best muxed file (picture + sound together) first.
 * An adaptive video-only stream plays only merged with the best audio-only
 * stream ([MergingMediaSource]) — a video-only stream on its own would play
 * in silence, and that is exactly the fault the [TubeStream.isMuxed] flag
 * exists to prevent. A ciphered stream is never offered: it has no plain URL
 * and the decipher step does not exist yet.
 *
 * Fullscreen, speed, subtitles and autoplay-next land here (night
 * queue 1): the picture takes the whole screen in landscape with its
 * own controls (tap shows/hides them, Back steps out of fullscreen
 * first), the speed pick is kept in the Tube's settings, a caption
 * track from the player answer rides merged into the stream as
 * WebVTT and is drawn over the picture, and a finished video moves
 * to the first related video when autoplay is on in settings.
 * Quality is a choice of the streams the play call
 * returned (Auto + each quality label), and the opening pick follows the
 * viewer's preferred quality in the Tube's settings (queue step 5,
 * settings screen) — Auto opens the best, as before. A video live now
 * plays from the HLS manifest its play answer carries (the client asks
 * IOS for it when the VR answer has none): the manifest's renditions
 * are the qualities, so no quality chips stand for it and the foot
 * says LIVE instead of a length. A finished stream is not live now —
 * its recording plays its files like any upload. The channel name opens
 * the channel screen (queue step 5, fourth screen), where Subscribe lives
 * as a local follow.
 * Save lands here (queue step 5, playlist screen): the Save button opens
 * the sheet that adds this video to one of the viewer's own local lists.
 * Note lands here too (queue step 5, notes screen): the Note button opens
 * the editor that writes the viewer's own note on this video, stamping the
 * current play position into it; a moment tap on the Notes screen reopens
 * this page at that position ([startPositionMs]).
 * Like/dislike and comments land here (night queue 1): the like count
 * YouTube prints to a visitor, the viewer's own local mark
 * ([TubeReactionStore] — no YouTube account, so no YouTube-side
 * engagement, and no dislike count, which YouTube does not publish),
 * and the comments read through the token the watch-next answer
 * carries — a preview first, the full list on tap, paging by token.
 * Writing a comment or a reply needs an account and is not offered.
 * Equalizer lands here too (queue step 5, equalizer screen): the EQ button
 * opens the page whose pick shapes this player's sound, through
 * [TubeEq.attach] on the player's audio session.
 * Play on lands here too (queue step 5, play-on screen): the Play on button
 * opens the sheet that hands this video to another device at the place
 * reached — a QR code of the watch link, plus Share and Copy.
 * Live chat / chat replay land here too (night queue 1): when the
 * watch-next answer carries a chat seed, the chat section
 * ([TubeLiveChatSection]) sits above the comments — polling while
 * live, paced to playback when it is a finished stream's replay.
 * Download lands here too (night queue 1): the Download button opens the
 * quality sheet ([TubeDownloadSheet]) and the video is saved through the
 * app's own download engine. A finished copy is what Auto plays — straight
 * from the saved file, no network — and when the play call cannot answer
 * at all (offline), the saved copy still opens this page and plays; a
 * quality chip tap is the viewer asking for the network stream instead.
 * Small-player controls follow Flow's arrangement (owner's paired
 * screenshots, 2026-12-11): chevron-down, cast, sleep and gear across
 * the top, previous/play/next in the middle, seek, time, quality and
 * fullscreen along the foot — a tap on the picture shows or hides
 * them, and they fade while playing. Every button does its real job:
 * cast opens the Play on sheet, sleep pauses after the picked minutes,
 * the gear opens quality/speed/subtitles/sleep picks, previous
 * restarts this video when no queue stands behind it, and next opens
 * the first related video.
 * Playlist queue lands here too (2026-12-11, playlists parity gap): a
 * video opened from a playlist — "Play all" or a row tap, YouTube list
 * or local list — plays through that list in order
 * ([TubePlaylistQueueMemory]): a finished video moves to the next row
 * whether or not autoplay-next is on (playing the list in order is
 * what was asked for), Next/Previous walk the list, the list itself
 * sits above Up next with this video marked, and a remote list longer
 * than the pages already loaded keeps paging as its end nears. At the
 * list's true end, Next — and a finished video, when autoplay-next is
 * on — falls back to the first related video as before; tapping a
 * related video leaves the list's order and clears the queue.
 * Related rows carry the local hides (2026-12-12, the Home/Search
 * store): Not interested / Don't show this channel drop the row on
 * this phone only, with the shared Undo bar under the list, and
 * Next/autoplay skip hidden rows too — a hidden video never starts
 * on its own. The video playing and a playlist queue's rows are
 * exempt: the viewer opened them on purpose.
 * Error state (pair 03c gap, 2026-12-12): when the play call fails
 * but watch-next answered, the page under the picture still stands
 * whole — title, actions, comments, playlist queue and Up next —
 * with the error as a card at its head, as in Flow's pair; only
 * what the play answer alone carries (channel, quality, download)
 * is absent, and nothing pretends at it. The seek bars (small and
 * fullscreen) are Flow's thin line with a small thumb, not the
 * Material slider's thick pill.
 * Fullscreen polish (2026-12-12, polish order after the small
 * player): fullscreen wears the same arrangement as the small
 * player in Flow's shape — chevron-down and the title across the
 * top with cast/captions/sleep/gear, previous/play/next in the
 * middle, time, speed and quality pills and the exit glyph above
 * the thin seek line at the foot, edge scrims behind the rows,
 * and the thin progress line standing when the controls are off.
 * The old black band at the foot and the dark-circle back button
 * are gone; every action the band carried still stands.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TubeWatchScreen(
    videoId: String,
    titleHint: String = "",
    startPositionMs: Long = 0,
    initialPlayedSeconds: Long = 0,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenVideoAt: (videoId: String, title: String, startMs: Long) -> Unit =
        { id, title, _ -> onOpenVideo(id, title) },
    onOpenChannel: (channelId: String, name: String) -> Unit = { _, _ -> },
    onOpenPlaylist: (playlistId: String, title: String) -> Unit = { _, _ -> },
    onOpenEqualizer: () -> Unit = {},
    onPlayAsShort: (TubeVideo) -> Unit = {},
    onOpenSearch: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var playback by remember(videoId) { mutableStateOf<TubePlayback?>(null) }
    var related by remember(videoId) { mutableStateOf<List<TubeVideo>>(emptyList()) }
    var relatedCollections by remember(videoId) {
        mutableStateOf<List<TubeRelatedCollection>>(emptyList())
    }
    var relatedToken by remember(videoId) { mutableStateOf<String?>(null) }
    var loading by remember(videoId) { mutableStateOf(true) }
    var failed by remember(videoId) { mutableStateOf(false) }
    // Which wall the failed play call met (BOT_WALL /
    // NETWORK_WALL), so the error card names it the way
    // Flow's does instead of a generic connection line.
    var failBlock by remember(videoId) {
        mutableStateOf<String?>(null)
    }
    var relatedPaging by remember(videoId) { mutableStateOf(false) }
    // Null = Auto (best muxed, else best video + audio); otherwise the picked video stream.
    var chosenQuality by remember(videoId) { mutableStateOf<TubeStream?>(null) }
    // The Save sheet: which of the viewer's own local lists this video sits in.
    var saveOpen by remember(videoId) { mutableStateOf(false) }
    // The Note editor: the viewer's own note on this video, with the
    // current play position to stamp into it (queue step 5, notes screen).
    var noteOpen by remember(videoId) { mutableStateOf(false) }
    // The Play on sheet: hand this video to another device at the place
    // reached (queue step 5, play-on screen). The position is captured
    // when the button is tapped, so the QR code does not change under
    // the scanner while this phone keeps playing.
    var playOnOpen by remember(videoId) { mutableStateOf(false) }
    // Download (night queue 1): the quality sheet, and whether a finished
    // saved copy is what Auto plays on this page.
    var downloadOpen by remember(videoId) { mutableStateOf(false) }
    // The Shorts-player suggestion (Flow): offered once on this page
    // for a video of 80 seconds or less standing in no queue.
    var shortsPromptOpen by remember(videoId) { mutableStateOf(false) }
    var shortsPromptShown by remember(videoId) { mutableStateOf(false) }
    var offlineCopy by remember(videoId) { mutableStateOf(false) }
    var playOnPositionMs by remember(videoId) { mutableLongStateOf(0L) }
    // Engagement (night queue 1): the printed like/comment counts and the
    // comments themselves, from the watch-next answer and its token.
    var likeCountText by remember(videoId) { mutableStateOf<String?>(null) }
    var commentCountText by remember(videoId) { mutableStateOf<String?>(null) }
    var nextChannelName by remember(videoId) { mutableStateOf<String?>(null) }
    var nextChannelId by remember(videoId) { mutableStateOf<String?>(null) }
    var nextChannelAvatar by remember(videoId) { mutableStateOf<String?>(null) }
    var nextViewsText by remember(videoId) { mutableStateOf<String?>(null) }
    var nextPublishedText by remember(videoId) { mutableStateOf<String?>(null) }
    var nextSubscriberText by remember(videoId) { mutableStateOf<String?>(null) }
    var descFactoids by remember(videoId) {
        mutableStateOf<List<TubeDescriptionFactoid>>(emptyList())
    }
    var descChannel by remember(videoId) {
        mutableStateOf<TubeDescriptionChannel?>(null)
    }
    var descMusic by remember(videoId) {
        mutableStateOf<TubeDescriptionMusic?>(null)
    }
    var descDisclosure by remember(videoId) {
        mutableStateOf<TubeDescriptionDisclosure?>(null)
    }
    var descAttributed by remember(videoId) {
        mutableStateOf<TubeDescriptionDisclosure?>(null)
    }
    var dislikeCount by remember(videoId) { mutableStateOf<Long?>(null) }
    var comments by remember(videoId) { mutableStateOf<List<TubeComment>>(emptyList()) }
    var commentsToken by remember(videoId) { mutableStateOf<String?>(null) }
    var commentsLoading by remember(videoId) { mutableStateOf(false) }
    var commentsFailed by remember(videoId) { mutableStateOf(false) }
    var commentsSheetOpen by remember(videoId) { mutableStateOf(false) }
    // The description panel (Flow): opened by "...more" on the small
    // screen and by tapping the title in fullscreen.
    var descriptionOpen by remember(videoId) { mutableStateOf(false) }
    // The comments sheet's order (Flow): Top and Newest are the
    // section's own sort menu, Oldest reads Newest to its end and
    // turns it around, Timed is YouTube's timed list or the
    // timestamped comments picked out of the ordinary orders.
    var commentSort by remember(videoId) { mutableStateOf(TubeCommentSort.TOP) }
    var commentSortOptions by remember(videoId) {
        mutableStateOf<List<TubeCommentSortOption>>(emptyList())
    }
    var oldestCapped by remember(videoId) { mutableStateOf(false) }
    var timedCursors by remember(videoId) { mutableStateOf<List<String?>>(emptyList()) }
    var commentsGeneration by remember(videoId) { mutableStateOf(0) }
    var commentsJob by remember(videoId) { mutableStateOf<Job?>(null) }
    // Live chat / chat replay (night queue 1): the seed token the
    // watch-next answer carried, and whether that chat is a
    // finished stream's replay. No seed, no section.
    var chapters by remember(videoId) { mutableStateOf<List<TubeChapter>>(emptyList()) }
    var chaptersOpen by remember(videoId) { mutableStateOf(false) }
    // Transcript (Flow): opened from the description sheet when the
    // video carries a caption track; the picked track is the
    // transcript's own, it never moves the video's subtitles.
    // Lines are kept per track so reopening costs no fetch.
    var transcriptOpen by remember(videoId) { mutableStateOf(false) }
    var transcriptTrackUrl by remember(videoId) { mutableStateOf<String?>(null) }
    var transcriptCues by remember(videoId) {
        mutableStateOf<List<TubeLyricLine>>(emptyList())
    }
    var transcriptLoading by remember(videoId) { mutableStateOf(false) }
    var transcriptCache by remember(videoId) {
        mutableStateOf<Map<String, List<TubeLyricLine>>>(emptyMap())
    }
    // Time pill (Flow): elapsed, or remaining after a tap on it.
    var showRemainingTime by remember(videoId) { mutableStateOf(false) }
    var liveChatSeed by remember(videoId) { mutableStateOf<String?>(null) }
    var liveChatIsReplay by remember(videoId) { mutableStateOf(false) }
    // The wide pane's chat panel (Flow): the preview card opens
    // it, its close returns the pane to the related list.
    var showLiveChatPanel by remember(videoId) { mutableStateOf(false) }
    // Replies (night queue 1): one entry per comment whose replies were
    // opened, keyed by comment id, so closing and reopening a thread
    // shows what already loaded instead of asking YouTube again.
    var repliesByComment by remember(videoId) {
        mutableStateOf<Map<String, TubeRepliesState>>(emptyMap())
    }
    // Fullscreen player (night queue 1): the picture alone, landscape,
    // with its own controls; speed and the caption pick ride along.
    var fullscreen by remember(videoId) { mutableStateOf(false) }
    var controlsVisible by remember(videoId) { mutableStateOf(true) }
    val controlsAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "controlsFade",
    )
    var speed by remember(videoId) {
        mutableStateOf(TubeSettingsStore.openingSpeed(null, null))
    }
    // Once the viewer picks a speed on this page, the opening rule
    // (channel/music/remembered) no longer moves it.
    var speedPicked by remember(videoId) { mutableStateOf(false) }
    var speedBoosting by remember(videoId) { mutableStateOf(false) }
    var captionTrack by remember(videoId) { mutableStateOf<TubeCaptionTrack?>(null) }
    // The picked audio track's key (Flow's Audio Track page); null
    // opens on the original track, as Flow's default does.
    var chosenAudioTrackKey by remember(videoId) {
        mutableStateOf<String?>(null)
    }
    var cueText by remember(videoId) { mutableStateOf("") }
    // Small-player gear panel + sleep timer (Flow gap 4, 2026-12-11):
    // the panel holds the quality/speed/subtitle/sleep picks over the
    // picture; the timer pauses playback after the picked minutes
    // (0 = off) and is per video, like the rest of this page's state.
    var playerSettingsOpen by remember(videoId) { mutableStateOf(false) }
    // Fullscreen like Flow (2026-12-18): loop this video, touch lock,
    // resize Fit/Fill/Zoom, stats card. Loop and lock are per video.
    var loopVideo by remember(videoId) { mutableStateOf(false) }
    var touchLocked by remember(videoId) { mutableStateOf(false) }
    var lockReveal by remember(videoId) { mutableStateOf(false) }
    var resizeMode by remember(videoId) { mutableStateOf(0) }
    var statsOpen by remember(videoId) { mutableStateOf(false) }
    // Sleep timer like Flow: the sheet picks minutes (slider,
    // presets or custom), end of this video, or close the app when
    // it fires. One timer is shared with the music player and the
    // mini window (TubeSleepTimer), so it stands across pages.
    var sleepOpen by remember { mutableStateOf(false) }
    // The playlist queue sheet (Flow): the dock under the page on
    // the small screen and the Next up card atop the wide pane
    // both open it; in the pane it takes the pane over.
    var queueOpen by remember(videoId) { mutableStateOf(false) }
    val sleepMinutes = TubeSleepTimer.minutes
    val sleepTriggerMs = TubeSleepTimer.triggerMs
    val sleepEndOfMedia = TubeSleepTimer.endOfMedia
    val sleepCloseAppActive = TubeSleepTimer.closeAppActive
    // Autoplay-next fires once per video, never in a loop at the end.
    var endedFired by remember(videoId) { mutableStateOf(false) }
    // The last related-row hide, for the Undo bar under the list. It
    // stands a few seconds, then goes on its own; the hide itself
    // stays until Undo or the settings clear row.
    var hiddenNotice by remember(videoId) { mutableStateOf<TubeHiddenNotice?>(null) }
    LaunchedEffect(hiddenNotice) {
        if (hiddenNotice != null) {
            delay(6_000)
            hiddenNotice = null
        }
    }

    suspend fun loadCommentsPage() {
        if (commentsLoading) return
        val generation = commentsGeneration
        commentsLoading = true
        // A page can answer with a header and no comments yet a token
        // for the next — page on a bounded few times rather than showing
        // an empty section while more pages exist.
        var attempts = 0
        while (attempts < 3) {
            attempts++
            val token = commentsToken ?: break
            val page = TubeClient.comments(token)
            if (generation != commentsGeneration) return
            if (page == null) {
                if (comments.isEmpty()) {
                    // A failed first page says so, with a Retry that
                    // really reloads; a failed later page keeps its
                    // token, so the Load more button is itself the retry.
                    commentsFailed = true
                }
                break
            }
            val have = comments.map { it.commentId }.toSet()
            comments = comments + page.comments.filterNot { it.commentId in have }
            commentsToken = page.continuation
            page.countText?.let { commentCountText = it }
            if (page.sortOptions.isNotEmpty()) commentSortOptions = page.sortOptions
            commentsFailed = false
            if (comments.isNotEmpty() || commentsToken == null) break
        }
        if (generation == commentsGeneration) commentsLoading = false
    }

    /** Reads [pagesPerOrder] more pages of each Timed order into the one list. */
    suspend fun walkTimedComments(generation: Int, pagesPerOrder: Int) {
        commentsLoading = true
        repeat(pagesPerOrder) {
            for (index in timedCursors.indices) {
                val token = timedCursors[index] ?: continue
                val page = TubeClient.comments(token) ?: continue
                if (generation != commentsGeneration) return
                timedCursors = timedCursors.toMutableList().also { it[index] = page.continuation }
                val have = comments.map { it.commentId }.toSet()
                comments = comments + page.comments.filterNot { it.commentId in have }
                if (page.sortOptions.isNotEmpty()) commentSortOptions = page.sortOptions
            }
        }
        if (generation == commentsGeneration) commentsLoading = false
    }

    /** The Timed sheet's Load more: two more pages of each order. */
    fun loadMoreTimedComments() {
        if (commentsLoading || timedCursors.none { it != null }) return
        val generation = commentsGeneration
        commentsJob = scope.launch { walkTimedComments(generation, pagesPerOrder = 2) }
    }

    /**
     * Applies a comments-sheet chip (Flow's arrangement, read from
     * its code 2026-12-18). Top and Newest reload the section from
     * the sort menu's token for that order; Oldest walks Newest page
     * by page to its end — at most 25 pages, about 500 comments —
     * and shows the list only once it has, since every page would
     * reorder it, saying how far it reached when it stopped early;
     * Timed asks YouTube for its timed list first and, when there
     * is none, reads Newest then Top eight pages each into one list
     * (Load more reads two more each), because no single order has
     * the timestamped comments on every video. Picking the order
     * already showing keeps what has loaded.
     */
    fun selectCommentSort(filter: TubeCommentSort) {
        if (filter == commentSort && (commentsLoading || comments.isNotEmpty())) return
        commentsJob?.cancel()
        commentsGeneration++
        val generation = commentsGeneration
        commentSort = filter
        oldestCapped = false
        timedCursors = emptyList()
        commentsFailed = false
        commentsJob = scope.launch {
            // The chips show before the first page brings the sort
            // menu; a pick made that early waits for the menu.
            if (commentSortOptions.isEmpty()) {
                commentsLoading = false
                loadCommentsPage()
                if (generation != commentsGeneration) return@launch
            }
            val options = commentSortOptions
            when (filter) {
                TubeCommentSort.TOP, TubeCommentSort.NEWEST -> {
                    val option = options.getOrNull(if (filter == TubeCommentSort.TOP) 0 else 1)
                        ?: return@launch
                    comments = emptyList()
                    commentsToken = option.token
                    commentsLoading = false
                    loadCommentsPage()
                }
                TubeCommentSort.OLDEST -> {
                    val newest = options.getOrNull(1) ?: return@launch
                    comments = emptyList()
                    commentsToken = null
                    commentsLoading = true
                    var page = TubeClient.comments(newest.token)
                    if (generation != commentsGeneration) return@launch
                    if (page == null) {
                        commentsFailed = true
                        commentsLoading = false
                        return@launch
                    }
                    if (page.sortOptions.isNotEmpty()) commentSortOptions = page.sortOptions
                    page.countText?.let { commentCountText = it }
                    var collected = page.comments
                    var pages = 1
                    while (page?.continuation != null && pages < 25) {
                        val next = TubeClient.comments(page.continuation!!) ?: break
                        if (generation != commentsGeneration) return@launch
                        val have = collected.map { it.commentId }.toSet()
                        collected = collected + next.comments.filterNot { it.commentId in have }
                        page = next
                        pages++
                    }
                    comments = collected
                    oldestCapped = page?.continuation != null
                    commentsLoading = false
                }
                TubeCommentSort.TIMED -> {
                    val orders = listOfNotNull(options.getOrNull(1), options.getOrNull(0))
                    if (orders.isEmpty()) return@launch
                    comments = emptyList()
                    commentsToken = null
                    commentsLoading = true
                    val timed = TubeClient.timedComments(orders.first().token)
                    if (generation != commentsGeneration) return@launch
                    if (timed.isNotEmpty()) {
                        comments = timed
                        commentsLoading = false
                        return@launch
                    }
                    timedCursors = orders.map { it.token }
                    walkTimedComments(generation, pagesPerOrder = 8)
                }
            }
        }
    }

    fun updateReplies(commentId: String, change: (TubeRepliesState) -> TubeRepliesState) {
        val current = repliesByComment[commentId] ?: TubeRepliesState()
        repliesByComment = repliesByComment + (commentId to change(current))
    }

    suspend fun loadReplies(comment: TubeComment, more: Boolean) {
        val state = repliesByComment[comment.commentId] ?: TubeRepliesState()
        if (state.loading) return
        val token = (if (more) state.token else comment.repliesContinuation) ?: return
        updateReplies(comment.commentId) { it.copy(open = true, loading = true, failed = false) }
        val page = TubeClient.commentReplies(token)
        if (page == null) {
            // What already loaded stays; the token is kept, so Retry /
            // Load more is itself the retry.
            updateReplies(comment.commentId) { it.copy(loading = false, failed = true) }
            return
        }
        updateReplies(comment.commentId) { current ->
            val have = current.replies.map { it.commentId }.toSet()
            current.copy(
                replies = current.replies + page.comments.filterNot { it.commentId in have },
                token = page.continuation,
                loading = false,
                failed = false,
                loaded = true,
            )
        }
    }

    fun toggleReplies(comment: TubeComment) {
        val state = repliesByComment[comment.commentId] ?: TubeRepliesState()
        if (state.open) {
            updateReplies(comment.commentId) { it.copy(open = false) }
        } else {
            updateReplies(comment.commentId) { it.copy(open = true) }
            if (!state.loaded && !state.loading) {
                scope.launch { loadReplies(comment, more = false) }
            }
        }
    }

    suspend fun loadWatch(
        skip: Set<String> = emptySet(),
        forceSabr: Boolean = false,
    ) {
        loading = true
        failed = false
        failBlock = null
        TubeDiagnostics.record("loadWatch start videoId=$videoId")
        val (got, next) = coroutineScope {
            val pb = async {
                TubeClient.player(
                    videoId, includeWebClients = true,
                    skipIdentities = skip,
                    forceSabr = forceSabr,
                )
            }
            val nx = async { TubeClient.watchNext(videoId) }
            pb.await() to nx.await()
        }
        // The watch-next side stands on its own answer, play call or
        // not (pair 03c): a failed play call must not throw away the
        // related videos, comments and counts that did arrive — the
        // error card heads the page, the rest of the page stands.
        related = next?.related.orEmpty()
        relatedCollections = next?.collections.orEmpty()
        relatedToken = next?.continuation
        likeCountText = next?.likeCountText
        commentCountText = next?.commentCountText
        nextChannelName = next?.channelName
        nextChannelId = next?.channelId
        nextChannelAvatar = next?.channelAvatarUrl
        nextViewsText = next?.viewsText
        nextPublishedText = next?.publishedText
        nextSubscriberText = next?.subscriberText
        descFactoids = next?.descriptionFactoids.orEmpty()
        descChannel = next?.descriptionChannel
        descMusic = next?.descriptionMusic
        descDisclosure = next?.descriptionDisclosure
        descAttributed = next?.descriptionAttributed
        commentsJob?.cancel()
        commentsGeneration++
        comments = emptyList()
        commentsToken = next?.commentsContinuation
        commentsFailed = false
        commentsLoading = false
        commentsSheetOpen = false
        descriptionOpen = false
        commentSort = TubeCommentSort.TOP
        commentSortOptions = emptyList()
        oldestCapped = false
        timedCursors = emptyList()
        chapters = next?.chapters.orEmpty()
        liveChatSeed = next?.liveChatContinuation
        liveChatIsReplay = next?.liveChatIsReplay == true
        repliesByComment = emptyMap()
        // The first comments page loads beside the page, not in front
        // of it — the preview fills in when it answers.
        if (commentsToken != null) scope.launch { loadCommentsPage() }
        scope.launch { dislikeCount = TubeClient.dislikeCount(videoId) }
        if (got != null) {
            playback = got
            captionTrack = null
            cueText = ""
            endedFired = false
            // The opening quality is the viewer's setting (TubeSettingsStore):
            // the first stream at the preferred height, or Auto (null) when
            // the viewer asked for Auto or the answer has no such stream —
            // the player then opens the best it has, as it always did. A
            // quality chip tap after this still wins for this video.
            // A finished saved copy is what Auto plays (night queue 1):
            // no network, no data spent. The quality pick stays Auto so
            // the saved file is the one that opens; a chip tap after this
            // is the viewer asking for the network stream instead.
            offlineCopy = TubeDownloads.completedFor(context, videoId) != null
            chosenQuality = if (offlineCopy || got.isLiveNow) null
                else TubeSettingsStore.preferredStream(got)?.let { first ->
                    val atHeight = got.videoStreams
                        .filter { it.qualityLabel == first.qualityLabel }
                        .sortedBy { it.isHdr }
                    atHeight.firstOrNull { TubeDecoderCheck.offers(it) }
                        ?: first
                }
            // The viewer opened this video: it goes into the local watch
            // history (Library tab), newest first — unless the viewer
            // switched history off in the Tube's settings. Recorded on the
            // player answer, not on play — a live video with no playable
            // stream was still opened, and a Retry re-records it at the front.
            if (TubeSettingsStore.allowsWatchHistory()) {
                TubeHistoryStore.record(videoId, got.title, got.channelName, got.thumbnailUrl)
            }
        } else {
            // No answer from YouTube — but a finished saved copy still
            // opens and plays (night queue 1). The page is built from
            // what the download itself carries; captions are a play
            // answer thing and honestly absent (related/comments
            // above stand when watch-next answered).
            val saved = TubeDownloads.completedFor(context, videoId)
            val meta = saved?.let { DownloadMeta.fromBytes(it.request.data) }
            if (saved != null && meta != null) {
                playback = TubePlayback(
                    videoId = videoId,
                    title = meta.title,
                    channelName = meta.tubeChannel,
                    channelId = null,
                    lengthSeconds = meta.durationSec.toLong(),
                    viewCount = 0,
                    isLive = false,
                    streams = emptyList(),
                    thumbnailUrl = meta.poster,
                )
                offlineCopy = true
                chosenQuality = null
                failed = false
            } else {
                failed = true
                failBlock = TubeClient.lastPlayerBlock
                TubeDiagnostics.record(
                    "loadWatch failed videoId=$videoId " +
                        "block=$failBlock " +
                        "watchNext=${if (next == null) "null" else "ok"}",
                )
            }
        }
        loading = false
    }

    suspend fun loadMoreRelated() {
        val token = relatedToken ?: return
        if (relatedPaging) return
        relatedPaging = true
        val next = TubeClient.watchNext(videoId, token)
        if (next != null) {
            val have = related.map { it.videoId }.toSet()
            val fresh = next.related.filterNot { it.videoId in have }
            // A further page's collections keep their place behind the
            // videos already listed; a repeat of one already standing
            // does not stand twice.
            val offset = related.size
            relatedCollections = (relatedCollections +
                next.collections.map { it.at(offset + it.position) })
                .distinctBy { it.key }
            related = related + fresh
            relatedToken = next.continuation
        }
        relatedPaging = false
    }

    LaunchedEffect(videoId) { loadWatch() }

    // This page's own player: built for this video, released when the page goes.
    val player = remember(videoId) { ExoPlayer.Builder(context).build() }
    // The shared sleep timer acts on this player while the page
    // stands (Flow attaches its front player the same way).
    DisposableEffect(player) {
        val token = TubeSleepTimer.attach(
            pause = { player.pause() },
            exit = { (context as? Activity)?.finish() },
        )
        onDispose { TubeSleepTimer.detach(token) }
    }
    // True once this page's player has been handed to the mini
    // player: leaving then releases nothing and writes no ledger —
    // the session owns both from there (see MhTubeMiniPlayer).
    var handedToMini by remember(videoId) { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    // The picture's own shape, for the floating window (PiP asks for the
    // video's shape, not the page's 16:9 box).
    var videoAspect by remember(videoId) { mutableStateOf(16f / 9f) }
    var playError by remember { mutableStateOf(false) }
    // Direct URLs refused and this answer carries a SABR
    // session: playback escalates to the session (Flow's
    // forced escalation) before the ladder is re-walked.
    // A seek inside the session rebuilds it at the new place,
    // because its pipes are append-only.
    var sabrEscalated by remember(videoId) { mutableStateOf(false) }
    var sabrSeekAt by remember(videoId) { mutableStateOf<Long?>(null) }
    fun seekVideo(targetMs: Long) {
        if (sabrEscalated &&
            dev.sourovstore.moviehouse.data.TubeSabrStream.active != null
        ) {
            sabrSeekAt = targetMs.coerceAtLeast(0)
        } else {
            player.seekTo(targetMs)
        }
    }
    // Identities whose stream already refused to open for
    // this video: the ladder is walked to its end, demoting
    // each refused client, never stopping after one (Flow
    // walks on the same way; Retry by hand resets this).
    var refusedIdentities by remember(videoId) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var attemptedIdentities by remember(videoId) {
        mutableStateOf<Set<String>>(emptySet())
    }
    // The stream refused to open: demote the identity that
    // served it and re-ask, walking the ladder to its end
    // (Flow's demotion). An identity already attempted is
    // never re-asked, so an expired URL's same-ladder
    // re-ask cannot loop.
    LaunchedEffect(playError) {
        if (playError && !offlineCopy && !sabrEscalated) {
            // Direct URLs refused: escalate to a SABR
            // session before re-walking the ladder
            // (Flow's forced escalation). A direct
            // winner's answer carries no session, so
            // the session is re-asked from the web
            // clients alone; an answer that already
            // carries one escalates in place.
            sabrEscalated = true
            TubeDiagnostics.record(
                "sabr escalate videoId=$videoId " +
                    "inPlace=${playback?.hasSabrSession == true}",
            )
            if (playback?.hasSabrSession == true) {
                playError = false
            } else {
                loadWatch(forceSabr = true)
            }
            return@LaunchedEffect
        }
        val servedBy = playback?.sourceIdentity
        if (playError && !offlineCopy && servedBy != null &&
            servedBy !in attemptedIdentities
        ) {
            attemptedIdentities =
                attemptedIdentities + servedBy
            val skipServed = TubeClient.reportStreamRefused(
                servedBy,
                playback?.videoStreams?.firstOrNull()?.url,
            )
            if (skipServed) {
                refusedIdentities =
                    refusedIdentities + servedBy
            }
            loadWatch(skip = refusedIdentities)
        }
    }

    // The recap's ledger (queue step 5, recap screen): how long this video
    // actually played — counted while it plays, written when the page goes.
    // The refs keep the dispose block reading the latest answer and count,
    // not the ones from when the player was built.
    var playedSeconds by remember { mutableLongStateOf(initialPlayedSeconds) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(1000)
            playedSeconds++
        }
    }
    val playbackRef = rememberUpdatedState(playback)
    val playedRef = rememberUpdatedState(playedSeconds)
    // The related rows the viewer has not hidden on this phone. Both
    // hide lists are Compose state, so hiding a row drops it at once
    // and Undo brings it back without a reload; Next and autoplay
    // read this same list, so a hidden video never starts on its own.
    val displayedRelated = TubeHiddenRows.filterVideos(
        related,
        TubeHiddenStore.hiddenVideoIds.toSet(),
        TubeHiddenStore.hiddenChannels.keys,
    )
    val relatedRef = rememberUpdatedState(displayedRelated)
    val openVideoRef = rememberUpdatedState(onOpenVideo)

    // The playlist queue (2026-12-11): set when this video was opened
    // from a playlist, null otherwise. The place in the list is derived
    // from the video id, so Back to an earlier page of the same list
    // still knows where it stands.
    val playlistQueue = TubePlaylistQueueMemory.queue
        ?.takeIf { it.indexOf(videoId) >= 0 }
    val queueIndex = playlistQueue?.indexOf(videoId) ?: -1
    val queuePrevious = playlistQueue?.previousBefore(videoId)
    val queueHasMorePages = playlistQueue != null &&
        TubePlaylistQueueMemory.continuation != null
    // Repeat-all (Flow): at the list's true end the next row is its
    // first again — never while further pages still wait, since that
    // end is not the list's end.
    val queueWraps = playlistQueue != null &&
        playlistQueue.nextAfter(videoId) == null &&
        TubePlaylistQueueMemory.repeatAll && !queueHasMorePages &&
        playlistQueue.videos.isNotEmpty()
    val queueNext = playlistQueue?.nextAfter(videoId)
        ?: if (queueWraps) playlistQueue?.videos?.firstOrNull() else null
    val queueNextPosition = if (queueWraps) 1 else queueIndex + 2

    // The Shorts-player suggestion (Flow's ShortVideoPromptEffect):
    // one second after a short-enough video stands here outside any
    // queue, offer the reel — once per page, and never while the
    // reel player is disabled or the suggestion switch is off.
    val promptDurationSec = playback?.lengthSeconds ?: 0L
    val promptIsLive = playback?.isLiveNow == true
    LaunchedEffect(
        promptDurationSec, promptIsLive, playlistQueue != null,
        TubeSettingsStore.effectiveDisableShortsPlayer,
        TubeSettingsStore.showShortsPlayerPrompt, shortsPromptShown,
    ) {
        val eligible = TubeShortsVisibility.shortsPrompt(
            durationSeconds = promptDurationSec,
            inQueue = playlistQueue != null,
            disablePlayer = TubeSettingsStore.effectiveDisableShortsPlayer,
            showPrompt = TubeSettingsStore.showShortsPlayerPrompt,
            isLive = promptIsLive,
        )
        if (!eligible) {
            shortsPromptOpen = false
            return@LaunchedEffect
        }
        if (!shortsPromptShown) {
            delay(1_000)
            if (TubeShortsVisibility.shortsPrompt(
                    durationSeconds = promptDurationSec,
                    inQueue = playlistQueue != null,
                    disablePlayer = TubeSettingsStore.effectiveDisableShortsPlayer,
                    showPrompt = TubeSettingsStore.showShortsPlayerPrompt,
                    isLive = promptIsLive,
                )
            ) {
                shortsPromptOpen = true
                shortsPromptShown = true
            }
        }
    }

    // A related tap leaves the list's order: the queue goes with it.
    fun openRelated(video: TubeVideo) {
        TubePlaylistQueueMemory.clear()
        openVideoRef.value(video.videoId, video.title)
    }

    // The next row of the list, fetching further pages of a remote
    // playlist when the loaded rows run out — a page of repeats alone
    // pages on, bounded, rather than ending the list early.
    suspend fun resolveQueueNext(): TubeVideo? {
        var next = TubePlaylistQueueMemory.queue?.nextAfter(videoId)
        var pages = 0
        while (next == null && pages < 5) {
            val token = TubePlaylistQueueMemory.continuation ?: break
            val feed = TubeClient.playlistMore(token) ?: break
            pages++
            val more = feed.items.filterIsInstance<TubeFeedItem.Video>()
                .map { it.video }
            TubePlaylistQueueMemory.extend(
                more, feed.continuation, videoId,
            )
            // The playlist screen behind this page keeps the grown list,
            // so going Back there shows every row already fetched.
            val remoteId = TubePlaylistQueueMemory.remotePlaylistId
            if (remoteId != null && TubePlaylistMemory.playlistId == remoteId) {
                TubePlaylistMemory.put(
                    remoteId,
                    TubePlaylistMemory.page,
                    TubePlaylistQueueMemory.queue?.videos
                        ?: TubePlaylistMemory.videos,
                    feed.continuation,
                    failed = false,
                )
            }
            next = TubePlaylistQueueMemory.queue?.nextAfter(videoId)
        }
        if (next == null && TubePlaylistQueueMemory.repeatAll &&
            TubePlaylistQueueMemory.continuation == null
        ) {
            next = TubePlaylistQueueMemory.queue?.videos?.firstOrNull()
        }
        return next
    }

    // Next, from the button ([auto] false) or a finished video (true):
    // the list's next row first; at its true end, the first related
    // video — by hand always, on its own only when autoplay-next is on.
    fun goNext(auto: Boolean) {
        scope.launch {
            val next = resolveQueueNext()
            if (next != null) {
                openVideoRef.value(next.videoId, next.title)
            } else if (!auto || TubeSettingsStore.autoplayNext) {
                relatedRef.value.firstOrNull { it.videoId != videoId }
                    ?.let { openRelated(it) }
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(v: Boolean) { isPlaying = v }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED) {
                    // Played to its end: it leaves Watch Later when the
                    // viewer turned that on (Flow), autoplay or not.
                    TubeWatchLaterCleanup.onFinished(videoId)
                }
                if (state == Player.STATE_ENDED &&
                    TubeSleepTimer.endOfMedia
                ) {
                    // Sleep timer, end of this video (Flow): stop here
                    // instead of moving on; close the app if picked.
                    endedFired = true
                    TubeSleepTimer.fireEndOfMedia()
                }
                if (state == Player.STATE_ENDED && !endedFired) {
                    // A playlist queue plays through in order whether
                    // or not autoplay-next is on; without a queue, the
                    // settings switch decides, as before. goNext falls
                    // back to the first related video at the list's end
                    // only under that switch.
                    val inQueue = TubePlaylistQueueMemory.queue
                        ?.indexOf(videoId)?.let { it >= 0 } == true
                    if (inQueue || TubeSettingsStore.autoplayNext) {
                        endedFired = true
                        goNext(auto = true)
                    }
                }
                if (state == Player.STATE_READY) {
                    playError = false
                    // The equalizer (queue step 5, equalizer screen): the
                    // session is real now, so the picked shape can ride
                    // on it — attach is a no-op when shaping is off, or
                    // when this player already carries an effect.
                    TubeEq.attach(player)
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                playError = true
                buffering = false
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = videoSize.width.toFloat() *
                        videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }
            override fun onCues(cueGroup: CueGroup) {
                cueText = cueGroup.cues.joinToString("\n") {
                    it.text?.toString().orEmpty()
                }.trim()
            }

        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            if (handedToMini) return@onDispose
            dev.sourovstore.moviehouse.data.TubeSabrStream.stopActive()
            // The equalizer goes with the player — its effect is released
            // here, before the player itself.
            TubeEq.detach(player)
            // The video was watched: its played seconds go into the recap's
            // ledger — unless the viewer switched history off in the Tube's
            // settings, which stops the recording as well as the History list.
            val pb = playbackRef.value
            if (pb != null && playedRef.value >= TubeWatchStatsStore.MIN_SECONDS &&
                TubeSettingsStore.allowsLearning()
            ) {
                TubeWatchStatsStore.record(
                    videoId, pb.title, pb.channelName, pb.thumbnailUrl,
                    playedRef.value, isSong = false,
                )
            }
            player.release()
        }
    }

    // SponsorBlock (Flow, off until switched on in Settings): the
    // segments of this video, a per-video off switch from the
    // settings panel, and the ones already acted on — reaching a
    // segment skips it, rewinding before it arms it again, and
    // turning it back on mid-segment leaves that segment alone.
    var sponsorSegments by remember(videoId) {
        mutableStateOf<List<TubeSponsorSegment>>(emptyList())
    }
    var sponsorOffForVideo by remember(videoId) { mutableStateOf(false) }
    var sponsorSubmitOpen by remember(videoId) {
        mutableStateOf(false)
    }
    var sponsorMuted by remember(videoId) { mutableStateOf(false) }
    val sponsorHandled = remember(videoId) { mutableSetOf<String>() }
    // Skip-once segments already skipped in this video, and ones the
    // manual Skip button already took: neither is offered again.
    val sponsorSkippedOnce =
        remember(videoId) { mutableStateOf<Set<String>>(emptySet()) }
    val sponsorManualDone =
        remember(videoId) { mutableStateOf<Set<String>>(emptySet()) }
    val sponsorActions = TubeSettingsStore.sponsorCategoryActions
    LaunchedEffect(videoId, TubeSettingsStore.sponsorBlockEnabled) {
        sponsorSegments = if (TubeSettingsStore.sponsorBlockEnabled) {
            // A saved copy plays its stored segments (Flow's
            // offline path); a download taken before they were
            // stored is backfilled from the API once and kept.
            val savedCopy =
                TubeDownloads.completedFor(context, videoId) != null
            val saved = if (savedCopy) {
                TubeDownloads.savedSponsorSegments(context, videoId)
            } else {
                null
            }
            if (saved != null) {
                saved
            } else {
                val fresh = TubeSponsorBlock.segments(videoId)
                if (savedCopy) {
                    TubeDownloads.storeSponsorSegments(
                        context, videoId, fresh,
                    )
                }
                fresh
            }
        } else {
            emptyList()
        }
        if (!TubeSettingsStore.sponsorBlockEnabled) sponsorMuted = false
    }
    fun sponsorChainEnd(atSeconds: Float): Pair<Float, TubeSponsorSegment>? {
        val auto = sponsorSegments.filter {
            TubeSponsorBlock.skipsAutomatically(
                it, sponsorActions, sponsorSkippedOnce.value,
            ) && it.uuid !in sponsorHandled
        }
        val hit = auto.firstOrNull {
            atSeconds >= it.startSeconds && atSeconds < it.endSeconds
        } ?: return null
        var end = hit.endSeconds
        var grew = true
        while (grew) {
            grew = false
            for (seg in auto) {
                if (seg.startSeconds <= end + 0.05f &&
                    seg.endSeconds > end
                ) {
                    end = seg.endSeconds
                    grew = true
                }
            }
        }
        return end to hit
    }
    fun sponsorSkipNotice(segment: TubeSponsorSegment) {
        if (TubeSettingsStore.sponsorBlockSkipNotice) {
            android.widget.Toast.makeText(
                context,
                "Skipped " + TubeSponsorBlock.label(segment.category),
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }
    fun seekWithSponsor(targetMs: Long) {
        if (TubeSettingsStore.sponsorBlockEnabled &&
            !sponsorOffForVideo
        ) {
            val jump = sponsorChainEnd(targetMs / 1000f)
            if (jump != null) {
                sponsorSegments
                    .filter {
                        it.isRange &&
                            it.startSeconds < jump.first &&
                            it.endSeconds > targetMs / 1000f
                    }
                    .forEach { seg ->
                        sponsorHandled += seg.uuid
                        if (TubeSponsorBlock.actionFor(
                                seg, sponsorActions,
                            ) == "skip_once"
                        ) {
                            sponsorSkippedOnce.value += seg.uuid
                        }
                    }
                seekVideo((jump.first * 1000).toLong())
                sponsorSkipNotice(jump.second)
                return
            }
        }
        seekVideo(targetMs)
    }
    LaunchedEffect(
        player, sponsorSegments, sponsorOffForVideo,
        TubeSettingsStore.sponsorBlockEnabled, sponsorActions,
    ) {
        if (!TubeSettingsStore.sponsorBlockEnabled ||
            sponsorOffForVideo || sponsorSegments.isEmpty()
        ) {
            sponsorMuted = false
            return@LaunchedEffect
        }
        while (true) {
            if (player.isPlaying) {
                val posSec = player.currentPosition / 1000f
                sponsorSegments
                    .filter { it.uuid in sponsorHandled }
                    .filter {
                        posSec < it.startSeconds - 1f ||
                            (it.startSeconds < 1f &&
                                posSec < it.startSeconds + 1f &&
                                posSec < it.endSeconds - 3f)
                    }
                    .forEach { sponsorHandled -= it.uuid }
                val jump = sponsorChainEnd(posSec)
                if (jump != null) {
                    sponsorSegments
                        .filter {
                            it.isRange &&
                                it.startSeconds < jump.first &&
                                it.endSeconds > posSec
                        }
                        .forEach { seg ->
                            sponsorHandled += seg.uuid
                            if (TubeSponsorBlock.actionFor(
                                    seg, sponsorActions,
                                ) == "skip_once"
                            ) {
                                sponsorSkippedOnce.value += seg.uuid
                            }
                        }
                    sponsorMuted = false
                    seekVideo((jump.first * 1000).toLong())
                    sponsorSkipNotice(jump.second)
                } else {
                    sponsorMuted = sponsorSegments.any {
                        TubeSponsorBlock.mutes(it, sponsorActions) &&
                            posSec >= it.startSeconds &&
                            posSec < it.endSeconds
                    }
                    // Notify (Flow): entering the segment names it
                    // once; rewinding before it arms it again.
                    sponsorSegments.firstOrNull {
                        TubeSponsorBlock.notifies(
                            it, sponsorActions,
                        ) && it.uuid !in sponsorHandled &&
                            posSec >= it.startSeconds &&
                            posSec < it.endSeconds
                    }?.let { seg ->
                        sponsorHandled += seg.uuid
                        android.widget.Toast.makeText(
                            context,
                            TubeSponsorBlock.label(seg.category) +
                                " segment",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
            delay(250)
        }
    }

    // The clock under the picture: position and length, refreshed twice a second.
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var progressSavedAt by remember(videoId) { mutableLongStateOf(0L) }
    LaunchedEffect(player, isPlaying) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = player.duration.coerceAtLeast(0)
            // A live SABR session is told where playback stands,
            // so its next ask continues from the playhead.
            dev.sourovstore.moviehouse.data.TubeSabrStream.active
                ?.updatePlayhead(positionMs)
            // The kept progress feeds the Watch Later sweep; saving it
            // every tick would rewrite the store twice a second, so it
            // lands every five seconds of play and at the watched line.
            if (durationMs > 0 && positionMs > 0 &&
                (positionMs - progressSavedAt >= 5_000 ||
                    TubeWatchLaterCleanup.isWatched(positionMs, durationMs))
            ) {
                progressSavedAt = positionMs
                TubeHistoryStore.updateProgress(videoId, positionMs, durationMs)
                TubeWatchLaterCleanup.onProgress(videoId, positionMs, durationMs)
            }
            delay(500)
        }
    }

    // Fullscreen: landscape (unless the viewer turned that off in
    // Player appearance), system bars away; leaving restores both
    // (the Live player's pattern). Back steps out of fullscreen first.
    val activity = context as? Activity
    LaunchedEffect(fullscreen, TubeSettingsStore.fullscreenLandscape) {
        val a = activity ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(a.window, a.window.decorView)
        if (fullscreen) {
            a.requestedOrientation = if (TubeSettingsStore.fullscreenLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controlsVisible = true
        } else {
            a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.let {
                WindowInsetsControllerCompat(it.window, it.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    BackHandler(
        enabled = fullscreen || touchLocked || commentsSheetOpen || descriptionOpen,
    ) {
        if (commentsSheetOpen) {
            commentsSheetOpen = false
        } else if (descriptionOpen) {
            descriptionOpen = false
        } else if (touchLocked) {
            touchLocked = false
            lockReveal = false
        } else {
            fullscreen = false
        }
    }
    // Controls fade while playing, small player and fullscreen alike;
    // paused, or with the gear panel open, they stay.
    LaunchedEffect(
        controlsVisible, isPlaying, playerSettingsOpen,
        TubeSettingsStore.controlsAutoHide,
    ) {
        val hideMs = TubeSettingsStore.controlsAutoHideMs()
        if (controlsVisible && isPlaying && !playerSettingsOpen &&
            !touchLocked && hideMs != null
        ) {
            delay(hideMs)
            controlsVisible = false
        }
    }
    // Loop (Flow's settings switch): the player repeats this video;
    // autoplay-next stands down while it is on, as in Flow.
    LaunchedEffect(loopVideo, player) {
        player.repeatMode =
            if (loopVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
    // Locked: a tap reveals the unlock button and the read-only bar
    // for a few seconds, then they fade on their own (Flow's lock).
    LaunchedEffect(lockReveal, touchLocked) {
        if (touchLocked && lockReveal) {
            delay(3_000)
            lockReveal = false
        }
    }
    // The speed pick shapes this player and is kept for the next video.
    // The opening speed rule needs the answer's channel and category,
    // so it settles once playback lands — unless a pick already stands.
    LaunchedEffect(playback?.videoId) {
        val answer = playback ?: return@LaunchedEffect
        if (!speedPicked) {
            speed = TubeSettingsStore.openingSpeed(
                answer.channelId, answer.category,
            )
        }
    }
    LaunchedEffect(speed, playback) { player.setPlaybackSpeed(speed) }
    // The sleep countdown itself lives in TubeSleepTimer, shared
    // with music and the mini window; this page only attaches.

    // A new answer, or a new quality pick, (re)starts the player — from where
    // it had got to when only the quality changed.
    var sourceStarted by remember(videoId) { mutableStateOf(false) }
    // Skip Silence (Flow, off by default): ExoPlayer's own switch,
    // so picture and sound stay together while silent parts jump.
    LaunchedEffect(TubeSettingsStore.skipSilence) {
        player.skipSilenceEnabled = TubeSettingsStore.skipSilence
    }
    // Normalize volume (Flow, on by default): the playing copy's
    // loudness turns the player down, never up; off, or no level
    // named, is full volume. A muxed pick carries its own level;
    // an adaptive picture takes the sound copy's.
    LaunchedEffect(
        playback, chosenQuality, chosenAudioTrackKey,
        TubeSettingsStore.videoNormalizeVolume,
        TubeSettingsStore.stableVolume,
        TubeSettingsStore.preferredAudioLanguage,
        sponsorMuted,
    ) {
        val pb = playback
        player.volume = if (sponsorMuted) {
            0f
        } else if (pb == null ||
            !TubeSettingsStore.videoNormalizeVolume
        ) {
            1f
        } else {
            val stream = chosenQuality?.takeIf {
                it.isMuxed && chosenAudioTrackKey == null
            } ?: pb.bestAudioFor(
                TubeSettingsStore.stableVolume, chosenAudioTrackKey,
                TubeSettingsStore.preferredAudioLanguage,
            )
            pb.loudnessVolume(stream)
        }
    }
    LaunchedEffect(
        playback, chosenQuality, captionTrack, offlineCopy,
        chosenAudioTrackKey, sabrEscalated, sabrSeekAt,
        TubeSettingsStore.stableVolume,
        TubeSettingsStore.preferredAudioLanguage,
    ) {
        val pb = playback ?: return@LaunchedEffect
        // Auto with a finished saved copy plays the file itself, never
        // the network (night queue 1). A quality, caption or audio
        // track pick is the viewer asking for the network stream,
        // so it wins.
        val saved = if (offlineCopy && chosenQuality == null &&
            captionTrack == null && chosenAudioTrackKey == null
        ) {
            TubeDownloads.completedFor(context, videoId)
        } else null
        val source = (saved?.let {
            TubeDownloads.offlineSource(
                context, it, TubeDownloads.savedSubtitle(context, videoId),
            )
        }
            ?: tubeMediaSource(
                pb, chosenQuality, captionTrack, context,
                audioTrackKey = chosenAudioTrackKey,
                useSabr = sabrEscalated,
                sabrStartMs = sabrSeekAt
                    ?: player.currentPosition.takeIf { it > 0 }
                    ?: startPositionMs,
                onSabrError = { message ->
                    TubeDiagnostics.record(
                        "sabr fatal videoId=$videoId $message",
                    )
                    scope.launch { playError = true }
                },
            )) ?: run {
            playError = true
            return@LaunchedEffect
        }
        val resumeAt = sabrSeekAt
            ?: player.currentPosition.takeIf { it > 0 }
            ?: startPositionMs
        // A quality or caption change keeps the viewer's play/pause
        // choice; only the first start plays by itself.
        val playWhenReady = if (sourceStarted) player.playWhenReady else true
        playError = false
        cueText = ""
        player.setMediaSource(source)
        player.prepare()
        if (resumeAt > 0) player.seekTo(resumeAt)
        player.playWhenReady = playWhenReady
        sourceStarted = true
    }

    // Background play + PiP (night queue 1). This page is the frontmost
    // player while it shows, so the floating window's three buttons act
    // on it; and its player is registered for the media session, which
    // comes up only while Background play is on and the video plays.
    val aspectRef = rememberUpdatedState(videoAspect)
    DisposableEffect(player) {
        val controls = object : Pip.Frontmost.Controls {
            override val playing: Boolean get() = player.isPlaying
            override val aspect: Float get() = aspectRef.value
            override val started: Boolean get() = playbackRef.value != null
            override val wantsToPlay: Boolean
                get() = player.isPlaying || player.playWhenReady
            override fun playPause() {
                if (player.isPlaying || player.playWhenReady) player.pause()
                else player.play()
            }
            override fun nudge(ms: Long) {
                runCatching {
                    val d = player.duration
                    val to = (player.currentPosition + ms).coerceAtLeast(0L)
                    seekVideo(if (d > 0) to.coerceAtMost(d - 1_000) else to)
                }
            }
        }
        Pip.Frontmost.tube = controls
        onDispose {
            if (Pip.Frontmost.tube === controls) Pip.Frontmost.tube = null
            if (!handedToMini) TubeBackgroundPlay.unregister(context, player)
        }
    }
    LaunchedEffect(playback, isPlaying) {
        val pb = playback
        if (pb != null) {
            TubeBackgroundPlay.register(
                context, player,
                TubeBackgroundPlay.NowPlaying(
                    videoId = videoId,
                    title = pb.title.ifBlank { titleHint },
                    channelName = pb.channelName,
                    posterUrl = pb.thumbnailUrl,
                ),
            )
        }
        if (isPlaying) TubeBackgroundPlay.onPlaying(context)
        // Keep the floating window's middle button honest.
        if (Pip.active) Pip.update(videoAspect, isPlaying)
    }
    // With Background play off, leaving the app pauses the video (the
    // floating window is not leaving — it is still on screen).
    PauseWhenAway(
        player,
        keepPlaying = { TubeSettingsStore.backgroundPlay || Pip.active },
    )

    // The action row's one-tap buttons, in Flow's order and words:
    // Background, Share, Copy link, Copy at time. Share carries the
    // title over the watch link; the copies land on the clipboard with
    // Flow's own toast; Background turns the switch on, keeps this
    // player playing under its media session and puts the app behind
    // whatever the viewer opens next.
    val shareVideo = {
        val title = playback?.title?.ifBlank { titleHint } ?: titleHint
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                android.content.Intent.EXTRA_TEXT,
                "Check out this video: " + title +
                    "\nhttps://youtube.com/watch?v=" + videoId,
            )
            putExtra(android.content.Intent.EXTRA_SUBJECT, title)
        }
        context.startActivity(
            android.content.Intent.createChooser(send, "Share video"),
        )
    }
    val copyLink = {
        val cm = context.getSystemService(
            android.content.Context.CLIPBOARD_SERVICE,
        ) as android.content.ClipboardManager
        cm.setPrimaryClip(
            android.content.ClipData.newPlainText(
                "video_link", "https://www.youtube.com/watch?v=" + videoId,
            ),
        )
        android.widget.Toast.makeText(
            context, "Link copied", android.widget.Toast.LENGTH_SHORT,
        ).show()
    }
    val copyAtTime = {
        val cm = context.getSystemService(
            android.content.Context.CLIPBOARD_SERVICE,
        ) as android.content.ClipboardManager
        cm.setPrimaryClip(
            android.content.ClipData.newPlainText(
                "video_link_at_time",
                "https://www.youtube.com/watch?v=" + videoId +
                    "&t=" + (player.currentPosition.coerceAtLeast(0) / 1000) + "s",
            ),
        )
        android.widget.Toast.makeText(
            context, "Link with timestamp copied",
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }
    // Collapse to the mini player (Flow's chevron / swipe down): the
    // shell floats this same player over the tabs, so nothing reloads.
    // A video that never loaded has nothing to float — plain Back.
    fun minimize() {
        val pb = playback
        if (pb == null || playError) {
            onBack()
            return
        }
        handedToMini = true
        TubeVideoMiniSession.adopt(
            context,
            TubeVideoMiniSession.Session(
                player = player,
                videoId = videoId,
                title = pb.title.ifBlank { titleHint },
                channelName = pb.channelName,
                thumbnailUrl = pb.thumbnailUrl,
                aspect = videoAspect,
                playedSeconds = playedSeconds,
                // The mini walks the same order this page would: the
                // playlist queue when this video stands in it, else
                // the related rows (hidden ones already left out).
                upNext = TubePlaylistQueueMemory.queue
                    ?.takeIf { it.indexOf(videoId) >= 0 }
                    ?.videos
                    ?.dropWhile { it.videoId != videoId }
                    ?.drop(1)
                    ?: displayedRelated.filter { it.videoId != videoId },
                inPlaylistQueue = TubePlaylistQueueMemory.queue
                    ?.indexOf(videoId)?.let { it >= 0 } == true,
            ),
        )
        onBack()
    }

    val startBackground = {
        TubeSettingsStore.setBackgroundPlay(true)
        if (!player.isPlaying) player.play()
        TubeBackgroundPlay.onPlaying(context)
        activity?.moveTaskToBack(true)
        Unit
    }

    // In the floating window this page draws the picture and nothing
    // else — the whole page shrunk into two inches is the fault the
    // film's window already fixed (see ClipsScreen). The player is not
    // touched, only which surface it draws on.
    if (Pip.activeFor(activity)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { player.setVideoSurfaceView(it) }
                },
                update = { it.keepScreenOn = isPlaying },
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    // Player-control picks shared by the small player and fullscreen
    // (fullscreen polish, 2026-12-12): one copy, so the two sizes can
    // never drift into different quality/speed/caption/sleep behaviour.
    val nextVideo = displayedRelated.firstOrNull { it.videoId != videoId }
    // Live now plays the manifest, whose renditions the player picks
    // itself — no file quality to cycle.
    val qualityStreams = if (playback?.isLiveNow == true) {
        emptyList()
    } else {
        playback?.videoStreams.orEmpty()
    }.filter { it.qualityLabel != null && TubeDecoderCheck.offers(it) }
        .sortedWith(
            compareByDescending<TubeStream> { it.height }
                .thenBy { it.isHdr }
                .thenBy { it.codecRank }
                .thenByDescending { it.bitrate },
        )
        .distinctBy { Triple(it.qualityLabel, it.codecLabel, it.isHdr) }
    fun cycleQuality() {
        if (qualityStreams.isEmpty()) return
        val idx = qualityStreams.indexOfFirst {
            it.itag == chosenQuality?.itag
        }
        chosenQuality =
            if (idx + 1 >= qualityStreams.size) null
            else qualityStreams[idx + 1]
    }
    fun cycleSpeed() {
        val speeds = TubeSettingsStore.speedOptions()
        val next = speeds[(speeds.indexOf(speed) + 1) % speeds.size]
        speed = next
        speedPicked = true
        TubeSettingsStore.saveChosenSpeed(next, playback?.channelId)
    }
    fun cycleCaptions() {
        val tracks = playback?.captions.orEmpty()
        if (tracks.isEmpty()) return
        val idx = tracks.indexOf(captionTrack)
        captionTrack = if (idx + 1 >= tracks.size) null else tracks[idx + 1]
        captionTrack?.let {
            TubeSettingsStore.setPreferredSubtitleLanguage(it.languageCode)
        }
    }
    fun startSleep(minutes: Int, closeApp: Boolean) {
        TubeSleepTimer.start(minutes, closeApp)
    }
    fun startSleepEndOfMedia(closeApp: Boolean) {
        TubeSleepTimer.startEndOfMedia(closeApp)
    }
    fun cancelSleep() {
        TubeSleepTimer.cancel()
    }
    val sleepActive = sleepEndOfMedia || sleepTriggerMs > 0L
    val sleepLabel = when {
        sleepEndOfMedia -> "End of video"
        sleepMinutes > 0 -> "$sleepMinutes minutes"
        else -> "Off"
    }

    // Wide layout like Flow: an expanded-width window (>=840dp) that
    // is wider than tall with at least medium height (>=480dp) puts
    // a 360dp supporting pane beside the video and its info, 24dp
    // spacer between, the library pane directive's own measures. An
    // upright tablet stays one column with the related grid, and
    // fullscreen/PiP take the whole window, exactly as Flow's
    // PlayerLayoutMode rules it — the window's shape alone decides,
    // so the pane stands even with related videos switched off: it
    // then rests on the comments, or the description when the video
    // has no comments to show, as Flow's side column does. Sheets
    // opened on the page (comments, description, chapters, download)
    // take the pane over instead of covering the video.
    val tubeConfig = LocalConfiguration.current
    val wideLayout = !fullscreen &&
        tubeConfig.screenWidthDp >= 840 &&
        tubeConfig.screenHeightDp >= 480 &&
        tubeConfig.screenWidthDp > tubeConfig.screenHeightDp

    // One sheet at a time, Flow's active-sheet rule: opening any of
    // the page sheets closes the others, so the wide pane never has
    // two claimants.
    fun closeTubeSheets() {
        commentsSheetOpen = false
        descriptionOpen = false
        chaptersOpen = false
        transcriptOpen = false
        downloadOpen = false
        playerSettingsOpen = false
        sleepOpen = false
        queueOpen = false
        showLiveChatPanel = false
    }

    // In the wide pane there is no bottom sheet to swallow Back, so
    // chapters and download close on Back there (comments and the
    // description already do, above).
    BackHandler(
        enabled = wideLayout &&
            (chaptersOpen || downloadOpen || playerSettingsOpen ||
                sleepOpen || queueOpen || transcriptOpen ||
                showLiveChatPanel),
    ) {
        showLiveChatPanel = false
        chaptersOpen = false
        transcriptOpen = false
        downloadOpen = false
        playerSettingsOpen = false
        sleepOpen = false
        queueOpen = false
    }

    // The related section of the page, one copy for the
    // single-column list and the wide supporting pane.
    // The related placeholder (Flow): only with the skeleton
    // gradient on, only while the related list is still empty
    // and unfailed, held a moment after loading ends since the
    // list can land just behind the video.
    val relatedSkeletonWanted = TubeSettingsStore.skeletonGradient &&
        related.isEmpty() && !failed
    var relatedSkeletonVisible by remember(videoId) {
        mutableStateOf(true)
    }
    LaunchedEffect(videoId, loading, relatedSkeletonWanted) {
        if (!relatedSkeletonWanted) {
            relatedSkeletonVisible = false
        } else if (loading) {
            relatedSkeletonVisible = true
        } else if (relatedSkeletonVisible) {
            delay(3_000)
            relatedSkeletonVisible = false
        }
    }
    val showsRelatedSkeleton =
        relatedSkeletonWanted && relatedSkeletonVisible

    fun androidx.compose.foundation.lazy.LazyListScope.tubeSideItems(
        pb: TubePlayback?,
        sideWidthDp: Float,
    ) {
                        if (showsRelatedSkeleton &&
                            TubeSettingsStore.showRelatedVideos
                        ) {
                            item(key = "related_skeleton") {
                                TubeRelatedSkeleton(
                                    compact = TubeSettingsStore
                                        .relatedCardStyle ==
                                        TubeSettingsStore
                                            .RELATED_CARD_COMPACT,
                                )
                            }
                            item { Spacer(Modifier.height(8.dp)) }
                            return
                        }
                        if (TubeSettingsStore.showRelatedVideos) {
                        // Playlists, Mixes and the Shorts shelf stand
                        // among the related videos at the place YouTube
                        // sent them (Flow's related collections), when
                        // their switch is on. The Shorts shelf also
                        // follows the Shorts master switch and the
                        // viewer's hides; autoplay never reads either.
                        val shownCollections =
                            if (TubeSettingsStore.showRelatedCollections) {
                                relatedCollections.mapNotNull { collection ->
                                    when (collection) {
                                        is TubeRelatedCollection.PlaylistCard ->
                                            collection
                                        is TubeRelatedCollection.ShortsShelf -> {
                                            if (!TubeSettingsStore.shortsContent) {
                                                null
                                            } else {
                                                val kept = TubeHiddenRows
                                                    .filterVideos(
                                                        collection.shorts,
                                                        TubeHiddenStore
                                                            .hiddenVideoIds.toSet(),
                                                        TubeHiddenStore
                                                            .hiddenChannels.keys,
                                                    )
                                                collection.copy(shorts = kept)
                                                    .takeIf { kept.isNotEmpty() }
                                            }
                                        }
                                    }
                                }
                            } else {
                                emptyList()
                            }
                        // A collection's place counts the raw related
                        // list; among the rows actually shown it stands
                        // behind the shown videos YouTube listed before
                        // it, so a hidden row does not move it.
                        val placedCollections = shownCollections.map { collection ->
                            val before = related.take(collection.position)
                                .map { it.videoId }.toSet()
                            collection.at(
                                displayedRelated.count { it.videoId in before },
                            )
                        }
                        // Flow's related grid: a medium window always
                        // grids, a phone only when Full Width asks for
                        // more than one column; the Compact style grids
                        // as one thumbnail-left column, and a row the
                        // grid cannot fill gives its trailing cards a
                        // thumbnail-left row each, thumbnail one grid
                        // column wide. Collections keep their place
                        // between the video segments.
                        val relatedCompact = TubeSettingsStore
                            .relatedCardStyle ==
                            TubeSettingsStore.RELATED_CARD_COMPACT
                        val relatedPlan = tubeFeedGridPlan(
                            widthDp = sideWidthDp,
                            listMode = false,
                            spansOwnRow = emptyList(),
                            includeLastRun = true,
                        )
                        val relatedGrid = tubeRelatedUsesGrid(
                            isMediumWindow = !relatedPlan.isCompact,
                            compactStyle = relatedCompact,
                            columns = relatedPlan.columns,
                        )
                        val relatedColumns =
                            if (relatedCompact) 1 else relatedPlan.columns
                        var segmentStart = 0
                        val segmentEnds = (placedCollections
                            .map {
                                it.position.coerceIn(
                                    0, displayedRelated.size,
                                )
                            }
                            .distinct().sorted() +
                            displayedRelated.size).distinct()
                        for (segmentEnd in segmentEnds) {
                            val segment = displayedRelated.subList(
                                segmentStart, segmentEnd,
                            )
                            if (relatedGrid) {
                                for (row in tubeRelatedGridRows(
                                    segment.size, relatedColumns,
                                )) {
                                    item(
                                        key = "related-row-" + row.joinToString(
                                            "-",
                                        ) { segment[it].videoId },
                                    ) {
                                        if (row.size == 1) {
                                            val video = segment[row.single()]
                                            Box(
                                                Modifier.padding(
                                                    horizontal = 12.dp,
                                                ),
                                            ) {
                                                TubeSearchListRow(
                                                    video = video,
                                                    thumbnailWidthDp =
                                                        relatedPlan
                                                            .listThumbnailWidthDp,
                                                ) { openRelated(video) }
                                            }
                                        } else {
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(
                                                        horizontal = 12.dp,
                                                        vertical = 6.dp,
                                                    ),
                                                horizontalArrangement =
                                                    Arrangement.spacedBy(
                                                        12.dp,
                                                    ),
                                            ) {
                                                for (offset in row) {
                                                    val video = segment[offset]
                                                    Box(Modifier.weight(1f)) {
                                                        TubeSearchGridCard(
                                                            video,
                                                        ) {
                                                            openRelated(video)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                for (video in segment) {
                                    item(key = video.videoId) {
                                        if (relatedCompact) {
                                            TubeRelatedRow(
                                                video,
                                                onHideNotice = {
                                                    hiddenNotice = it
                                                },
                                            ) { openRelated(video) }
                                        } else {
                                            // Flow's Full Width related
                                            // card: the stacked card,
                                            // inset 12dp like Home.
                                            Box(
                                                Modifier.padding(
                                                    horizontal = 12.dp,
                                                ),
                                            ) {
                                                TubeVideoRow(
                                                    video = video,
                                                    onHideNotice = {
                                                        hiddenNotice = it
                                                    },
                                                ) { openRelated(video) }
                                            }
                                        }
                                    }
                                }
                            }
                            for (collection in placedCollections.filter {
                                it.position.coerceIn(
                                    0, displayedRelated.size,
                                ) == segmentEnd
                            }) {
                                item(key = collection.key) {
                                    when (collection) {
                                        is TubeRelatedCollection.PlaylistCard ->
                                            TubeRelatedPlaylistCard(
                                                playlist =
                                                    collection.playlist,
                                                // The card takes the
                                                // shape of the video
                                                // cards around it:
                                                // stacked under Full
                                                // Width, a row under
                                                // Compact or the grid.
                                                stacked = !relatedGrid &&
                                                    !relatedCompact,
                                            ) {
                                                onOpenPlaylist(
                                                    collection.playlist
                                                        .playlistId,
                                                    collection.playlist
                                                        .title,
                                                )
                                            }
                                        is TubeRelatedCollection.ShortsShelf ->
                                            TubeShortsShelf(
                                                videos = collection.shorts,
                                                onHideNotice = {
                                                    hiddenNotice = it
                                                },
                                                title = collection.title,
                                            ) { openRelated(it) }
                                    }
                                }
                            }
                            segmentStart = segmentEnd
                        }
                        if ((pb != null || failed) && related.isNotEmpty() &&
                            displayedRelated.isEmpty()
                        ) {
                            item {
                                Text(
                                    text = "Everything here is hidden on this phone.",
                                    color = MhTextSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(
                                        horizontal = 16.dp, vertical = 8.dp,
                                    ),
                                )
                            }
                        }
                        if (relatedToken != null) {
                            item {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (relatedPaging) {
                                        CircularProgressIndicator(
                                            color = MhTubeAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    } else {
                                        Button(
                                            onClick = { scope.launch { loadMoreRelated() } },
                                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                                        ) {
                                            Text("Load more", color = MhTextPrimary, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }
                        if (pb != null && related.isEmpty()) {
                            item {
                                Text(
                                    text = "No related videos for this one.",
                                    color = MhTextSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
    }

    // The page sheets, one host each: on the small screen they rise
    // over the page (bottom sheet, or the fullscreen drawer); in the
    // wide layout the same content stands inside the supporting
    // pane, Flow's side column, and the video stays visible.
    @Composable
    fun tubeCommentsHost(inPane: Boolean) {
        TubeCommentsSheet(
            comments = comments,
            countText = commentCountText,
            loading = commentsLoading,
            failed = commentsFailed,
            sort = commentSort,
            sortOptions = commentSortOptions,
            oldestCapped = oldestCapped,
            hasMore = when (commentSort) {
                TubeCommentSort.TIMED -> timedCursors.any { it != null }
                TubeCommentSort.OLDEST -> false
                else -> commentsToken != null
            },
            positionMs = positionMs,
            durationMs = durationMs,
            onSort = { selectCommentSort(it) },
            onLoadMore = {
                if (commentSort == TubeCommentSort.TIMED) loadMoreTimedComments()
                else scope.launch { loadCommentsPage() }
            },
            onRetry = {
                if (commentSort == TubeCommentSort.TOP) {
                    scope.launch { loadCommentsPage() }
                } else {
                    val retrySort = commentSort
                    commentSort = TubeCommentSort.TOP
                    selectCommentSort(retrySort)
                }
            },
            onSeekMs = { seekVideo(it) },
            repliesByComment = repliesByComment,
            onToggleReplies = { toggleReplies(it) },
            onLoadMoreReplies = { comment ->
                scope.launch { loadReplies(comment, more = true) }
            },
            onRetryReplies = { comment ->
                scope.launch {
                    val state = repliesByComment[comment.commentId]
                    loadReplies(comment, more = state?.loaded == true)
                }
            },
            onOpenChannel = onOpenChannel,
            onDismiss = { commentsSheetOpen = false },
            inFullscreenPanel = fullscreen && !inPane,
            inPane = inPane,
        )
    }

    @Composable
    fun tubeDescriptionHost(inPane: Boolean) {
        TubeDescriptionSheet(
            // Original titles (Flow): the description sheet title
            // matches the watch title above it.
            title = rememberTubeDisplayTitle(
                videoId,
                playback?.title?.ifBlank { titleHint } ?: titleHint,
            ),
            viewsText = nextViewsText?.takeIf { it.isNotBlank() }
                ?: playback?.let { formatViews(it.viewCount) },
            publishedText = nextPublishedText,
            likeCountText = likeCountText,
            factoids = descFactoids,
            descChannel = descChannel,
            descMusic = descMusic,
            descDisclosure = descDisclosure,
            descAttributed = descAttributed,
            chapterCount = chapters.size,
            onChaptersClick = if (chapters.isEmpty()) null else {
                {
                    closeTubeSheets()
                    chaptersOpen = true
                }
            },
            noteText = TubeNoteStore.noteFor(TubeNoteKind.VIDEO, videoId)?.text,
            onEditNote = {
                descriptionOpen = false
                noteOpen = true
            },
            tags = (listOfNotNull(playback?.category) +
                playback?.tags.orEmpty()).distinct(),
            onHashtagClick = { tag ->
                descriptionOpen = false
                onOpenSearch("#$tag")
            },
            onOpenSongVideo = { id, title ->
                descriptionOpen = false
                onOpenVideo(id, title)
            },
            onOpenVideoAt = { id, title, startMs ->
                descriptionOpen = false
                onOpenVideoAt(id, title, startMs)
            },
            onOpenSongChannel = { id, name ->
                descriptionOpen = false
                onOpenChannel(id, name)
            },
            onOpenSongPlaylist = { id, title ->
                descriptionOpen = false
                onOpenPlaylist(id, title)
            },
            onOpenDescChannel = { id, name ->
                descriptionOpen = false
                onOpenChannel(id, name)
            },
            description = playback?.description.orEmpty(),
            artworkUrl = playback?.thumbnailUrl,
            ownVideoId = videoId,
            inFullscreenPanel = fullscreen && !inPane,
            inPane = inPane,
            onSeekMs = { seekVideo(it) },
            onDismiss = { descriptionOpen = false },
            // Flow shows the row only when a caption track exists.
            onTranscriptClick = if (playback?.captions.isNullOrEmpty()) {
                null
            } else {
                {
                    closeTubeSheets()
                    transcriptOpen = true
                }
            },
        )
    }

    @Composable
    fun tubeTranscriptHost(inPane: Boolean) {
        val tracks = playback?.captions.orEmpty()
        // Flow's opening track: a pick in the sheet for this video,
        // then the subtitle showing, then the transcript language
        // picked last (a hand-made track in it before an
        // auto-generated one), then the spoken language, which is
        // the one the auto-generated track is in.
        fun inLanguage(language: String) =
            tracks.firstOrNull {
                !it.isAutoGenerated &&
                    it.languageCode.substringBefore('-')
                        .equals(language, ignoreCase = true)
            } ?: tracks.firstOrNull {
                it.languageCode.substringBefore('-')
                    .equals(language, ignoreCase = true)
            }
        val track = tracks.firstOrNull { it.url == transcriptTrackUrl }
            ?: captionTrack?.takeIf { pick -> tracks.any { it.url == pick.url } }
            ?: TubeSettingsStore.transcriptLanguage
                .takeIf { it.isNotBlank() }
                ?.let { inLanguage(it) }
            ?: tracks.firstOrNull { it.isAutoGenerated }
            ?: tracks.firstOrNull()
        LaunchedEffect(track?.url) {
            val url = track?.url ?: return@LaunchedEffect
            val kept = transcriptCache[url]
            if (kept != null) {
                transcriptCues = kept
                transcriptLoading = false
            } else if (track != null) {
                transcriptLoading = true
                transcriptCues = emptyList()
                val lines = TubeClient.transcript(track)
                transcriptCache = transcriptCache + (url to lines)
                transcriptCues = lines
                transcriptLoading = false
            }
        }
        TubeTranscriptSheet(
            cues = transcriptCues,
            loading = transcriptLoading,
            tracks = tracks,
            selectedTrack = track,
            onTrackSelected = {
                transcriptTrackUrl = it.url
                // Flow remembers the base language of the pick, so
                // the next video's transcript opens in it.
                TubeSettingsStore.setTranscriptLanguage(it.languageCode)
            },
            chapters = chapters,
            positionMs = positionMs,
            artworkUrl = playback?.thumbnailUrl,
            title = playback?.title?.ifBlank { titleHint } ?: titleHint,
            inFullscreenPanel = fullscreen && !inPane,
            inPane = inPane,
            onSeekMs = { seekVideo(it) },
            onDismiss = { transcriptOpen = false },
        )
    }

    @Composable
    fun tubeChaptersHost(inPane: Boolean) {
        TubeChaptersSheet(
            chapters = chapters,
            positionMs = positionMs,
            inPane = inPane,
            onPick = { chapter ->
                seekVideo(chapter.startSeconds * 1000)
                chaptersOpen = false
            },
            onDismiss = { chaptersOpen = false },
        )
    }

    @Composable
    fun tubeDownloadHost(inPane: Boolean) {
        val pb = playback
        if (pb != null) {
            TubeDownloadSheet(
                playback = pb,
                playingCodecMime = player.videoFormat?.sampleMimeType,
                inPane = inPane,
                chapters = chapters,
                onDismiss = { downloadOpen = false },
            )
        }
    }


    @Composable
    fun tubeQueueHost(inPane: Boolean) {
        val queue = playlistQueue
        if (queue != null) {
            TubeQueueSheet(
                queue = queue,
                currentVideoId = videoId,
                inPane = inPane,
                shuffled = TubePlaylistQueueMemory.shuffled,
                repeatAll = TubePlaylistQueueMemory.repeatAll,
                loopVideo = loopVideo,
                onShuffleToggle = { enabled ->
                    TubePlaylistQueueMemory.setShuffle(videoId, enabled)
                },
                onCycleRepeat = {
                    // Flow's cycle: off, the whole queue, this video.
                    when {
                        loopVideo -> loopVideo = false
                        TubePlaylistQueueMemory.repeatAll -> {
                            TubePlaylistQueueMemory.updateRepeatAll(false)
                            loopVideo = true
                        }
                        else ->
                            TubePlaylistQueueMemory.updateRepeatAll(true)
                    }
                },
                onOpen = { video ->
                    queueOpen = false
                    if (video.videoId != videoId) {
                        onOpenVideo(video.videoId, video.title)
                    }
                },
                onRemove = { video ->
                    TubePlaylistQueueMemory.remove(video.videoId)
                },
                onMove = { from, to ->
                    TubePlaylistQueueMemory.move(from, to)
                },
                onRestore = { video, index ->
                    TubePlaylistQueueMemory.restore(video, index)
                },
                onDismiss = { queueOpen = false },
            )
        }
    }

    @Composable
    fun tubeSleepHost(inPane: Boolean) {
        TubeSleepTimerSheet(
            active = sleepActive,
            endOfMedia = sleepEndOfMedia,
            triggerMs = sleepTriggerMs,
            closeAppActive = sleepCloseAppActive,
            inPane = inPane,
            onStart = { minutes, closeApp -> startSleep(minutes, closeApp) },
            onEndOfMedia = { closeApp -> startSleepEndOfMedia(closeApp) },
            onCancelTimer = { cancelSleep() },
            onDismiss = { sleepOpen = false },
        )
    }

    // The player settings, one host: Flow's drawer in fullscreen,
    // the bottom sheet on the small screen, and inside the wide
    // supporting pane (Flow's side column takes settings over too,
    // every page it owns), so the video stays visible.
    @Composable
    fun tubePlayerSettingsHost(
        modifier: Modifier,
        exitFullscreenForEqualizer: Boolean,
    ) {
        TubeFullscreenSettingsPanel(
            qualityLabels = listOf("Auto") +
                qualityStreams.map { it.qualityOptionLabel },
            qualityHeights = listOf(0) +
                qualityStreams.map { it.height },
            qualityCodecLabels = listOf("") +
                qualityStreams.map {
                    it.codecLabel +
                        if (it.isHdr) " HDR" else ""
                },
            qualityIndex = if (chosenQuality == null) {
                0
            } else {
                qualityStreams.indexOfFirst {
                    it.itag == chosenQuality?.itag
                } + 1
            },
            onQualityPick = { idx ->
                chosenQuality =
                    if (idx == 0) null else qualityStreams[idx - 1]
            },
            speed = speed,
            onSpeedPick = { picked ->
                speed = picked
                speedPicked = true
                TubeSettingsStore.saveChosenSpeed(
                    picked, playback?.channelId,
                )
            },
            loopVideo = loopVideo,
            onLoop = {
                loopVideo = it
                if (it) TubePlaylistQueueMemory.updateRepeatAll(false)
            },
            autoplayNext = TubeSettingsStore.autoplayNext,
            onAutoplay = {
                TubeSettingsStore.setAutoplayNext(it)
            },
            sponsorSegmentCount =
                if (TubeSettingsStore.sponsorBlockEnabled) {
                    sponsorSegments.count { it.isRange }
                } else {
                    0
                },
            sponsorOffForVideo = sponsorOffForVideo,
            onSponsorToggle = { on ->
                sponsorOffForVideo = !on
                if (on) {
                    val posSec =
                        player.currentPosition / 1000f
                    sponsorSegments
                        .filter {
                            it.isRange &&
                                posSec >= it.startSeconds &&
                                posSec < it.endSeconds
                        }
                        .forEach {
                            sponsorHandled += it.uuid
                        }
                } else {
                    sponsorMuted = false
                }
            },
            captionLabels = listOf("Off") +
                playback?.captions.orEmpty().map { it.pickerLabel },
            captionIndex = playback?.captions.orEmpty()
                .indexOf(captionTrack) + 1,
            onCaptionPick = { idx ->
                captionTrack = if (idx == 0) {
                    null
                } else {
                    playback?.captions?.getOrNull(idx - 1)
                }
                captionTrack?.let {
                    TubeSettingsStore
                        .setPreferredSubtitleLanguage(it.languageCode)
                }
            },
            audioTrackLabels = tubeAudioTrackLabels(
                playback, TubeSettingsStore.stableVolume,
            ),
            audioTrackLanguages = playback
                ?.audioTracks(TubeSettingsStore.stableVolume)
                .orEmpty().map { it.language ?: "" },
            audioTrackIndex = tubeAudioTrackIndex(
                playback, TubeSettingsStore.stableVolume,
                chosenAudioTrackKey,
            ),
            onAudioTrackPick = { idx ->
                chosenAudioTrackKey = playback
                    ?.audioTracks(
                        TubeSettingsStore.stableVolume,
                    )?.getOrNull(idx)?.key
            },
            sleepLabel = sleepLabel,
            onSleep = {
                playerSettingsOpen = false
                sleepOpen = true
            },
            onCast = {
                playOnPositionMs = player.currentPosition
                playOnOpen = true
            },
            onPip = { Pip.enter(context, videoAspect) },
            onEqualizer = {
                playerSettingsOpen = false
                if (exitFullscreenForEqualizer) fullscreen = false
                onOpenEqualizer()
            },
            skipSilence = TubeSettingsStore.skipSilence,
            onSkipSilence = {
                TubeSettingsStore.setSkipSilence(it)
            },
            normalizeVolume =
                TubeSettingsStore.videoNormalizeVolume,
            onNormalizeVolume = {
                TubeSettingsStore.setVideoNormalizeVolume(it)
            },
            stableVolume = TubeSettingsStore.stableVolume,
            stableAvailable =
                playback?.hasStableVariant == true,
            onStableVolume = {
                TubeSettingsStore.setStableVolume(it)
            },
            ambient = TubeSettingsStore.ambientMode,
            onAmbient = {
                TubeSettingsStore.setAmbientMode(it)
            },
            ambientGlow = TubeSettingsStore.ambientGlow,
            onAmbientGlow = {
                TubeSettingsStore.setAmbientGlow(it)
            },
            notePositionMs = positionMs.takeIf {
                playback?.isLiveNow != true
            },
            onAddNote = {
                playerSettingsOpen = false
                noteOpen = true
            },
            onStats = {
                statsOpen = true
                playerSettingsOpen = false
            },
            onClose = { playerSettingsOpen = false },
            modifier = modifier,
        )
    }

    Row(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight(),
    ) {
        // The picture, pinned above the scrolling content like the MovieHouse
        // watch page's small player — it never scrolls away with the list.
        Box(
            if (fullscreen) {
                Modifier.fillMaxSize().background(Color.Black)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
            },
        ) {
            // Ambient (Flow): the letterbox bars glow with the video's
            // own poster, blurred — only the bars show it, the picture
            // itself stands over the middle.
            // Ambient glow (Flow): on the small page the video's own
            // colours glow around the player — the poster blurred
            // and spilling past the picture's edges. Fullscreen and
            // the wide pane keep it off, as Flow does.
            if (!fullscreen && TubeSettingsStore.ambientGlow &&
                !playback?.thumbnailUrl.isNullOrBlank()
            ) {
                AsyncImage(
                    model = playback?.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(scaleX = 1.15f, scaleY = 1.35f)
                        .blur(64.dp)
                        .alpha(0.5f),
                )
            }
            if (fullscreen && TubeSettingsStore.ambientMode &&
                !playback?.thumbnailUrl.isNullOrBlank()
            ) {
                AsyncImage(
                    model = playback?.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(48.dp)
                        .alpha(0.55f),
                )
            }
            BoxWithConstraints(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                // Resize (Flow's fullscreen button): Fit keeps the whole
                // picture, Fill stretches it to the screen, Zoom crops
                // it to cover. The small player always fills its 16:9 box.
                val aspect = videoAspect.coerceAtLeast(0.1f)
                val surfaceModifier = if (!fullscreen) {
                    Modifier.fillMaxSize()
                } else when (resizeMode) {
                    1 -> Modifier.fillMaxSize()
                    2 -> {
                        val zw = maxOf(maxWidth, maxHeight * aspect)
                        Modifier.width(zw).height(zw / aspect)
                    }
                    else -> {
                        val fw = minOf(maxWidth, maxHeight * aspect)
                        Modifier.width(fw).height(fw / aspect)
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).also { player.setVideoSurfaceView(it) }
                    },
                    update = { it.keepScreenOn = isPlaying },
                    modifier = surfaceModifier
                        // The floating window grows out of the picture, not
                        // out of the page (see Pip.sourceRect).
                        .onGloballyPositioned { coords ->
                            val r = coords.boundsInWindow()
                            Pip.sourceRect = android.graphics.Rect(
                                r.left.toInt(), r.top.toInt(),
                                r.right.toInt(), r.bottom.toInt(),
                            )
                        },
                )
            }
            // A tap on the picture shows or hides the controls, small
            // player and fullscreen alike (Flow gap 4). The control
            // rows are drawn after this layer, so their taps win.
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(videoId, touchLocked) {
                        detectTapGestures(
                            onTap = {
                                if (touchLocked) {
                                    lockReveal = !lockReveal
                                } else {
                                    controlsVisible = !controlsVisible
                                    if (!controlsVisible) {
                                        playerSettingsOpen = false
                                    }
                                }
                            },
                            onLongPress = {
                                val hold =
                                    TubeSettingsStore.longPressPlaybackSpeed
                                if (hold > 0f && !touchLocked) {
                                    speedBoosting = true
                                    player.setPlaybackSpeed(hold)
                                }
                            },
                            onPress = {
                                try {
                                    awaitRelease()
                                } finally {
                                    if (speedBoosting) {
                                        speedBoosting = false
                                        player.setPlaybackSpeed(speed)
                                    }
                                }
                            },
                        )
                    }
                    .then(
                        if (fullscreen) {
                            Modifier
                        } else {
                            // A swipe down on the picture collapses it
                            // into the mini player, as in Flow.
                            Modifier.pointerInput(videoId) {
                                var dragged = 0f
                                detectVerticalDragGestures(
                                    onDragStart = { dragged = 0f },
                                    onVerticalDrag = { change, amount ->
                                        dragged += amount
                                        if (dragged > 24f) change.consume()
                                    },
                                    onDragEnd = {
                                        if (dragged > 120f) minimize()
                                    },
                                )
                            }
                        },
                    ),
            )
            if (speedBoosting) {
                Text(
                    text = TubeSettingsStore.speedLabel(
                        TubeSettingsStore.longPressPlaybackSpeed,
                    ).replace("\u00d7", "x"),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 16.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            if (captionTrack != null && cueText.isNotBlank()) {
                // Flow's Subtitle Style, applied: size, colours,
                // opacities, edge, bold and the position for this
                // shape of screen. The standing size/weight/band
                // picks still stand underneath it.
                val subPosition = when {
                    !fullscreen -> TubeSettingsStore.subtitleBottomPadding
                    tubeConfig.screenHeightDp > tubeConfig.screenWidthDp ->
                        TubeSettingsStore.subtitleVerticalPadding
                    else -> TubeSettingsStore.subtitleFullscreenPadding
                }
                Text(
                    text = cueText,
                    color = Color(TubeSettingsStore.subtitleTextColor),
                    fontSize = (TubeSettingsStore.subtitleFontSize *
                        (if (fullscreen) 18f / 14f else 1f) *
                        TubeSettingsStore.captionFontScale()).sp,
                    fontWeight = if (TubeSettingsStore.subtitleBold) {
                        FontWeight.Bold
                    } else when (TubeSettingsStore.captionWeight) {
                        TubeSettingsStore.CAPTION_WEIGHT_NORMAL ->
                            FontWeight.Normal
                        TubeSettingsStore.CAPTION_WEIGHT_BOLD ->
                            FontWeight.Bold
                        else -> FontWeight.Medium
                    },
                    style = TextStyle(
                        shadow = if (
                            TubeSettingsStore.subtitleEdge ==
                            TubeSettingsStore.SUBTITLE_EDGE_NONE
                        ) {
                            null
                        } else {
                            androidx.compose.ui.graphics.Shadow(
                                color = Color(
                                    TubeSettingsStore.subtitleEdgeColor,
                                ),
                                offset = androidx.compose.ui.geometry.Offset(
                                    if (TubeSettingsStore.subtitleEdge ==
                                        "Drop shadow"
                                    ) {
                                        2f
                                    } else {
                                        0f
                                    },
                                    if (TubeSettingsStore.subtitleEdge ==
                                        "Drop shadow"
                                    ) {
                                        2f
                                    } else {
                                        0f
                                    },
                                ),
                                blurRadius = if (
                                    TubeSettingsStore.subtitleEdge ==
                                    "Drop shadow"
                                ) {
                                    2f
                                } else {
                                    6f
                                },
                            )
                        },
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            horizontal = 24.dp,
                            vertical = (subPosition +
                                if (controlsVisible) 76f else 0f).dp,
                        )
                        .background(
                            Color(TubeSettingsStore.subtitleWindowColor)
                                .copy(
                                    alpha = TubeSettingsStore
                                        .subtitleWindowAlpha,
                                ),
                        )
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (TubeSettingsStore.captionBackground) {
                                Color(
                                    TubeSettingsStore
                                        .subtitleBackgroundColor,
                                ).copy(
                                    alpha = TubeSettingsStore
                                        .subtitleBackgroundAlpha,
                                )
                            } else {
                                Color.Transparent
                            },
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            if (failed || playError) {
                // Flow: the failed player stands on the video's own
                // poster, dimmed, with the short wall message in
                // the middle -- never a bare black box.
                val failedPoster = playback?.thumbnailUrl
                    ?.takeIf { it.isNotBlank() }
                    ?: ("https://i.ytimg.com/vi/" + videoId +
                        "/hqdefault.jpg")
                AsyncImage(
                    model = failedPoster,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.55f),
                )
                Box(
                    Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                )
                if (failed && !playError) {
                    Text(
                        text = when (failBlock) {
                            "NETWORK_WALL" ->
                                "YouTube is blocking this network"
                            "BOT_WALL" ->
                                "YouTube wants to confirm you're not a bot"
                            else -> "This video could not be played"
                        },
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 32.dp)
                            .padding(top = 72.dp),
                    )
                }
            }
            if (buffering && !playError) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(36.dp),
                )
            }
            if (playError) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                ) {
                    Text(
                        text = "This video could not be played",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            refusedIdentities = emptySet()
                            attemptedIdentities = emptySet()
                            sabrEscalated = false
                            scope.launch { loadWatch() }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                    ) {
                        Text("Retry", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (!isPlaying && !loading && !controlsVisible) {
                // Paused with the controls hidden: the big play mark in
                // the middle. With the controls showing (small or
                // fullscreen), the centre play/pause button below is
                // that mark.
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { player.play() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            if (fullscreen && playError) {
                // The error card stands in the middle; the chevron is
                // still the visible way out of fullscreen.
                Box(Modifier.align(Alignment.TopStart)) {
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        description = "Exit fullscreen",
                        glyphSize = 32.dp,
                        onClick = { fullscreen = false },
                    )
                }
            }
            if (fullscreen && controlsVisible && !playError && !touchLocked) { Box(Modifier.fillMaxSize().alpha(controlsAlpha)) {
                // The fullscreen controls, in the same arrangement as
                // the small player's (Flow's shape, polish order
                // 2026-12-12): chevron-down + title / cast / captions /
                // sleep / gear across the top, previous / play / next
                // in the middle, time + speed + quality + exit above
                // the thin seek line at the foot. Edge scrims stand
                // behind the top and bottom rows so the bare glyphs
                // read over a bright picture; the old black band and
                // dark-circle back button are gone.
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(80.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.55f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(96.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.55f),
                                ),
                            ),
                        ),
                )
                // Flow's fullscreen top row: chevron, title with the
                // channel under it, PiP beside the title, then resize,
                // cast, sleep moon, lock and gear on the right. Captions
                // and autoplay buttons are Flow settings that stand off
                // by default, so they do not stand here; both live in
                // the gear panel.
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 40.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        description = "Exit fullscreen",
                        glyphSize = 32.dp,
                        onClick = { fullscreen = false },
                    )
                    Column(
                        Modifier.weight(1f).clickable {
                            closeTubeSheets()
                            descriptionOpen = true
                        },
                    ) {
                        Text(
                            text = rememberTubeDisplayTitle(
                                videoId,
                                playback?.title?.ifBlank { titleHint } ?: titleHint,
                            ),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val channel = nextChannelName
                            ?: playback?.channelName
                        if (!channel.isNullOrBlank()) {
                            Text(
                                text = channel,
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (TubeSettingsStore.overlayPipButton) {
                        TubeOverlayIconButton(
                            icon = Icons.Rounded.PictureInPicture,
                            description = "Picture in picture",
                            onClick = { Pip.enter(context, videoAspect) },
                        )
                    }
                    if (TubeSettingsStore.sponsorContribute) {
                        TubeOverlayIconButton(
                            icon = Icons.Rounded.Upload,
                            description = "Submit Segment",
                            onClick = { sponsorSubmitOpen = true },
                        )
                    }
                    if (TubeSettingsStore.overlayCaptionsButton) {
                        TubeOverlayIconButton(
                            icon = if (captionTrack != null) {
                                Icons.Rounded.ClosedCaption
                            } else {
                                Icons.Outlined.ClosedCaption
                            },
                            description = "Subtitles: " +
                                (captionTrack?.pickerLabel ?: "Off"),
                            tint = if (captionTrack != null) {
                                MhTubeAccent
                            } else {
                                Color.White
                            },
                            onClick = { cycleCaptions() },
                        )
                    }
                    TubeOverlayIconButton(
                        icon = when (resizeMode) {
                            1 -> Icons.Rounded.Fullscreen
                            2 -> Icons.Rounded.ZoomIn
                            else -> Icons.Rounded.AspectRatio
                        },
                        description = "Resize: " + when (resizeMode) {
                            1 -> "Fill"
                            2 -> "Zoom"
                            else -> "Fit"
                        },
                        onClick = { resizeMode = (resizeMode + 1) % 3 },
                    )
                    if (playback != null) {
                        TubeOverlayIconButton(
                            icon = Icons.Rounded.Cast,
                            description = "Play on another device",
                            onClick = {
                                playOnPositionMs = player.currentPosition
                                playOnOpen = true
                            },
                        )
                    }
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.Bedtime,
                        description = if (sleepActive) {
                            "Sleep timer active"
                        } else {
                            "Sleep Timer"
                        },
                        tint = if (sleepActive) MhTubeAccent else Color.White,
                        onClick = {
                            closeTubeSheets()
                            sleepOpen = true
                        },
                    )
                    if (TubeSettingsStore.overlayLockButton) {
                        TubeOverlayIconButton(
                            icon = Icons.Rounded.Lock,
                            description = "Lock controls",
                            onClick = {
                                touchLocked = true
                                lockReveal = true
                                playerSettingsOpen = false
                            },
                        )
                    }
                    if (liveChatSeed != null) {
                        // Flow's fullscreen top bar: the live chat
                        // button stands only in fullscreen when a
                        // chat exists, before the gear; a tap opens
                        // the chat drawer, another tap closes it.
                        TubeOverlayIconButton(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            description = if (liveChatIsReplay) {
                                "Chat replay"
                            } else {
                                "Live chat"
                            },
                            tint = if (showLiveChatPanel) {
                                MhTubeAccent
                            } else {
                                Color.White
                            },
                            onClick = {
                                if (showLiveChatPanel) {
                                    showLiveChatPanel = false
                                } else {
                                    closeTubeSheets()
                                    showLiveChatPanel = true
                                }
                            },
                        )
                    }
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.Settings,
                        description = "Player settings",
                        tint = if (playerSettingsOpen) MhTubeAccent else Color.White,
                        onClick = {
                        if (!playerSettingsOpen) closeTubeSheets()
                        playerSettingsOpen = !playerSettingsOpen
                    },
                    )
                }
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.SkipPrevious,
                        description = if (queuePrevious != null) {
                            "Previous video"
                        } else {
                            "Restart"
                        },
                        glyphSize = 36.dp,
                        onClick = {
                            val previous = queuePrevious
                            if (previous != null) {
                                onOpenVideo(previous.videoId, previous.title)
                            } else {
                                seekVideo(0)
                            }
                        },
                    )
                    Spacer(Modifier.width(48.dp))
                    Box(
                        Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable {
                                if (player.isPlaying) player.pause() else player.play()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) {
                                Icons.Rounded.Pause
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                    Spacer(Modifier.width(48.dp))
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.SkipNext,
                        description = "Next video",
                        glyphSize = 36.dp,
                        tint = if (queueNext != null || queueHasMorePages ||
                            nextVideo != null
                        ) {
                            Color.White
                        } else {
                            Color.White.copy(alpha = 0.35f)
                        },
                        onClick = { goNext(auto = false) },
                    )
                }
                if (playerSettingsOpen) {
                    // Flow's fullscreen settings: a drawer from the right
                    // edge (about 42% of the width, 240-420 dp), not a
                    // small floating panel.
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val drawerWidth = minOf(
                            maxOf(maxWidth * 0.42f, 240.dp), 420.dp,
                        )
                        tubePlayerSettingsHost(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(drawerWidth)
                                .fillMaxHeight(),
                            exitFullscreenForEqualizer = true,
                        )
                    }
                }
                if (statsOpen) {
                    TubeStatsCard(
                        videoId = videoId,
                        qualityLabel = chosenQuality?.qualityDisplayLabel ?: "Auto",
                        speedLabel = TubeSettingsStore.speedLabel(speed),
                        positionMs = positionMs,
                        durationMs = durationMs,
                        bufferedMs = player.bufferedPosition,
                        videoFormat = player.videoFormat?.let { f ->
                            listOfNotNull(
                                if (f.width > 0) "${f.width}x${f.height}" else null,
                                f.codecs,
                                if (f.bitrate > 0) "${f.bitrate / 1000} kbps" else null,
                            ).joinToString(" · ")
                        },
                        audioFormat = player.audioFormat?.let { f ->
                            listOfNotNull(
                                f.codecs,
                                if (f.bitrate > 0) "${f.bitrate / 1000} kbps" else null,
                                if (f.sampleRate > 0) "${f.sampleRate} Hz" else null,
                            ).joinToString(" · ")
                        },
                        onClose = { statsOpen = false },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 56.dp, top = 64.dp),
                    )
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                ) {
                    Row(
                        // Flow's fullscreen foot stands clear of the
                        // rounded corners: pills 56 dp in, seek line
                        // 48 dp in and 30 dp up from the bottom edge.
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Flow's fullscreen pill row opens with the
                        // comments button (overlay setting, on by
                        // default) when this video has comments and
                        // is not live; it turns accent while the
                        // panel stands open beside the video.
                        if (TubeSettingsStore.overlayCommentsButton &&
                            playback?.isLiveNow != true &&
                            (commentsToken != null || comments.isNotEmpty() ||
                                commentCountText != null)
                        ) {
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .clickable {
                                        commentsSheetOpen = !commentsSheetOpen
                                        if (commentsSheetOpen) {
                                            descriptionOpen = false
                                            playerSettingsOpen = false
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = "Comments",
                                    tint = if (commentsSheetOpen) {
                                        MhTubeAccent
                                    } else {
                                        Color.White
                                    },
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        TubeTimePill(
                            positionMs = positionMs,
                            durationMs = durationMs,
                            isLive = playback?.isLiveNow == true,
                            showRemaining = showRemainingTime,
                            onClick = {
                                if (playback?.isLiveNow != true) {
                                    showRemainingTime = !showRemainingTime
                                }
                            },
                        )
                        val currentChapter = chapters.lastOrNull {
                            positionMs >= it.startSeconds * 1000
                        }
                        if (currentChapter != null) {
                            Spacer(Modifier.width(8.dp))
                            TubeChapterPill(
                                title = currentChapter.title,
                                maxWidth = if (fullscreen) 200.dp else 96.dp,
                            ) {
                                closeTubeSheets()
                                chaptersOpen = true
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable { cycleQuality() }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = chosenQuality?.qualityDisplayLabel ?: "Auto",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        TubeOverlayIconButton(
                            icon = Icons.Rounded.CloseFullscreen,
                            description = "Exit fullscreen",
                            onClick = { fullscreen = false },
                        )
                    }
                    var fsSeeking by remember { mutableStateOf(false) }
                    var fsSeekTo by remember { mutableLongStateOf(0L) }
                    TubeThinSeekSlider(
                        // Clamped: a live window's position can stand
                        // past the length the player reports, and the
                        // slider must not be handed a value outside
                        // its own range.
                        value = (if (fsSeeking) fsSeekTo.toFloat() else positionMs.toFloat())
                            .coerceIn(0f, durationMs.toFloat().coerceAtLeast(1f)),
                        onValueChange = { fsSeeking = true; fsSeekTo = it.toLong() },
                        onValueChangeFinished = {
                            seekWithSponsor(fsSeekTo)
                            fsSeeking = false
                        },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                        sponsorSegments = sponsorSegments.filter {
                            TubeSponsorBlock.visible(
                                it, sponsorActions,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 48.dp)
                            .padding(bottom = 30.dp)
                            .height(24.dp),
                    )
                }
            } }
            if (fullscreen && touchLocked && !playError) {
                // Flow's locked controls: everything stands down; a tap
                // reveals only the unlock button (top right), the time
                // pill and a read-only seek line that cannot be scrubbed.
                if (lockReveal) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 18.dp, end = 56.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f))
                            .clickable {
                                touchLocked = false
                                lockReveal = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = "Unlock controls",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 48.dp)
                            .padding(bottom = 30.dp),
                    ) {
                        TubeTimePill(
                            positionMs = positionMs,
                            durationMs = durationMs,
                            isLive = playback?.isLiveNow == true,
                            showRemaining = showRemainingTime,
                            onClick = {},
                        )
                        Spacer(Modifier.height(8.dp))
                        TubeThinSeekSlider(
                            value = positionMs.toFloat().coerceIn(
                                0f, durationMs.toFloat().coerceAtLeast(1f),
                            ),
                            onValueChange = {},
                            onValueChangeFinished = {},
                            valueRange = 0f..durationMs.toFloat()
                                .coerceAtLeast(1f),
                            sponsorSegments = sponsorSegments.filter {
                                TubeSponsorBlock.visible(
                                    it, sponsorActions,
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(24.dp),
                        )
                    }
                }
            }
            if (sponsorSubmitOpen) {
                TubeSponsorSubmitDialog(
                    videoId = videoId,
                    currentPositionMs = player.currentPosition,
                    onDismiss = { sponsorSubmitOpen = false },
                    onSubmitted = {
                        // The new segment stands on the seek line
                        // at once, as Flow reloads it.
                        if (TubeSettingsStore.sponsorBlockEnabled) {
                            scope.launch {
                                sponsorSegments =
                                    TubeSponsorBlock.segments(videoId)
                            }
                        }
                    },
                )
            }
            if (!fullscreen && controlsVisible && !playError) { Box(Modifier.fillMaxSize().alpha(controlsAlpha)) {
                // The small player's controls, in Flow's arrangement
                // (gap 4): chevron-down / cast / sleep / gear across
                // the top, previous / play / next in the middle, and
                // seek + time + quality + fullscreen along the foot.
                // Like/Dislike/Save/Download and Comments already sit
                // under the picture, as in Flow's pair.
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 0.dp, vertical = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        description = "Mini player",
                        // The chevron glyph sits small inside its own
                        // box (pair 03c: tiny beside Flow's), so it
                        // is drawn larger than the other top glyphs.
                        // Like Flow's, it collapses the page into the
                        // mini player instead of closing the video.
                        glyphSize = 32.dp,
                        onClick = { minimize() },
                    )
                    if (TubeSettingsStore.sponsorContribute) {
                        TubeOverlayIconButton(
                            icon = Icons.Rounded.Upload,
                            description = "Submit Segment",
                            onClick = { sponsorSubmitOpen = true },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (playback != null) {
                        TubeOverlayIconButton(
                            icon = Icons.Rounded.Cast,
                            description = "Play on another device",
                            onClick = {
                                playOnPositionMs = player.currentPosition
                                playOnOpen = true
                            },
                        )
                    }
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.Bedtime,
                        description = if (sleepActive) {
                            "Sleep timer active"
                        } else {
                            "Sleep Timer"
                        },
                        tint = if (sleepActive) MhTubeAccent else Color.White,
                        onClick = {
                            closeTubeSheets()
                            sleepOpen = true
                        },
                    )
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.Settings,
                        description = "Player settings",
                        tint = if (playerSettingsOpen) MhTubeAccent else Color.White,
                        onClick = {
                        if (!playerSettingsOpen) closeTubeSheets()
                        playerSettingsOpen = !playerSettingsOpen
                    },
                    )
                }
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.SkipPrevious,
                        description = if (queuePrevious != null) {
                            "Previous video"
                        } else {
                            "Restart"
                        },
                        onClick = {
                            val previous = queuePrevious
                            if (previous != null) {
                                onOpenVideo(previous.videoId, previous.title)
                            } else {
                                seekVideo(0)
                            }
                        },
                    )
                    Spacer(Modifier.width(51.dp))
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable {
                                if (player.isPlaying) player.pause() else player.play()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) {
                                Icons.Rounded.Pause
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    Spacer(Modifier.width(51.dp))
                    TubeOverlayIconButton(
                        icon = Icons.Rounded.SkipNext,
                        description = "Next video",
                        tint = if (queueNext != null || queueHasMorePages ||
                            nextVideo != null
                        ) {
                            Color.White
                        } else {
                            Color.White.copy(alpha = 0.35f)
                        },
                        onClick = { goNext(auto = false) },
                    )
                }
                if (playerSettingsOpen && !wideLayout) {
                    // Flow opens the same full player settings from the
                    // small player's gear as from fullscreen — a bottom
                    // sheet over the page (expanded to 75% of the
                    // window), not a short pick list on the picture.
                    // In the wide layout the pane hosts it instead.
                    TubePlayerSettingsSheet(
                        onDismiss = { playerSettingsOpen = false },
                    ) {
                        tubePlayerSettingsHost(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.75f),
                            exitFullscreenForEqualizer = false,
                        )
                    }
                }
                if (statsOpen) {
                    TubeStatsCard(
                        videoId = videoId,
                        qualityLabel = chosenQuality?.qualityDisplayLabel ?: "Auto",
                        speedLabel = TubeSettingsStore.speedLabel(speed),
                        positionMs = positionMs,
                        durationMs = durationMs,
                        bufferedMs = player.bufferedPosition,
                        videoFormat = player.videoFormat?.let { f ->
                            listOfNotNull(
                                if (f.width > 0) "${f.width}x${f.height}" else null,
                                f.codecs,
                                if (f.bitrate > 0) "${f.bitrate / 1000} kbps" else null,
                            ).joinToString(" \u00b7 ")
                        },
                        audioFormat = player.audioFormat?.let { f ->
                            listOfNotNull(
                                f.codecs,
                                if (f.bitrate > 0) "${f.bitrate / 1000} kbps" else null,
                                if (f.sampleRate > 0) "${f.sampleRate} Hz" else null,
                            ).joinToString(" \u00b7 ")
                        },
                        onClose = { statsOpen = false },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 8.dp, top = 48.dp),
                    )
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TubeTimePill(
                            positionMs = positionMs,
                            durationMs = durationMs,
                            isLive = playback?.isLiveNow == true,
                            showRemaining = showRemainingTime,
                            onClick = {
                                if (playback?.isLiveNow != true) {
                                    showRemainingTime = !showRemainingTime
                                }
                            },
                        )
                        val currentChapter = chapters.lastOrNull {
                            positionMs >= it.startSeconds * 1000
                        }
                        if (currentChapter != null) {
                            Spacer(Modifier.width(8.dp))
                            TubeChapterPill(
                                title = currentChapter.title,
                                maxWidth = if (fullscreen) 200.dp else 96.dp,
                            ) {
                                closeTubeSheets()
                                chaptersOpen = true
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable { cycleQuality() }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = chosenQuality?.qualityDisplayLabel ?: "Auto",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        TubeOverlayIconButton(
                            icon = Icons.Rounded.Fullscreen,
                            description = "Fullscreen",
                            onClick = { fullscreen = true },
                        )
                    }
                    var smallSeeking by remember { mutableStateOf(false) }
                    var smallSeekTo by remember { mutableLongStateOf(0L) }
                    TubeThinSeekSlider(
                        value = (if (smallSeeking) {
                            smallSeekTo.toFloat()
                        } else {
                            positionMs.toFloat()
                        }).coerceIn(0f, durationMs.toFloat().coerceAtLeast(1f)),
                        onValueChange = {
                            smallSeeking = true
                            smallSeekTo = it.toLong()
                        },
                        onValueChangeFinished = {
                            seekWithSponsor(smallSeekTo)
                            smallSeeking = false
                        },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                        sponsorSegments = sponsorSegments.filter {
                            TubeSponsorBlock.visible(
                                it, sponsorActions,
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(24.dp),
                    )
                }
            } }
            if (!playError && !touchLocked &&
                TubeSettingsStore.sponsorBlockEnabled &&
                !sponsorOffForVideo
            ) {
                val manual = TubeSponsorBlock.manualSegment(
                    sponsorSegments, positionMs / 1000f,
                    sponsorActions, sponsorSkippedOnce.value,
                    sponsorManualDone.value,
                )
                // The pill slides in from the end edge and fades,
                // and slides back out the same way (Flow's skip
                // button: fast spatial slide, default effects
                // fade; the springs stand in for the motion scheme
                // our stable Material3 does not carry yet). The
                // segment it last stood for is kept while it
                // leaves, so the label does not blank mid-slide.
                // A plain Box carries the place: the pill stands
                // inside both a Box and a Column here, and the two
                // AnimatedVisibility scopes would otherwise clash.
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 16.dp,
                            bottom = if (fullscreen) {
                                84.dp
                            } else {
                                64.dp
                            },
                        ),
                ) {
                    TubeSponsorSkipPill(
                        manual = manual,
                        controlsVisible = controlsVisible,
                        onSkip = { seg ->
                            sponsorManualDone.value += seg.uuid
                            sponsorHandled += seg.uuid
                            seekVideo(
                                ((if (seg.isRange) {
                                    seg.endSeconds
                                } else {
                                    seg.startSeconds
                                }) * 1000).toLong(),
                            )
                        },
                    )
                }
            }
            if (!controlsVisible && !playError) {
                // Controls off: only the thin progress line stands at
                // the picture's foot, as in Flow's controls-off shot.
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.35f)),
                ) {
                    val fraction = if (durationMs > 0) {
                        (positionMs.toFloat() / durationMs.toFloat())
                            .coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(3.dp)
                            .background(MhTubeAccent),
                    )
                }
            }
        }

        if (!fullscreen) {

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                else -> {
                    val pb = playback
                    // Read here, in composition: the related grid
                    // inside the list cannot read it there.
                    val watchWidthDp = LocalConfiguration.current
                        .screenWidthDp.toFloat()
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (failed) {
                            // Pair 03c: the error heads the page, it
                            // does not replace it — title and the
                            // actions that need no play answer stand
                            // here, comments/queue/Up next below.
                            item {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                                    TubeWatchError(
                                        videoId = videoId,
                                        block = failBlock,
                                        onRetry = {
                                            refusedIdentities =
                                                emptySet()
                                            attemptedIdentities =
                                                emptySet()
                                            sabrEscalated = false
                                            scope.launch { loadWatch() }
                                        },
                                        onResetSession = {
                                            TubeClient.clearVisitorData()
                                            TubeDiagnostics.record(
                                                "session reset videoId=$videoId",
                                            )
                                            refusedIdentities =
                                                emptySet()
                                            attemptedIdentities =
                                                emptySet()
                                            sabrEscalated = false
                                            scope.launch { loadWatch() }
                                        },
                                    )
                                    if (titleHint.isNotBlank()) {
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            text = titleHint,
                                            color = MhTextPrimary,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!nextViewsText.isNullOrBlank() ||
                                        !nextPublishedText.isNullOrBlank()
                                    ) {
                                        Spacer(Modifier.height(4.dp))
                                        TubeViewsLine(nextViewsText, nextPublishedText) {
                                            closeTubeSheets()
                                            descriptionOpen = true
                                        }
                                    }
                                    val fChannelId = nextChannelId
                                    val fChannelName = nextChannelName
                                    if (!fChannelId.isNullOrBlank() && !fChannelName.isNullOrBlank()) {
                                        Spacer(Modifier.height(12.dp))
                                        TubeChannelRow(fChannelId, fChannelName, nextChannelAvatar, nextSubscriberText) {
                                            onOpenChannel(fChannelId, fChannelName)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    TubeWatchFailedActions(
                                        videoId = videoId,
                                        videoTitle = titleHint,
                                        channelName = nextChannelName ?: "",
                                        likeCountText = likeCountText,
                                        dislikeCount = dislikeCount,
                                        onSave = { saveOpen = true },
                                        onDownload = { scope.launch { loadWatch() } },
                                        onBackground = startBackground,
                                        onShare = shareVideo,
                                        onCopyLink = copyLink,
                                        onCopyAtTime = copyAtTime,
                                        onNote = { noteOpen = true },
                                        onPlayOn = {
                                            playOnPositionMs = positionMs
                                            playOnOpen = true
                                        },
                                    )
                                }
                            }
                        }

                        if (pb != null) {
                            item {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                                    Text(
                                        text = rememberTubeDisplayTitle(
                                            videoId,
                                            pb.title.ifBlank { titleHint },
                                        ),
                                        color = MhTextPrimary,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TubeViewsLine(
                                        listOfNotNull(
                                            formatViews(pb.viewCount) ?: nextViewsText,
                                            if (pb.isLiveNow) "LIVE" else null,
                                        ).joinToString(" • ").ifBlank { null },
                                        if (pb.isLiveNow) null else nextPublishedText,
                                    ) {
                                        closeTubeSheets()
                                        descriptionOpen = true
                                    }
                                    if (offlineCopy && chosenQuality == null &&
                                        captionTrack == null
                                    ) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Playing downloaded copy",
                                            color = MhTubeAccent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    // The channel itself: a tap opens the
                                    // channel screen (queue step 5, fourth
                                    // screen), where Subscribe lives as a
                                    // local follow. No channel id, no row —
                                    // the name is already in the line above.
                                    val channelId = pb.channelId
                                    if (!channelId.isNullOrBlank() && pb.channelName.isNotBlank()) {
                                        Spacer(Modifier.height(12.dp))
                                        TubeChannelRow(channelId, pb.channelName, nextChannelAvatar, nextSubscriberText) {
                                            onOpenChannel(channelId, pb.channelName)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                    ) {
                                        // Like / Dislike: the viewer's own
                                        // local mark (TubeReactionStore),
                                        // beside the count YouTube prints.
                                        // No dislike count is shown —
                                        // YouTube does not publish one to
                                        // a visitor.
                                        TubeLikeDislikePill(
                                            videoId = videoId,
                                            likeCountText = likeCountText,
                                            dislikeCount = dislikeCount,
                                        ) {
                                            TubeReactionStore.toggle(
                                                videoId, TubeReaction.LIKE,
                                                TubeVideo(
                                                    videoId = videoId,
                                                    title = pb.title.ifBlank { titleHint },
                                                    channelName = pb.channelName,
                                                    channelId = pb.channelId,
                                                    thumbnailUrl = pb.thumbnailUrl,
                                                    durationText = null,
                                                    viewCountText = null,
                                                    publishedText = null,
                                                ),
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        val isSaved = TubePlaylistStore.contains(
                                            TubePlaylistStore.WATCH_LATER_ID, videoId,
                                        ) || TubePlaylistStore.videoPlaylists.any {
                                            TubePlaylistStore.contains(it.playlistId, videoId)
                                        }
                                        Button(
                                            onClick = { saveOpen = true },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isSaved) {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                },
                                                contentColor = if (isSaved) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            ),
                                            contentPadding = PaddingValues(
                                                horizontal = 14.dp, vertical = 8.dp,
                                            ),
                                        ) {
                                            Icon(
                                                imageVector = if (isSaved) {
                                                    Icons.Filled.Bookmark
                                                } else {
                                                    Icons.Outlined.BookmarkBorder
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (isSaved) "Saved" else "Save",
                                                fontSize = 14.sp,
                                            )
                                        }
                                        // Download (night queue 1): save
                                        // this video for offline. The label
                                        // is the engine's own state, so a
                                        // saved or saving video says so
                                        // instead of offering a second copy.
                                        val dlRevision = Downloads.revision
                                        val dlState = remember(dlRevision, videoId) {
                                            TubeDownloads.forVideo(context, videoId)
                                                .firstOrNull {
                                                    !dev.sourovstore.moviehouse.data
                                                        .TubeDownloadRules
                                                        .isCompanion(it.request.id)
                                                }
                                        }
                                        if (pb.videoStreams.isNotEmpty() || dlState != null) {
                                            Spacer(Modifier.width(8.dp))
                                            val isDownloaded = dlState?.state ==
                                                Download.STATE_COMPLETED
                                            Button(
                                                onClick = {
                                                    closeTubeSheets()
                                                    downloadOpen = true
                                                },
                                                enabled = pb.videoStreams.isNotEmpty(),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (isDownloaded) {
                                                        MaterialTheme.colorScheme.secondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                                    },
                                                    contentColor = if (isDownloaded) {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                ),
                                                contentPadding = PaddingValues(
                                                    horizontal = 14.dp, vertical = 8.dp,
                                                ),
                                            ) {
                                                Icon(
                                                    imageVector = if (isDownloaded) {
                                                        Icons.Outlined.CheckCircle
                                                    } else {
                                                        Icons.Outlined.Download
                                                    },
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = if (isDownloaded) {
                                                        "Downloaded"
                                                    } else {
                                                        "Download"
                                                    },
                                                    fontSize = 14.sp,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        val hasNote = TubeNoteStore.noteFor(
                                            TubeNoteKind.VIDEO, videoId,
                                        ) != null
                                        Button(
                                            onClick = { noteOpen = true },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (hasNote) {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                },
                                                contentColor = if (hasNote) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            ),
                                            contentPadding = PaddingValues(
                                                horizontal = 14.dp, vertical = 8.dp,
                                            ),
                                        ) {
                                            Icon(
                                                imageVector = if (hasNote) {
                                                    Icons.Filled.StickyNote2
                                                } else {
                                                    Icons.Outlined.StickyNote2
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (hasNote) "Note" else "Add note",
                                                fontSize = 14.sp,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        TubeActionButton(
                                            Icons.Outlined.Headphones,
                                            "Background", startBackground,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        TubeActionButton(
                                            Icons.Outlined.Share,
                                            "Share", shareVideo,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        TubeActionButton(
                                            Icons.Outlined.Link,
                                            "Copy link", copyLink,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        TubeActionButton(
                                            Icons.Outlined.Timer,
                                            "Copy at time", copyAtTime,
                                        )
                                    }
                                }
                            }
                        }
                        // Flow's order on the small screen: the
                        // chat preview card stands above the
                        // comments, and tapping it raises the chat
                        // as a bottom sheet. In the wide layout the
                        // same preview stands in the pane instead,
                        // never in the main column as well.
                        if (liveChatSeed != null && !wideLayout) {
                            item(key = "live_chat_preview") {
                                TubeLiveChatPreview(
                                    isReplay = liveChatIsReplay,
                                    onClick = {
                                        closeTubeSheets()
                                        showLiveChatPanel = true
                                    },
                                )
                            }
                        }
                        if (commentsToken != null || comments.isNotEmpty() ||
                            commentsFailed || commentCountText != null
                        ) {
                            item {
                                TubeCommentsSection(
                                    comments = comments,
                                    countText = commentCountText,
                                    loading = commentsLoading,
                                    failed = commentsFailed,
                                    onExpand = {
                                        closeTubeSheets()
                                        commentsSheetOpen = true
                                    },
                                    onRetry = { scope.launch { loadCommentsPage() } },
                                )
                            }
                        }
                        if (!wideLayout) {
                            tubeSideItems(pb, watchWidthDp)
                        }
                    }
                }
            }
        }

        hiddenNotice?.let { notice ->
            TubeHiddenNoticeBar(notice) { hiddenNotice = null }
        }

        // The queue dock (Flow): while a playlist queue plays, what
        // plays next stands at the foot of the page and opens the
        // queue sheet. In the wide layout the same card stands atop
        // the supporting pane instead, never both.
        val dockQueue = playlistQueue
        if (!wideLayout && dockQueue != null && queueIndex >= 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                TubeQueueNextCard(
                    next = queueNext,
                    nextPosition = queueNextPosition,
                    queueName = dockQueue.name,
                    queueSize = dockQueue.videos.size,
                    inPane = false,
                    onClick = {
                        closeTubeSheets()
                        queueOpen = true
                    },
                    modifier = Modifier.widthIn(max = 600.dp),
                )
            }
        }

        } // if (!fullscreen)

        // The comments and the description (Flow): bottom sheet on
        // the small screen, right drawer in fullscreen, and inside
        // the supporting pane in the wide layout (below), so here
        // they stand only when the pane does not.
        if (!wideLayout && commentsSheetOpen) {
            tubeCommentsHost(inPane = false)
        }
        if (!wideLayout && descriptionOpen) {
            tubeDescriptionHost(inPane = false)
        }
        if (!wideLayout && transcriptOpen) {
            tubeTranscriptHost(inPane = false)
        }
        // The live chat (Flow): the preview card raises the sheet
        // over the page foot on the small screen, the video staying
        // visible above; in fullscreen the top-bar chat button
        // raises the right-edge drawer instead, never both.
        val sheetChatSeed = liveChatSeed
        if (fullscreen && showLiveChatPanel && sheetChatSeed != null) {
            TubeFullscreenDrawer(
                onDismiss = { showLiveChatPanel = false },
            ) {
                TubeLiveChatSection(
                    seed = sheetChatSeed,
                    isReplay = liveChatIsReplay,
                    positionMs = positionMs,
                    onOpenChannel = onOpenChannel,
                    inPane = true,
                    onClose = { showLiveChatPanel = false },
                )
            }
        }
        if (!fullscreen && !wideLayout && showLiveChatPanel &&
            sheetChatSeed != null
        ) {
            ModalBottomSheet(
                onDismissRequest = { showLiveChatPanel = false },
                sheetState = rememberModalBottomSheetState(
                    skipPartiallyExpanded = true,
                ),
                containerColor = MhBg,
                shape = RoundedCornerShape(0.dp),
            ) {
                TubeLiveChatSection(
                    seed = sheetChatSeed,
                    isReplay = liveChatIsReplay,
                    positionMs = positionMs,
                    onOpenChannel = onOpenChannel,
                    inSheet = true,
                    onClose = { showLiveChatPanel = false },
                )
            }
        }

        // The Shorts-player suggestion (Flow's dialog): SmartDisplay
        // mark, Play Mode Suggestion, Shorts Player / Close.
        if (shortsPromptOpen &&
            !TubeSettingsStore.effectiveDisableShortsPlayer &&
            TubeSettingsStore.showShortsPlayerPrompt
        ) {
            AlertDialog(
                onDismissRequest = { shortsPromptOpen = false },
                containerColor = MhCard,
                icon = {
                    Icon(
                        Icons.Outlined.SmartDisplay,
                        contentDescription = null,
                        tint = MhTextPrimary,
                    )
                },
                title = {
                    Text(
                        text = "Play Mode Suggestion",
                        color = MhTextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text = "This video is less than 2 minutes long. " +
                            "Would you like to switch to a specialized player?",
                        color = MhTextSecondary,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            shortsPromptOpen = false
                            val pb = playback
                            onPlayAsShort(
                                TubeVideo(
                                    videoId = videoId,
                                    title = pb?.title?.ifBlank { titleHint }
                                        ?: titleHint,
                                    channelName = pb?.channelName.orEmpty(),
                                    channelId = pb?.channelId,
                                    thumbnailUrl = pb?.thumbnailUrl,
                                    durationText = null,
                                    viewCountText = null,
                                    publishedText = null,
                                    isShort = true,
                                ),
                            )
                        },
                    ) {
                        Text(text = "Shorts Player", color = MhRed)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { shortsPromptOpen = false }) {
                        Text(text = "Close", color = MhTextPrimary)
                    }
                },
            )
        }

        // The Save sheet, over the page: the video as the play call knows
        // it — or, on the error page, as the row that opened it named it.
        val pbForSave = playback
        if (saveOpen) {
            TubeSaveSheet(
                video = TubeVideo(
                    videoId = videoId,
                    title = pbForSave?.title?.ifBlank { titleHint } ?: titleHint,
                    channelName = pbForSave?.channelName.orEmpty(),
                    channelId = pbForSave?.channelId,
                    thumbnailUrl = pbForSave?.thumbnailUrl,
                    durationText = null,
                    viewCountText = null,
                    publishedText = null,
                ),
                onDismiss = { saveOpen = false },
            )
        }

        // The Note editor, over the page: the video as the play call knows
        // it, with the position the player has reached; on the error
        // page the row's title stands in. Saving blank text deletes
        // the note — the store's rule, stated in the editor itself.
        val pbForNote = playback
        if (noteOpen) {
            TubeNoteEditorDialog(
                title = pbForNote?.title?.ifBlank { titleHint } ?: titleHint,
                initialText = TubeNoteStore.noteFor(TubeNoteKind.VIDEO, videoId)?.text.orEmpty(),
                currentPositionMs = positionMs,
                onSave = { text ->
                    TubeNoteStore.save(
                        TubeNoteKind.VIDEO,
                        videoId,
                        text,
                        TubeNoteSubject(
                            title = pbForNote?.title?.ifBlank { titleHint }
                                ?: titleHint,
                            channelName = pbForNote?.channelName.orEmpty(),
                            channelId = pbForNote?.channelId.orEmpty(),
                            thumbnailUrl = pbForNote?.thumbnailUrl.orEmpty(),
                            durationSeconds = pbForNote?.lengthSeconds ?: 0,
                        ),
                    )
                    noteOpen = false
                },
                onDismiss = { noteOpen = false },
            )
        }

        // The Play on sheet, over the page: the video at the position
        // captured when the button was tapped; on the error page the
        // row's title stands in.
        val pbForPlayOn = playback
        if (playOnOpen) {
            TubePlayOnSheet(
                videoId = videoId,
                title = pbForPlayOn?.title?.ifBlank { titleHint } ?: titleHint,
                positionMs = playOnPositionMs,
                onDismiss = { playOnOpen = false },
            )
        }

        // Chapters and Download, over the page on the small screen;
        // in the wide layout they stand in the pane instead.
        if (!wideLayout && chaptersOpen && chapters.isNotEmpty()) {
            tubeChaptersHost(inPane = false)
        }
        if (!wideLayout && downloadOpen) {
            tubeDownloadHost(inPane = false)
        }
        if (!wideLayout && sleepOpen) {
            tubeSleepHost(inPane = false)
        }
        if (!wideLayout && queueOpen) {
            tubeQueueHost(inPane = false)
        }
    }
    if (wideLayout) {
        Spacer(Modifier.width(24.dp))
        Box(
            Modifier
                .width(360.dp)
                .fillMaxHeight(),
        ) {
            when {
                // An opened sheet takes the pane over, Flow's side
                // column order; Back or its close button returns
                // the pane to what rests there.
                commentsSheetOpen -> tubeCommentsHost(inPane = true)
                playerSettingsOpen -> tubePlayerSettingsHost(
                    modifier = Modifier.fillMaxSize(),
                    exitFullscreenForEqualizer = false,
                )
                descriptionOpen -> tubeDescriptionHost(inPane = true)
                transcriptOpen -> tubeTranscriptHost(inPane = true)
                chaptersOpen && chapters.isNotEmpty() ->
                    tubeChaptersHost(inPane = true)
                downloadOpen && playback != null ->
                    tubeDownloadHost(inPane = true)
                sleepOpen -> tubeSleepHost(inPane = true)
                queueOpen && playlistQueue != null ->
                    tubeQueueHost(inPane = true)
                // The chat panel takes the resting pane over
                // (Flow), above the related-off resting rule.
                liveChatSeed != null && showLiveChatPanel -> {
                    val chatSeed = liveChatSeed
                    if (chatSeed != null) {
                        TubeLiveChatSection(
                            seed = chatSeed,
                            isReplay = liveChatIsReplay,
                            positionMs = positionMs,
                            onOpenChannel = onOpenChannel,
                            inPane = true,
                            onClose = { showLiveChatPanel = false },
                        )
                    }
                }
                // Related videos off and no queue: the pane keeps
                // its place and rests on the comments, or the
                // description when there are none to show (Flow).
                !TubeSettingsStore.showRelatedVideos &&
                    playlistQueue == null -> {
                    if (commentsToken != null || comments.isNotEmpty() ||
                        commentsFailed || commentCountText != null
                    ) {
                        tubeCommentsHost(inPane = true)
                    } else {
                        tubeDescriptionHost(inPane = true)
                    }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding =
                        androidx.compose.foundation.layout.PaddingValues(
                            bottom = 80.dp,
                        ),
                ) {
                    val paneQueue = playlistQueue
                    if (paneQueue != null && queueIndex >= 0) {
                        item {
                            Box(
                                Modifier.padding(
                                    horizontal = 12.dp, vertical = 8.dp,
                                ),
                            ) {
                                TubeQueueNextCard(
                                    next = queueNext,
                                    nextPosition = queueNextPosition,
                                    queueName = paneQueue.name,
                                    queueSize = paneQueue.videos.size,
                                    inPane = true,
                                    onClick = {
                                        closeTubeSheets()
                                        queueOpen = true
                                    },
                                )
                            }
                        }
                    }
                    if (liveChatSeed != null) {
                        item(key = "live_chat_preview") {
                            TubeLiveChatPreview(
                                isReplay = liveChatIsReplay,
                                onClick = {
                                    closeTubeSheets()
                                    showLiveChatPanel = true
                                },
                            )
                        }
                    }
                    tubeSideItems(playback, 360f)
                }
            }
        }
    }
    }
}

/**
 * The SponsorBlock skip pill on its own, so its AnimatedVisibility
 * stands outside the player's Box and Column scopes (the two
 * together refuse the call). It slides in from the end edge and
 * fades, and slides back out the same way (Flow's skip button:
 * fast spatial slide, default effects fade; the springs stand in
 * for the motion scheme our stable Material3 does not carry yet).
 * The segment it last stood for is kept while it leaves, so the
 * label does not blank mid-slide.
 */
@Composable
private fun TubeSponsorSkipPill(
    manual: TubeSponsorSegment?,
    controlsVisible: Boolean,
    onSkip: (TubeSponsorSegment) -> Unit,
) {
    var displayManual by remember {
        mutableStateOf<TubeSponsorSegment?>(null)
    }
    LaunchedEffect(manual) {
        if (manual != null) displayManual = manual
    }
    AnimatedVisibility(
        visible = manual != null,
        enter = slideInHorizontally(
            androidx.compose.animation.core.spring(
                dampingRatio = 0.6f, stiffness = 800f,
            ),
            initialOffsetX = { it },
        ) + fadeIn(
            androidx.compose.animation.core.spring(
                dampingRatio = 1f, stiffness = 1600f,
            ),
        ),
        exit = slideOutHorizontally(
            androidx.compose.animation.core.spring(
                dampingRatio = 0.6f, stiffness = 800f,
            ),
            targetOffsetX = { it },
        ) + fadeOut(
            androidx.compose.animation.core.spring(
                dampingRatio = 1f, stiffness = 1600f,
            ),
        ),
    ) {
        val manual = displayManual
            ?: return@AnimatedVisibility
        var dimmed by remember(manual.uuid) {
            mutableStateOf(false)
        }
        LaunchedEffect(manual.uuid, controlsVisible) {
            dimmed = false
            if (!controlsVisible) {
                delay(5_000)
                dimmed = true
            }
        }
        val pillAlpha by androidx.compose.animation.core
            .animateFloatAsState(
                targetValue = if (dimmed) 0.45f else 1f,
                animationSpec = androidx.compose
                    .animation.core.spring(
                        dampingRatio = 1f,
                        stiffness = 1600f,
                    ),
                label = "sbSkipAlpha",
            )
        Row(
            Modifier
                .alpha(pillAlpha)
                .clip(RoundedCornerShape(50))
                .background(
                    Color.Black.copy(alpha = 0.72f),
                )
                .clickable { onSkip(manual) }
                .padding(
                    if (
                        TubeSettingsStore
                            .sponsorSkipButtonStyle ==
                            "icon_only"
                    ) {
                        androidx.compose.foundation
                            .layout.PaddingValues(10.dp)
                    } else {
                        androidx.compose.foundation
                            .layout.PaddingValues(
                                horizontal = 16.dp,
                                vertical = 9.dp,
                            )
                    },
                ),
            verticalAlignment =
                Alignment.CenterVertically,
            horizontalArrangement =
                Arrangement.spacedBy(6.dp),
        ) {
            // Full names the segment, Compact just
            // Skip/Jump, Icon only stands alone; the
            // spoken name stays the full one.
            val fullLabel = if (manual.isRange) {
                "Skip " + TubeSponsorBlock.label(
                    manual.category,
                )
            } else {
                "Jump to highlight"
            }
            val shownLabel = when (
                TubeSettingsStore
                    .sponsorSkipButtonStyle
            ) {
                "compact" -> if (manual.isRange) {
                    "Skip"
                } else {
                    "Jump"
                }
                "icon_only" -> null
                else -> fullLabel
            }
            if (shownLabel != null) {
                Text(
                    text = shownLabel,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = fullLabel,
                tint = Color.White,
                modifier = Modifier.size(
                    if (shownLabel == null) {
                        20.dp
                    } else {
                        16.dp
                    },
                ),
            )
        }
    }
}

/**
 * What the player opens for this answer and this quality pick. Live
 * now, the HLS manifest opens first — its renditions are the
 * qualities, and a live answer's progressive files, when it offers
 * any, are not the live picture. Otherwise a muxed stream opens
 * alone; a picture-only stream opens merged with the best sound-only
 * stream. Null when nothing playable exists at all (an answer with
 * only ciphered streams, or live now with no manifest from either
 * identity). Shared with the Shorts reel, which plays the same
 * answers one short at a time.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun tubeMediaSource(
    pb: TubePlayback,
    chosen: TubeStream?,
    caption: TubeCaptionTrack? = null,
    context: android.content.Context? = null,
    audioTrackKey: String? = null,
    useSabr: Boolean = false,
    sabrStartMs: Long = 0,
    onSabrError: (String) -> Unit = {},
): androidx.media3.exoplayer.source.MediaSource? {
    val factory = ProgressiveMediaSource.Factory(
        dev.sourovstore.moviehouse.data.TubeProxy
            .httpDataSourceFactory(pb.sourceIdentity),
    )
    fun single(url: String) = factory.createMediaSource(MediaItem.fromUri(url))
    // With a caption track picked, the picture's item carries it as a
    // WebVTT subtitle configuration and DefaultMediaSourceFactory
    // merges the timed text in — the MovieHouse player's own shape.
    // Without one, the plain progressive source is untouched (the
    // Shorts reel calls this with no caption, exactly as before).
    fun picture(url: String): androidx.media3.exoplayer.source.MediaSource {
        if (caption == null) return single(url)
        val item = MediaItem.Builder()
            .setUri(url)
            .setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(
                        android.net.Uri.parse(caption.vttUrl()),
                    )
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage(caption.languageCode)
                        .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT)
                        .build(),
                ),
            )
            .build()
        return DefaultMediaSourceFactory(
            dev.sourovstore.moviehouse.data.TubeProxy
                .httpDataSourceFactory(pb.sourceIdentity),
        ).createMediaSource(item)
    }
    val hls = pb.hlsManifestUrl?.takeIf { it.isNotBlank() }
    if (pb.isLiveNow && hls != null) {
        // The manifest, declared as HLS so the factory builds the HLS
        // source (the Live player's own shape); a picked caption rides
        // merged in exactly as it does over a file.
        val item = MediaItem.Builder()
            .setUri(hls)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .apply {
                if (caption != null) {
                    setSubtitleConfigurations(
                        listOf(
                            MediaItem.SubtitleConfiguration.Builder(
                                android.net.Uri.parse(caption.vttUrl()),
                            )
                                .setMimeType(MimeTypes.TEXT_VTT)
                                .setLanguage(caption.languageCode)
                                .setSelectionFlags(
                                    androidx.media3.common.C.SELECTION_FLAG_DEFAULT,
                                )
                                .build(),
                        ),
                    )
                }
            }
            .build()
        return DefaultMediaSourceFactory(
            dev.sourovstore.moviehouse.data.TubeProxy
                .httpDataSourceFactory(pb.sourceIdentity),
        ).createMediaSource(item)
    }
    // Auto climbs only to streams this device decodes smoothly and,
    // on a screen that cannot show HDR, leaves HDR for a manual
    // pick — Flow's forAuto rule, unless the video has nothing
    // else. A picked stream is never filtered.
    fun autoPick(pool: List<TubeStream>): TubeStream? =
        (if (chosen == null && context != null) {
            TubeDecoderCheck.autoCandidates(context, pool)
        } else {
            pool
        }).maxByOrNull { it.height }
    // The Preferred Audio Language opens its track the same
    // way a hand pick does, unless that track is the original
    // already baked into a muxed file.
    val preferredTrack = if (audioTrackKey == null) {
        pb.preferredAudioTrack(
            TubeSettingsStore.stableVolume,
            TubeSettingsStore.preferredAudioLanguage,
        )
    } else {
        null
    }
    val pickedAudio = audioTrackKey?.let {
        pb.bestAudioFor(TubeSettingsStore.stableVolume, it)
    } ?: preferredTrack?.takeIf { !it.isOriginal }?.stream
    // Escalated: the session serves the picked height's
    // picture-only copy and the picked sound, merged. A
    // muxed pick names its height; the session asks for the
    // adaptive copy at that height, as a track switch does.
    if (useSabr && pb.hasSabrSession && !pb.isLiveNow) {
        val sabrVideo = chosen?.takeIf { !it.isMuxed && !it.isAudioOnly }
            ?: chosen?.let { pick ->
                pb.videoStreams.filter { !it.isMuxed }
                    .minByOrNull { kotlin.math.abs(it.height - pick.height) }
            }
            ?: autoPick(pb.videoStreams.filter { !it.isMuxed })
        val sabrAudio = pickedAudio
            ?: pb.bestAudioFor(
                TubeSettingsStore.stableVolume,
                preferredLanguage =
                    TubeSettingsStore.preferredAudioLanguage,
            )
        dev.sourovstore.moviehouse.data.TubeSabrStream.sourceFor(
            pb, sabrVideo, sabrAudio,
            startPositionMs = sabrStartMs,
            caption = caption,
            onFatal = onSabrError,
        )?.let { return it }
    }
    val video = chosen ?: autoPick(pb.muxedStreams)
    if (video != null && video.playable) {
        if (video.isMuxed && pickedAudio == null) {
            return picture(video.url!!)
        }
        // A picked track cannot ride inside a muxed file — its
        // sound is already baked in — so the picture-only copy at
        // the same height carries the picked sound instead, as
        // Flow reloads picture and sound separately on a switch.
        val pictureStream = if (video.isMuxed) {
            pb.videoStreams.filter { !it.isMuxed }
                .minByOrNull { kotlin.math.abs(it.height - video.height) }
                ?: video
        } else {
            video
        }
        val videoSource = picture(pictureStream.url!!)
        if (pictureStream.isMuxed) return videoSource
        val audio = pickedAudio
            ?: pb.bestAudioFor(
                TubeSettingsStore.stableVolume,
                preferredLanguage =
                    TubeSettingsStore.preferredAudioLanguage,
            )
            ?: return videoSource
        return MergingMediaSource(videoSource, single(audio.url!!))
    }
    // No muxed stream at all: best separate picture + sound.
    val v = autoPick(pb.videoStreams.filter { !it.isMuxed }) ?: return null
    val videoSource = picture(v.url!!)
    val audio = pickedAudio
        ?: pb.bestAudioFor(
            TubeSettingsStore.stableVolume,
            preferredLanguage = TubeSettingsStore.preferredAudioLanguage,
        )
        ?: return videoSource
    return MergingMediaSource(videoSource, single(audio.url!!))
}

/**
 * Flow's Submit Segment dialog: the end stands at the playhead,
 * the start is typed, swap exchanges them, the category is picked
 * from the submittable ones, and Create Segment sends it. A bad
 * time marks its field; a refused send stays with the reason.
 */
@Composable
private fun TubeSponsorSubmitDialog(
    videoId: String,
    currentPositionMs: Long,
    onDismiss: () -> Unit,
    onSubmitted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var startTime by remember { mutableStateOf("") }
    var endTime by remember {
        mutableStateOf(
            TubeSponsorBlock.formatTimestamp(currentPositionMs),
        )
    }
    var category by remember {
        mutableStateOf(TubeSponsorBlock.submittable.first())
    }
    var categoryOpen by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var startError by remember { mutableStateOf(false) }
    var endError by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Text(
                "Submit Segment",
                color = MhTextPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = {
                            startTime = it
                            startError = false
                        },
                        label = { Text("Start time") },
                        isError = startError,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable {
                                val held = startTime
                                startTime = endTime
                                endTime = held
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapVert,
                            contentDescription = "Swap timestamps",
                            tint = MhTextPrimary,
                        )
                    }
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = {
                            endTime = it
                            endError = false
                        },
                        label = { Text("End time") },
                        isError = endError,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = TubeSponsorBlock.label(category),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = {
                            Icon(
                                imageVector =
                                    Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Category",
                                tint = MhTextSecondary,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { categoryOpen = true },
                    )
                    DropdownMenu(
                        expanded = categoryOpen,
                        onDismissRequest = { categoryOpen = false },
                    ) {
                        TubeSponsorBlock.submittable.forEach {
                            option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        TubeSponsorBlock
                                            .label(option),
                                        color = MhTextPrimary,
                                    )
                                },
                                onClick = {
                                    category = option
                                    categoryOpen = false
                                },
                            )
                        }
                    }
                }
                if (failed) {
                    Text(
                        "Failed to submit segment. " +
                            "Please try again.",
                        color = Color(0xFFFF6B6B),
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val start =
                        TubeSponsorBlock.parseTimestampSeconds(
                            startTime,
                        )
                    val end =
                        TubeSponsorBlock.parseTimestampSeconds(
                            endTime,
                        )
                    if (start == null) {
                        startError = true
                        return@Button
                    }
                    if (end == null || end <= start) {
                        endError = true
                        return@Button
                    }
                    submitting = true
                    failed = false
                    scope.launch {
                        val ok = TubeSponsorBlock.submitSegment(
                            videoId = videoId,
                            startSeconds = start,
                            endSeconds = end,
                            category = category,
                            userId = TubeSettingsStore
                                .sponsorUserIdOrCreate(),
                        )
                        submitting = false
                        if (ok) {
                            onSubmitted()
                            onDismiss()
                        } else {
                            failed = true
                        }
                    }
                },
                enabled = !submitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MhTubeAccent,
                ),
            ) {
                if (submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Text("Create Segment", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextPrimary)
            }
        },
    )
}

/** One round icon button over the small player's picture (Flow gap 4). */
@Composable
private fun TubeOverlayIconButton(
    icon: ImageVector,
    description: String,
    tint: Color = Color.White,
    glyphSize: androidx.compose.ui.unit.Dp = 24.dp,
    onClick: () -> Unit,
) {
    // Bare white glyph over the picture, as in Flow's small player —
    // no dark circle behind it; the 48 dp box is the touch target.
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(glyphSize),
        )
    }
}

/**
 * Flow's seek line (pair 03c): a 3 dp track with a small round
 * thumb, standing at the picture's foot — not the Material
 * slider's thick pill. Same value/range contract as [Slider];
 * the touch height is the caller's modifier.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeThinSeekSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    sponsorSegments: List<TubeSponsorSegment> = emptyList(),
) {
    val colors = SliderDefaults.colors(
        thumbColor = MhTubeAccent,
        activeTrackColor = MhTubeAccent,
        inactiveTrackColor = Color.White.copy(alpha = 0.35f),
    )
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        colors = colors,
        thumb = {
            Box(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MhTubeAccent),
            )
        },
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val fraction = if (span > 0f) {
                ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
            } else {
                0f
            }
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.35f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .background(MhTubeAccent),
                )
                // SponsorBlock segments stand on the line in their
                // standing colours, readable over the track.
                if (span > 0f) {
                    sponsorSegments.filter { it.isRange }
                        .forEach { segment ->
                            val startFrac = (
                                segment.startSeconds * 1000f / span
                                ).coerceIn(0f, 1f)
                            val endFrac = (
                                segment.endSeconds * 1000f / span
                                ).coerceIn(0f, 1f)
                            if (endFrac > startFrac) {
                                Box(
                                    Modifier
                                        .padding(start = maxWidth * startFrac)
                                        .width(
                                            maxWidth * (endFrac - startFrac),
                                        )
                                        .height(3.dp)
                                        .background(
                                            tubeSponsorColor(
                                                segment.category,
                                                TubeSettingsStore
                                                    .sponsorCategoryColors,
                                            ).copy(alpha = 0.78f),
                                        ),
                                )
                            }
                        }
                }
            }
        },
        modifier = modifier,
    )
}

/**
 * The portrait host for the player settings: a bottom sheet expanded
 * to 75% of the window, as Flow's settings sheet stands. The panel
 * inside is the same one fullscreen shows in its right drawer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubePlayerSettingsSheet(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Black,
    ) {
        content()
    }
}


/** A segment's seek-bar colour: the viewer's pick for its
 * category, else the standing colour Flow paints. */
private fun tubeSponsorColor(
    category: String,
    picks: Map<String, Int>,
): Color = Color(
    picks[category]
        ?: TubeSponsorBlock.defaultColorArgb(category),
)

/** Flow's track rows: the printed name, else "Audio Track N". */
private fun tubeAudioTrackLabels(
    playback: TubePlayback?,
    stable: Boolean,
): List<String> = playback?.audioTracks(stable).orEmpty()
    .mapIndexed { idx, track ->
        track.label?.takeIf { it.isNotBlank() } ?: "Audio Track ${idx + 1}"
    }

/**
 * Which track row stands picked: the viewer's pick, else the
 * preferred language's track, else the original track (the
 * opening sound), else the first row.
 */
private fun tubeAudioTrackIndex(
    playback: TubePlayback?,
    stable: Boolean,
    chosenKey: String?,
): Int {
    val tracks = playback?.audioTracks(stable).orEmpty()
    if (tracks.isEmpty()) return 0
    val picked = tracks.indexOfFirst { it.key == chosenKey }
    if (picked >= 0) return picked
    val preferred = tracks.indexOfFirst {
        dev.sourovstore.moviehouse.data.tubeAudioLanguageMatches(
            it.languageTag,
            TubeSettingsStore.preferredAudioLanguage,
        )
    }
    if (preferred >= 0) return preferred
    return tracks.indexOfFirst { it.isOriginal }.coerceAtLeast(0)
}

/** Flow's equalizer summary: Off, else the standing preset's name. */
@Composable
private fun tubeEqualizerSummary(): String {
    val probe = remember { TubeEq.probe() }
    return when (val preset = TubeEqStore.preset) {
        TubeEqStore.PRESET_OFF -> "Off"
        TubeEqStore.PRESET_CUSTOM -> "Custom"
        else -> probe?.presetNames?.getOrNull(preset) ?: "On"
    }
}


/**
 * Flow's fullscreen player settings, as a drawer from the right edge:
 * sections Video / Playback / Captions / Overlay controls / Audio
 * effects / Display, switch rows where Flow has switches, and a list
 * page behind Quality, Playback speed and Subtitles. Written from
 * Flow's settings page arrangement in our own code.
 */
@Composable
private fun TubeFullscreenSettingsPanel(
    qualityLabels: List<String>,
    qualityHeights: List<Int> = emptyList(),
    qualityCodecLabels: List<String> = emptyList(),
    qualityIndex: Int,
    onQualityPick: (Int) -> Unit,
    speed: Float,
    onSpeedPick: (Float) -> Unit,
    loopVideo: Boolean,
    onLoop: (Boolean) -> Unit,
    autoplayNext: Boolean,
    onAutoplay: (Boolean) -> Unit,
    sponsorSegmentCount: Int = 0,
    sponsorOffForVideo: Boolean = false,
    onSponsorToggle: (Boolean) -> Unit = {},
    captionLabels: List<String>,
    captionIndex: Int,
    onCaptionPick: (Int) -> Unit,
    audioTrackLabels: List<String> = emptyList(),
    audioTrackLanguages: List<String> = emptyList(),
    audioTrackIndex: Int = 0,
    onAudioTrackPick: (Int) -> Unit = {},
    sleepLabel: String,
    onSleep: () -> Unit,
    onCast: () -> Unit,
    onPip: () -> Unit,
    onEqualizer: () -> Unit,
    skipSilence: Boolean,
    onSkipSilence: (Boolean) -> Unit,
    normalizeVolume: Boolean,
    onNormalizeVolume: (Boolean) -> Unit,
    stableVolume: Boolean,
    stableAvailable: Boolean,
    onStableVolume: (Boolean) -> Unit,
    ambient: Boolean,
    onAmbient: (Boolean) -> Unit,
    ambientGlow: Boolean = false,
    onAmbientGlow: (Boolean) -> Unit = {},
    notePositionMs: Long? = null,
    onAddNote: () -> Unit = {},
    onStats: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var page by remember { mutableStateOf("main") }
    Column(
        modifier
            .background(Color.Black.copy(alpha = 0.92f))
            .verticalScroll(rememberScrollState())
            .padding(vertical = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (page != "main") {
                TubeOverlayIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    description = "Back",
                    onClick = { page = "main" },
                )
            }
            Text(
                text = when (page) {
                    "quality" -> "Quality"
                    "speed" -> "Playback speed"
                    "audio" -> "Audio Track"
                    "captions" -> "Subtitles"
                    "subtitle-style" -> "Subtitle Style"
                    else -> "Player settings"
                },
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            TubeOverlayIconButton(
                icon = Icons.Rounded.Close,
                description = "Close settings",
                onClick = onClose,
            )
        }
        when (page) {
            "subtitle-style" -> TubeSubtitleStylePage()
            "quality" -> if (
                TubeSettingsStore.groupedQualitySelector &&
                qualityHeights.size == qualityLabels.size
            ) {
                // Flow's grouped selector: Auto first, then one row
                // per resolution with its codec chips inside; the
                // row holding the pick names itself in the accent.
                TubeSettingsPickRow("Auto", qualityIndex == 0) {
                    onQualityPick(0)
                    page = "main"
                }
                qualityLabels.indices.drop(1)
                    .groupBy { qualityHeights[it] }
                    .entries.sortedByDescending { it.key }
                    .forEach { (_, indices) ->
                        val rowPicked = indices.any { it == qualityIndex }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = qualityLabels[indices.first()]
                                    .removeSuffix(
                                        " " + qualityCodecLabels
                                            .getOrElse(indices.first()) { "" },
                                    ),
                                color = if (rowPicked) {
                                    MhTubeAccent
                                } else {
                                    Color.White
                                },
                                fontSize = 15.sp,
                                fontWeight = if (rowPicked) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                                maxLines = 1,
                                modifier = Modifier.width(84.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Row(
                                Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                indices.forEach { idx ->
                                    TubeQualityChip(
                                        label = qualityCodecLabels
                                            .getOrElse(idx) {
                                                qualityLabels[idx]
                                            },
                                        selected = idx == qualityIndex,
                                    ) {
                                        onQualityPick(idx)
                                        page = "main"
                                    }
                                }
                            }
                        }
                    }
            } else {
                qualityLabels.forEachIndexed { idx, label ->
                    TubeSettingsPickRow(label, idx == qualityIndex) {
                        onQualityPick(idx)
                        page = "main"
                    }
                }
            }
            // Flow's picker: the slider while Speed Slider Mode is
            // on (it stays open while dragging), else the checked
            // list of offered speeds, own presets included.
            "speed" -> if (TubeSettingsStore.speedSliderEnabled) {
                TubeSpeedSlider(speed = speed, onSpeed = onSpeedPick)
            } else {
                TubeSettingsStore.speedOptions().forEach { option ->
                    TubeSettingsPickRow(
                        TubeSettingsStore.speedLabel(option),
                        option == speed,
                    ) {
                        onSpeedPick(option)
                        page = "main"
                    }
                }
            }
            "audio" -> audioTrackLabels.forEachIndexed { idx, label ->
                TubeSettingsPickRow(
                    label, idx == audioTrackIndex,
                    supporting = audioTrackLanguages.getOrElse(idx) { "" }
                        .takeIf { it.isNotBlank() && it != label },
                ) {
                    onAudioTrackPick(idx)
                    page = "main"
                }
            }
            "captions" -> captionLabels.forEachIndexed { idx, label ->
                TubeSettingsPickRow(label, idx == captionIndex) {
                    onCaptionPick(idx)
                    page = "main"
                }
            }
            else -> {
                TubeSettingsSection("Video")
                TubeSettingsNavRow(
                    Icons.Filled.HighQuality, "Quality",
                    qualityLabels.getOrElse(qualityIndex) { "Auto" },
                ) { page = "quality" }
                TubeSettingsSection("Playback")
                TubeSettingsNavRow(
                    Icons.Rounded.Speed, "Playback speed",
                    TubeSettingsStore.speedLabel(speed),
                ) { page = "speed" }
                TubeSettingsSwitchRow(
                    Icons.Rounded.Repeat, "Loop video", loopVideo, onLoop,
                )
                TubeSettingsSwitchRow(
                    Icons.Rounded.SkipNext, "Autoplay next",
                    autoplayNext && !loopVideo, onAutoplay,
                    enabled = !loopVideo,
                )
                if (sponsorSegmentCount > 0) {
                    TubeSettingsSwitchRow(
                        Icons.Rounded.Block,
                        "SponsorBlock for this video",
                        !sponsorOffForVideo, onSponsorToggle,
                        supporting = if (sponsorSegmentCount == 1) {
                            "1 segment in this video"
                        } else {
                            "$sponsorSegmentCount segments in this video"
                        },
                    )
                }
                if (notePositionMs != null) {
                    TubeSettingsSection("Note")
                    TubeSettingsNavRow(
                        Icons.Outlined.MoreTime,
                        "Note at " +
                            tubeFormatClock(notePositionMs / 1000L),
                        "",
                    ) { onAddNote() }
                }
                TubeSettingsSection("Audio Settings")
                TubeSettingsNavRow(
                    Icons.Filled.AudioFile, "Audio Track",
                    audioTrackLabels.getOrElse(audioTrackIndex) { "" },
                ) { page = "audio" }
                TubeSettingsSection("Captions")
                TubeSettingsNavRow(
                    Icons.Rounded.Subtitles, "Subtitles",
                    if (captionIndex > 0) "On" else "Off",
                ) { page = "captions" }
                TubeSettingsNavRow(
                    Icons.Rounded.Tune, "Subtitle Style", "",
                ) { page = "subtitle-style" }
                TubeSettingsSection("Overlay controls")
                TubeSettingsNavRow(Icons.Rounded.Cast, "Cast to TV", "") { onCast() }
                TubeSettingsNavRow(
                    Icons.Rounded.PictureInPicture, "Picture in picture", "",
                ) { onPip() }
                TubeSettingsNavRow(
                    Icons.Rounded.Bedtime, "Sleep Timer", sleepLabel,
                ) { onSleep() }
                TubeSettingsSection("Audio effects")
                TubeSettingsNavRow(
                    Icons.Filled.Equalizer, "Equalizer",
                    tubeEqualizerSummary(),
                ) { onEqualizer() }
                TubeSettingsSwitchRow(
                    Icons.Rounded.GraphicEq, "Skip Silence",
                    skipSilence, onSkipSilence,
                )
                TubeSettingsSwitchRow(
                    Icons.AutoMirrored.Rounded.VolumeUp,
                    "Normalize volume", normalizeVolume,
                    onNormalizeVolume,
                )
                TubeSettingsSwitchRow(
                    Icons.Rounded.Compress, "Stable volume",
                    stableVolume, onStableVolume,
                    enabled = stableAvailable,
                    supporting = if (stableAvailable) {
                        null
                    } else {
                        "Not available for this video"
                    },
                )
                TubeSettingsSection("Display")
                TubeSettingsSwitchRow(
                    Icons.Filled.WbTwilight, "Ambient mode", ambient, onAmbient,
                    supporting = "Fills black bars with the video's colors",
                )
                TubeSettingsSwitchRow(
                    Icons.Filled.WbTwilight, "Ambient glow",
                    ambientGlow, onAmbientGlow,
                    supporting =
                        "The video's colors glow around the player",
                )
                TubeSettingsNavRow(
                    Icons.Filled.QueryStats, "Stats for nerds", "",
                ) { onStats() }
            }
        }
    }
}

@Composable
private fun TubeSettingsSection(title: String) {
    Text(
        text = title,
        color = Color.White.copy(alpha = 0.6f),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
    )
}

@Composable
private fun TubeSettingsNavRow(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White,
            modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = Color.White, fontSize = 14.sp,
            modifier = Modifier.weight(1f))
        if (value.isNotBlank()) {
            Text(
                value, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            Icons.Rounded.ChevronRight, contentDescription = null,
            tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun TubeSettingsSwitchRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    enabled: Boolean = true,
    supporting: String? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChecked(!checked) }
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = if (enabled) {
                    Color.White
                } else {
                    Color.White.copy(alpha = 0.35f)
                },
                fontSize = 14.sp,
            )
            if (supporting != null) {
                Text(
                    supporting,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MhTubeAccent,
            ),
        )
    }
}

@Composable
private fun TubeSettingsPickRow(
    label: String,
    selected: Boolean,
    supporting: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, fontSize = 14.sp)
            if (supporting != null) {
                Text(
                    supporting,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
            }
        }
        if (selected) {
            Icon(
                Icons.Rounded.Check, contentDescription = "Selected",
                tint = MhTubeAccent, modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Flow's Stats for nerds, as a small card over the picture. */
@Composable
private fun TubeStatsCard(
    videoId: String,
    qualityLabel: String,
    speedLabel: String,
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    videoFormat: String?,
    audioFormat: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .widthIn(max = 340.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.88f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Stats for nerds", color = Color.White, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Rounded.Close, contentDescription = "Close stats",
                tint = Color.White,
                modifier = Modifier.size(20.dp).clickable { onClose() },
            )
        }
        Spacer(Modifier.height(6.dp))
        val rows = listOfNotNull(
            "Video ID" to videoId,
            "Quality" to qualityLabel,
            "Speed" to speedLabel,
            "Position" to "${fmtTime(positionMs)} / ${fmtTime(durationMs)}",
            "Buffered to" to fmtTime(bufferedMs.coerceAtLeast(0)),
            videoFormat?.takeIf { it.isNotBlank() }?.let { "Video" to it },
            audioFormat?.takeIf { it.isNotBlank() }?.let { "Audio" to it },
        )
        rows.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(
                    label, color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp, modifier = Modifier.width(92.dp),
                )
                Text(value, color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

/** Quality chips: Auto, then each playable picture quality, best first. */
@Composable
private fun TubeQualityRow(
    qualities: List<TubeStream>,
    chosen: TubeStream?,
    onPick: (TubeStream?) -> Unit,
) {
    val forms = qualities.filter { it.qualityLabel != null }
        .sortedWith(
            compareByDescending<TubeStream> { it.height }
                .thenBy { it.isHdr }
                .thenBy { it.codecRank }
                .thenByDescending { it.bitrate },
        )
        .distinctBy { Triple(it.qualityLabel, it.codecLabel, it.isHdr) }
    if (TubeSettingsStore.groupedQualitySelector) {
        // Flow's grouped selector: Auto first, then one row per
        // resolution (label 84dp, 12dp gap) with codec chips inside.
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(bottom = 6.dp)) {
                TubeQualityChip(label = "Auto", selected = chosen == null) {
                    onPick(null)
                }
            }
            forms.groupBy { it.height }.entries
                .sortedByDescending { it.key }
                .forEach { (_, group) ->
                    val rowPicked = group.any { it.itag == chosen?.itag }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = (group.first().qualityLabel
                                ?: "${group.first().height}p")
                                .replace(
                                    Regex("(?i)\\s*HDR\\s*$"), "",
                                ),
                            color = if (rowPicked) {
                                MhTubeAccent
                            } else {
                                MhTextPrimary
                            },
                            fontSize = 15.sp,
                            fontWeight = if (rowPicked) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Normal
                            },
                            maxLines = 1,
                            modifier = Modifier.width(84.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Row(
                            Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            group.forEach { stream ->
                                TubeQualityChip(
                                    label = stream.codecLabel +
                                        if (stream.isHdr) " HDR" else "",
                                    selected = chosen?.itag == stream.itag,
                                ) { onPick(stream) }
                            }
                        }
                    }
                }
        }
        return
    }
    Row(Modifier.fillMaxWidth()) {
        TubeQualityChip(label = "Auto", selected = chosen == null) { onPick(null) }
        // One chip per quality form: codec forms at one height stand
        // apart like Flow's list (H264, VP9, AV1), SDR before HDR,
        // each chip carrying the best-bitrate stream of its form.
        qualities.filter { it.qualityLabel != null }
            .sortedWith(
                compareByDescending<TubeStream> { it.height }
                    .thenBy { it.isHdr }
                    .thenBy { it.codecRank }
                    .thenByDescending { it.bitrate },
            )
            .distinctBy { Triple(it.qualityLabel, it.codecLabel, it.isHdr) }
            .forEach { stream ->
            TubeQualityChip(
                label = stream.qualityOptionLabel,
                selected = chosen?.itag == stream.itag,
            ) { onPick(stream) }
        }
    }
}

@Composable
private fun TubeQualityChip(label: String, selected: Boolean, onPick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MhTubeAccent else MhCard)
            .clickable { onPick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else MhTextPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** Speed chips: every offered speed, the pick in the Tube accent. */
@Composable
private fun TubeSpeedRow(speed: Float, onPick: (Float) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Speed",
            color = MhTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(end = 10.dp),
        )
        TubeSettingsStore.speedOptions().forEach { option ->
            TubeQualityChip(
                label = TubeSettingsStore.speedLabel(option),
                selected = speed == option,
            ) { onPick(option) }
        }
    }
}

/** Subtitle chips: Off first, then each caption track the answer offers. */
@Composable
private fun TubeCaptionRow(
    tracks: List<TubeCaptionTrack>,
    chosen: TubeCaptionTrack?,
    onPick: (TubeCaptionTrack?) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Subtitles",
            color = MhTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(end = 10.dp),
        )
        TubeQualityChip(label = "Off", selected = chosen == null) { onPick(null) }
        tracks.forEach { track ->
            TubeQualityChip(
                label = track.pickerLabel,
                selected = chosen == track,
            ) { onPick(track) }
        }
    }
}

/** One related video: small thumbnail, title, channel and views — tap opens it. Its three-dot menu carries the local hides, like a Home row. */
/**
 * A playlist or Mix among the related videos, drawn like the video
 * cards around it: YouTube's own badge ("Mix", "25 videos") with the
 * playlist mark where a video shows its length, then the title, the
 * byline and the details lines YouTube sent. No menu button stands
 * here, but its room does, so the text wraps where the videos' text
 * wraps.
 */
@Composable
private fun TubeRelatedPlaylistCard(
    playlist: TubePlaylist,
    stacked: Boolean,
    onOpen: () -> Unit,
) {
    val badge = tubePlaylistBadgeText(playlist)
    val byline = playlist.channelName.takeIf { it.isNotBlank() }
    val details = playlist.detailsText?.takeIf { it.isNotBlank() }
    if (stacked) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable { onOpen() }
                .padding(horizontal = 12.dp),
        ) {
            TubeRelatedPlaylistThumb(playlist, badge, 12)
            Row(Modifier.padding(12.dp)) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = playlist.title,
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val line = listOfNotNull(byline, details)
                        .joinToString(" \u2022 ")
                    if (line.isNotEmpty()) {
                        Text(
                            text = line,
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(40.dp))
            }
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onOpen() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Box(Modifier.width(168.dp)) {
                TubeRelatedPlaylistThumb(playlist, badge, 8)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    color = MhTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                if (byline != null) {
                    Text(
                        text = byline,
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (details != null) {
                    Text(
                        text = details,
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(40.dp))
        }
    }
}

@Composable
private fun TubeRelatedPlaylistThumb(
    playlist: TubePlaylist,
    badge: String?,
    cornerDp: Int,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(cornerDp.dp))
            .background(MhCard),
        contentAlignment = Alignment.Center,
    ) {
        if (!playlist.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = playlist.thumbnailUrl,
                contentDescription = playlist.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                contentDescription = null,
                tint = MhTextSecondary,
                modifier = Modifier.size(32.dp),
            )
        }
        if (!badge.isNullOrBlank()) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TubeRelatedRow(
    video: TubeVideo,
    onHideNotice: (TubeHiddenNotice) -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(168.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MhCard),
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val badge = if (video.isLive) "LIVE" else video.durationText
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = if (video.isLive) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (video.isLive) MhRed else Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = rememberTubeDisplayTitle(video),
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = listOfNotNull(
                    video.channelName.takeIf { it.isNotBlank() },
                    video.viewCountText,
                    video.publishedText,
                ).joinToString(" • "),
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TubeHideMenuButton(
            videoId = video.videoId,
            channelId = video.channelId,
            channelName = video.channelName,
            onHideNotice = onHideNotice,
            videoTitle = video.title,
            thumbnailUrl = video.thumbnailUrl,
            durationText = video.durationText,
        )
    }
}

/**
 * A small in-memory ring of what the watch page just did, so the
 * error card's Copy logs copies something real (Flow's panel copies
 * its player diagnostics the same way). Nothing leaves the phone
 * unless the viewer pastes it somewhere.
 */
internal object TubeDiagnostics {
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun record(line: String) {
        // Mirrored to logcat under MHDIAG: the emulator walk
        // dumps that tag, so a refusal's cause is in the
        // shots folder and not only on the clipboard.
        android.util.Log.i("MHDIAG", line)
        lines.addLast("${System.currentTimeMillis()} $line")
        while (lines.size > 50) lines.removeFirst()
    }

    @Synchronized
    fun text(videoId: String): String =
        (listOf("MH Tube diagnostics", "videoId=$videoId") + lines)
            .joinToString("\n")
}

/**
 * The play call answered nothing playable (or YouTube did not
 * answer): Flow's error panel heading the page — hint, full-width
 * Reset YouTube session, Retry beside Copy logs, Open in YouTube
 * under them — the page below it still stands. Reset really drops
 * the visitor identity and reloads; a fresh one is minted on the
 * next call. The heading names the wall the play call met, the
 * way Flow's VideoErrorMapper does: a wall that held for a fresh
 * visitor names the network (hint shaped by VPN / Wi-Fi / mobile,
 * metered Wi-Fi counting as mobile), a wall with no fresh visitor
 * tried names the session. Anything else keeps the generic line.
 * Flow shows Reset only for session-shaped errors; ours always
 * stands here (named gap).
 */
@Composable
private fun TubeWatchError(
    videoId: String,
    block: String?,
    onRetry: () -> Unit,
    onResetSession: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val caps = remember {
            val cm = context.getSystemService(
                android.net.ConnectivityManager::class.java,
            )
            cm?.getNetworkCapabilities(cm.activeNetwork)
        }
        val onVpn = caps?.hasTransport(
            android.net.NetworkCapabilities.TRANSPORT_VPN,
        ) == true
        val onWifi = caps != null &&
            (caps.hasTransport(
                android.net.NetworkCapabilities.TRANSPORT_WIFI,
            ) || caps.hasTransport(
                android.net.NetworkCapabilities.TRANSPORT_ETHERNET,
            )) &&
            caps.hasCapability(
                android.net.NetworkCapabilities
                    .NET_CAPABILITY_NOT_METERED,
            )
        Text(
            text = when (block) {
                "NETWORK_WALL" -> "YouTube is blocking this " +
                    "network. " + when {
                        onVpn -> "Try another network or turn " +
                            "off your VPN."
                        onWifi -> "Try mobile data or a VPN, " +
                            "or wait a while. This usually " +
                            "clears on its own."
                        else -> "Try Wi-Fi or a VPN, or wait " +
                            "a while. This usually clears " +
                            "on its own."
                    }
                "BOT_WALL" -> "YouTube wants to confirm " +
                    "you're not a bot. Reset the YouTube " +
                    "session, then try again."
                else -> "Could not load this video. " +
                    "Check your connection and try again."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
        )
        Button(
            onClick = onResetSession,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                Icons.Rounded.RestartAlt, contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Reset YouTube session",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedButton(
                onClick = onRetry,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    Icons.Rounded.Refresh, contentDescription = null,
                    tint = MhTextPrimary, modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Retry", color = MhTextPrimary, fontSize = 14.sp)
            }
            OutlinedButton(
                onClick = {
                    clipboard.setText(
                        androidx.compose.ui.text.AnnotatedString(
                            TubeDiagnostics.text(videoId),
                        ),
                    )
                    android.widget.Toast.makeText(
                        context, "Logs copied", android.widget.Toast.LENGTH_SHORT,
                    ).show()
                },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    Icons.Rounded.ContentCopy, contentDescription = null,
                    tint = MhTextPrimary, modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Copy logs", color = MhTextPrimary, fontSize = 14.sp)
            }
        }
        OutlinedButton(
            onClick = {
                val opened = runCatching {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.youtube.com/watch?v=$videoId"),
                        ),
                    )
                }.isSuccess
                if (!opened) {
                    android.widget.Toast.makeText(
                        context, "No app can open this link",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                Icons.Rounded.OpenInBrowser, contentDescription = null,
                tint = MhTextPrimary, modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Open in YouTube", color = MhTextPrimary, fontSize = 14.sp)
        }
    }
}

/**
 * Like and Dislike as one joined pill, Flow's connected pair: one
 * card-coloured capsule, a hairline between the halves, each half
 * its own tap. The dislike count stands only when there is one.
 */
@Composable
private fun TubeLikeDislikePill(
    videoId: String,
    likeCountText: String?,
    dislikeCount: Long?,
    onLike: () -> Unit,
) {
    val reaction = TubeReactionStore.reactions[videoId]
    val liked = reaction == TubeReaction.LIKE
    val disliked = reaction == TubeReaction.DISLIKE
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            Modifier
                .height(40.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 20.dp, bottomStart = 20.dp,
                        topEnd = 4.dp, bottomEnd = 4.dp,
                    ),
                )
                .background(
                    if (liked) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                )
                .clickable { onLike() }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (liked) {
                    Icons.Filled.ThumbUp
                } else {
                    Icons.Outlined.ThumbUp
                },
                contentDescription = "Like",
                tint = if (liked) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (likeCountText.isNullOrBlank()) {
                    if (liked) "Liked" else "Like"
                } else {
                    tubeLikeCountText(likeCountText, liked) ?: "Like"
                },
                color = if (liked) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                fontSize = 14.sp,
            )
        }
        Row(
            Modifier
                .height(40.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 4.dp, bottomStart = 4.dp,
                        topEnd = 20.dp, bottomEnd = 20.dp,
                    ),
                )
                .background(
                    if (disliked) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                )
                .clickable {
                    TubeReactionStore.toggle(videoId, TubeReaction.DISLIKE)
                }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (disliked) {
                    Icons.Filled.ThumbDown
                } else {
                    Icons.Outlined.ThumbDown
                },
                contentDescription = "Dislike",
                tint = if (disliked) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(18.dp),
            )
            if (dislikeCount != null && dislikeCount > 0) {
                Spacer(Modifier.width(6.dp))
                Text(
                    formatCount(dislikeCount),
                    color = if (disliked) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    fontSize = 14.sp,
                )
            }
        }
    }
}

/**
 * The actions that stand on the error page: the viewer's own local
 * like/dislike, Save, Note and Play on — none of them needs the
 * play answer. EQ and Download do (a player session, streams), so
 * they are honestly absent here, as is the channel row.
 */
/** Flow's views line: "1.9M views • 1 week ago" then bold "...more". */
@Composable
private fun TubeViewsLine(
    viewsText: String?,
    publishedText: String?,
    onMore: () -> Unit = {},
) {
    val line = listOfNotNull(
        viewsText?.takeIf { it.isNotBlank() },
        publishedText?.takeIf { it.isNotBlank() && viewsText?.contains(it) != true },
    ).joinToString(" \u2022 ")
    Row(
        Modifier.clickable { onMore() }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (line.isNotBlank()) {
            Text(
                text = line,
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = "...more",
            color = MhTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * Flow's Subscribe control on the watch page: a compact extra-small
 * pill. Subscribed shows no label, only the bell and a small menu
 * arrow; the bell itself turns notifications on and off, the arrow
 * opens Flow's menu — Notifications On/Off, Add note, Add to group,
 * Unsubscribe — so one stray tap never undoes the subscription.
 * Subscribing and unsubscribing say so, naming the channel, as Flow
 * does. The menu is 200dp wide with Flow's icons and dividers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TubeSubscribeControl(channelId: String, name: String, wide: Boolean = false) {
    val context = LocalContext.current
    val followed = channelId in TubeFollowStore.followedIds
    val notifyOn = channelId in TubeFollowStore.notifyIds
    var menuOpen by remember(channelId) { mutableStateOf(false) }
    var noteOpen by remember(channelId) { mutableStateOf(false) }
    var groupsOpen by remember(channelId) { mutableStateOf(false) }
    var newGroupOpen by remember(channelId) { mutableStateOf(false) }

    fun toast(text: String) {
        android.widget.Toast.makeText(
            context, text, android.widget.Toast.LENGTH_SHORT,
        ).show()
    }

    Box {
        if (followed) {
            Row(
                Modifier
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MhCard)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (notifyOn) {
                        Icons.Rounded.NotificationsActive
                    } else {
                        Icons.Rounded.NotificationsOff
                    },
                    contentDescription = "Notifications",
                    tint = MhTextPrimary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { TubeFollowStore.setNotify(channelId, !notifyOn) },
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Subscribed",
                    tint = MhTextPrimary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { menuOpen = true },
                )
            }
        } else {
            Box(
                Modifier
                    .then(if (wide) Modifier.fillMaxWidth() else Modifier)
                    .height(if (wide) 40.dp else 32.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MhTubeAccent)
                    .clickable {
                        TubeFollowStore.toggle(channelId, name)
                        toast("Subscribed to $name")
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Subscribe",
                    color = Color.White,
                    fontSize = if (wide) 14.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            modifier = Modifier.width(200.dp),
        ) {
            Text(
                text = "Notifications",
                color = MhTextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            DropdownMenuItem(
                text = { Text("On") },
                leadingIcon = {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                },
                trailingIcon = {
                    if (notifyOn) Icon(Icons.Rounded.Check, contentDescription = null)
                },
                onClick = {
                    TubeFollowStore.setNotify(channelId, true)
                    menuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text("Off") },
                leadingIcon = {
                    Icon(Icons.Rounded.NotificationsOff, contentDescription = null)
                },
                trailingIcon = {
                    if (!notifyOn) Icon(Icons.Rounded.Check, contentDescription = null)
                },
                onClick = {
                    TubeFollowStore.setNotify(channelId, false)
                    menuOpen = false
                },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Add note") },
                leadingIcon = {
                    Icon(Icons.Outlined.StickyNote2, contentDescription = null)
                },
                onClick = {
                    menuOpen = false
                    noteOpen = true
                },
            )
            DropdownMenuItem(
                text = { Text("Add to group") },
                leadingIcon = {
                    Icon(Icons.Rounded.Folder, contentDescription = null)
                },
                onClick = {
                    menuOpen = false
                    groupsOpen = true
                },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Unsubscribe") },
                leadingIcon = {
                    Icon(Icons.Rounded.PersonRemove, contentDescription = null)
                },
                onClick = {
                    menuOpen = false
                    TubeFollowStore.toggle(channelId, name)
                    toast("Unsubscribed from $name")
                },
            )
        }
    }

    if (noteOpen) {
        TubeNoteEditorDialog(
            title = name,
            initialText = TubeNoteStore.noteFor(TubeNoteKind.CHANNEL, channelId)
                ?.text.orEmpty(),
            currentPositionMs = null,
            onSave = { text ->
                TubeNoteStore.save(
                    TubeNoteKind.CHANNEL,
                    channelId,
                    text,
                    TubeNoteSubject(title = name, channelName = name, channelId = channelId),
                )
                noteOpen = false
            },
            onDismiss = { noteOpen = false },
        )
    }

    if (groupsOpen) {
        ModalBottomSheet(
            onDismissRequest = { groupsOpen = false },
            containerColor = MhCard,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    text = "Channel groups",
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                if (TubeFollowStore.groups.isEmpty()) {
                    Text(
                        text = "No groups yet",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                TubeFollowStore.groups.forEach { (group, ids) ->
                    val inside = channelId in ids
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                TubeFollowStore.setInGroup(group, channelId, !inside)
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = MhTextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = group,
                            color = MhTextPrimary,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (inside) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = "In group",
                                tint = MhTubeAccent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        groupsOpen = false
                        newGroupOpen = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                ) {
                    Text(text = "New Group", color = Color.White, fontSize = 14.sp)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (newGroupOpen) {
        var groupName by remember(channelId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newGroupOpen = false },
            containerColor = MhCard,
            title = {
                Text("New Group", color = MhTextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MhBg)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    if (groupName.isEmpty()) {
                        Text(
                            text = "Group name",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                        )
                    }
                    BasicTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(MhTubeAccent),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        TubeFollowStore.createGroup(groupName)
                        TubeFollowStore.setInGroup(groupName.trim(), channelId, true)
                        newGroupOpen = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                ) {
                    Text(text = "Save", color = Color.White)
                }
            },
            dismissButton = {
                Button(
                    onClick = { newGroupOpen = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MhBg),
                ) {
                    Text(text = "Cancel", color = MhTextPrimary)
                }
            },
        )
    }
}

/** Flow's channel row: 44dp avatar, name, subscriber count, compact Subscribe. */
@Composable
private fun TubeChannelRow(
    channelId: String,
    name: String,
    avatarUrl: String?,
    subscriberText: String? = null,
    onOpen: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clickable { onOpen() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(model = avatarUrl, contentDescription = name,
                    modifier = Modifier.size(44.dp).clip(CircleShape))
            } else {
                Box(Modifier.size(44.dp).clip(CircleShape).background(MhCard), contentAlignment = Alignment.Center) {
                    Text(name.take(1).uppercase(), color = MhTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(name, color = MhTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val compactSubscribers = subscriberText
                    ?.removeSuffix(" subscribers")
                    ?.removeSuffix(" subscriber")
                if (!compactSubscribers.isNullOrBlank()) {
                    Text(compactSubscribers, color = MhTextSecondary, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        TubeSubscribeControl(channelId, name)
    }
}

/** One one-tap action under the video, in the row's own shape. */
@Composable
private fun TubeActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Icon(
            icon, contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 14.sp)
    }
}

/**
 * The time pill on the picture's foot, Flow's shape: a 28dp dark pill,
 * elapsed bold beside the length; a tap swaps elapsed for the time
 * remaining, and a live video shows the red dot and LIVE instead.
 */
@Composable
private fun TubeTimePill(
    positionMs: Long,
    durationMs: Long,
    isLive: Boolean,
    showRemaining: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .height(28.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLive) {
            Box(
                Modifier.size(8.dp).clip(CircleShape).background(MhRed),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "LIVE", color = Color.White, fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        } else {
            Text(
                text = if (showRemaining) {
                    "-" + fmtTime((durationMs - positionMs).coerceAtLeast(0))
                } else {
                    fmtTime(positionMs)
                },
                color = Color.White, fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                " / ", color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
            )
            Text(
                fmtTime(durationMs),
                color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp,
            )
        }
    }
}

/**
 * The chapter pill beside the time, Flow's shape: the current
 * chapter's name in a 28dp dark pill with a chevron; a tap opens the
 * chapters sheet. The name ellipsises at Flow's widths.
 */
@Composable
private fun TubeChapterPill(
    title: String,
    maxWidth: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .height(28.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title, color = Color.White, fontSize = 12.sp,
            fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = maxWidth),
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Rounded.ChevronRight, contentDescription = "Chapters",
            tint = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.size(14.dp),
        )
    }
}


/**
 * The sleep timer sheet like Flow: while no timer runs, a minutes
 * slider (5 to 120 in steps of 5), preset picks, a custom minutes
 * field (1 to 1440), End of song / video, and the close-app switch
 * (remembered); while one runs, the countdown with Reset and Cancel
 * Timer. One content, two hosts: bottom sheet on the small screen,
 * the supporting pane itself in the wide layout.
 */
/**
 * What plays next (Flow's queue dock on the small screen, its Next
 * up card atop the wide pane): the next video's thumbnail at 72dp,
 * "Next up" with its place in the queue, its title and the playlist
 * name, and the open button — an up arrow on the dock, the queue
 * mark in the pane. At the queue's end there is no next video and
 * the card names the queue itself, as Flow's does.
 */
@Composable
internal fun TubeQueueNextCard(
    next: TubeVideo?,
    nextPosition: Int,
    queueName: String,
    queueSize: Int,
    inPane: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (inPane) Modifier else Modifier.height(76.dp))
            .clip(RoundedCornerShape(if (inPane) 16.dp else 28.dp))
            .background(MhCard)
            .clickable { onClick() }
            .padding(
                start = 12.dp, end = 10.dp,
                top = if (inPane) 12.dp else 0.dp,
                bottom = if (inPane) 12.dp else 0.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (next != null) {
            Box(
                Modifier
                    .width(72.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MhBg),
            ) {
                if (!next.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = next.thumbnailUrl,
                        contentDescription = next.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (next != null) {
                    "Next up \u2022 $nextPosition of $queueSize"
                } else {
                    "Next up"
                },
                color = MhTubeAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = rememberTubeDisplayTitle(
                    next?.videoId ?: "",
                    next?.title ?: "Playlist queue",
                ),
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (queueName.isNotBlank()) {
                Text(
                    text = queueName,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .clickable { onClick() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (inPane) {
                    Icons.AutoMirrored.Rounded.QueueMusic
                } else {
                    Icons.Rounded.KeyboardArrowUp
                },
                contentDescription = "Playlist queue",
                tint = MhTextPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * One queue mode toggle in the sheet header (Flow's filled tonal
 * toggle): accent-filled while its mode stands, card-coloured off.
 */
@Composable
internal fun TubeQueueModeToggle(
    checked: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (checked) MhTubeAccent else MhCard)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (checked) Color.White else MhTextSecondary,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * The playlist queue itself (Flow's queue sheet): the playlist name
 * over the playing video's place, then every row in order with the
 * playing one marked; a row tap plays it, and any row but the
 * playing one can leave the queue. Bottom sheet on the small
 * screen, the whole supporting pane in the wide layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TubeQueueSheet(
    queue: dev.sourovstore.moviehouse.data.TubePlaylistQueue,
    currentVideoId: String,
    inPane: Boolean,
    shuffled: Boolean,
    repeatAll: Boolean,
    loopVideo: Boolean,
    onShuffleToggle: (Boolean) -> Unit,
    onCycleRepeat: () -> Unit,
    onOpen: (TubeVideo) -> Unit,
    onRemove: (TubeVideo) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRestore: (TubeVideo, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentIndex = queue.indexOf(currentVideoId)
    // Flow's sheet drags a display copy and commits the move when
    // the finger lifts; the queue itself changes once, at the end.
    val displayItems = remember(queue.videos) {
        queue.videos.toMutableStateList()
    }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableIntStateOf(0) }
    var removedUndo by remember {
        mutableStateOf<Pair<TubeVideo, Int>?>(null)
    }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(removedUndo) {
        if (removedUndo != null) {
            delay(5000L)
            removedUndo = null
        }
    }
    val content: @Composable () -> Unit = {
        Column(
            if (inPane) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = queue.name.ifBlank { "Playlist queue" },
                        color = MhTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (currentIndex >= 0) {
                        // Flow's subtitle: the place in the queue,
                        // then how much stands after this video.
                        val afterSeconds = queue.videos
                            .drop(currentIndex + 1)
                            .sumOf {
                                TubeArtworkMatch
                                    .durationSeconds(it.durationText)
                                    .toLong()
                            }
                        val afterLabel = when {
                            afterSeconds >= 3600 ->
                                "${afterSeconds / 3600} hr " +
                                    "${(afterSeconds % 3600) / 60} min"
                            afterSeconds >= 60 ->
                                "${afterSeconds / 60} min"
                            else -> null
                        }
                        Text(
                            text = "${currentIndex + 1} / " +
                                "${queue.videos.size}" +
                                (afterLabel?.let {
                                    " \u2022 $it after this"
                                } ?: ""),
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
                TubeQueueModeToggle(
                    checked = shuffled,
                    icon = Icons.Rounded.Shuffle,
                    description = "Shuffle",
                    onClick = { onShuffleToggle(!shuffled) },
                )
                Spacer(Modifier.width(4.dp))
                TubeQueueModeToggle(
                    checked = repeatAll || loopVideo,
                    icon = if (loopVideo) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    description = when {
                        loopVideo -> "Repeat one"
                        repeatAll -> "Repeat all"
                        else -> "Repeat off"
                    },
                    onClick = onCycleRepeat,
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (inPane) {
                            Modifier.weight(1f)
                        } else {
                            Modifier.heightIn(max = 520.dp)
                        },
                    ),
                contentPadding =
                    androidx.compose.foundation.layout.PaddingValues(
                        top = 8.dp, bottom = 24.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(
                    displayItems,
                    key = { _, it -> "queue-sheet-" + it.videoId },
                ) { index, video ->
                    val isPlaying = video.videoId == currentVideoId
                    val isDragging = draggingId == video.videoId
                    TubeQueueRow(
                        video = video,
                        isPlaying = isPlaying,
                        isPlayed = currentIndex >= 0 &&
                            index < currentIndex,
                        modifier = Modifier
                            .animateItem()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffsetY
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                            }
                            .onSizeChanged {
                                if (it.height > 0) {
                                    rowHeightPx = it.height
                                }
                            },
                        dragHandleModifier = Modifier.pointerInput(
                            video.videoId,
                        ) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingId = video.videoId
                                    dragFrom = displayItems
                                        .indexOfFirst {
                                            it.videoId == video.videoId
                                        }
                                    dragOffsetY = 0f
                                },
                                onDragEnd = {
                                    val to = displayItems
                                        .indexOfFirst {
                                            it.videoId == video.videoId
                                        }
                                    if (dragFrom >= 0 && to >= 0 &&
                                        dragFrom != to
                                    ) {
                                        onMove(dragFrom, to)
                                    }
                                    draggingId = null
                                    dragFrom = -1
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragFrom = -1
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffsetY += amount.y
                                    val height = rowHeightPx
                                        .takeIf { it > 0 }
                                        ?: return@detectDragGesturesAfterLongPress
                                    var at = displayItems
                                        .indexOfFirst {
                                            it.videoId == video.videoId
                                        }
                                    while (dragOffsetY > height / 2 &&
                                        at in 0 until
                                        displayItems.lastIndex
                                    ) {
                                        displayItems.add(
                                            at + 1,
                                            displayItems.removeAt(at),
                                        )
                                        dragOffsetY -= height
                                        at += 1
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType
                                                .SegmentFrequentTick,
                                        )
                                    }
                                    while (dragOffsetY < -height / 2 &&
                                        at > 0
                                    ) {
                                        displayItems.add(
                                            at - 1,
                                            displayItems.removeAt(at),
                                        )
                                        dragOffsetY += height
                                        at -= 1
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType
                                                .SegmentFrequentTick,
                                        )
                                    }
                                },
                            )
                        },
                        onOpen = { onOpen(video) },
                        onRemove = if (isPlaying) {
                            null
                        } else {
                            {
                                removedUndo = video to index
                                onRemove(video)
                            }
                        },
                        onMoveUp = if (index > 0) {
                            { onMove(index, index - 1) }
                        } else {
                            null
                        },
                        onMoveDown = if (
                            index < displayItems.lastIndex
                        ) {
                            { onMove(index, index + 1) }
                        } else {
                            null
                        },
                    )
                }
            }
            // Flow announces the removal with an Undo; ours stands
            // at the sheet's foot for a few seconds.
            removedUndo?.let { (video, index) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Removed from queue",
                        color = MhTextPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Undo",
                        color = MhTubeAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onRestore(video, index)
                                removedUndo = null
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
    if (inPane) {
        content()
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
            ),
            containerColor = MhBg,
        ) { content() }
    }
}

/**
 * One queue row like Flow's: swipe towards the start removes it
 * (the playing row neither swipes nor leaves), a long press opens
 * the video's quick-actions sheet with Remove from queue at its
 * foot, the two-bar handle at the end drags it to a new place
 * after a hold, and move up/down stand as accessibility actions.
 * The playing row is card-coloured with Flow's equalizer mark on
 * its thumbnail and no duration; rows already played read dimmer.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun TubeQueueRow(
    video: TubeVideo,
    isPlaying: Boolean,
    isPlayed: Boolean,
    modifier: Modifier,
    dragHandleModifier: Modifier,
    onOpen: () -> Unit,
    onRemove: (() -> Unit)?,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
) {
    // Not saveable: a row brought back by Undo must not return
    // already swiped away and remove itself again.
    val swipeState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart &&
                onRemove != null
            ) {
                onRemove()
                true
            } else {
                false
            }
        },
    )
    var menuOpen by remember(video.videoId) { mutableStateOf(false) }
    var saveOpen by remember(video.videoId) { mutableStateOf(false) }
    val actions = buildList {
        listOf(
            "Move up" to onMoveUp,
            "Move down" to onMoveDown,
            "Remove from queue" to onRemove,
        ).forEach { (label, action) ->
            if (action != null) {
                add(
                    CustomAccessibilityAction(label) {
                        action()
                        true
                    },
                )
            }
        }
    }
    SwipeToDismissBox(
        state = swipeState,
        modifier = modifier
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .semantics { customActions = actions },
        enableDismissFromStartToEnd = false,
        gesturesEnabled = onRemove != null,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MhRedDark)
                    .padding(end = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = Color.White,
                )
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (isPlaying) MhCard else MhBg)
                .combinedClickable(
                    onClick = { onOpen() },
                    onLongClick = { menuOpen = true },
                )
                .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .width(112.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MhCard),
            ) {
                if (!video.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (isPlaying) {
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MhTubeAccent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = "Now playing",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else if (!video.durationText.isNullOrBlank()) {
                    Text(
                        text = video.durationText.orEmpty(),
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.8f))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = rememberTubeDisplayTitle(video),
                    color = if (isPlayed && !isPlaying) {
                        MhTextSecondary
                    } else {
                        MhTextPrimary
                    },
                    fontSize = 16.sp,
                    fontWeight = if (isPlaying) {
                        FontWeight.SemiBold
                    } else {
                        FontWeight.Medium
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (video.channelName.isNotBlank()) {
                    Text(
                        text = video.channelName,
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Flow's handle: two 3dp bars in a 20x28dp drawing,
            // standing in a 48dp touch box.
            Box(
                dragHandleModifier
                    .size(48.dp)
                    .semantics {
                        contentDescription = "Reorder queue item"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.size(width = 20.dp, height = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(
                        6.dp, Alignment.CenterVertically,
                    ),
                ) {
                    repeat(2) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    MhTextSecondary.copy(alpha = 0.8f),
                                ),
                        )
                    }
                }
            }
        }
    }
    if (menuOpen) {
        TubeVideoQuickActionsSheet(
            video = video,
            onDismiss = { menuOpen = false },
            onSave = {
                menuOpen = false
                saveOpen = true
            },
            onRemoveFromCollection = onRemove,
            removeFromCollectionLabel = onRemove?.let {
                "Remove from queue"
            },
        )
    }
    if (saveOpen) {
        TubeSaveSheet(video = video, onDismiss = { saveOpen = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TubeSleepTimerSheet(
    active: Boolean,
    endOfMedia: Boolean,
    triggerMs: Long,
    closeAppActive: Boolean,
    inPane: Boolean,
    endOfMediaLabel: String = "End of current video",
    onStart: (Int, Boolean) -> Unit,
    onEndOfMedia: (Boolean) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    var sliderValue by remember { mutableFloatStateOf(30f) }
    var customInput by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf(false) }
    var closeApp by remember {
        mutableStateOf(
            if (active) closeAppActive else TubeSettingsStore.sleepCloseApp,
        )
    }
    var remainingMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(active, triggerMs) {
        if (active && triggerMs > 0L) {
            while (true) {
                remainingMs =
                    (triggerMs - System.currentTimeMillis()).coerceAtLeast(0L)
                if (remainingMs == 0L) break
                delay(500L)
            }
        } else {
            remainingMs = 0L
        }
    }
    val content: @Composable () -> Unit = {
        Column(
            (if (inPane) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Bedtime, contentDescription = null,
                    tint = MhTubeAccent, modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "Sleep Timer", color = MhTextPrimary, fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (inPane) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close, contentDescription = "Close",
                            tint = MhTextPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            if (active) {
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MhCard)
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Rounded.Bedtime, contentDescription = null,
                        tint = MhTextPrimary, modifier = Modifier.size(28.dp),
                    )
                    Text(
                        "Stops in", color = MhTextSecondary, fontSize = 14.sp,
                    )
                    Text(
                        text = if (endOfMedia) {
                            endOfMediaLabel
                        } else {
                            tubeSleepCountdown(remainingMs)
                        },
                        color = MhTextPrimary,
                        fontSize = if (endOfMedia) 28.sp else 56.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
                if (closeApp) {
                    Text(
                        "App will close when timer ends",
                        color = MhTextSecondary, fontSize = 12.sp,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = {
                            onStart(sliderValue.roundToInt(), closeApp)
                        },
                        enabled = !endOfMedia,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MhCard,
                        ),
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Text("Reset", color = MhTextPrimary, fontSize = 14.sp)
                    }
                    Button(
                        onClick = {
                            onCancelTimer()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MhTubeAccent,
                        ),
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Text(
                            "Cancel Timer", color = Color.White,
                            fontSize = 14.sp,
                        )
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MhCard)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            sliderValue.roundToInt().toString(),
                            color = MhTubeAccent, fontSize = 56.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "min", color = MhTextSecondary, fontSize = 16.sp,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                    Slider(
                        value = sliderValue,
                        onValueChange = { value ->
                            sliderValue = value
                            if (customInput.isEmpty() ||
                                customInput.toIntOrNull() != null
                            ) {
                                customInput = value.roundToInt().toString()
                                inputError = false
                            }
                        },
                        valueRange = 5f..120f,
                        steps = 22,
                        colors = SliderDefaults.colors(
                            thumbColor = MhTubeAccent,
                            activeTrackColor = MhTubeAccent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "5 min", color = MhTextSecondary, fontSize = 11.sp,
                        )
                        Text(
                            "120 min", color = MhTextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(10, 15, 30, 45, 60, 90).forEach { minutes ->
                        val picked = sliderValue.roundToInt() == minutes
                        Box(
                            Modifier.weight(1f).height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (picked) MhTubeAccent else MhCard,
                                )
                                .clickable {
                                    sliderValue = minutes.toFloat()
                                    customInput = minutes.toString()
                                    inputError = false
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                minutes.toString(),
                                color = if (picked) {
                                    Color.White
                                } else {
                                    MhTextPrimary
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { text ->
                        customInput = text
                        inputError = false
                        val parsed = text.toIntOrNull()
                        if (parsed != null && parsed in 1..1440) {
                            sliderValue = parsed.toFloat().coerceIn(5f, 120f)
                        }
                    },
                    label = { Text("Custom time") },
                    supportingText = if (inputError) {
                        { Text("Enter a value between 1 and 1440") }
                    } else {
                        null
                    },
                    isError = inputError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                    ),
                    trailingIcon = {
                        Text(
                            "min", color = MhTextSecondary, fontSize = 14.sp,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        onEndOfMedia(closeApp)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MhCard,
                    ),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(
                        Icons.Rounded.Bedtime, contentDescription = null,
                        tint = MhTextPrimary, modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "End of song / video", color = MhTextPrimary,
                        fontSize = 14.sp,
                    )
                }
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MhCard)
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Close app when timer ends",
                            color = MhTextPrimary, fontSize = 14.sp,
                        )
                        Text(
                            "Exit app to preserve battery",
                            color = MhTextSecondary, fontSize = 12.sp,
                        )
                    }
                    Switch(
                        checked = closeApp,
                        onCheckedChange = { enabled ->
                            closeApp = enabled
                            TubeSettingsStore.setSleepCloseApp(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MhTubeAccent,
                        ),
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MhCard,
                        ),
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Text("Cancel", color = MhTextPrimary, fontSize = 14.sp)
                    }
                    Button(
                        onClick = {
                            val minutes = customInput.toIntOrNull()
                            when {
                                customInput.isNotEmpty() &&
                                    (minutes == null || minutes < 1 ||
                                        minutes > 1440) -> {
                                    inputError = true
                                }
                                customInput.isNotEmpty() && minutes != null -> {
                                    onStart(minutes, closeApp)
                                    onDismiss()
                                }
                                else -> {
                                    onStart(sliderValue.roundToInt(), closeApp)
                                    onDismiss()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MhTubeAccent,
                        ),
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Text("Start", color = Color.White, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (inPane) {
        content()
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
            ),
            containerColor = MhBg,
        ) { content() }
    }
}

private fun tubeSleepCountdown(ms: Long): String {
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

/** The chapters sheet: every chapter, its start, the current one marked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeChaptersSheet(
    chapters: List<TubeChapter>,
    positionMs: Long,
    inPane: Boolean = false,
    onPick: (TubeChapter) -> Unit,
    onDismiss: () -> Unit,
) {
    val current = chapters.lastOrNull { positionMs >= it.startSeconds * 1000 }
    // One content, two hosts (Flow): a bottom sheet on the small
    // screen, the supporting pane itself in the wide layout.
    val content: @Composable () -> Unit = {
        Column(if (inPane) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Chapters", color = MhTextPrimary, fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            if (inPane) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            items(chapters) { chapter ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPick(chapter) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val thumb = chapter.thumbnailUrl
                    if (!thumb.isNullOrBlank()) {
                        AsyncImage(
                            model = thumb, contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 72.dp, height = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MhCard),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            chapter.title,
                            color = if (chapter == current) {
                                MhTubeAccent
                            } else {
                                MhTextPrimary
                            },
                            fontSize = 14.sp,
                            fontWeight = if (chapter == current) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            fmtTime(chapter.startSeconds * 1000),
                            color = MhTextSecondary, fontSize = 12.sp,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        }
    }
    if (inPane) {
        content()
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MhBg,
        ) { content() }
    }
}

@Composable
private fun TubeWatchFailedActions(
    videoId: String,
    videoTitle: String = "",
    channelName: String = "",
    likeCountText: String?,
    dislikeCount: Long? = null,
    onSave: () -> Unit,
    onNote: () -> Unit,
    onPlayOn: () -> Unit,
    onDownload: () -> Unit = {},
    onBackground: () -> Unit = {},
    onShare: () -> Unit = {},
    onCopyLink: () -> Unit = {},
    onCopyAtTime: () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        TubeLikeDislikePill(
            videoId = videoId,
            likeCountText = likeCountText,
            dislikeCount = dislikeCount,
        ) {
            TubeReactionStore.toggle(
                videoId, TubeReaction.LIKE,
                TubeVideo(
                    videoId = videoId, title = videoTitle,
                    channelName = channelName, channelId = null,
                    thumbnailUrl = null, durationText = null,
                    viewCountText = null, publishedText = null,
                ),
            )
        }
        Spacer(Modifier.width(8.dp))
        val isSaved = TubePlaylistStore.contains(
            TubePlaylistStore.WATCH_LATER_ID, videoId,
        ) || TubePlaylistStore.videoPlaylists.any {
            TubePlaylistStore.contains(it.playlistId, videoId)
        }
        Button(
            onClick = onSave,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isSaved) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (isSaved) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = if (isSaved) {
                    Icons.Filled.Bookmark
                } else {
                    Icons.Outlined.BookmarkBorder
                },
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (isSaved) "Saved" else "Save", fontSize = 14.sp)
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onDownload,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Download,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Download", fontSize = 14.sp)
        }
        Spacer(Modifier.width(8.dp))
        val hasNote = TubeNoteStore.noteFor(TubeNoteKind.VIDEO, videoId) != null
        Button(
            onClick = onNote,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (hasNote) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (hasNote) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = if (hasNote) {
                    Icons.Filled.StickyNote2
                } else {
                    Icons.Outlined.StickyNote2
                },
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (hasNote) "Note" else "Add note", fontSize = 14.sp)
        }
        Spacer(Modifier.width(8.dp))
        TubeActionButton(Icons.Outlined.Headphones, "Background", onBackground)
        Spacer(Modifier.width(8.dp))
        TubeActionButton(Icons.Outlined.Share, "Share", onShare)
        Spacer(Modifier.width(8.dp))
        TubeActionButton(Icons.Outlined.Link, "Copy link", onCopyLink)
        Spacer(Modifier.width(8.dp))
        TubeActionButton(Icons.Outlined.Timer, "Copy at time", onCopyAtTime)
    }
}

private fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

private fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
    n >= 1_000 -> "%.1fK".format(n / 1_000.0)
    else -> "$n"
}

private fun formatViews(n: Long): String? = when {
    n <= 0 -> null
    n >= 1_000_000 -> "%.1fM views".format(n / 1_000_000.0)
    n >= 1_000 -> "%.1fK views".format(n / 1_000.0)
    else -> "$n views"
}

/**
 * The comments under the video (night queue 1): a preview of the first
 * comment, the full list on tap, then paging by token. A comment with
 * replies opens them in place (indented under it, paging by their own
 * token). Read-only — MH Tube signs into no YouTube account, so there
 * is no comment box and no reply-writing button pretending at one.
 */

/** One comment's opened replies, kept by comment id (watch page and Shorts sheet). */
internal data class TubeRepliesState(
    val replies: List<TubeComment> = emptyList(),
    val token: String? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val open: Boolean = false,
    val loaded: Boolean = false,
)
/** The orders the comments sheet offers (Flow's chips, in its order). */
internal enum class TubeCommentSort(val label: String) {
    TOP("Top"),
    NEWEST("Newest"),
    OLDEST("Oldest"),
    TIMED("Timed"),
}

/**
 * The comments preview under the video (Flow): "Comments · count"
 * and the first comment in a compact box; a tap opens the comments
 * sheet. Read-only — MH Tube signs into no YouTube account, so
 * there is no comment box pretending at one.
 */
@Composable
private fun TubeCommentsSection(
    comments: List<TubeComment>,
    countText: String?,
    loading: Boolean,
    failed: Boolean,
    onExpand: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable { onExpand() }
            .padding(12.dp),
    ) {
        Text(
            text = listOfNotNull("Comments", countText?.replace("Comments","")?.trim()?.takeIf { it.isNotBlank() })
                .joinToString(" · "),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        when {
            failed && comments.isEmpty() -> {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Comments could not be loaded.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = MhBg),
                ) {
                    Text("Retry", color = MhTextPrimary, fontSize = 14.sp)
                }
            }
            comments.isEmpty() && loading -> {
                Spacer(Modifier.height(8.dp))
                CircularProgressIndicator(
                    color = MhTubeAccent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                )
            }
            comments.isEmpty() -> {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Add a comment...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                Spacer(Modifier.height(12.dp))
                val first = comments.first()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!first.authorAvatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = first.authorAvatarUrl,
                            contentDescription = first.authorName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(24.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    } else {
                        Box(
                            Modifier.size(24.dp).clip(CircleShape).background(MhBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = first.authorName.trim().firstOrNull()?.uppercase() ?: "?",
                                color = MhTextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = first.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Where Timed places a comment, in seconds: YouTube's own time for it, or the first time its text points at. */
internal fun tubeCommentTimedSeconds(comment: TubeComment): Long? {
    comment.timedAtMs?.let { return it / 1_000L }
    val match = TUBE_TIMESTAMP_RE.find(comment.text) ?: return null
    val hours = match.groupValues[1].toLongOrNull() ?: 0L
    val minutes = match.groupValues[2].toLongOrNull() ?: return null
    val seconds = match.groupValues[3].toLongOrNull() ?: return null
    return hours * 3_600L + minutes * 60L + seconds
}

private val TUBE_TIMESTAMP_RE = Regex("""\b(?:(\d+):)?([0-5]?\d):([0-5]\d)\b""")

/** The printed like count as a number, for ordering ties the way Flow does. */
private fun tubeLikeCountValue(text: String): Long {
    val cleaned = text.trim().replace(",", "")
    if (cleaned.isEmpty()) return 0L
    val multiplier = when (cleaned.last().uppercaseChar()) {
        'K' -> 1_000L
        'M' -> 1_000_000L
        'B' -> 1_000_000_000L
        else -> 1L
    }
    val number = cleaned.dropLast(if (multiplier == 1L) 0 else 1).toDoubleOrNull() ?: return 0L
    return (number * multiplier).toLong()
}

/**
 * The comments with a timestamp, latest position first, the most
 * liked first at the same position (Flow's Timed order). Times past
 * the end of the video go once the length is known — YouTube marks
 * those as positions too.
 */
internal fun tubeTimedCommentsInOrder(
    comments: List<TubeComment>,
    durationMs: Long,
): List<TubeComment> =
    comments
        .mapNotNull { comment ->
            tubeCommentTimedSeconds(comment)
                ?.takeIf { durationMs <= 0L || it * 1_000L <= durationMs }
                ?.let { seconds -> comment to seconds }
        }
        .sortedWith(
            compareByDescending<Pair<TubeComment, Long>> { it.second }
                .thenByDescending { tubeLikeCountValue(it.first.likeCountText) },
        )
        .map { it.first }

private fun tubeFormatClock(totalSeconds: Long): String {
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/**
 * The comments sheet (Flow's, read from its code 2026-12-18): the
 * "Comments" title with the section's own total and a close button,
 * the Top / Newest / Oldest / Timed chips under it — Top and
 * Newest under the names YouTube's sort menu sent, once it has —
 * the "Follow the video" switch while Timed is picked, then the
 * list. Oldest says how far it reached when it stopped early.
 * While following, Timed shows the comments the video has reached,
 * latest first with the newest lit, and a row naming when the next
 * one comes; not following, it reads in playback order. Paging is
 * automatic except in Timed, where Load more reads more orders —
 * only a few comments in a hundred carry a timestamp, so following
 * the list's end could walk a whole comment section.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeCommentsSheet(
    comments: List<TubeComment>,
    countText: String?,
    loading: Boolean,
    failed: Boolean,
    sort: TubeCommentSort,
    sortOptions: List<TubeCommentSortOption>,
    oldestCapped: Boolean,
    hasMore: Boolean,
    positionMs: Long,
    durationMs: Long,
    onSort: (TubeCommentSort) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onSeekMs: (Long) -> Unit,
    repliesByComment: Map<String, TubeRepliesState>,
    onToggleReplies: (TubeComment) -> Unit,
    onLoadMoreReplies: (TubeComment) -> Unit,
    onRetryReplies: (TubeComment) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    onDismiss: () -> Unit,
    inFullscreenPanel: Boolean = false,
    inPane: Boolean = false,
) {
    val visible = remember(comments, sort, durationMs) {
        when (sort) {
            TubeCommentSort.TOP, TubeCommentSort.NEWEST -> comments
            TubeCommentSort.OLDEST -> {
                val (pinned, rest) = comments.partition { it.isPinned }
                pinned + rest.asReversed()
            }
            TubeCommentSort.TIMED -> tubeTimedCommentsInOrder(comments, durationMs)
        }
    }
    val following = sort == TubeCommentSort.TIMED && TubeSettingsStore.timedCommentsFollow
    val anchor = if (following) {
        visible.indexOfFirst {
            (tubeCommentTimedSeconds(it) ?: Long.MAX_VALUE) * 1_000L <= positionMs
        }
    } else {
        -1
    }
    val shown = when {
        sort != TubeCommentSort.TIMED -> visible
        following -> if (anchor < 0) emptyList() else visible.subList(anchor, visible.size)
        else -> visible.asReversed()
    }
    val nextTimedSeconds = if (following) {
        when {
            anchor < 0 -> visible.lastOrNull()
            else -> visible.getOrNull(anchor - 1)
        }?.let { tubeCommentTimedSeconds(it) }
    } else {
        null
    }
    val listState = rememberLazyListState()
    var followPausedUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                // Reading holds following off, so the list never
                // moves under the viewer's thumb (Flow: 5 seconds).
                if (!scrolling) followPausedUntil = SystemClock.elapsedRealtime() + 5_000L
            }
    }
    LaunchedEffect(anchor, following) {
        if (following && anchor >= 0 &&
            SystemClock.elapsedRealtime() >= followPausedUntil
        ) {
            runCatching { listState.animateScrollToItem(0) }
        }
    }
    LaunchedEffect(sort) { runCatching { listState.scrollToItem(0) } }
    val latestOnLoadMore = rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, sort, hasMore, loading) {
        if (sort == TubeCommentSort.TIMED || !hasMore) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3
        }.distinctUntilChanged().collectLatest { nearEnd ->
            if (nearEnd) latestOnLoadMore.value()
        }
    }

    // One content, three hosts (Flow): the small screen raises it
    // as a bottom sheet; fullscreen slides it in as the right
    // drawer; the wide layout stands it in the supporting pane —
    // either way the video stays visible beside it.
    val content: @Composable () -> Unit = {
        Column(
            if (inFullscreenPanel || inPane) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxWidth().heightIn(max = 640.dp)
            },
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Comments",
                        color = MhTextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    val total = countText?.replace("Comments", "")?.trim()
                        ?.takeIf { it.isNotBlank() }
                    if (total != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = total,
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).clickable { onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MhTextPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(top = 2.dp, bottom = 6.dp),
                ) {
                    TubeCommentSort.entries.forEachIndexed { index, filter ->
                        val menuIndex = when (filter) {
                            TubeCommentSort.TOP -> 0
                            TubeCommentSort.NEWEST -> 1
                            else -> null
                        }
                        val offered = when {
                            filter == TubeCommentSort.TIMED -> true
                            sortOptions.isEmpty() -> true
                            menuIndex == null -> sortOptions.size > 1
                            else -> menuIndex < sortOptions.size
                        }
                        if (!offered) return@forEachIndexed
                        if (index > 0) Spacer(Modifier.width(8.dp))
                        val label = menuIndex
                            ?.let { sortOptions.getOrNull(it)?.title?.takeIf { t -> t.isNotBlank() } }
                            ?: filter.label
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (sort == filter) MhTubeAccent else MhCard)
                                .clickable { onSort(filter) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = label,
                                color = if (sort == filter) Color.White else MhTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (sort == filter) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Normal
                                },
                            )
                        }
                    }
                }
                if (sort == TubeCommentSort.OLDEST && oldestCapped) {
                    Text(
                        text = if (comments.size == 1) {
                            "Oldest of the latest 1 comment"
                        } else {
                            "Oldest of the latest ${comments.size} comments"
                        },
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }
            if (sort == TubeCommentSort.TIMED) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            TubeSettingsStore.setTimedCommentsFollow(
                                !TubeSettingsStore.timedCommentsFollow,
                            )
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Follow the video",
                        color = MhTextPrimary,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = TubeSettingsStore.timedCommentsFollow,
                        onCheckedChange = { TubeSettingsStore.setTimedCommentsFollow(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MhTubeAccent,
                        ),
                    )
                }
            }
            HorizontalDivider(color = MhCard)
            when {
                loading && comments.isEmpty() -> {
                    Column(Modifier.padding(16.dp)) {
                        repeat(6) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape).background(MhCard),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Box(
                                        Modifier.width(100.dp).height(12.dp)
                                            .clip(RoundedCornerShape(4.dp)).background(MhCard),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Box(
                                        Modifier.fillMaxWidth().height(12.dp)
                                            .clip(RoundedCornerShape(4.dp)).background(MhCard),
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        Modifier.width(200.dp).height(12.dp)
                                            .clip(RoundedCornerShape(4.dp)).background(MhCard),
                                    )
                                }
                            }
                        }
                    }
                }
                failed && comments.isEmpty() -> {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Comments could not be loaded.",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                        ) {
                            Text("Retry", color = MhTextPrimary, fontSize = 14.sp)
                        }
                    }
                }
                visible.isEmpty() && !following -> {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (sort == TubeCommentSort.TIMED) {
                                "No comments with a timestamp yet"
                            } else {
                                "No comments yet"
                            },
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                        )
                        if (sort == TubeCommentSort.TIMED && hasMore) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = onLoadMore,
                                enabled = !loading,
                                colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                            ) {
                                Text(
                                    text = if (loading) "Loading" else "Load more comments",
                                    color = MhTextPrimary,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = if (inFullscreenPanel || inPane) {
                            Modifier.fillMaxWidth().weight(1f)
                        } else {
                            Modifier.fillMaxWidth().heightIn(max = 460.dp)
                        },
                    ) {
                        itemsIndexed(
                            items = shown,
                            key = { _, comment -> "${sort.name}_${comment.commentId}" },
                        ) { index, comment ->
                            Box(
                                Modifier.fillMaxWidth()
                                    .background(
                                        if (following && index == 0) MhCard else Color.Transparent,
                                    )
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                TubeCommentRow(
                                    comment, onOpenChannel, repliesByComment,
                                    onToggleReplies, onLoadMoreReplies, onRetryReplies,
                                )
                            }
                        }
                        if (following) {
                            item(key = "timed_next") {
                                val next = nextTimedSeconds
                                Box(
                                    Modifier.fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MhCard)
                                        .then(
                                            if (next != null) {
                                                Modifier.clickable { onSeekMs(next * 1_000L) }
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = when {
                                            next == null ->
                                                "No more timed comments in this video"
                                            shown.isEmpty() ->
                                                "Comments about what you're watching show up " +
                                                    "here as the video plays. The next one is " +
                                                    "at ${tubeFormatClock(next)}."
                                            else ->
                                                "Next comment at ${tubeFormatClock(next)}"
                                        },
                                        color = MhTextSecondary,
                                        fontSize = 14.sp,
                                    )
                                }
                            }
                        }
                        if (sort == TubeCommentSort.TIMED) {
                            if (loading) {
                                item(key = "timed_loading") {
                                    Box(
                                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            color = MhTubeAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            } else if (hasMore) {
                                item(key = "timed_load_more") {
                                    Box(
                                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Button(
                                            onClick = onLoadMore,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MhCard,
                                            ),
                                        ) {
                                            Text(
                                                "Load more comments",
                                                color = MhTextPrimary,
                                                fontSize = 14.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (hasMore && loading) {
                            item(key = "loading_more") {
                                Box(
                                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        color = MhTubeAccent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                }
                        }
                        item(key = "sheet_bottom") { Spacer(Modifier.height(32.dp)) }
                    }
                }
            }
        }
    }
    if (inPane) {
        content()
    } else if (inFullscreenPanel) {
        TubeFullscreenDrawer(onDismiss) { content() }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MhBg,
            shape = RoundedCornerShape(0.dp),
        ) { content() }
    }
}

/** One comment: avatar, author and time, the text, its printed counts, and its replies when opened. */
@Composable
internal fun TubeCommentRow(
    comment: TubeComment,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    repliesByComment: Map<String, TubeRepliesState>,
    onToggleReplies: (TubeComment) -> Unit,
    onLoadMoreReplies: (TubeComment) -> Unit,
    onRetryReplies: (TubeComment) -> Unit,
    depth: Int = 0,
) {
    val repliesState = repliesByComment[comment.commentId]
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .size(if (depth == 0) 36.dp else 28.dp)
                    .clip(CircleShape)
                    .background(MhCard)
                    .then(
                        comment.authorChannelId?.takeIf { it.isNotBlank() }?.let { channelId ->
                            Modifier.clickable { onOpenChannel(channelId, comment.authorName) }
                        } ?: Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (!comment.authorAvatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = comment.authorAvatarUrl,
                        contentDescription = comment.authorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = comment.authorName.trim().firstOrNull()?.uppercase() ?: "?",
                        color = MhTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = listOfNotNull(
                        comment.authorName.takeIf { it.isNotBlank() },
                        comment.publishedText.takeIf { it.isNotBlank() },
                        if (comment.isPinned) "Pinned" else null,
                    ).joinToString(" • "),
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                var commentTranslation by remember(comment.commentId) {
                    mutableStateOf<TubeTranslation?>(null)
                }
                Text(
                    text = commentTranslation?.text ?: comment.text,
                    color = MhTextPrimary,
                    fontSize = 14.sp,
                )
                TubeTranslateLink(
                    text = comment.text,
                    translation = commentTranslation,
                    onTranslation = { commentTranslation = it },
                )
                // The reply count is the open/close button when the
                // replies can be opened; without a token it stays a
                // printed count, never a button that does nothing.
                val canOpenReplies = comment.repliesContinuation != null && depth < 2
                val counts = listOfNotNull(
                    comment.likeCountText.takeIf { it.isNotBlank() }?.let { "$it likes" },
                    comment.replyCountText.takeIf { it.isNotBlank() && !canOpenReplies },
                ).joinToString(" • ")
                if (counts.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = counts,
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                    )
                }
                if (canOpenReplies) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (repliesState?.open == true) {
                            "Hide replies"
                        } else {
                            comment.replyCountText.takeIf { it.isNotBlank() } ?: "View replies"
                        },
                        color = MhTubeAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onToggleReplies(comment) },
                    )
                }
            }
        }
        if (repliesState?.open == true) {
            Column(Modifier.fillMaxWidth().padding(start = 46.dp, top = 10.dp)) {
                repliesState.replies.forEach { reply ->
                    TubeCommentRow(
                        reply, onOpenChannel, repliesByComment,
                        onToggleReplies, onLoadMoreReplies, onRetryReplies,
                        depth = depth + 1,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                when {
                    repliesState.loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = MhTubeAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Loading replies",
                                color = MhTextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                    repliesState.failed -> {
                        Text(
                            text = "Replies could not be loaded.",
                            color = MhTextSecondary,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { onRetryReplies(comment) },
                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                        ) {
                            Text("Retry", color = MhTextPrimary, fontSize = 14.sp)
                        }
                    }
                    repliesState.loaded && repliesState.replies.isEmpty() -> {
                        Text(
                            text = "No replies to show.",
                            color = MhTextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                    repliesState.token != null -> {
                        Button(
                            onClick = { onLoadMoreReplies(comment) },
                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                        ) {
                            Text("Load more replies", color = MhTextPrimary, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Translate" under a comment in another language (Flow): shown
 * only when Android's on-device language detector is sure the text
 * is none of the viewer's languages — under every comment where
 * Android cannot tell (before Android 10). A tap hands the text to
 * the viewer's translator app: Android's Translate action first,
 * the text-processing action most translators register as the
 * fallback, a chooser when several take it, and a plain word when
 * none does. When Translate is set to the viewer's own server
 * (Settings > Language & region), the comment translates in place
 * instead: "Translating…" while it runs, then "Show original" beside
 * "Translated by <host>".
 */
@Composable
private fun TubeTranslateLink(
    text: String,
    translation: TubeTranslation?,
    onTranslation: (TubeTranslation?) -> Unit,
) {
    val context = LocalContext.current
    if (translation != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Show original",
                color = MhTubeAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onTranslation(null) }
                    .padding(vertical = 4.dp),
            )
            Text(
                text = "Translated by ${translation.host}",
                color = MhTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        return
    }
    if (text.isBlank()) return
    var foreign by remember(text) {
        mutableStateOf(if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) true else null)
    }
    if (foreign == null) {
        LaunchedEffect(text) {
            foreign = withContext(Dispatchers.Default) {
                tubeIsForeignText(context.applicationContext, text)
            }
        }
    }
    if (foreign != true) return
    var loading by remember(text) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Text(
        text = if (loading) "Translating\u2026" else "Translate",
        color = MhTubeAccent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable {
                if (!loading) {
                    scope.launch {
                        loading = true
                        try {
                            tubeTranslateOrHandOff(context, text)
                                ?.let(onTranslation)
                        } finally {
                            loading = false
                        }
                    }
                }
            }
            .padding(vertical = 4.dp),
    )
}

/**
 * Translate on a comment or description (Flow): in place through the
 * viewer's server, or handed to their translator app. Returns the
 * translation to show, or null when the text went to an app or the
 * server failed (already said).
 */
private suspend fun tubeTranslateOrHandOff(
    context: Context,
    text: String,
): TubeTranslation? = when (val result = tubeTranslateText(text)) {
    is TubeTranslationResult.Done -> result.translation
    TubeTranslationResult.NoServer -> {
        tubeOpenTranslator(context, text)
        null
    }
    is TubeTranslationResult.Failed -> {
        android.widget.Toast.makeText(
            context,
            "${result.host} couldn't translate this",
            android.widget.Toast.LENGTH_LONG,
        ).show()
        null
    }
}

private val tubeForeignCache = android.util.LruCache<String, Boolean>(1_000)

/** Whether [text] is in a language the viewer does not use; unsure counts as not foreign. */
private fun tubeIsForeignText(context: Context, text: String): Boolean {
    tubeForeignCache.get(text)?.let { return it }
    val foreign = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        true
    } else {
        val classifier = context.getSystemService(TextClassificationManager::class.java)
            ?.textClassifier
        val language = classifier?.let {
            runCatching {
                it.detectLanguage(TextLanguage.Request.Builder(text).build())
            }.getOrNull()
        }
        if (language == null) {
            false
        } else {
            val hypotheses = (0 until language.localeHypothesisCount).map { index ->
                val locale = language.getLocale(index)
                locale.language to language.getConfidenceScore(locale)
            }
            val viewer = buildSet {
                val app = context.resources.configuration.locales
                for (i in 0 until app.size()) add(tubeBaseLanguage(app.get(i).language))
                val system = android.content.res.Resources.getSystem()
                    .configuration.locales
                for (i in 0 until system.size()) add(tubeBaseLanguage(system.get(i).language))
            }.filter { it.isNotEmpty() }.toSet()
            val best = hypotheses.maxByOrNull { it.second }
            best != null && best.second >= 0.5f &&
                tubeBaseLanguage(best.first).isNotEmpty() &&
                tubeBaseLanguage(best.first) !in viewer
        }
    }
    tubeForeignCache.put(text, foreign)
    return foreign
}

/** "pt-BR" and "pt" are one language here; Java still spells Hebrew, Indonesian and Yiddish the old way. */
private fun tubeBaseLanguage(tag: String): String =
    when (val base = tag.substringBefore('-').substringBefore('_').lowercase()) {
        "iw" -> "he"
        "in" -> "id"
        "ji" -> "yi"
        "und" -> ""
        else -> base
    }

/** Hands [text] to the viewer's translator app, or says there is none. */
private fun tubeOpenTranslator(context: Context, text: String) {
    val packageManager = context.packageManager
    fun activitiesFor(intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent, PackageManager.ResolveInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }
    var intent: Intent? = null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val translate = Intent(Intent.ACTION_TRANSLATE).putExtra(Intent.EXTRA_TEXT, text)
        if (activitiesFor(translate).isNotEmpty()) intent = translate
    }
    if (intent == null) {
        val process = Intent(Intent.ACTION_PROCESS_TEXT)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
            .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
        val apps = activitiesFor(process)
            .filter { it.activityInfo.packageName != context.packageName }
        intent = when (apps.size) {
            0 -> null
            1 -> process.setClassName(
                apps[0].activityInfo.packageName, apps[0].activityInfo.name,
            )
            else -> Intent.createChooser(process, "Translate with")
        }
    }
    val started = intent != null && try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
    if (!started) {
        android.widget.Toast.makeText(
            context,
            "No translator app found. You can add your own server in " +
                "Settings \u203a Language & region.",
            android.widget.Toast.LENGTH_LONG,
        ).show()
    }
}

/**
 * Flow's fullscreen side drawer: slides in from the right edge at
 * 42% of the width capped at 420dp, never under 240dp or half the
 * window when that is smaller, full height, over the still-playing
 * video. It drags with the finger and closes when let go past 38%
 * of its width or flung toward its edge faster than Flow's tuned
 * 900px/s at density 3, scaled; otherwise it springs back. Opening
 * rides the motion scheme's default spatial spring, closing the
 * fast one. A tap on the video side or Back closes it too.
 */
@Composable
private fun TubeFullscreenDrawer(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Flow's side panel width: the preset's share, capped at
        // 420dp scaled by its share of Default, floored at 240dp
        // or half the window when that is smaller.
        val fraction = TubeSettingsStore.sidePanelFraction
        val cap = 420.dp * (fraction / 0.42f)
        val drawerWidth = maxOf(
            minOf(maxWidth * fraction, cap),
            minOf(240.dp, maxWidth * 0.5f),
        )
        val density = LocalDensity.current
        val drawerWidthPx = with(density) { drawerWidth.toPx() }
        val offsetPx = remember { Animatable(drawerWidthPx) }
        val scope = rememberCoroutineScope()
        // Flow's expressive motion scheme springs at their published
        // values (default spatial 0.8/380, fast spatial 0.6/800);
        // our stable Material3 has no motionScheme API yet.
        val openSpec = androidx.compose.animation.core.spring<Float>(
            dampingRatio = 0.8f, stiffness = 380f,
        )
        val closeSpec = androidx.compose.animation.core.spring<Float>(
            dampingRatio = 0.6f, stiffness = 800f,
        )
        LaunchedEffect(drawerWidthPx) {
            offsetPx.updateBounds(0f, drawerWidthPx)
            offsetPx.animateTo(0f, openSpec)
        }
        fun closeDrawer() {
            scope.launch {
                offsetPx.animateTo(drawerWidthPx, closeSpec)
                onDismiss()
            }
        }
        BackHandler { closeDrawer() }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .offset { IntOffset(offsetPx.value.roundToInt(), 0) }
                .width(drawerWidth)
                .fillMaxHeight()
                .background(MhBg)
                .pointerInput(Unit) { detectTapGestures { } }
                .pointerInput(drawerWidthPx) {
                    if (drawerWidthPx <= 0f) return@pointerInput
                    val closeVelocity = 900f * (density.density / 3f)
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            velocityTracker.addPointerInputChange(change)
                            change.consume()
                            scope.launch {
                                offsetPx.snapTo(
                                    (offsetPx.value + dragAmount)
                                        .coerceIn(0f, drawerWidthPx),
                                )
                            }
                        },
                        onDragCancel = {
                            velocityTracker.resetTracking()
                            scope.launch {
                                offsetPx.animateTo(0f, openSpec)
                            }
                        },
                        onDragEnd = {
                            val velocityX =
                                velocityTracker.calculateVelocity().x
                            velocityTracker.resetTracking()
                            if (velocityX > closeVelocity ||
                                offsetPx.value > drawerWidthPx * 0.38f
                            ) {
                                closeDrawer()
                            } else {
                                scope.launch {
                                    offsetPx.animateTo(0f, openSpec)
                                }
                            }
                        },
                    )
                },
        ) { content() }
    }
}

/**
 * The description (Flow's sheet): "Description" header with close,
 * the title, views and date, channel and like count when known, then
 * the video's own words — timestamps in the text seek, links open.
 * Bottom sheet on the small screen, right drawer in fullscreen.
 * The header carries Flow's translate and copy buttons: translate
 * sends title and description together (in place through the
 * viewer's server, or to their translator app), copy puts the
 * description on the clipboard. Factoid cards, the collapsed body card, hashtag row and the
 * channel card stand at Flow's measures. Named gaps vs Flow:
 * music/disclosure sections and rich video cards inside the text
 * are not read yet; hashtag taps open YouTube's hashtag page
 * outside instead of an in-app search; colours are brand, not
 * artwork tint.
 */
/** Flow's description section row: title, subtitle, chevron. */
@Composable
private fun TubeDescriptionSectionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = MhTextSecondary,
                fontSize = 12.sp,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MhTextSecondary,
        )
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)
@Composable
private fun TubeDescriptionSheet(
    title: String,
    viewsText: String?,
    publishedText: String?,
    likeCountText: String?,
    factoids: List<TubeDescriptionFactoid>,
    descChannel: TubeDescriptionChannel?,
    onOpenDescChannel: (String, String) -> Unit,
    descMusic: TubeDescriptionMusic? = null,
    descDisclosure: TubeDescriptionDisclosure? = null,
    descAttributed: TubeDescriptionDisclosure? = null,
    chapterCount: Int = 0,
    onChaptersClick: (() -> Unit)? = null,
    noteText: String? = null,
    onEditNote: (() -> Unit)? = null,
    tags: List<String> = emptyList(),
    onHashtagClick: ((String) -> Unit)? = null,
    onOpenSongVideo: (String, String) -> Unit = { _, _ -> },
    onOpenVideoAt: (String, String, Long) -> Unit = { id, title, _ ->
        onOpenSongVideo(id, title)
    },
    onOpenSongChannel: (String, String) -> Unit = { _, _ -> },
    onOpenSongPlaylist: (String, String) -> Unit = { _, _ -> },
    description: String,
    artworkUrl: String? = null,
    ownVideoId: String = "",
    inFullscreenPanel: Boolean,
    inPane: Boolean = false,
    onSeekMs: (Long) -> Unit,
    onDismiss: () -> Unit,
    onTranscriptClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    // Flow tints the description cards from the video artwork.
    val artwork = rememberTubeArtworkColors(artworkUrl)
    val cardColor = artwork?.container ?: MhCard
    var translated by remember(title, description) {
        mutableStateOf<TubeTitledTranslation?>(null)
    }
    var translating by remember(title, description) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val content: @Composable () -> Unit = {
        Column(
            if (inFullscreenPanel || inPane) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxWidth().heightIn(max = 640.dp)
            },
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Description",
                    color = MhTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable {
                        if (translated != null) {
                            translated = null
                        } else if (!translating) {
                            scope.launch {
                                translating = true
                                try {
                                    translated = tubeTranslateOrHandOff(
                                        context,
                                        tubeTitledText(title, description),
                                    )?.splitTitle()
                                } finally {
                                    translating = false
                                }
                            }
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Translate,
                        contentDescription = if (translated != null) {
                            "Show original"
                        } else {
                            "Translate title and description"
                        },
                        tint = if (translated != null) {
                            MhTubeAccent
                        } else {
                            MhTextPrimary
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable {
                        val clipboard = context.getSystemService(
                            Context.CLIPBOARD_SERVICE,
                        ) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(
                            android.content.ClipData.newPlainText(
                                "description", description,
                            ),
                        )
                        android.widget.Toast.makeText(
                            context,
                            "Description copied to clipboard",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy description",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = translated?.title?.takeIf { it.isNotBlank() } ?: title,
                    color = MhTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                translated?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Translated by ${it.host}",
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                    )
                }
                // Flow's figures: the server's factoids, else
                // likes / views / date from what is known.
                val stats = factoids.ifEmpty {
                    listOfNotNull(
                        likeCountText?.takeIf { it.isNotBlank() }
                            ?.let { TubeDescriptionFactoid(it, "Likes") },
                        viewsText?.takeIf { it.isNotBlank() }
                            ?.let { TubeDescriptionFactoid(it, "Views") },
                        publishedText?.takeIf { it.isNotBlank() }
                            ?.let { TubeDescriptionFactoid(it, "Uploaded") },
                    )
                }
                if (stats.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        stats.forEach { factoid ->
                            Column(
                                Modifier.weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(cardColor)
                                    .padding(vertical = 14.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = factoid.value,
                                    color = MhTextPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = factoid.label,
                                    color = MhTextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                val shownDescription =
                    translated?.body?.takeIf { it.isNotBlank() } ?: description
                // Flow's body card: 16dp padding, text collapsed to
                // 6 lines, See more/less only when something hides.
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardColor)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (shownDescription.isBlank()) {
                        Text(
                            text = "No description for this video.",
                            color = MhTextSecondary,
                            fontSize = 16.sp,
                        )
                    } else {
                        // Flow's blocks: a video link ending its line
                        // lifts out into a card; collapsed shows up
                        // to the first text block, See more the rest.
                        val blocks = remember(
                            shownDescription, ownVideoId, descAttributed,
                            translated,
                        ) {
                            val rich = descAttributed?.takeIf {
                                translated == null &&
                                    !it.body.isNullOrBlank()
                            }
                            if (rich != null) {
                                tubeRichDescriptionBlocks(rich, ownVideoId)
                            } else {
                                tubeDescriptionBlocks(
                                    shownDescription, ownVideoId,
                                )
                            }
                        }
                        var bodyExpanded by remember(shownDescription) {
                            mutableStateOf(false)
                        }
                        var bodyOverflowed by remember(shownDescription) {
                            mutableStateOf(false)
                        }
                        val collapsedCount = blocks.indexOfFirst {
                            it is TubeDescBlock.Text
                        } + 1
                        val shownBlocks = if (bodyExpanded ||
                            collapsedCount == 0
                        ) {
                            blocks
                        } else {
                            blocks.take(collapsedCount)
                        }
                        shownBlocks.forEach { block ->
                            when (block) {
                                is TubeDescBlock.Text -> {
                                    val annotated = remember(block) {
                                        val rich = block.rich
                                        if (rich != null) {
                                            tubeDisclosureText(
                                                rich,
                                                block.richStart,
                                                block.richStart +
                                                    block.text.length,
                                            )
                                        } else {
                                            tubeDescriptionText(block.text)
                                        }
                                    }
                                    ClickableText(
                                        text = annotated,
                                        style = TextStyle(
                                            color = MhTextPrimary,
                                            fontSize = 16.sp,
                                            lineHeight = 24.sp,
                                        ),
                                        maxLines = if (bodyExpanded) {
                                            Int.MAX_VALUE
                                        } else {
                                            6
                                        },
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { result ->
                                            if (result.hasVisualOverflow) {
                                                bodyOverflowed = true
                                            }
                                        },
                                        onClick = { offset ->
                                            annotated.getStringAnnotations(
                                                "seek", offset, offset,
                                            ).firstOrNull()?.item
                                                ?.toLongOrNull()
                                                ?.let { onSeekMs(it * 1_000L) }
                                            annotated.getStringAnnotations(
                                                "video", offset, offset,
                                            ).firstOrNull()?.item
                                                ?.let { id ->
                                                    val start = annotated
                                                        .getStringAnnotations(
                                                            "videoStart",
                                                            offset, offset,
                                                        ).firstOrNull()?.item
                                                        ?.toLongOrNull() ?: 0L
                                                    onOpenVideoAt(
                                                        id, "", start * 1_000L,
                                                    )
                                                }
                                            annotated.getStringAnnotations(
                                                "channel", offset, offset,
                                            ).firstOrNull()?.item
                                                ?.let { id ->
                                                    onOpenSongChannel(id, "")
                                                }
                                            annotated.getStringAnnotations(
                                                "hashtag", offset, offset,
                                            ).firstOrNull()?.item
                                                ?.let { tag ->
                                                    onHashtagClick?.invoke(tag)
                                                }
                                            annotated.getStringAnnotations(
                                                "url", offset, offset,
                                            ).firstOrNull()?.item
                                                ?.let { url ->
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(
                                                                Intent.ACTION_VIEW,
                                                                android.net.Uri
                                                                    .parse(url),
                                                            ),
                                                        )
                                                    }
                                                }
                                        },
                                    )
                                }
                                is TubeDescBlock.VideoCard -> {
                                    // Flow's card: 12dp padding and
                                    // gaps, 96dp thumbnail, title over
                                    // the source line.
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MhBg)
                                            .clickable {
                                                onOpenVideoAt(
                                                    block.videoId,
                                                    block.title,
                                                    block.startSeconds *
                                                        1_000L,
                                                )
                                            }
                                            .padding(12.dp),
                                        verticalAlignment =
                                            Alignment.CenterVertically,
                                        horizontalArrangement =
                                            Arrangement.spacedBy(12.dp),
                                    ) {
                                        AsyncImage(
                                            model = "https://i.ytimg.com/vi/" +
                                                block.videoId +
                                                "/hqdefault.jpg",
                                            contentDescription = null,
                                            contentScale =
                                                androidx.compose.ui.layout
                                                    .ContentScale.Crop,
                                            modifier = Modifier.width(96.dp)
                                                .aspectRatio(16f / 9f)
                                                .clip(
                                                    RoundedCornerShape(8.dp),
                                                ),
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = block.title,
                                                color = MhTextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "YouTube",
                                                color = MhTextSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (bodyOverflowed || bodyExpanded ||
                            shownBlocks.size < blocks.size
                        ) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = { bodyExpanded = !bodyExpanded },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (bodyExpanded) "See less"
                                    else "See more",
                                )
                            }
                        }
                    }
                }
                // Flow's hashtag row: at most five, accent, labelLarge.
                val hashtags = remember(description) {
                    Regex("#\\w+").findAll(description)
                        .map { it.value }.distinct().take(5).toList()
                }
                if (hashtags.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        hashtags.forEach { tag ->
                            Text(
                                text = tag,
                                color = MhTubeAccent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = if (onHashtagClick == null) {
                                    Modifier
                                } else {
                                    Modifier.clip(CircleShape).clickable {
                                        onHashtagClick(tag.removePrefix("#"))
                                    }
                                },
                            )
                        }
                    }
                }
                // Flow's Music section: the songs the video
                // credits, label over cards, 8dp between, song row
                // 12dp padding, 56dp artwork with 8dp corners.
                descMusic?.let { music ->
                    Spacer(Modifier.height(16.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = music.title ?: "Music",
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        music.songs.forEach { song ->
                            val songVideoId = song.videoId
                            val songChannelId = song.channelId
                            val songPlaylistId = song.playlistId
                            val openSong: (() -> Unit)? = when {
                                songVideoId != null -> {
                                    { onOpenSongVideo(songVideoId, song.title) }
                                }
                                songChannelId != null -> {
                                    { onOpenSongChannel(songChannelId, song.artist) }
                                }
                                songPlaylistId != null -> {
                                    { onOpenSongPlaylist(songPlaylistId, song.title) }
                                }
                                song.url != null -> {
                                    {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(song.url),
                                                ),
                                            )
                                        }
                                        Unit
                                    }
                                }
                                else -> null
                            }
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(cardColor)
                                    .then(
                                        if (openSong == null) Modifier
                                        else Modifier.clickable { openSong() },
                                    )
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement =
                                    Arrangement.spacedBy(12.dp),
                            ) {
                                if (song.thumbnailUrl != null) {
                                    AsyncImage(
                                        model = song.thumbnailUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(56.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        color = MhTextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    listOfNotNull(
                                        song.artist.takeIf { it.isNotBlank() },
                                        song.album,
                                    ).forEach { line ->
                                        Text(
                                            text = line,
                                            color = MhTextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // Flow's "How this was made" disclosure: label over
                // a 16dp-padded card, header semibold, body under it.
                descDisclosure?.let { disclosure ->
                    Spacer(Modifier.height(16.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = disclosure.title ?: "How this was made",
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(cardColor)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            disclosure.header?.let { header ->
                                Text(
                                    text = header,
                                    color = MhTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            disclosure.body?.let { body ->
                                val annotated = remember(disclosure) {
                                    if (disclosure.spans.isEmpty() &&
                                        disclosure.styles.isEmpty() &&
                                        disclosure.highlights.isEmpty()
                                    ) {
                                        tubeDescriptionText(body)
                                    } else {
                                        tubeDisclosureText(disclosure)
                                    }
                                }
                                ClickableText(
                                    text = annotated,
                                    style = TextStyle(
                                        color = MhTextPrimary,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                    ),
                                    onClick = { offset ->
                                        annotated.getStringAnnotations(
                                            "seek", offset, offset,
                                        ).firstOrNull()?.item?.toLongOrNull()
                                            ?.let { onSeekMs(it * 1_000L) }
                                        annotated.getStringAnnotations(
                                            "video", offset, offset,
                                        ).firstOrNull()?.item?.let { id ->
                                            onOpenSongVideo(id, "")
                                        }
                                        annotated.getStringAnnotations(
                                            "channel", offset, offset,
                                        ).firstOrNull()?.item?.let { id ->
                                            onOpenDescChannel(id, "")
                                        }
                                        annotated.getStringAnnotations(
                                            "hashtag", offset, offset,
                                        ).firstOrNull()?.item?.let { tag ->
                                            onHashtagClick?.invoke(tag)
                                        }
                                        annotated.getStringAnnotations(
                                            "url", offset, offset,
                                        ).firstOrNull()?.item?.let { url ->
                                            runCatching {
                                                context.startActivity(
                                                    Intent(
                                                        Intent.ACTION_VIEW,
                                                        android.net.Uri.parse(url),
                                                    ),
                                                )
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                // Flow's Chapters row, only with chapters to show.
                if (chapterCount > 0 && onChaptersClick != null) {
                    Spacer(Modifier.height(16.dp))
                    TubeDescriptionSectionRow(
                        title = "Chapters",
                        subtitle = if (chapterCount == 1) {
                            "1 chapter"
                        } else {
                            "$chapterCount chapters"
                        },
                        onClick = onChaptersClick,
                    )
                }
                if (onTranscriptClick != null) {
                    // Flow's section row: title, subtitle, chevron,
                    // 16dp sides and 14dp top/bottom inside.
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardColor)
                            .clickable { onTranscriptClick() }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Transcript",
                                color = MhTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Follow along using the transcript.",
                                color = MhTextSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MhTextSecondary,
                        )
                    }
                }
                // Flow's Note: the row while no note stands, the
                // note card itself once one does.
                if (onEditNote != null) {
                    Spacer(Modifier.height(16.dp))
                    if (noteText.isNullOrBlank()) {
                        TubeDescriptionSectionRow(
                            title = "Note",
                            subtitle = "Add note",
                            onClick = onEditNote,
                        )
                    } else {
                        var noteExpanded by remember(noteText) {
                            mutableStateOf(false)
                        }
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(cardColor)
                                .clickable { noteExpanded = !noteExpanded }
                                .padding(
                                    start = 16.dp, end = 4.dp,
                                    top = 12.dp, bottom = 14.dp,
                                ),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.StickyNote2,
                                    contentDescription = null,
                                    tint = MhTextPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Note",
                                    color = MhTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                        .padding(start = 8.dp),
                                )
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .clickable { onEditNote() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.EditNote,
                                        contentDescription = "Edit note",
                                        tint = MhTextPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            val noteAnnotated = remember(noteText) {
                                tubeDescriptionText(noteText)
                            }
                            ClickableText(
                                text = noteAnnotated,
                                style = TextStyle(
                                    color = MhTextPrimary,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                ),
                                maxLines = if (noteExpanded) {
                                    Int.MAX_VALUE
                                } else {
                                    3
                                },
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(end = 12.dp),
                                onClick = { offset ->
                                    noteAnnotated.getStringAnnotations(
                                        "seek", offset, offset,
                                    ).firstOrNull()?.item?.toLongOrNull()
                                        ?.let { onSeekMs(it * 1_000L) }
                                        ?: run { noteExpanded = !noteExpanded }
                                },
                            )
                        }
                    }
                }
                // Flow's channel card: avatar, name, subscribers,
                // creator links as outlined chips.
                descChannel?.let { channel ->
                    Spacer(Modifier.height(16.dp))
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardColor)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = if (channel.channelId.isBlank()) {
                                Modifier
                            } else {
                                Modifier.clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onOpenDescChannel(
                                            channel.channelId, channel.name,
                                        )
                                    }
                            },
                        ) {
                            AsyncImage(
                                model = channel.avatarUrl,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp)
                                    .clip(CircleShape),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = channel.name,
                                    color = MhTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (channel.subscribersText.isNotBlank()) {
                                    Text(
                                        text = channel.subscribersText,
                                        color = MhTextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (channel.links.isNotEmpty()) {
                            androidx.compose.foundation.layout.FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.spacedBy(8.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(8.dp),
                            ) {
                                channel.links.forEach { link ->
                                    Row(
                                        verticalAlignment =
                                            Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .border(
                                                1.dp,
                                                MhTextSecondary.copy(
                                                    alpha = 0.35f,
                                                ),
                                                CircleShape,
                                            )
                                            .clickable {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(
                                                            Intent.ACTION_VIEW,
                                                            android.net.Uri
                                                                .parse(link.url),
                                                        ),
                                                    )
                                                }
                                            }
                                            .padding(
                                                horizontal = 12.dp,
                                                vertical = 8.dp,
                                            ),
                                    ) {
                                        if (link.iconUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = link.iconUrl,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text(
                                            text = link.title,
                                            color = MhTextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // Flow's Tags: category first, then the video's
                // own tags sorted, plain chips (no tap in Flow's
                // player sheet), 12/6 padding, 8dp gaps.
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Tags",
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        androidx.compose.foundation.layout.FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            tags.sortedWith(
                                compareBy(String.CASE_INSENSITIVE_ORDER) { it },
                            ).forEach { tag ->
                                Text(
                                    text = tag,
                                    color = MhTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.clip(CircleShape)
                                        .background(cardColor)
                                        .padding(
                                            horizontal = 12.dp,
                                            vertical = 6.dp,
                                        ),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
    if (inPane) {
        content()
    } else if (inFullscreenPanel) {
        TubeFullscreenDrawer(onDismiss) { content() }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MhBg,
            shape = RoundedCornerShape(0.dp),
        ) { content() }
    }
}

/** One piece of a description: words, or a lifted video card. */
private sealed interface TubeDescBlock {
    data class Text(
        val text: String,
        val rich: TubeDescriptionDisclosure? = null,
        val richStart: Int = 0,
    ) : TubeDescBlock
    data class VideoCard(
        val videoId: String,
        val title: String,
        val startSeconds: Long = 0,
    ) : TubeDescBlock
}

/**
 * Flow's rule in our words: a link to another video that ends its
 * line lifts out into a card, the label before it on the line as
 * its title; a link with words after it stays in the sentence,
 * and a link back to this video is a position, never a card.
 */
private fun tubeDescriptionBlocks(
    description: String,
    ownVideoId: String,
): List<TubeDescBlock> {
    val link = Regex(
        "https?://(?:www\\.|m\\.)?(?:youtube\\.com/watch\\?\\S*?" +
            "v=|youtu\\.be/|youtube\\.com/shorts/)" +
            "([A-Za-z0-9_-]{6,})\\S*",
    )
    val blocks = mutableListOf<TubeDescBlock>()
    var cursor = 0
    fun addText(from: Int, to: Int) {
        val piece = description.substring(from, to).trim()
        if (piece.isNotEmpty()) blocks += TubeDescBlock.Text(piece)
    }
    for (match in link.findAll(description)) {
        val id = match.groups[1]?.value ?: continue
        if (id == ownVideoId || match.range.first < cursor) continue
        val lineEnd = description.indexOf('\n', match.range.last + 1)
            .let { if (it < 0) description.length else it }
        if (description.substring(match.range.last + 1, lineEnd)
                .isNotBlank()
        ) {
            continue
        }
        val lineStart = description.lastIndexOf('\n', match.range.first)
            .let { if (it < 0) 0 else it + 1 }
        val label = description.substring(lineStart, match.range.first)
            .trim().removePrefix("•").trim()
            .removeSuffix(":").removeSuffix("-").trim()
        addText(cursor, lineStart)
        // Flow carries the link's start time into the card.
        val startSeconds = Regex("[?&]t=(\\d+)")
            .find(match.value)?.groups?.get(1)?.value
            ?.toLongOrNull() ?: 0L
        if (label.isNotEmpty()) {
            // The label names the card; it does not also stand as
            // words above it when it is only the label.
            blocks += TubeDescBlock.VideoCard(
                id, label, startSeconds,
            )
        } else {
            blocks += TubeDescBlock.VideoCard(
                id, "Watch on YouTube", startSeconds,
            )
        }
        cursor = minOf(lineEnd + 1, description.length)
    }
    if (blocks.isEmpty()) return listOf(TubeDescBlock.Text(description))
    addText(cursor, description.length)
    return blocks
}

/**
 * Flow's blocks from the server-marked body: a link to another
 * video that ends its line lifts out into a card named by the
 * link's own printed title (the server prints it as a bullet and
 * the title cut short, padded with non-breaking spaces; the card
 * ellipsizes itself), whatever precedes it on the line staying
 * text above the card. A link with words after it stays in the
 * sentence, and a link back to this video is a position.
 */
private fun tubeRichDescriptionBlocks(
    rich: TubeDescriptionDisclosure,
    ownVideoId: String,
): List<TubeDescBlock> {
    val body = rich.body.orEmpty()
    val blocks = mutableListOf<TubeDescBlock>()
    var cursor = 0
    fun addText(from: Int, to: Int) {
        var start = from
        var end = to
        while (start < end && body[start].isWhitespace()) start++
        while (end > start && body[end - 1].isWhitespace()) end--
        if (start < end) {
            blocks += TubeDescBlock.Text(
                body.substring(start, end), rich, start,
            )
        }
    }
    rich.spans.sortedBy { it.start }.forEach { span ->
        val videoId = span.videoId ?: return@forEach
        val end = span.start + span.length
        if (videoId == ownVideoId || span.start < cursor ||
            end > body.length
        ) {
            return@forEach
        }
        val lineEnd = body.indexOf('\n', end)
            .let { if (it < 0) body.length else it }
        if (body.substring(end, lineEnd).isNotBlank()) return@forEach
        val title = body.substring(span.start, end)
            .trim().removePrefix("\u2022").trim()
            .removeSuffix("...").removeSuffix("\u2026").trim()
            .replace('\u00A0', ' ')
        if (title.isEmpty()) return@forEach
        addText(cursor, span.start)
        blocks += TubeDescBlock.VideoCard(
            videoId, title, span.videoStartSeconds ?: 0L,
        )
        cursor = minOf(lineEnd + 1, body.length)
    }
    if (blocks.isEmpty()) {
        return listOf(TubeDescBlock.Text(body, rich, 0))
    }
    addText(cursor, body.length)
    return blocks
}

/** Description text with timestamps and links marked for tapping. */
/**
 * The disclosure body with the server's own marks (Flow): a
 * timestamp or hashtag reads accent bold, a channel accent
 * medium, another link accent underlined medium; a chipped
 * range keeps the text colour over an accent tint at Flow's
 * 0.12 alpha, with no underline. Faces the writer set stand.
 */
private fun tubeDisclosureText(
    disclosure: TubeDescriptionDisclosure,
    from: Int = 0,
    to: Int = disclosure.body.orEmpty().length,
) = buildAnnotatedString {
    val body = disclosure.body.orEmpty()
    append(body.substring(from, to))
    disclosure.highlights.forEach { (start, length) ->
        val s0 = maxOf(start, from)
        val e0 = minOf(start + length, to)
        if (s0 < e0) {
            addStyle(
                SpanStyle(background = MhTubeAccent.copy(alpha = 0.12f)),
                s0 - from, e0 - from,
            )
        }
    }
    disclosure.styles.forEach { style ->
        if (maxOf(style.start, from) >=
            minOf(style.start + style.length, to)
        ) {
            return@forEach
        }
        addStyle(
            SpanStyle(
                fontWeight = if (style.bold) FontWeight.Bold else null,
                fontStyle = if (style.italic) {
                    androidx.compose.ui.text.font.FontStyle.Italic
                } else null,
                textDecoration = if (style.strikethrough) {
                    androidx.compose.ui.text.style.TextDecoration.LineThrough
                } else null,
            ),
            maxOf(style.start, from) - from,
            minOf(style.start + style.length, to) - from,
        )
    }
    disclosure.spans.forEach { span ->
        if (span.start + span.length <= from || span.start >= to) {
            return@forEach
        }
        val end = span.start + span.length
        val chipped = disclosure.highlights.any { (start, length) ->
            span.start >= start && end <= start + length
        }
        val look = when {
            chipped -> SpanStyle()
            span.seekSeconds != null || span.hashtag != null ->
                SpanStyle(color = MhTubeAccent, fontWeight = FontWeight.Bold)
            span.channelId != null -> SpanStyle(
                color = MhTubeAccent, fontWeight = FontWeight.Medium,
            )
            else -> SpanStyle(
                color = MhTubeAccent,
                fontWeight = FontWeight.Medium,
                textDecoration =
                    androidx.compose.ui.text.style.TextDecoration.Underline,
            )
        }
        val s0 = maxOf(span.start, from) - from
        val e0 = minOf(end, to) - from
        addStyle(look, s0, e0)
        when {
            span.seekSeconds != null -> addStringAnnotation(
                "seek", span.seekSeconds.toString(), s0, e0,
            )
            span.videoId != null -> {
                addStringAnnotation(
                    "video", span.videoId.orEmpty(), s0, e0,
                )
                addStringAnnotation(
                    "videoStart",
                    (span.videoStartSeconds ?: 0L).toString(), s0, e0,
                )
            }
            span.channelId != null -> addStringAnnotation(
                "channel", span.channelId.orEmpty(), s0, e0,
            )
            span.hashtag != null -> addStringAnnotation(
                "hashtag", span.hashtag.orEmpty().removePrefix("#"), s0, e0,
            )
            span.url != null -> addStringAnnotation(
                "url", span.url.orEmpty(), s0, e0,
            )
        }
    }
}

private fun tubeDescriptionText(description: String) = buildAnnotatedString {
    val pattern = Regex(
        "(https?://\\S+)|(?<![\\d:])(?:(\\d+):)?([0-5]?\\d):([0-5]\\d)(?![\\d:])",
    )
    var last = 0
    for (match in pattern.findAll(description)) {
        append(description.substring(last, match.range.first))
        val url = match.groups[1]?.value
        if (url != null) {
            pushStringAnnotation("url", url)
            withStyle(SpanStyle(color = MhTubeAccent)) { append(url) }
            pop()
        } else {
            val seconds = (match.groups[2]?.value?.toLongOrNull() ?: 0L) * 3600 +
                (match.groups[3]?.value?.toLongOrNull() ?: 0L) * 60 +
                (match.groups[4]?.value?.toLongOrNull() ?: 0L)
            pushStringAnnotation("seek", seconds.toString())
            withStyle(SpanStyle(color = MhTubeAccent, fontWeight = FontWeight.Bold)) {
                append(match.value)
            }
            pop()
        }
        last = match.range.last + 1
    }
    append(description.substring(last))
}


/**
 * The transcript (Flow's sheet, own code): the caption track as a
 * readable, seekable list that follows playback. Header with the
 * export menu (copy, copy with timestamps, save as a text file),
 * a search field and the language pick beside it when the video
 * carries more than one track, chapter headings over their lines,
 * a timestamp pill on every line, the spoken line marked, tap
 * seeks, and scrolling hands the list to the reader until the
 * Sync to video pill brings it back. Bottom sheet on the small
 * screen, right drawer in fullscreen, the pane itself when wide.
 * Artwork tint, the inline timestamp slot, the sheet header and
 * the language chip stand at Flow's measures. Named gaps vs Flow:
 * colours are brand where Flow uses surface tones.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
)
@Composable
private fun TubeTranscriptSheet(
    cues: List<TubeLyricLine>,
    loading: Boolean,
    tracks: List<TubeCaptionTrack>,
    selectedTrack: TubeCaptionTrack?,
    onTrackSelected: (TubeCaptionTrack) -> Unit,
    chapters: List<TubeChapter>,
    positionMs: Long,
    artworkUrl: String? = null,
    title: String,
    inFullscreenPanel: Boolean,
    inPane: Boolean = false,
    onSeekMs: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var following by remember(cues) { mutableStateOf(true) }
    val listState = rememberLazyListState()
    val tint = rememberTubeArtworkTint(artworkUrl)
    // Flow's timestamp slot: as wide as the longest stamp (the last
    // line's) plus its 8dp sides and the 10dp gap, as tall as the
    // stamp plus 3dp top and bottom, so every line starts alike and
    // a wrapped line uses the full width under the stamp.
    val stampMeasurer = rememberTextMeasurer()
    val stampDensity = LocalDensity.current
    val stampSlot = remember(cues, stampDensity) {
        val longest = cues.lastOrNull()?.startMs ?: 0L
        val measured = stampMeasurer.measure(
            fmtTime(longest),
            TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
        ).size
        with(stampDensity) {
            (measured.width + (8.dp * 2 + 10.dp).toPx()).toSp() to
                (measured.height + 3.dp.toPx() * 2).toSp()
        }
    }
    // Rows: a chapter heading (String) or a spoken line, a heading
    // only where a line of that chapter actually stands, so a
    // search never leaves one over somebody else's lines (Flow).
    val items = remember(cues, chapters, query) {
        val shown = if (query.isBlank()) cues else cues.filter {
            it.text.contains(query, ignoreCase = true)
        }
        val ordered = chapters.filter { it.title.isNotBlank() }
            .sortedBy { it.startSeconds }
        val out = mutableListOf<Any>()
        var cursor = -1
        var heading: TubeChapter? = null
        shown.forEach { cue ->
            while (cursor + 1 < ordered.size &&
                ordered[cursor + 1].startSeconds * 1000 <= cue.startMs
            ) cursor++
            val chapter = ordered.getOrNull(cursor)
            if (chapter != null && chapter != heading) {
                out += chapter.title
                heading = chapter
            }
            out += cue
        }
        out
    }
    val activeStartMs = cues.lastOrNull { it.startMs <= positionMs }?.startMs
    // The reader's own scroll stops the follow; the follow's own
    // scroll never reaches this connection (Flow's rule).
    val readerScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput &&
                    available.y != 0f
                ) following = false
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(activeStartMs, following, items, query) {
        if (!following || query.isNotBlank()) return@LaunchedEffect
        val index = items.indexOfFirst {
            it is TubeLyricLine && it.startMs == activeStartMs
        }
        if (index >= 0) listState.animateScrollToItem(index)
    }
    fun transcriptText(withTimestamps: Boolean): String {
        val ordered = chapters.filter { it.title.isNotBlank() }
            .sortedBy { it.startSeconds }
        val out = StringBuilder()
        var cursor = -1
        var heading: TubeChapter? = null
        cues.forEach { cue ->
            while (cursor + 1 < ordered.size &&
                ordered[cursor + 1].startSeconds * 1000 <= cue.startMs
            ) cursor++
            val chapter = ordered.getOrNull(cursor)
            if (chapter != null && chapter != heading) {
                if (out.isNotEmpty()) out.append("\n")
                out.append(chapter.title).append("\n")
                heading = chapter
            }
            if (withTimestamps) {
                out.append(fmtTime(cue.startMs)).append(" ")
            }
            out.append(cue.text).append("\n")
        }
        return out.toString().trim()
    }
    var pendingSave by remember { mutableStateOf<String?>(null) }
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        val text = pendingSave
        pendingSave = null
        if (uri != null && text != null) {
            scope.launch(Dispatchers.IO) {
                val saved = runCatching {
                    context.contentResolver.openOutputStream(uri)
                        ?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    true
                }.getOrDefault(false)
                launch(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        context,
                        if (saved) "Transcript saved"
                        else "Couldn't save the transcript",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
    val content: @Composable () -> Unit = {
        Column(
            if (inFullscreenPanel || inPane) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 640.dp)
            },
        ) {
            // Flow's sheet header: in a drawer or pane 12dp stands
            // above the title instead of a drag handle; the title
            // row pads 16dp at the sides and 6dp below, the title
            // is titleLarge bold, buttons are 40dp, and an
            // outlineVariant divider at 0.2 alpha closes it.
            if (inFullscreenPanel || inPane) {
                Spacer(Modifier.height(12.dp))
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Transcript",
                    color = MhTextPrimary,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.weight(1f),
                )
                if (cues.isNotEmpty()) {
                    var exportOpen by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { exportOpen = true },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Transcript options",
                                tint = MhTextPrimary,
                            )
                        }
                        DropdownMenu(
                            expanded = exportOpen,
                            onDismissRequest = { exportOpen = false },
                        ) {
                            listOf(
                                Triple(
                                    "Copy", false,
                                    Icons.Outlined.ContentCopy,
                                ),
                                Triple(
                                    "Copy with timestamps", true,
                                    Icons.Outlined.Schedule,
                                ),
                            ).forEach { (label, stamps, icon) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    leadingIcon = {
                                        Icon(icon, contentDescription = null)
                                    },
                                    onClick = {
                                        exportOpen = false
                                        val text = transcriptText(stamps)
                                        if (text.length > 250_000) {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Too long to copy. Save it as a file instead",
                                                android.widget.Toast.LENGTH_LONG,
                                            ).show()
                                        } else {
                                            val clipboard = context
                                                .getSystemService(
                                                    Context.CLIPBOARD_SERVICE,
                                                ) as android.content
                                                .ClipboardManager
                                            clipboard.setPrimaryClip(
                                                android.content.ClipData
                                                    .newPlainText(title, text),
                                            )
                                            // Android 13 and later
                                            // confirm a copy themselves.
                                            if (Build.VERSION.SDK_INT <
                                                Build.VERSION_CODES.TIRAMISU
                                            ) {
                                                android.widget.Toast
                                                    .makeText(
                                                        context,
                                                        "Transcript copied",
                                                        android.widget.Toast
                                                            .LENGTH_SHORT,
                                                    ).show()
                                            }
                                        }
                                    },
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Save as text file") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.SaveAlt,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    exportOpen = false
                                    pendingSave = transcriptText(true)
                                    val name = listOfNotNull(
                                        title,
                                        selectedTrack?.label,
                                    ).filter { it.isNotBlank() }
                                        .joinToString(" - ")
                                        .ifBlank { "transcript" }
                                    saveLauncher.launch("$name.txt")
                                },
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                    )
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant
                    .copy(alpha = 0.2f),
            )
            if (cues.isNotEmpty() || tracks.size > 1) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (cues.isNotEmpty()) {
                        // Flow's search pill at its exact measures:
                        // 40dp tall, extra-large corners, start
                        // padding 16dp, end 4dp, 32dp clear button.
                        Row(
                            Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .background(MhCard)
                                .padding(start = 16.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = "Search transcript",
                                        color = MhTextSecondary,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                androidx.compose.foundation.text
                                    .BasicTextField(
                                        value = query,
                                        onValueChange = { query = it },
                                        singleLine = true,
                                        textStyle =
                                            androidx.compose.ui.text
                                                .TextStyle(
                                                    color = MhTextPrimary,
                                                    fontSize = 16.sp,
                                                ),
                                        cursorBrush =
                                            androidx.compose.ui.graphics
                                                .SolidColor(MhTubeAccent),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                            }
                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = { query = "" },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = MhTextSecondary,
                                    )
                                }
                            }
                        }
                    }
                    if (tracks.size > 1) {
                        var langOpen by remember { mutableStateOf(false) }
                        Box {
                            // Flow's dropdown filter chip: the
                            // expressive corners with the pressed
                            // morph, selected while a track stands,
                            // chevron trailing.
                            TubeFlowFilterChip(
                                label = selectedTrack?.label ?: "Language",
                                selected = selectedTrack != null,
                                onClick = { langOpen = true },
                                trailingIcon = {
                                    Icon(
                                        imageVector =
                                            Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(
                                            FilterChipDefaults.IconSize,
                                        ),
                                    )
                                },
                            )
                            DropdownMenu(
                                expanded = langOpen,
                                onDismissRequest = { langOpen = false },
                            ) {
                                tracks.forEach { track ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                // Flow's template: a
                                                // translated track reads
                                                // "Label (translated)",
                                                // an auto-generated one
                                                // "Label (Auto)".
                                                when {
                                                    track.isTranslated ->
                                                        "${track.label} (translated)"
                                                    track.isAutoGenerated ->
                                                        "${track.label} (Auto)"
                                                    else -> track.label
                                                },
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow.Ellipsis,
                                            )
                                        },
                                        leadingIcon = if (
                                            track.url == selectedTrack?.url
                                        ) {
                                            {
                                                Icon(
                                                    imageVector =
                                                        Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    modifier =
                                                        Modifier.size(18.dp),
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            langOpen = false
                                            onTrackSelected(track)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            when {
                loading -> Box(
                    Modifier.fillMaxWidth().height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = MhTubeAccent, strokeWidth = 2.dp,
                    )
                }
                items.isEmpty() -> Box(
                    Modifier.fillMaxWidth().height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (cues.isEmpty()) {
                            "No transcript is available for this video"
                        } else {
                            "No lines match your search"
                        },
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                else -> Box(Modifier.fillMaxWidth().weight(1f)) {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(readerScroll),
                            contentPadding =
                                androidx.compose.foundation.layout
                                    .PaddingValues(bottom = 64.dp),
                        ) {
                            items(items) { item ->
                                when (item) {
                                    is String -> Text(
                                        text = item,
                                        color = MhTextPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = 16.dp, end = 16.dp,
                                                top = 20.dp, bottom = 4.dp,
                                            ),
                                    )
                                    is TubeLyricLine -> {
                                        val active =
                                            item.startMs == activeStartMs
                                        val label = fmtTime(item.startMs)
                                        val lineText = remember(label, item.text) {
                                            buildAnnotatedString {
                                                appendInlineContent(
                                                    "timestamp",
                                                    "$label ",
                                                )
                                                append(item.text)
                                            }
                                        }
                                        Text(
                                            text = lineText,
                                            inlineContent = mapOf(
                                                "timestamp" to
                                                    InlineTextContent(
                                                        Placeholder(
                                                            width = stampSlot.first,
                                                            height = stampSlot.second,
                                                            placeholderVerticalAlign =
                                                                PlaceholderVerticalAlign.TextCenter,
                                                        ),
                                                    ) { stamp ->
                                                        Box(
                                                            Modifier.fillMaxSize(),
                                                            contentAlignment =
                                                                Alignment.CenterStart,
                                                        ) {
                                                            Box(
                                                                Modifier
                                                                    .clip(RoundedCornerShape(50))
                                                                    .background(
                                                                        if (active) tint.accent
                                                                        else tint.container,
                                                                    )
                                                                    .padding(
                                                                        horizontal = 8.dp,
                                                                        vertical = 3.dp,
                                                                    ),
                                                            ) {
                                                                Text(
                                                                    text = stamp.trim(),
                                                                    color = if (active) {
                                                                        tint.container
                                                                    } else {
                                                                        tint.onContainer
                                                                    },
                                                                    fontSize = 11.sp,
                                                                    fontWeight =
                                                                        FontWeight.Medium,
                                                                    maxLines = 1,
                                                                )
                                                            }
                                                        }
                                                    },
                                            ),
                                            color = if (active) {
                                                MhTextPrimary
                                            } else {
                                                MhTextSecondary
                                            },
                                            fontSize = 16.sp,
                                            fontWeight = if (active) {
                                                FontWeight.SemiBold
                                            } else {
                                                FontWeight.Normal
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onSeekMs(item.startMs)
                                                }
                                                .padding(
                                                    horizontal = 16.dp,
                                                    vertical = 12.dp,
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !following && query.isBlank() &&
                            activeStartMs != null,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { following = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = tint.accent,
                                contentColor = tint.container,
                            ),
                            contentPadding =
                                androidx.compose.foundation.layout
                                    .PaddingValues(
                                        horizontal = 16.dp,
                                        vertical = 8.dp,
                                    ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Sync to video",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
    if (inPane) {
        content()
    } else if (inFullscreenPanel) {
        TubeFullscreenDrawer(onDismiss) { content() }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
            ),
            containerColor = MhBg,
            shape = RoundedCornerShape(0.dp),
        ) { content() }
    }
}

/**
 * Flow's Subtitle Customization page, in our own code: a preview in
 * the standing style, font size and position sliders (small player,
 * then fullscreen landscape/vertical), text/background/window colour
 * swatches with opacity sliders, edge style chips with their colour
 * row, the Bold Text switch and Reset to Default. Flow also offers a
 * custom colour picker behind each row; ours offers the swatches
 * only, a named gap.
 */
@Composable
private fun TubeSubtitleStylePage() {
    var editingVertical by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            "Subtitle Customization",
            color = MhTubeAccent,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Text(
                "Preview Subtitle Text",
                color = Color(TubeSettingsStore.subtitleTextColor),
                fontSize = TubeSettingsStore.subtitleFontSize.sp,
                fontWeight = if (TubeSettingsStore.subtitleBold) {
                    FontWeight.Bold
                } else {
                    FontWeight.Medium
                },
                modifier = Modifier
                    .padding(
                        bottom = (TubeSettingsStore.subtitleBottomPadding *
                            0.35f).dp,
                    )
                    .background(
                        Color(TubeSettingsStore.subtitleWindowColor).copy(
                            alpha = TubeSettingsStore.subtitleWindowAlpha,
                        ),
                    )
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Color(TubeSettingsStore.subtitleBackgroundColor)
                            .copy(
                                alpha = TubeSettingsStore
                                    .subtitleBackgroundAlpha,
                            ),
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        TubeSubtitleSlider(
            "Font Size: ${TubeSettingsStore.subtitleFontSize.toInt()}",
            TubeSettingsStore.subtitleFontSize,
            12f..32f,
            steps = 10,
        ) { TubeSettingsStore.setSubtitleFontSize(it) }
        TubeSubtitleSlider(
            "Position: ${TubeSettingsStore.subtitleBottomPadding.toInt()}",
            TubeSettingsStore.subtitleBottomPadding,
            0f..300f,
            steps = 29,
        ) { TubeSettingsStore.setSubtitleBottomPadding(it) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "Landscape", true to "Vertical")
                    .forEach { (vertical, label) ->
                        TubeSubtitleChip(label, editingVertical == vertical) {
                            editingVertical = vertical
                        }
                    }
            }
            val fullscreenPosition = if (editingVertical) {
                TubeSettingsStore.subtitleVerticalPadding
            } else {
                TubeSettingsStore.subtitleFullscreenPadding
            }
            TubeSubtitleSlider(
                "Position in fullscreen: ${fullscreenPosition.toInt()}",
                fullscreenPosition,
                0f..300f,
                steps = 29,
            ) {
                if (editingVertical) {
                    TubeSettingsStore.setSubtitleVerticalPadding(it)
                } else {
                    TubeSettingsStore.setSubtitleFullscreenPadding(it)
                }
            }
        }
        TubeSubtitleColorRow(
            "Text Color",
            listOf(
                0xFFFFFFFFL, 0xFFFFF59DL, 0xFF80DEEAL,
                0xFFA5D6A7L, 0xFFFFCC80L, 0xFFF8BBD0L,
            ),
            TubeSettingsStore.subtitleTextColor,
        ) { TubeSettingsStore.setSubtitleTextColor(it) }
        TubeSubtitleColorRow(
            "Background Color",
            listOf(
                0xFF000000L, 0xFF1F2937L, 0xFF263238L,
                0xFF4E342EL, 0xFF102A43L, 0xFF37474FL,
            ),
            TubeSettingsStore.subtitleBackgroundColor,
        ) { TubeSettingsStore.setSubtitleBackgroundColor(it) }
        TubeSubtitleSlider(
            "Background Opacity: " +
                "${(TubeSettingsStore.subtitleBackgroundAlpha * 100).toInt()}%",
            TubeSettingsStore.subtitleBackgroundAlpha,
            0f..1f,
        ) { TubeSettingsStore.setSubtitleBackgroundAlpha(it) }
        TubeSubtitleColorRow(
            "Window Color",
            listOf(
                0xFF000000L, 0xFF1F2937L, 0xFF263238L,
                0xFF4E342EL, 0xFF102A43L, 0xFF37474FL,
            ),
            TubeSettingsStore.subtitleWindowColor,
        ) { TubeSettingsStore.setSubtitleWindowColor(it) }
        TubeSubtitleSlider(
            "Window Opacity: " +
                "${(TubeSettingsStore.subtitleWindowAlpha * 100).toInt()}%",
            TubeSettingsStore.subtitleWindowAlpha,
            0f..1f,
        ) { TubeSettingsStore.setSubtitleWindowAlpha(it) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Edge Style",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TubeSettingsStore.SUBTITLE_EDGE_OPTIONS.forEach { option ->
                    TubeSubtitleChip(
                        option,
                        TubeSettingsStore.subtitleEdge == option,
                    ) { TubeSettingsStore.setSubtitleEdge(option) }
                }
            }
        }
        if (TubeSettingsStore.subtitleEdge !=
            TubeSettingsStore.SUBTITLE_EDGE_NONE
        ) {
            TubeSubtitleColorRow(
                "Edge Color",
                listOf(
                    0xFF000000L, 0xFFFFFFFFL, 0xFF263238L,
                    0xFFFFF59DL, 0xFF80DEEAL, 0xFFF8BBD0L,
                ),
                TubeSettingsStore.subtitleEdgeColor,
            ) { TubeSettingsStore.setSubtitleEdgeColor(it) }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Bold Text",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Switch(
                checked = TubeSettingsStore.subtitleBold,
                onCheckedChange = { TubeSettingsStore.setSubtitleBold(it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MhTubeAccent,
                ),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.1f))
                .clickable { TubeSettingsStore.resetSubtitleStyle() }
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Reset to Default", color = Color.White, fontSize = 14.sp)
        }
    }
}

@Composable
private fun TubeSubtitleSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit,
) {
    Column {
        Text(
            label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MhTubeAccent,
                activeTrackColor = MhTubeAccent,
            ),
        )
    }
}

@Composable
private fun TubeSubtitleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) {
                    MhTubeAccent
                } else {
                    Color.White.copy(alpha = 0.12f)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

@Composable
private fun TubeSubtitleColorRow(
    label: String,
    swatches: List<Long>,
    selected: Long,
    onSelect: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            swatches.forEach { argb ->
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .clickable { onSelect(argb) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (argb == selected) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = if (argb == 0xFFFFFFFFL ||
                                argb == 0xFFFFF59DL
                            ) {
                                Color.Black
                            } else {
                                Color.White
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}


