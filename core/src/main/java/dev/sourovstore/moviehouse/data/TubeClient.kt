package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * MH TUBE — the innertube client, written from scratch for this app.
 * =============================================================================
 * (Queue step 4, per the step-2 study of Flow's data route — the route, not
 * their code: nothing here is copied from Flow, whose code is GPL. The
 * shapes below are YouTube's own public inner-API answers.)
 *
 * The app talks straight to YouTube's inner API (youtubei/v1) with no server
 * or gateway of ours in between, as a VISITOR — no YouTube login is ever
 * needed. Only the MovieHouse login gates the mode, per the owner's
 * no-guest rule; inside MH Tube the viewer is anonymous to YouTube.
 *
 *   - [TubeIdentity] — which YouTube client the call pretends to be. Browse
 *     and search go as WEB; play goes as ANDROID_VR, because that identity
 *     is the one that hands back plain adaptive streams (one URL per
 *     quality) instead of ciphered ones — the step-2 study's note, and the
 *     reason the player step can open the URLs as-is.
 *   - Visitor data is minted once from /visitor_id, kept in private prefs
 *     and sent on every call; a stale one is re-minted and the call retried
 *     once on a 401/403.
 *   - The WEB client version is read from YouTube's own homepage
 *     (INNERTUBE_CLIENT_VERSION) and cached, because YouTube rotates it and
 *     a stale version is the usual silent breakage. The compiled-in
 *     versions below are fallbacks only, for the first call before the
 *     homepage has been read.
 *
 * Live chat / chat replay ([liveChat]) landed with the watch
 * page's chat section, on this same plumbing; synced lyrics ([lyrics])
 * read the caption track the player answer carries, fetched as WebVTT.
 * Not here yet, on purpose: updated_metadata — that lands with the
 * screen that needs it, on this same [post] plumbing. Engagement that
 * needs an account (liking, subscribing, commenting on YouTube's side)
 * is not here at all: the viewer is a visitor, so those marks are local
 * stores. What a visitor is shown — the like count, the comments — is
 * read here ([parseNext], [comments]). Music home ([musicHome],
 * WEB_REMIX on music.youtube.com)
 * landed with the Music tab, the first music piece in step 5; the artist
 * and album pages ([musicArtist], [musicAlbum]) landed with the Music
 * tab's follow-up, the eleventh screen; the Explore destinations
 * ([exploreDestination]) and the music charts ([musicCharts]) landed with
 * the Categories screen, the thirteenth screen; the community posts
 * ([communityPosts], [communityPost]) landed with the community post
 * screen, the fourteenth screen.
 */
object TubeClient {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .tubeProxy()

    private const val BASE = "https://www.youtube.com/youtubei/v1"
    private const val MUSIC_BASE = "https://music.youtube.com/youtubei/v1"

    /**
     * The API key YouTube's own web pages ship in every request. It is not a
     * secret and not ours: it is printed in youtube.com's own page source,
     * and every browser session sends it. It only identifies the WEB client;
     * it grants nothing and signs nothing in.
     */
    private const val API_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"

    private const val PREF = "mh_tube"
    private const val K_VISITOR = "visitor_data"
    private const val K_VISITOR_SAVED_AT = "visitor_data_saved_at"
    private const val K_VISITOR_NETWORK = "visitor_data_network"
    private const val K_VISITOR_REROLLS = "visitor_rerolls"
    private const val K_WEB_VERSION = "web_client_version"
    private const val K_NSIG_PLAYER = "nsig_player_id"
    private const val K_NSIG_STS = "nsig_player_sts"
    private const val K_NSIG_EXPIRY = "nsig_player_expiry_ms"

    // PipePipe's public signature/n decoder, the same free
    // route Flow's TV step solves against (its exact protocol:
    // latest-player, then decode?sig= / decode?n=).
    private const val DECODER_LATEST_PLAYER =
        "https://api.pipepipe.dev/decoder/latest-player"
    private const val DECODER_DECODE =
        "https://api.pipepipe.dev/decoder/decode"
    private const val DECODER_UA = "PipePipe/4.9.0"
    private const val DECODER_TTL_MS =
        24L * 60L * 60L * 1000L
    private val JSON = "application/json".toMediaType()

    /** The posts tab's usual params, when the channel answer published none of its own. */
    private const val CHANNEL_POSTS_PARAMS = "EgVwb3N0c_IGBAoCSgA="

    /** The Shorts tab's usual params, when the channel answer published none of its own. */
    private const val CHANNEL_SHORTS_PARAMS = "EgZzaG9ydHPyBgUKA5oBAA=="

    /** The channel Search tab's params: YouTube's own token for that tab. */
    private const val CHANNEL_SEARCH_PARAMS = "EgZzZWFyY2jyBgQKAloA"

    /** The browse id a /post/ link resolves to. */
    private const val POST_DETAIL_BROWSE_ID = "FEpost_detail"

    /** The roots that can hold a posts list's next-page token (see [parseCommunityPosts]). */
    private val POST_LIST_ROOTS = listOf(
        "contents", "onResponseReceivedEndpoints",
        "onResponseReceivedActions", "continuationContents",
    )

    private var sp: SharedPreferences? = null
    private var visitorData: String? = null
    private var webVersion: String? = null
    private var webVersionRefreshed = false

    /**
     * Which YouTube client a call pretends to be. The version strings are
     * compiled-in defaults, refreshed from YouTube's own pages at run time
     * for WEB; they are not measured facts about today's YouTube.
     */
    enum class TubeIdentity(
        val clientName: String,
        val defaultVersion: String,
        val userAgent: String,
        // The numeric client id every innertube call repeats
        // as X-YouTube-Client-Name (Flow carries it on the
        // client itself the same way).
        val clientId: String,
    ) {
        WEB(
            "WEB", "2.20241202.00.00",
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            "1",
        ),
        ANDROID(
            "ANDROID", "19.47.53",
            "com.google.android.youtube/19.47.53 (Linux; U; Android 14; Pixel 8) gzip",
            "3",
        ),
        ANDROID_VR(
            "ANDROID_VR", "1.65.10",
            "com.google.android.apps.youtube.vr.oculus/1.65.10 " +
                "(Linux; U; Android 12L; eureka-user " +
                "Build/SQ3A.220605.009.A1) gzip",
            "28",
        ),
        /**
         * The older VR builds Flow keeps behind 1.65.10: a bot
         * wall is reputation-bound, not structural, so a build
         * that stops answering does not condemn its siblings.
         * Asked in this order, after the solved TV step.
         */
        ANDROID_VR_1_61_48(
            "ANDROID_VR", "1.61.48",
            "com.google.android.apps.youtube.vr.oculus/1.61.48 " +
                "(Linux; U; Android 12; en_US; Quest 3; " +
                "Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)",
            "28",
        ),
        ANDROID_VR_NO_AUTH(
            "ANDROID_VR", "1.61.48",
            "com.google.android.apps.youtube.vr.oculus/1.61.48 " +
                "(Linux; U; Android 12; en_US; Oculus Quest 3; " +
                "Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)",
            "28",
        ),
        ANDROID_VR_1_43_32(
            "ANDROID_VR", "1.43.32",
            "com.google.android.apps.youtube.vr.oculus/1.43.32 " +
                "(Linux; U; Android 12; en_US; Quest 3; " +
                "Build/SQ3A.220605.009.A1; Cronet/107.0.5284.2)",
            "28",
        ),
        /**
         * The last-resort mobile identity (Flow's MOBILE): the
         * current Android app build, asked with a signature
         * timestamp after every other client, its formats
         * solved like the TV client's. No device fields ride
         * its context, as Flow sends none.
         */
        MOBILE(
            "ANDROID", "21.03.38",
            "com.google.android.youtube/21.03.38 " +
                "(Linux; U; Android 14) gzip",
            "3",
        ),
        /**
         * The YouTube Music web identity (step-2 study): the Music home
         * browse goes to music.youtube.com as this client. Its version is
         * a compiled-in fallback like ANDROID's — only WEB's is refreshed
         * from YouTube's own pages.
         */
        WEB_REMIX(
            "WEB_REMIX", "1.20261122.17.00",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
            "67",
        ),
        /**
         * The iOS app identity, for the Shorts reel chain only
         * ([shortsSequence]): its page is a few kilobytes per entry,
         * where ANDROID's carries a serialized prefetch of every
         * reel's player answer and runs to megabytes for the same ids
         * (Flow's measured note on the same route). The version is a
         * compiled-in fallback like ANDROID's.
         */
        IOS(
            "IOS", "21.03.1",
            "com.google.ios.youtube/21.03.1 (iPhone16,2; U; CPU iOS 18_2 like Mac OS X;)",
            "5",
        ),
        /**
         * The visionOS identity Flow's ladder leads with for direct
         * streams: direct adaptive URLs with no PO Token and no
         * n parameter, so it stands first here too.
         */
        VISIONOS(
            "VISIONOS", "1.02",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 " +
                "(KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            "101",
        ),
        /**
         * The newer visionOS build Flow's stream-client choice
         * offers as visionOS Experimental; asked first only when
         * the viewer picks it in Network settings.
         */
        VISIONOS_1_06(
            "VISIONOS", "1.06",
            "com.google.visionosyoutube/1.06 (RealityDevice14,1; U; " +
                "CPU visionOS 27_2 like Mac OS X; en_US) gzip",
            "101",
        ),
        /**
         * The mobile-web identity (Network's Mobile web pick). Its
         * formats are signed and ciphered, which our direct-URL
         * player usually cannot open; asked first only from the
         * watch page when picked, an unplayable answer falls
         * through to the usual ladder.
         */
        MWEB(
            "MWEB", "2.20261123.09.00",
            "Mozilla/5.0 (iPad; CPU OS 16_7_10 like Mac OS X) " +
                "AppleWebKit/605.1.15 (KHTML, like Gecko) " +
                "Version/16.6 Mobile/15E148 Safari/604.1,gzip(gfe)",
            "2",
        ),
        /**
         * The Samsung Tizen TV identity (Network's TV pick), asked
         * anonymously with its Tizen device fields; without them
         * the player answer asks for a reload. Its formats are
         * signed; [tizenPlayback] solves them, which is also the
         * walled-visitor fallback behind the app-client ladder.
         */
        TVHTML5(
            "TVHTML5", "5.20260707",
            "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) " +
                "AppleWebKit/538.1 (KHTML, like Gecko) " +
                "Version/2.4.0 TV Safari/538.1",
            "7",
        ),
        /**
         * PlayStation's TV identity (Network's TV Simply pick);
         * signed formats again, so it falls through when nothing
         * playable stands in its answer.
         */
        TVHTML5_SIMPLY(
            "TVHTML5_SIMPLY", "1.1",
            "Mozilla/5.0 (PS4; Leanback Shell) Gecko/20100101 " +
                "Firefox/65.0 LeanbackShell/01.00.01.75 " +
                "Sony PS4/ (PS4, , no, CH)",
            "75",
        ),
    }

    private var appContext: Context? = null

    /** Called beside [ModeStore.init] in MainActivity: restores the visitor identity. */
    fun init(ctx: Context) {
        appContext = ctx.applicationContext
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        visitorData = sp?.getString(K_VISITOR, null)
        webVersion = sp?.getString(K_WEB_VERSION, null)
    }

    /** Forgets the visitor identity (a fresh one is minted on the next call). */
    fun clearVisitorData() {
        visitorData = null
        sp?.edit()?.remove(K_VISITOR)
            ?.remove(K_VISITOR_SAVED_AT)?.apply()
    }

    // Clients whose stream bytes GVS refused, remembered for
    // 30 minutes so the ladder stops restarting at one
    // (Flow's gate memory). In memory only: a gate belongs to
    // the current network and visitor, so a stale one on disk
    // would demote a working client after a network move.
    private val gatedUntilMs =
        java.util.concurrent.ConcurrentHashMap<String, Long>()

    // A gate belongs to the client name, not the build:
    // GVS walls ANDROID_VR as a family, so every VR build
    // demotes together (Flow keys its gate the same way).
    private fun gateKey(name: String): String =
        if (name.startsWith("ANDROID_VR")) "ANDROID_VR" else name

    private fun isGated(name: String): Boolean {
        val key = gateKey(name)
        val until = gatedUntilMs[key] ?: return false
        if (System.currentTimeMillis() >= until) {
            gatedUntilMs.remove(key, until)
            return false
        }
        return true
    }

    // PO-token refusals per identity: demoted on the second
    // strike only, one can be a cold attestation the next
    // mint fixes (Flow's rule).
    private val tokenRefusalStrikes =
        java.util.concurrent.ConcurrentHashMap<String, Int>()

    private fun gateIdentity(rawKey: String) {
        val key = gateKey(rawKey)
        gatedUntilMs[key] =
            System.currentTimeMillis() + 30L * 60L * 1000L
        // VISIONOS and ANDROID_VR are walled per visitor
        // rather than per client, so a gate on either also
        // replaces the visitor identity - a fresh visitor
        // is served on them again.
        if (key == "VISIONOS" || key == "ANDROID_VR") {
            clearVisitorData()
        }
    }


    // ------------------------------------------------ player-wall re-roll

    // Bumped on every visitor replacement, so a wall verdict
    // about the old identity is never answered twice.
    @Volatile
    private var identityGeneration = 0

    // The generation a /player wall re-roll produced: its own
    // wall points at the network, not the visitor, so it is
    // not re-rolled again (Flow's rule).
    @Volatile
    private var playerWallRerollGeneration = -1

    private val rerollMutex = kotlinx.coroutines.sync.Mutex()

    /**
     * Which wall the last non-forced [player] call met, for
     * the error card (Flow's PlaybackBlock naming): BOT_WALL
     * when every client was walled and no fresh visitor
     * could be tried, NETWORK_WALL when the wall held for
     * the fresh visitor too, null when the failure was
     * anything else or the call played.
     */
    @Volatile
    var lastPlayerBlock: String? = null
        private set

    private fun activeNetworkHandle(): Long? = runCatching {
        val cm = appContext?.getSystemService(
            android.net.ConnectivityManager::class.java,
        )
        cm?.activeNetwork?.networkHandle
    }.getOrNull()

    /**
     * Whether the visitor in use was minted on another network
     * than the one active now; none recorded counts as minted
     * elsewhere (Flow's rule), so carrying a walled visitor
     * onto a new network re-rolls without spending budget.
     */
    private fun mintedOnOtherNetwork(): Boolean {
        val minted = sp?.getLong(K_VISITOR_NETWORK, -1L) ?: -1L
        return minted == -1L || minted != activeNetworkHandle()
    }

    /**
     * Spends one identity re-roll from the persisted budget:
     * at most 2 in any 6 hours, so a network that walls every
     * visitor cannot loop (Flow's budget). Returns the time
     * taken, to hand back when no fresh visitor could be
     * fetched, or null when the budget is spent.
     */
    private fun tryTakeReroll(nowMs: Long): Long? {
        val history = sp?.getString(K_VISITOR_REROLLS, null)
            ?.split(',')?.mapNotNull { it.trim().toLongOrNull() }
            .orEmpty()
        val recent = history.filter { nowMs - it in 0 until 6L * 60L * 60L * 1000L }
        if (recent.size >= 2) return null
        sp?.edit()?.putString(
            K_VISITOR_REROLLS,
            (recent + nowMs).joinToString(","),
        )?.apply()
        return nowMs
    }

    private fun refundReroll(takenAtMs: Long) {
        val history = sp?.getString(K_VISITOR_REROLLS, null)
            ?.split(',')?.mapNotNull { it.trim().toLongOrNull() }
            .orEmpty()
        sp?.edit()?.putString(
            K_VISITOR_REROLLS,
            (history - takenAtMs).joinToString(","),
        )?.apply()
    }

    private val BOT_WALL_RE =
        Regex("not a bot|confirm you.re", RegexOption.IGNORE_CASE)

    /**
     * One client's refusal as the wall verdict reads it back.
     * Extraction runs in en/US, so the reason is English; a
     * bot wall in the reason, subreason or messages is marked
     * BOT_WALL, anything else keeps its status and words.
     */
    private fun refusalReason(root: JsonObject): String {
        val status = root.obj("playabilityStatus")
        val reason = status?.str("reason")
        val subreason = status?.str("subreason")
        val messages = status?.arr("messages")
            ?.mapNotNull {
                (it as? JsonPrimitive)
                    ?.takeIf { p -> p.isString }?.content
            }?.filter { it.isNotBlank() }.orEmpty()
        val walled = (listOfNotNull(reason, subreason) + messages)
            .any { BOT_WALL_RE.containsMatchIn(it) }
        if (walled) return "BOT_WALL, reason=$reason"
        return buildString {
            append("status=${status?.str("status")}, reason=$reason")
            subreason?.let { append(", subreason=$it") }
            if (messages.isNotEmpty()) {
                append(", messages=${messages.joinToString(" ")}")
            }
            if (root.obj("videoDetails") != null) {
                append(", details=yes")
            }
        }
    }

    /**
     * A bot wall explains the failure: every client that
     * answered was walled, or some were and the rest only
     * asked for a sign-in without naming why. A named refusal
     * (age, privacy, removal, country, membership, rate
     * limit) is never a wall. Clients never asked and clients
     * that never answered say nothing either way.
     */
    private fun wallExplains(reasons: List<String>): Boolean {
        val notAsked = Regex("demoted|not asked|decoder unavailable")
        val noAnswer = Regex("timeout or null response|exception=")
        val answered = reasons.filterNot {
            notAsked.containsMatchIn(it) || noAnswer.containsMatchIn(it)
        }
        if (answered.isNotEmpty() &&
            answered.all { "BOT_WALL" in it }
        ) {
            return true
        }
        val named = Regex(
            "in your (country|region)|try again later|" +
                "members-only|join this (youtube )?channel|" +
                "channel's members|requires payment|" +
                "premium members|has been removed|" +
                "removed following|no longer available|" +
                "confirm your age|age-restricted|private video|" +
                "video is private|copyright|removed by the uploader|" +
                "music premium|video (is )?unavailable",
            RegexOption.IGNORE_CASE,
        )
        return reasons.any { "BOT_WALL" in it } &&
            reasons.any { "status=LOGIN_REQUIRED" in it } &&
            reasons.none { named.containsMatchIn(it) }
    }

    /**
     * Every client was bot-walled at /player, which issues no
     * stream URLs, so no refusal ever reaches the stream
     * re-roll. Replaces the visitor [walledGeneration] names,
     * once, under the persisted budget; the fresh visitor is
     * fetched before the old one is dropped, so no request
     * goes out without a visitor. True when a fresh visitor
     * stands and the ladder should walk again.
     */
    private suspend fun rerollAfterPlayerWall(
        walledGeneration: Int,
    ): Boolean = rerollMutex.withLock {
        if (identityGeneration != walledGeneration) {
            return@withLock true
        }
        if (playerWallRerollGeneration == identityGeneration) {
            return@withLock false
        }
        val now = System.currentTimeMillis()
        val takenAt = if (mintedOnOtherNetwork()) {
            null
        } else {
            tryTakeReroll(now) ?: return@withLock false
        }
        val old = visitorData
        val fresh = mintVisitorData()
            ?.takeIf { it.isNotBlank() && it != old }
        if (fresh == null) {
            takenAt?.let { refundReroll(it) }
            return@withLock false
        }
        identityGeneration++
        playerWallRerollGeneration = identityGeneration
        gatedUntilMs.clear()
        tokenRefusalStrikes.clear()
        true
    }

    /**
     * Why a refused stream URL was refused, as far as the URL
     * itself can tell (Flow's classification): EXPIRED when
     * its expire deadline has passed (30s grace for clock
     * skew), ATTESTATION when the deadline stands and no pot
     * rides the URL, TOKEN when a pot rode it and was still
     * refused, UNKNOWN when no deadline is readable.
     */
    private fun denialKindOf(url: String?): String {
        val query = url?.substringAfter('?', "")
            ?.substringBefore('#') ?: return "UNKNOWN"
        var expire: Long? = null
        var pot = false
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq < 0) continue
            when (pair.substring(0, eq)) {
                "expire" -> expire =
                    pair.substring(eq + 1).toLongOrNull()
                "pot" -> pot = pair.length > eq + 1
            }
        }
        val deadline = expire ?: return "UNKNOWN"
        val nowSeconds = System.currentTimeMillis() / 1000
        if (deadline - nowSeconds <= 30L) return "EXPIRED"
        return if (pot) "TOKEN" else "ATTESTATION"
    }

    /**
     * A stream minted by [identity] refused to open; [url] is
     * the refused stream's own address. Returns whether the
     * caller's one re-ask should skip this identity: an
     * expired URL gates nothing and re-asks the same ladder
     * for a fresh URL, an attestation gate demotes the
     * identity for 30 minutes, a refused token demotes only
     * on its second strike, and an unreadable URL gates
     * nothing but still steps aside for the re-ask.
     */
    fun reportStreamRefused(
        identity: String?,
        url: String? = null,
    ): Boolean {
        val key = identity?.takeIf { it.isNotBlank() }
            ?.uppercase() ?: return false
        return when (denialKindOf(url)) {
            "EXPIRED" -> false
            "ATTESTATION" -> {
                gateIdentity(key)
                true
            }
            "TOKEN" -> {
                val strikes = tokenRefusalStrikes.merge(
                    key, 1, Int::plus,
                ) ?: 1
                if (strikes >= 2) {
                    tokenRefusalStrikes.remove(key)
                    gateIdentity(key)
                }
                true
            }
            else -> true
        }
    }

    private fun clientVersion(identity: TubeIdentity): String =
        if (identity == TubeIdentity.WEB) webVersion ?: identity.defaultVersion
        else identity.defaultVersion

    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    /**
     * The context block every innertube call carries: who is
     * asking, in what language. [localeOverride] is an
     * (hl, gl) pair forced over the viewer's own - the TV
     * extraction call asks en/US whatever the viewer picked
     * (Flow's extraction locale), because the answer's
     * formats, not its words, are what that call is for.
     */
    private fun contextJson(
        identity: TubeIdentity,
        visitor: String?,
        localeOverride: Pair<String, String>? = null,
    ): String = buildString {
        append("{\"client\":{")
        append("\"clientName\":").append(q(identity.clientName))
        append(",\"clientVersion\":").append(q(clientVersion(identity)))
        append(",\"hl\":").append(
            q(localeOverride?.first ?: TubeSettingsStore.contentHl),
        )
        append(",\"gl\":").append(
            q(localeOverride?.second ?: TubeSettingsStore.trendingRegion),
        )
        if (identity == TubeIdentity.ANDROID) {
            append(",\"androidSdkVersion\":34")
            append(",\"osName\":\"Android\",\"osVersion\":\"14\"")
            append(",\"deviceMake\":\"Google\",\"deviceModel\":\"Pixel 8\"")
        }
        if (identity == TubeIdentity.ANDROID_VR ||
            identity == TubeIdentity.ANDROID_VR_1_61_48 ||
            identity == TubeIdentity.ANDROID_VR_1_43_32
        ) {
            append(",\"androidSdkVersion\":32")
            append(",\"osName\":\"Android\",\"osVersion\":")
            append(
                q(
                    if (identity == TubeIdentity.ANDROID_VR) {
                        "12L"
                    } else {
                        "12"
                    },
                ),
            )
            append(",\"deviceMake\":\"Oculus\",\"deviceModel\":\"Quest 3\"")
        }
        if (identity == TubeIdentity.IOS) {
            append(",\"osName\":\"iOS\",\"osVersion\":\"18.2.22C152\"")
            append(",\"deviceMake\":\"Apple\",\"deviceModel\":\"iPhone16,2\"")
        }
        if (identity == TubeIdentity.VISIONOS) {
            append(",\"osName\":\"visionOS\",\"osVersion\":\"26.5.23O471\"")
            append(",\"deviceMake\":\"Apple\",\"deviceModel\":\"RealityDevice17,1\"")
        }
        if (identity == TubeIdentity.VISIONOS_1_06) {
            append(",\"osName\":\"visionOS\",\"osVersion\":\"27.2\"")
            append(",\"deviceMake\":\"Apple\",\"deviceModel\":\"RealityDevice14,1\"")
        }
        if (identity == TubeIdentity.TVHTML5) {
            append(",\"osName\":\"Tizen\",\"osVersion\":\"2.4.0\"")
            append(",\"deviceMake\":\"Samsung\",\"deviceModel\":\"SmartTV\"")
        }
        if (identity == TubeIdentity.TVHTML5_SIMPLY) {
            append(",\"osName\":\"PlayStation 4\"")
            append(",\"deviceMake\":\"Sony\",\"deviceModel\":\"PS4\"")
        }
        if (visitor != null) append(",\"visitorData\":").append(q(visitor))
        append("},\"user\":{\"lockedSafetyMode\":false},\"request\":{\"internalExperimentFlags\":[],\"useSsl\":true}}")
    }

    /**
     * Reads the current WEB client version from YouTube's own homepage and
     * caches it. Best effort and once per launch: if the homepage cannot be
     * read, the compiled-in default is used and nothing fails.
     */
    private suspend fun refreshWebVersion(): Unit = withContext(Dispatchers.IO) {
        if (webVersionRefreshed) return@withContext
        webVersionRefreshed = true
        runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/")
                .header("User-Agent", TubeIdentity.WEB.userAgent)
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string() ?: return@runCatching
                WEB_VERSION_RE.find(body)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() }?.let { v ->
                        webVersion = v
                        sp?.edit()?.putString(K_WEB_VERSION, v)?.apply()
                    }
            }
        }
    }

    private val WEB_VERSION_RE = Regex(""""INNERTUBE_CLIENT_VERSION"\s*:\s*"([^"]+)"""")

    /**
     * Mints a fresh visitor identity from /visitor_id and keeps it. Null
     * means YouTube could not be reached — the caller carries on without one,
     * and YouTube assigns a fresh identity server-side for that call.
     */
    suspend fun mintVisitorData(): String? {
        val root = postRaw("visitor_id", TubeIdentity.WEB, "", includeVisitor = false)
        val v = root?.obj("responseContext")?.str("visitorData")
        if (!v.isNullOrBlank()) {
            visitorData = v
            sp?.edit()?.putString(K_VISITOR, v)
                ?.putLong(
                    K_VISITOR_SAVED_AT,
                    System.currentTimeMillis(),
                )
                ?.putLong(
                    K_VISITOR_NETWORK,
                    activeNetworkHandle() ?: -1L,
                )
                ?.apply()
        }
        return visitorData
    }

    /** One raw call, no retry: the body is context + [extra] (already JSON, no braces). */
    private suspend fun postRaw(
        endpoint: String,
        identity: TubeIdentity,
        extra: String,
        includeVisitor: Boolean,
        base: String = BASE,
        headers: Map<String, String> = emptyMap(),
        localeOverride: Pair<String, String>? = null,
    ): JsonObject? = withContext(Dispatchers.IO) {
        val body = buildString {
            append("{\"context\":")
            append(
                contextJson(
                    identity,
                    if (includeVisitor) visitorData else null,
                    localeOverride,
                ),
            )
            if (extra.isNotBlank()) append(",").append(extra)
            append("}")
        }
        val origin = if (base == MUSIC_BASE) {
            "https://music.youtube.com"
        } else {
            "https://www.youtube.com"
        }
        val req = Request.Builder()
            .url(
                if (base == MUSIC_BASE) {
                    "$base/$endpoint?prettyPrint=false"
                } else {
                    "$base/$endpoint?key=$API_KEY&prettyPrint=false"
                },
            )
            .header("User-Agent", identity.userAgent)
            .header("Content-Type", "application/json")
            .header("X-Goog-Api-Format-Version", "1")
            .header("X-YouTube-Client-Name", identity.clientId)
            .header(
                "X-YouTube-Client-Version",
                clientVersion(identity),
            )
            .header("X-Origin", origin)
            .apply {
                if (base == MUSIC_BASE) {
                    header("Accept", "application/json")
                    val hl = localeOverride?.first
                        ?: TubeSettingsStore.contentHl
                    val lang = hl.substringBefore('-')
                    header(
                        "Accept-Language",
                        when {
                            hl == "en" -> "en-US,en;q=0.9"
                            lang == "en" || hl == lang ->
                                "$hl,en;q=0.9"
                            else -> "$hl,$lang;q=0.9,en;q=0.8"
                        },
                    )
                    header("Cache-Control", "no-cache")
                }
            }
            .header("Referer", "$origin/")
            .apply {
                if (includeVisitor) {
                    visitorData?.let {
                        header("X-Goog-Visitor-Id", it)
                    }
                }
                if (identity == TubeIdentity.WEB) header("Origin", "https://www.youtube.com")
                headers.forEach { (name, value) -> header(name, value) }
            }
            .post(body.toRequestBody(JSON))
            .build()
        runCatching {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                val s = res.body?.string() ?: return@runCatching null
                json.parseToJsonElement(s) as? JsonObject
            }
        }.getOrNull()
    }

    /**
     * One call with the visitor safety net: a missing identity is minted
     * first, and a failed call is retried once after a fresh mint — a stale
     * visitor identity is the usual reason YouTube answers 401/403 here.
     * Null means the call did not come back with a usable answer.
     */
    private suspend fun post(
        endpoint: String,
        identity: TubeIdentity,
        extra: String,
        base: String = BASE,
        headers: Map<String, String> = emptyMap(),
        localeOverride: Pair<String, String>? = null,
    ): JsonObject? {
        if (identity == TubeIdentity.WEB) refreshWebVersion()
        if (visitorData == null) mintVisitorData()
        postRaw(
            endpoint, identity, extra, includeVisitor = true,
            base = base, headers = headers,
            localeOverride = localeOverride,
        )?.let { return it }
        mintVisitorData()
        return postRaw(
            endpoint, identity, extra, includeVisitor = true,
            base = base, headers = headers,
            localeOverride = localeOverride,
        )
    }

    // ------------------------------------------------------------------ feeds

    /**
     * The Home tab feed. Pass the previous page's token for the next page.
     *
     * When the first page comes back EMPTY — YouTube serves a fresh visitor
     * on some networks (datacentres included) a home of rich-grid chrome
     * and zero videos, measured 2026-12-10 — the feed falls back to the
     * Explore destinations, first page with rows wins: News, then Live,
     * Sports, Learning, Fashion (measured the same day at 198 / 71 / 30 /
     * 90 / 83 rows on this network). Gaming's Trending tab is NOT in the
     * chain: it serves game cards and zero video rows. A fallback page is
     * marked on the feed ([TubeFeed.fallback]), so the screens page it
     * with [channelMore] — its token is a browse continuation, not a home
     * one. When every destination also comes back empty, the feed is
     * honestly empty and the screens say so; a failed call (null) is NOT
     * fallen back from — that is the screens' Retry state.
     */
    suspend fun homeFeed(continuation: String? = null): TubeFeed? {
        val extra = if (continuation == null) "\"browseId\":\"FEwhat_to_watch\""
        else "\"continuation\":${q(continuation)}"
        val first = post("browse", TubeIdentity.WEB, extra)?.let { parseHome(it) }
        if (continuation != null || first == null || first.items.isNotEmpty()) return first
        for ((browseId, params) in HOME_FALLBACK_DESTINATIONS) {
            val page = exploreDestination(browseId, params)
            if (page != null && page.items.isNotEmpty()) {
                return TubeFeed(page.items, page.continuation, fallback = true)
            }
        }
        return first
    }

    /**
     * The Explore destinations the home feed falls back to, in order —
     * the browse ids Flow's ExploreDestinations measured (the ids only,
     * not their code). News carries no params: its selected tab is Top
     * stories. None of these is a general Home — News is the closest
     * thing to one, and the broadest by rows — so the order is by rows
     * measured, and the first page with rows wins.
     */
    private val HOME_FALLBACK_DESTINATIONS = listOf(
        "FEnews_destination" to null,
        "UC4R8DWoMoI7CAwX8_LjQHig" to null, // Live
        "UCEgdi0XIXXZ-qJOFPf4JSKw" to null, // Sports
        "UCtFRv9O2AHqOZjjynzrv-xg" to null, // Learning
        "UCrpQ4p1Ql_hG8rKXIKM1MOQ" to null, // Fashion
    )

    /**
     * Search. Pass the previous page's token (and no query) for the next
     * page. [filters] ride in the `params` token on the first page only —
     * a continuation token already carries the search it came from.
     */
    suspend fun search(
        query: String,
        continuation: String? = null,
        filters: TubeSearchFilters = TubeSearchFilters.DEFAULT,
        exactQuery: Boolean = false,
    ): TubeSearchResult? {
        val extra = if (continuation == null) {
            val params = filters.params(exactQuery)
            "\"query\":${q(query)}" + if (params != null) ",\"params\":${q(params)}" else ""
        } else "\"continuation\":${q(continuation)}"
        return post("search", TubeIdentity.WEB, extra)?.let { parseSearch(it) }
    }

    /**
     * Typeahead suggestions while typing, from YouTube's suggest host —
     * not an innertube door, and never retried: a suggestion the viewer
     * has typed past is worth nothing, and the next keystroke asks again.
     * Empty when the host does not answer.
     */
    suspend fun searchSuggestions(query: String): List<TubeSuggestion> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@withContext emptyList()
            runCatching {
                val url = "https://suggestqueries-clients6.youtube.com/complete/search" +
                    "?client=youtube&ds=yt&hl=" + TubeSettingsStore.contentHl +
                        "&gl=" + TubeSettingsStore.trendingRegion + "&q=" +
                    java.net.URLEncoder.encode(trimmed, "UTF-8")
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", TubeIdentity.WEB.userAgent)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use emptyList()
                    val body = res.body?.string() ?: return@use emptyList()
                    TubeSearchSuggestions.parse(body)
                }
            }.getOrDefault(emptyList())
        }

    /**
     * The streams for one video — the play call, as ANDROID_VR. Null =
     * not playable. One exception: a video that is live now but whose
     * VR answer carries no HLS manifest (the identity that gives plain
     * files is not the one that reliably gives the live manifest) is
     * asked again as IOS, and only the manifest — and the live-now
     * truth — is taken from that answer; everything else stays the VR
     * answer's. A finished stream with playable files never makes the
     * second call: it plays its files like any upload.
     */
    suspend fun player(
        videoId: String,
        includeWebClients: Boolean = false,
        skipIdentities: Set<String> = emptySet(),
        forceSabr: Boolean = false,
    ): TubePlayback? {
        // A wall at /player issues no stream URLs, so no
        // 403 ever reaches the stream re-roll, and a retry
        // would ask again with the same walled visitor:
        // when the whole ladder's answers say bot wall,
        // the visitor is replaced once and the ladder
        // walks again (Flow's player-wall step). The
        // first answer stands for the error card when the
        // re-roll is unavailable or still fails.
        val generation = identityGeneration
        val reasons = mutableListOf<String>()
        val first = walkPlayerLadder(
            videoId, includeWebClients, skipIdentities,
            reasons, forceSabr,
        )
        // A forced SABR ask stands or falls on the session
        // alone (Flow): no wall re-roll, no direct winner
        // quietly replacing it. The caller falls back to
        // the demotion ladder when this returns no session.
        Log.i("MHDIAG",
            "player ladder videoId=$videoId forceSabr=$forceSabr " +
                "playable=${first != null && isPlayable(first)} " +
                "reasons=${reasons.joinToString(" | ")}",
        )
        if (forceSabr) return first
        if (first != null && isPlayable(first)) {
            lastPlayerBlock = null
            return first
        }
        if (!wallExplains(reasons)) {
            lastPlayerBlock = null
            return first
        }
        if (!rerollAfterPlayerWall(generation)) {
            lastPlayerBlock = "BOT_WALL"
            return first
        }
        val retryReasons = mutableListOf<String>()
        val retry = walkPlayerLadder(
            videoId, includeWebClients, skipIdentities,
            retryReasons,
        )
        Log.i("MHDIAG",
            "player ladder retry videoId=$videoId " +
                "playable=${retry != null && isPlayable(retry)} " +
                "reasons=${retryReasons.joinToString(" | ")}",
        )
        lastPlayerBlock = when {
            retry != null && isPlayable(retry) -> null
            wallExplains(retryReasons) -> "NETWORK_WALL"
            else -> null
        }
        return retry ?: first
    }

    /**
     * A SABR session's reload: the server demanded a fresh
     * player answer (RELOAD_PLAYER_RESPONSE), so the SAME
     * client that opened the session is asked again — never
     * the SABR order, which would contradict the answer the
     * server is tracking (Flow's reload rule). The reload
     * token rides playbackContext.reloadPlaybackContext,
     * the session's cpn stays stable (a fresh one reads as
     * a new playback and re-triggers the demand), and a
     * fresh BotGuard mint binds to the new session the same
     * way the first did: player token in StreamerContext.
     * Null when the fresh answer carries no session with a
     * picture and a sound format to ask it for.
     */
    suspend fun sabrReload(
        videoId: String,
        identityName: String,
        reloadToken: String?,
        cpn: String,
    ): TubePlayback? {
        val identity = when (identityName.uppercase()) {
            TubeIdentity.MWEB.name -> TubeIdentity.MWEB
            TubeIdentity.WEB.name -> TubeIdentity.WEB
            else -> return null
        }
        if (visitorData == null) mintVisitorData()
        val visitor = visitorData ?: return null
        val context = appContext ?: return null
        val minted = TubePoToken.mint(context, videoId, visitor, API_KEY)
            ?: return null
        val decoder = decoderPlayer()
        val playbackContext = buildString {
            append(",\"playbackContext\":{")
            var first = true
            if (decoder != null) {
                append(
                    "\"contentPlaybackContext\":{" +
                        "\"signatureTimestamp\":${decoder.second}}",
                )
                first = false
            }
            if (!reloadToken.isNullOrEmpty()) {
                if (!first) append(",")
                append(
                    "\"reloadPlaybackContext\":{" +
                        "\"reloadPlaybackParams\":{" +
                        "\"token\":${q(reloadToken)}}}",
                )
            }
            append("}")
        }
        val root = post(
            "player", identity,
            "\"videoId\":${q(videoId)}," +
                "\"contentCheckOk\":true," +
                "\"racyCheckOk\":true," +
                "\"cpn\":${q(cpn)}" + playbackContext +
                ",\"serviceIntegrityDimensions\":{" +
                "\"poToken\":${q(minted.playerToken)}}",
            localeOverride = "en" to "US",
        ) ?: return null
        val answer = parsePlayer(root) ?: return null
        val bound = answer.copy(
            sabrPoToken = minted.playerToken,
            sabrVisitorData = visitorData,
            sourceIdentity = identity.name,
        )
        return bound.takeIf {
            it.hasSabrSession &&
                it.bestVideoOnly != null &&
                it.bestAudio != null
        }
    }

    /**
     * A live SABR session's attestation refresh: the server
     * cut media demanding attestation (status 3), so a
     * fresh BotGuard mint is forced — never the held token
     * it just refused — under the session's own visitor,
     * and its videoId-bound player token goes back into
     * the session's StreamerContext (Flow's urgent
     * refresh). Null when the mint cannot be done; the
     * caller ends the session plainly then.
     */
    suspend fun sabrRefreshPoToken(
        videoId: String,
        sessionVisitorData: String,
    ): String? {
        val visitor = sessionVisitorData.ifBlank {
            if (visitorData == null) mintVisitorData()
            visitorData ?: return null
        }
        val context = appContext ?: return null
        val minted = TubePoToken.mint(
            context, videoId, visitor, API_KEY,
            forceFresh = true,
        ) ?: return null
        return minted.playerToken.ifBlank { null }
    }

    /** A winner plays whole, as the ladder judges it. */
    private fun isPlayable(pb: TubePlayback): Boolean =
        pb.hlsManifestUrl != null ||
            pb.muxedStreams.isNotEmpty() ||
            (pb.bestVideoOnly != null && pb.bestAudio != null)

    private suspend fun walkPlayerLadder(
        videoId: String,
        includeWebClients: Boolean,
        skipIdentities: Set<String>,
        reasons: MutableList<String>,
        forceSabr: Boolean = false,
    ): TubePlayback? {
        // Flow asks a ladder of clients, never one alone, leading
        // with VISIONOS (direct URLs, no PO Token); ANDROID_VR is
        // gated below it. Ours stands the same order and falls
        // through when an answer is missing or holds nothing
        // playable; the first playable answer wins, and if none
        // is playable the first real answer stands for the error
        // card. skipIdentities leaves out a winner whose stream
        // refused to open, so the re-ask reaches the next client.
        // The Network stream-client pick is asked before the ladder
        // (web picks only where includeWebClients stands: the watch
        // page — Shorts, music and downloads skip them, Flow's
        // rule), and its unplayable answer falls through the same.
        // The TV pick is the solved TV answer first, not the
        // plain ciphered one (Flow's chosen-TV step); when it
        // cannot be solved the ladder below still runs.
        if (!forceSabr && TubeSettingsStore.streamClient ==
            TubeStreamClient.TV &&
            TubeIdentity.TVHTML5.name !in skipIdentities
        ) {
            tizenPlayback(videoId, reasons)?.let { return it }
        }
        // The fast client is VISIONOS alone, and a gate on it
        // walls the visitor, not just that client: the other
        // app clients stop at the same minute, so the solved
        // TV answer is asked before them, not behind them
        // (Flow's walled step). When it cannot be solved the
        // ladder below still runs, gated client last.
        if (!forceSabr && isGated(TubeIdentity.VISIONOS.name) &&
            TubeIdentity.TVHTML5.name !in skipIdentities
        ) {
            tizenPlayback(videoId, reasons)?.let { return it }
        }
        var pb: TubePlayback? = null
        // Flow's order whole: the pick, VISIONOS, the solved TV
        // step, the VR builds, IOS, MOBILE last. A null step is
        // the TV answer. A client GVS is refusing walks last,
        // not first -- demoted, never dropped, so the demoted
        // retry still reaches it when nothing else answers.
        val sequence = mutableListOf<String?>()
        if (forceSabr) {
            // Flow's forced escalation: only the SABR
            // clients are asked, MWEB before WEB, WEB
            // first when the viewer picked Web, so a
            // forced reload stays on their client. A
            // direct winner's answer carries no session
            // at all, which is why escalation must
            // re-ask instead of reusing that answer.
            val order = if (TubeSettingsStore.streamClient ==
                TubeStreamClient.WEB
            ) {
                listOf(TubeIdentity.WEB.name, TubeIdentity.MWEB.name)
            } else {
                listOf(TubeIdentity.MWEB.name, TubeIdentity.WEB.name)
            }
            sequence += order.filter { it !in skipIdentities }
        } else {
            val names = TubeSettingsStore.streamClient
                .ladderNames(includeWebClients)
                .filter { it !in skipIdentities }
            for (name in names) {
                sequence += name
                if (name == TubeIdentity.VISIONOS.name) sequence += null
            }
            if (null !in sequence) sequence.add(0, null)
            // Flow's durable step: a web client carrying a
            // BotGuard token, MWEB before WEB, ranked above
            // every unattested client below it - the VR
            // builds are served only until GVS cuts them.
            val webAt = sequence.indexOf(null) + 1
            listOf(
                TubeIdentity.MWEB.name,
                TubeIdentity.WEB.name,
            ).filter { it !in names && it !in skipIdentities }
                .forEachIndexed { i, name ->
                    sequence.add(webAt + i, name)
                }
            if (TubeIdentity.TVHTML5.name in skipIdentities) {
                sequence.remove(null)
            }
        }
        val steps = sequence.sortedBy {
            if (it != null && isGated(it)) 1 else 0
        }
        var minted: TubePoToken.Minted? = null
        var mintTried = false
        for (step in steps) {
            if (step == null) {
                tizenPlayback(videoId, reasons)?.let { return it }
                continue
            }
            val identity = TubeIdentity.entries
                .find { it.name == step } ?: continue
            // The clients Flow marks for a signature timestamp
            // carry the decoder's, or their signatures would not
            // match the player they are solved against.
            val needsSts = identity == TubeIdentity.MOBILE ||
                identity == TubeIdentity.MWEB ||
                identity == TubeIdentity.WEB ||
                identity == TubeIdentity.TVHTML5_SIMPLY
            val decoder = if (needsSts) decoderPlayer() else null
            val stsExtra = decoder?.let {
                ",\"playbackContext\":{" +
                    "\"contentPlaybackContext\":{" +
                    "\"signatureTimestamp\":${it.second}}}"
            } ?: ""
            val webFamily =
                identity == TubeIdentity.MWEB ||
                    identity == TubeIdentity.WEB
            if (webFamily && !mintTried) {
                mintTried = true
                if (visitorData == null) mintVisitorData()
                val visitor = visitorData
                val context = appContext
                if (visitor != null && context != null) {
                    minted = TubePoToken.mint(
                        context, videoId, visitor,
                        API_KEY,
                    )
                }
            }
            val potExtra = if (webFamily) {
                minted?.let {
                    ",\"serviceIntegrityDimensions\":" +
                        "{\"poToken\":" +
                        q(it.playerToken) + "}"
                } ?: ""
            } else {
                ""
            }
            val root = post(
                "player", identity,
                "\"videoId\":${q(videoId)}," +
                    "\"contentCheckOk\":true," +
                    "\"racyCheckOk\":true" + stsExtra +
                    potExtra,
                localeOverride = "en" to "US",
            )
            if (root == null) {
                reasons += "${identity.name}: " +
                    "timeout or null response"
                continue
            }
            var answer = parsePlayer(root)
            if (answer == null) {
                reasons += "${identity.name}: " +
                    refusalReason(root)
                continue
            }
            // Ciphered formats are solved, never left unplayable,
            // and an unsolved n drops its stream -- except on
            // MOBILE, the last resort, where Flow keeps the raw
            // n rather than lose the only answer left.
            if (answer.streams.any { it.cipher != null }) {
                val solver = decoder ?: decoderPlayer()
                if (solver != null) {
                    answer = answer.copy(
                        streams = solveStreams(
                            answer.streams, solver.first,
                            allowRawN =
                                identity == TubeIdentity.MOBILE,
                        ),
                    )
                }
            }
            // An explicitly non-null local keeps the
            // type the null check proved: assigning
            // `answer` inside let drops its smart cast,
            // and inference alone stays nullable.
            var resolved: TubePlayback = answer
            if (webFamily) {
                // The SABR session binds to the same mint:
                // StreamerContext.po_token carries the
                // videoId-bound PLAYER token, visitor
                // beside it -- the binding Flow measured
                // working; the streaming token rides the
                // direct URLs as pot= below, not the
                // session.
                minted?.let { tokens ->
                    resolved = resolved.copy(
                        sabrPoToken = tokens.playerToken,
                        sabrVisitorData = visitorData,
                    )
                }
                minted?.let { tokens ->
                    resolved = resolved.copy(
                        streams = resolved.streams.map { s ->
                            val url = s.url
                            if (url == null ||
                                url.contains("pot=")
                            ) {
                                s
                            } else {
                                val sep = if ('?' in url) {
                                    "&"
                                } else {
                                    "?"
                                }
                                s.copy(
                                    url = url + sep + "pot=" +
                                        URLEncoder.encode(
                                            tokens.streamingToken,
                                            "UTF-8",
                                        ),
                                )
                            }
                        },
                    )
                }
            }
            answer = resolved.copy(sourceIdentity = identity.name)
            if (pb == null ||
                (answer.hasSabrSession && !pb!!.hasSabrSession)
            ) {
                pb = answer
            }
            // A winner plays whole: a manifest, a muxed stream,
            // or picture and sound together. Video alone is a
            // silent page, not a win (Flow asks both). A
            // forced SABR ask wins only on a session with a
            // picture and a sound format to ask it for; a
            // session alone cannot play, and direct formats
            // alone are what just refused.
            val winner = if (forceSabr) {
                answer.hasSabrSession &&
                    resolved.bestVideoOnly != null &&
                    resolved.bestAudio != null
            } else {
                resolved.hlsManifestUrl != null ||
                    resolved.muxedStreams.isNotEmpty() ||
                    (resolved.bestVideoOnly != null &&
                        resolved.bestAudio != null)
            }
            if (winner) {
                pb = answer
                break
            }
            if (forceSabr && !answer.hasSabrSession) {
                // No session in this answer: it must not
                // stand as the forced result.
                if (pb === answer) pb = null
            }
            reasons += "${identity.name}: " + when {
                resolved.streams.isEmpty() ->
                    "no adaptive formats"
                resolved.bestVideoOnly == null &&
                    resolved.muxedStreams.isEmpty() ->
                    "no video formats with direct URLs"
                resolved.bestAudio == null &&
                    resolved.muxedStreams.isEmpty() ->
                    "no audio formats with direct URLs"
                else -> "formats, none resolvable"
            }
        }
        pb ?: return null
        val needsManifest = pb.hlsManifestUrl == null &&
            (pb.isLiveNow || (pb.isLive && pb.videoStreams.isEmpty()))
        if (!needsManifest) return pb
        val ios = post(
            "player", TubeIdentity.IOS,
            "\"videoId\":${q(videoId)}," +
                "\"contentCheckOk\":true," +
                "\"racyCheckOk\":true",
            localeOverride = "en" to "US",
        )
            ?.let { parsePlayer(it) } ?: return pb
        return pb.copy(
            hlsManifestUrl = ios.hlsManifestUrl,
            isLiveNow = pb.isLiveNow || ios.isLiveNow,
        )
    }

    // ------------------------------------------------------ TV solved step

    /**
     * The decoder player the TV signatures are solved against, kept
     * 24 hours in prefs so a fresh process does not refetch it in
     * front of the first walled video (Flow keeps it the same way).
     */
    private var decoderPlayerId: String? = null
    private var decoderSts: Int? = null
    private var decoderExpiryMs: Long = 0L

    private suspend fun decoderPlayer(): Pair<String, Int>? {
        val now = System.currentTimeMillis()
        val cachedId = decoderPlayerId
            ?: sp?.getString(K_NSIG_PLAYER, null)?.takeIf { it.isNotEmpty() }
        val cachedSts = decoderSts
            ?: sp?.getInt(K_NSIG_STS, 0)?.takeIf { it != 0 }
        val expiry = if (decoderExpiryMs != 0L) decoderExpiryMs
            else sp?.getLong(K_NSIG_EXPIRY, 0L) ?: 0L
        if (cachedId != null && cachedSts != null && now < expiry) {
            decoderPlayerId = cachedId
            decoderSts = cachedSts
            decoderExpiryMs = expiry
            return cachedId to cachedSts
        }
        val body = decoderGet(DECODER_LATEST_PLAYER) ?: return null
        val root = runCatching {
            json.parseToJsonElement(body) as? JsonObject
        }.getOrNull() ?: return null
        val id = root.str("player")?.takeIf { it.isNotEmpty() }
            ?: return null
        val sts = root.int("signatureTimestamp")?.takeIf { it != 0 }
            ?: return null
        decoderPlayerId = id
        decoderSts = sts
        decoderExpiryMs = now + DECODER_TTL_MS
        sp?.edit()
            ?.putString(K_NSIG_PLAYER, id)
            ?.putInt(K_NSIG_STS, sts)
            ?.putLong(K_NSIG_EXPIRY, decoderExpiryMs)
            ?.apply()
        return id to sts
    }

    /** One decoder call; null on any failure, never fatal. */
    private suspend fun decoderGet(url: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", DECODER_UA)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) null
                    else res.body?.string()
                }
            }.getOrNull()
        }

    /** The decoder's answers sit at responses[0].data, keyed by input. */
    private suspend fun decoderData(url: String): JsonObject? {
        val body = decoderGet(url) ?: return null
        val root = runCatching {
            json.parseToJsonElement(body) as? JsonObject
        }.getOrNull() ?: return null
        val first = root.arr("responses")?.firstOrNull() as? JsonObject
            ?: return null
        return first.obj("data")
    }

    /**
     * One format's signatureCipher read apart: the unsigned URL, the
     * scrambled signature, and the parameter the solved signature
     * goes in (`sp`, defaulting to `signature`).
     */
    private fun parseCipher(
        cipher: String?,
    ): Triple<String, String, String>? {
        if (cipher.isNullOrBlank()) return null
        val fields = cipher.split('&').mapNotNull { pair ->
            val at = pair.indexOf('=')
            if (at <= 0) null
            else pair.substring(0, at) to runCatching {
                URLDecoder.decode(pair.substring(at + 1), "UTF-8")
            }.getOrDefault(pair.substring(at + 1))
        }.toMap()
        val url = fields["url"]?.takeIf { it.isNotBlank() } ?: return null
        val sig = fields["s"]?.takeIf { it.isNotBlank() } ?: return null
        val param = fields["sp"]?.takeIf { it.isNotBlank() }
            ?: "signature"
        return Triple(url, sig, param)
    }

    private val N_PARAM_RE = Regex("([?&])n=([^&]+)")

    /**
     * Every ciphered stream solved in two batched decoder calls -
     * signatures first, then the `n` throttling parameter of the
     * signed URLs. A stream that cannot be solved keeps no URL and
     * stays unplayable, exactly as it arrived.
     */
    private suspend fun solveStreams(
        streams: List<TubeStream>,
        decoderPlayerId: String,
        allowRawN: Boolean = false,
    ): List<TubeStream> {
        val ciphers = streams.associateWith { parseCipher(it.cipher) }
        val wanted = ciphers.values.mapNotNull { it?.second }.distinct()
        val solved = mutableMapOf<String, String>()
        if (wanted.isNotEmpty()) {
            val joined = wanted.joinToString(",") {
                URLEncoder.encode(it, "UTF-8")
            }
            val data = decoderData(
                "$DECODER_DECODE?player=$decoderPlayerId&sig=$joined",
            )
            if (data != null) {
                for (sig in wanted) {
                    data.str(sig)?.takeIf { it.isNotEmpty() }
                        ?.let { solved[sig] = it }
                }
            }
        }
        val signed = streams.map { stream ->
            val cipher = ciphers[stream]
            when {
                cipher == null -> stream
                solved[cipher.second] == null ->
                    stream.copy(url = null)
                else -> {
                    val sep = if ('?' in cipher.first) "&" else "?"
                    val encoded = URLEncoder.encode(
                        solved.getValue(cipher.second), "UTF-8",
                    )
                    stream.copy(
                        url = "${cipher.first}$sep" +
                            "${cipher.third}=$encoded",
                        cipher = null,
                    )
                }
            }
        }
        val rawNs = signed.mapNotNull { stream ->
            stream.url?.let { N_PARAM_RE.find(it)?.groupValues?.get(2) }
        }.map {
            runCatching { URLDecoder.decode(it, "UTF-8") }
                .getOrDefault(it)
        }.distinct()
        if (rawNs.isEmpty()) return signed
        val joined = rawNs.joinToString(",") {
            URLEncoder.encode(it, "UTF-8")
        }
        val data = decoderData(
            "$DECODER_DECODE?player=$decoderPlayerId&n=$joined",
        )
        val decoded = if (data == null) {
            emptyMap()
        } else {
            rawNs.mapNotNull { n ->
                data.str(n)?.takeIf { it.isNotEmpty() && it != n }
                    ?.let { n to it }
            }.toMap()
        }
        // A stream whose n stays unsolved is dropped, never
        // kept with its raw throttling parameter (Flow drops
        // the format the same way): the raw n is exactly what
        // GVS refuses or throttles to a stop.
        return signed.map { stream ->
            val url = stream.url ?: return@map stream
            val match = N_PARAM_RE.find(url) ?: return@map stream
            val raw = runCatching {
                URLDecoder.decode(match.groupValues[2], "UTF-8")
            }.getOrDefault(match.groupValues[2])
            val replacement = decoded[raw]
                ?: return@map if (allowRawN) {
                    stream
                } else {
                    stream.copy(url = null)
                }
            stream.copy(
                url = url.replaceFirst(
                    N_PARAM_RE,
                    "$1n=" + URLEncoder.encode(replacement, "UTF-8"),
                ),
            )
        }
    }

    /**
     * How long the content bytes stay refused behind a start
     * pre-roll: 0.8 of the skip offset, capped at 8 seconds (Flow's
     * measured rule on this client). No start placement, no wait.
     */
    private fun prerollWaitMs(root: JsonObject): Long {
        val placements = root.arr("adPlacements") ?: return 0L
        val waits = placements.mapNotNull { element ->
            val renderer = (element as? JsonObject)
                ?.obj("adPlacementRenderer") ?: return@mapNotNull null
            val kind = renderer.obj("config")
                ?.obj("adPlacementConfig")?.str("kind")
            if (kind != "AD_PLACEMENT_KIND_START") {
                return@mapNotNull null
            }
            val skip = renderer.obj("renderer")
                ?.obj("instreamVideoAdRenderer")
                ?.str("skipOffsetMilliseconds")?.toLongOrNull()
            if (skip == null) 8_000L else (skip * 0.8).toLong()
        }
        return waits.maxOrNull()?.coerceAtMost(8_000L) ?: 0L
    }

    /**
     * The TV client's streams with their signatures solved - the
     * source that keeps serving a visitor the app clients wall
     * (Flow's TV_TIZEN step). The player call carries the decoder's
     * signature timestamp, or the signatures would not match the
     * player they are solved against. Null when any step is
     * unavailable; the caller falls back to what it had. A live
     * broadcast is refused by this client and reads as null here,
     * so the live manifest path above stays the live source.
     */
    private suspend fun tizenPlayback(
        videoId: String,
        reasons: MutableList<String>? = null,
    ): TubePlayback? {
        val (decoderId, sts) = decoderPlayer() ?: run {
            reasons?.add("TVHTML5: not asked " +
                "(decoder unavailable)")
            return null
        }
        val root = post(
            "player", TubeIdentity.TVHTML5,
            "\"videoId\":${q(videoId)}," +
                "\"contentCheckOk\":true," +
                "\"racyCheckOk\":true," +
                "\"playbackContext\":{" +
                "\"contentPlaybackContext\":{" +
                "\"signatureTimestamp\":$sts}}",
            localeOverride = "en" to "US",
        ) ?: run {
            reasons?.add("TVHTML5: timeout or null response")
            return null
        }
        val answeredAt = SystemClock.elapsedRealtime()
        val parsed = parsePlayer(root) ?: run {
            reasons?.add("TVHTML5: ${refusalReason(root)}")
            return null
        }
        val solved = parsed.copy(
            streams = solveStreams(parsed.streams, decoderId),
            sourceIdentity = TubeIdentity.TVHTML5.name,
        )
        val hasVideo = solved.videoStreams.any { it.height > 0 }
        val hasAudio = solved.audioStreams.isNotEmpty()
        if (!hasVideo || !hasAudio) {
            reasons?.add(
                "TVHTML5: ${solved.streams.size} formats solved",
            )
            return null
        }
        val waitMs = prerollWaitMs(root) -
            (SystemClock.elapsedRealtime() - answeredAt)
        if (waitMs > 0) delay(waitMs)
        return solved
    }

    /**
     * A song's synced lyrics: the caption track the player answer carried
     * ([TubeLyrics.pickTrack] over [TubePlayback.captions]), fetched as
     * WebVTT from the timed-text address YouTube itself served and parsed
     * into timed lines. Empty when the answer carries no track, the fetch
     * fails, or the track holds no words — the full player says so plainly
     * instead of inventing lyrics from anywhere else.
     */
    suspend fun lyrics(playback: TubePlayback): List<TubeLyricLine> =
        withContext(Dispatchers.IO) {
            val track = TubeLyrics.pickTrack(playback.captions)
                ?: return@withContext emptyList()
            runCatching {
                val req = Request.Builder()
                    .url(track.vttUrl())
                    .header("User-Agent", TubeIdentity.WEB.userAgent)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use emptyList()
                    val body = res.body?.string() ?: return@use emptyList()
                    TubeLyrics.parseVtt(body)
                }
            }.getOrDefault(emptyList())
        }

    /**
     * One caption track as a transcript: the same timed text the
     * lyrics read, for the track the viewer picked in the transcript
     * sheet (Flow reads its transcript from the caption track too).
     * Empty when the fetch fails or the track holds no words.
     */
    suspend fun transcript(track: TubeCaptionTrack): List<TubeLyricLine> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(track.vttUrl())
                    .header("User-Agent", TubeIdentity.WEB.userAgent)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use emptyList()
                    val body = res.body?.string() ?: return@use emptyList()
                    TubeLyrics.parseVtt(body)
                }
            }.getOrDefault(emptyList())
        }

    /** The watch page's remainder (related videos). Token for the next page. */

    /** Dislike count via Return YouTube Dislike, as Flow does. Null on any failure. */
    suspend fun dislikeCount(videoId: String): Long? {
        if (!TubeSettingsStore.dislikesEnabled) return null
        return withContext(Dispatchers.IO) {
        try {
            val req = okhttp3.Request.Builder()
                .url("https://returnyoutubedislikeapi.com/votes?videoId=" + videoId)
                .header("User-Agent", "MovieHouse")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                val obj = kotlinx.serialization.json.Json.parseToJsonElement(body) as? JsonObject
                obj?.get("dislikes")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() }
            }
        } catch (e: Exception) { null }
        }
    }

    /**
     * The Details page's facts for one item, gathered the way Flow
     * gathers its MediaInfo: the watch-next answer for owner, upload
     * date and subscribers, the player answer for duration and the
     * best audio format (highest-bitrate adaptive audio, else the
     * highest-bitrate muxed audio), and Return YouTube Dislike for
     * views, likes and dislikes. A part that fails leaves its facts
     * null; the page prints only what stands.
     */
    suspend fun mediaDetails(videoId: String): TubeMediaDetails {
        val next = runCatching { watchNext(videoId) }.getOrNull()
        val playback = runCatching { player(videoId) }.getOrNull()
        val votes = withContext(Dispatchers.IO) {
            runCatching {
                val req = okhttp3.Request.Builder()
                    .url(
                        "https://returnyoutubedislikeapi.com/votes?videoId=" +
                            videoId,
                    )
                    .header("User-Agent", "MovieHouse")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    kotlinx.serialization.json.Json
                        .parseToJsonElement(body) as? JsonObject
                }
            }.getOrNull()
        }
        fun vote(key: String): Long? =
            (votes?.get(key) as? kotlinx.serialization.json.JsonPrimitive)
                ?.content?.toLongOrNull()
        val bestAudio = playback?.streams
            ?.filter { it.isAudioOnly && !it.isMuxed }
            ?.maxByOrNull { it.bitrate }
            ?: playback?.streams
                ?.filter { it.isAudioOnly }
                ?.maxByOrNull { it.bitrate }
        return TubeMediaDetails(
            title = playback?.title?.takeIf { it.isNotBlank() },
            author = next?.channelName?.takeIf { it.isNotBlank() }
                ?: playback?.channelName?.takeIf { it.isNotBlank() },
            authorId = next?.channelId?.takeIf { it.isNotBlank() }
                ?: playback?.channelId?.takeIf { it.isNotBlank() },
            subscribers = next?.subscriberText?.trim()
                ?.takeIf { it.isNotEmpty() },
            uploadDate = next?.publishedText?.takeIf { it.isNotBlank() },
            viewCount = vote("viewCount"),
            likeCount = vote("likes"),
            dislikeCount = vote("dislikes"),
            durationSeconds = playback?.lengthSeconds?.takeIf { it > 0 },
            mimeType = bestAudio?.mimeType,
            bitrate = bestAudio?.bitrate?.toLong()?.takeIf { it > 0 },
            sampleRate = bestAudio?.audioSampleRate,
            contentLength = bestAudio?.contentLength,
            qualityLabel = bestAudio?.qualityLabel,
            itag = bestAudio?.itag,
        )
    }

    suspend fun watchNext(videoId: String, continuation: String? = null): TubeWatchNext? {
        val extra = if (continuation == null) "\"videoId\":${q(videoId)}"
        else "\"continuation\":${q(continuation)}"
        return post("next", TubeIdentity.WEB, extra)
            ?.let { parseNext(it, videoId) }
    }

    /**
     * One page of the endless Shorts reel chain. There is no Shorts
     * browse feed (FEshorts answers HTTP 400 on every identity), but
     * `reel/reel_watch_sequence` is YouTube's own anonymous reel feed:
     * asked with the seedless first-page token it answers one entry and
     * the continuation of the rest, and every page names the next, so
     * the reel need not end where the home feed's shelf does. Pass the
     * previous page's token for the next page; null asks for the first.
     *
     * IOS first, for the small page (see [TubeIdentity.IOS]); ANDROID
     * answers the same chain when IOS comes back empty or not at all.
     * Null means neither identity answered — the reel keeps whatever it
     * already has and asks again on the next swipe.
     */
    suspend fun shortsSequence(continuation: String? = null): TubeShortsPage? {
        val extra = "\"sequenceParams\":${q(continuation ?: SHORTS_FIRST_PAGE)}"
        val ios = post("reel/reel_watch_sequence", TubeIdentity.IOS, extra)
            ?.let { parseShortsSequence(it) }
        if (ios != null && ios.shorts.isNotEmpty()) return ios
        val android = post("reel/reel_watch_sequence", TubeIdentity.ANDROID, extra)
            ?.let { parseShortsSequence(it) }
        return android?.takeIf { it.shorts.isNotEmpty() } ?: ios ?: android
    }

    /**
     * The Like and Comments counts for the Short on screen (Flow's reel
     * overlay): one `reel/reel_item_watch` for that reel, player answer
     * disabled so the reply stays small. The counts are read wherever
     * the answer prints them — the legacy like button and the comment
     * count text — and either may be missing. Null when neither stands.
     */
    private val shortsOverlayCache =
        mutableMapOf<String, Pair<Long, TubeShortsOverlay?>>()

    suspend fun shortsOverlay(videoId: String): TubeShortsOverlay? {
        // Flow keeps each reel's overlay for thirty minutes; scrolling
        // back to a Short must not ask YouTube again.
        val now = System.currentTimeMillis()
        shortsOverlayCache[videoId]?.let { (at, cached) ->
            if (now - at < 30 * 60_000L) return cached
        }
        val extra = "\"playerRequest\":{\"videoId\":${q(videoId)}}," +
            "\"disablePlayerResponse\":true"
        val root = post("reel/reel_item_watch", TubeIdentity.WEB, extra) ?: return null
        // Legacy shape first, then the view-model shape the web answer
        // carries now (Flow reads both).
        val like = findText(root, "likeCountText")
            ?: findObject(root, "likeButtonViewModel")
                ?.let { findString(it, "title") }
        val comments = findText(root, "commentCountText")
            ?: findObject(root, "commentCount")?.text()
            ?: findCommentButtonTitle(root)
        val sound = findObject(root, "pivotButtonViewModel")
            ?.obj("soundAttributionTitle")?.str("content")
            ?: findObject(root, "pivotButtonRenderer")
                ?.obj("contentDescription")?.text()
        val linked = findLinkedVideo(root)
        // The channel the overlay itself names (Flow reads both shapes):
        // view-model channel bar first, legacy header behind it, so the
        // channel row and Subscribe stand even when the feed card and
        // the player answer carry no channel.
        val channelBar = findObject(root, "reelChannelBarViewModel")
        val header = findObject(root, "reelPlayerHeaderRenderer")
        val channelName = channelBar?.obj("channelName")?.str("content")
            ?: header?.obj("channelTitleText")?.text()
        val channelId = channelBar?.let { findObject(it, "browseEndpoint") }?.str("browseId")
            ?: header?.obj("channelNavigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
            ?: findObject(root, "subscribeButtonRenderer")?.str("channelId")
        val channelAvatar = channelBar
            ?.obj("decoratedAvatarViewModel")?.obj("decoratedAvatarViewModel")
            ?.obj("avatar")?.obj("avatarViewModel")?.obj("image")?.bestSourceUrl()
            ?: header?.obj("channelThumbnail")?.bestThumb()
        val overlayTitle = findObject(root, "shortsVideoTitleViewModel")
            ?.obj("text")?.str("content")
            ?: header?.obj("reelTitleText")?.text()
        if (like.isNullOrBlank() && comments.isNullOrBlank() &&
            sound.isNullOrBlank() && linked == null &&
            channelName.isNullOrBlank()
        ) return null
        val overlay = TubeShortsOverlay(
            likeCountText = like?.takeIf { it.isNotBlank() },
            commentCountText = comments?.takeIf { it.isNotBlank() },
            soundTitle = sound?.takeIf { it.isNotBlank() },
            linkedVideoId = linked?.first,
            linkedVideoTitle = linked?.second,
            channelId = channelId?.takeIf { it.isNotBlank() },
            channelName = channelName?.takeIf { it.isNotBlank() },
            channelAvatarUrl = channelAvatar?.takeIf { it.isNotBlank() },
            title = overlayTitle?.takeIf { it.isNotBlank() },
        )
        shortsOverlayCache[videoId] = now to overlay
        return overlay
    }

    /** First object anywhere in the tree standing under [key]. */
    private fun findObject(node: JsonObject, key: String): JsonObject? {
        node.obj(key)?.let { return it }
        for (value in node.values) {
            when (value) {
                is JsonObject -> findObject(value, key)?.let { return it }
                is JsonArray -> for (item in value) {
                    (item as? JsonObject)?.let { findObject(it, key) }?.let { return it }
                }
                else -> Unit
            }
        }
        return null
    }

    /** First printed text anywhere in the tree standing under [key]. */
    private fun findText(node: JsonObject, key: String): String? =
        findObject(node, key)?.text()

    /** First plain string anywhere in the tree standing under [key]. */
    private fun findString(node: JsonObject, key: String): String? {
        node.str(key)?.takeIf { it.isNotBlank() }?.let { return it }
        for (value in node.values) {
            when (value) {
                is JsonObject -> findString(value, key)?.let { return it }
                is JsonArray -> for (item in value) {
                    (item as? JsonObject)?.let { findString(it, key) }
                        ?.let { return it }
                }
                else -> Unit
            }
        }
        return null
    }

    /** The view-model comment button's printed count, by its icon name. */
    private fun findCommentButtonTitle(node: JsonObject): String? {
        if (node.str("iconName") == "SHORTS_COMMENT") {
            node.str("title")?.takeIf { it.isNotBlank() }?.let { return it }
        }
        for (value in node.values) {
            when (value) {
                is JsonObject -> findCommentButtonTitle(value)?.let { return it }
                is JsonArray -> for (item in value) {
                    (item as? JsonObject)?.let { findCommentButtonTitle(it) }
                        ?.let { return it }
                }
                else -> Unit
            }
        }
        return null
    }

    /**
     * The full video a reel links to, from its carousel: the button
     * whose tap is a watch endpoint, with its printed title. The same
     * carousel holds the sound pivot and links to other reels, which
     * open through a reel endpoint instead.
     */
    private fun findLinkedVideo(root: JsonObject): Pair<String, String?>? {
        val carousel = findObject(root, "reelCarouselViewModel") ?: return null
        val buttons = carousel.arr("buttonViewModels") ?: return null
        for (entry in buttons) {
            val button = (entry as? JsonObject)
                ?.obj("reelCarouselButtonViewModel")
                ?.obj("buttonViewModel")?.obj("buttonViewModel") ?: continue
            val videoId = button.obj("onTap")?.obj("innertubeCommand")
                ?.obj("watchEndpoint")?.str("videoId") ?: continue
            val title = button.obj("titleFormatted")?.str("content")
                ?: button.str("accessibilityText")
            return videoId to title?.trim()?.takeIf { it.isNotEmpty() }
        }
        return null
    }

    /** The seedless reel chain's first page: YouTube's own token for it. */
    private const val SHORTS_FIRST_PAGE = "CA8%3D"
    private const val MUSIC_VIDEO_KNOWN_CAP = 300

    /**
     * One page of a video's comments: the token the watch-next answer
     * carried ([TubeWatchNext.commentsContinuation]) for the first page,
     * then each page's own token. The same `next` door, as WEB — a
     * visitor is shown the comments; writing one needs an account and is
     * not offered. Null when the call does not answer.
     */
    suspend fun comments(continuation: String): TubeCommentsPage? {
        return post("next", TubeIdentity.WEB, "\"continuation\":${q(continuation)}")
            ?.let { parseComments(it) }
    }

    /**
     * One page of a comment's replies: the token kept on the comment
     * ([TubeComment.repliesContinuation]) for the first page, then each
     * page's own token. The same `next` door, as WEB, and the answer is
     * the same thread shape one level down, so [parseComments] reads it
     * unchanged — its page token is the continuation item standing in
     * the replies list itself, never a token nested inside a reply.
     * Null when the call does not answer.
     */
    suspend fun commentReplies(continuation: String): TubeCommentsPage? {
        return post("next", TubeIdentity.WEB, "\"continuation\":${q(continuation)}")
            ?.let { parseComments(it) }
    }

    /**
     * YouTube's own Timed list for the comment section [continuation]
     * opens, in playback order, each comment carrying the time
     * YouTube shows it at ([TubeComment.timedAtMs]). Only the iOS
     * client accepts the Timed filter without a login — Android
     * answers it with HTTP 400 and the web has no Timed order at
     * all; the web section's token works here as it is (Flow's
     * measured note on the same route, read 2026-12-18). Asking for
     * the entity mutations alone keeps the answer small. Empty when
     * YouTube gives no timed list — the caller then reads the
     * ordinary orders and picks the timestamped comments out.
     */
    suspend fun timedComments(continuation: String): List<TubeComment> {
        val extra = "\"continuation\":${q(continuation)}," +
            "\"formData\":{\"commentsFilterFormData\":" +
            "{\"commentsFilter\":{\"sortBy\":\"SORT_BY_TIMED\" }}}"
        return post(
            "next", TubeIdentity.IOS, extra,
            headers = mapOf(
                "X-Goog-FieldMask" to "frameworkUpdates.entityBatchUpdate.mutations",
            ),
        )?.let { parseTimedComments(it) }.orEmpty()
    }

    /**
     * One page of a video's live chat — or, with [replay], of a
     * finished stream's chat replay. The first token is the seed
     * the watch-next answer carried
     * ([TubeWatchNext.liveChatContinuation]); each page hands back
     * the next. [playerOffsetMs] tells a replay where playback
     * stands, so its first page opens at that place in the video
     * instead of at the start. The same visitor door as everything
     * else, as WEB: a visitor is shown the chat; writing in it
     * needs an account and is not offered. Null when the call
     * does not answer.
     */
    suspend fun liveChat(
        continuation: String,
        replay: Boolean = false,
        playerOffsetMs: Long? = null,
    ): TubeChatPage? {
        val extra = buildString {
            append("\"continuation\":").append(q(continuation))
            if (playerOffsetMs != null) {
                append(",\"currentPlayerState\":{\"playerOffsetMs\":")
                    .append(q(playerOffsetMs.coerceAtLeast(0).toString()))
                    .append("}")
            }
        }
        val door = if (replay) "live_chat/get_live_chat_replay" else "live_chat/get_live_chat"
        return post(door, TubeIdentity.WEB, extra)?.let { parseLiveChat(it) }
    }

    private val resolvedChannelIds = mutableMapOf<String, String>()

    /**
     * The channel id behind an @handle, /c/ or /user/ link, which browse
     * cannot open directly (it answers 400 to a handle): YouTube's own
     * resolve door names the endpoint the site would follow. Kept for
     * the process; null when no channel stands behind the link.
     */
    suspend fun resolveChannelId(url: String): String? {
        resolvedChannelIds[url]?.let { return it }
        val id = post(
            "navigation/resolve_url", TubeIdentity.WEB, "\"url\":${q(url)}",
        )?.obj("endpoint")?.obj("browseEndpoint")?.str("browseId")
            ?.takeIf { it.startsWith("UC") } ?: return null
        resolvedChannelIds[url] = id
        return id
    }

    /** A channel's header and videos. */
    suspend fun channel(channelId: String): TubeChannelPage? {
        return post("browse", TubeIdentity.WEB, "\"browseId\":${q(channelId)}")
            ?.let { parseChannel(it) }
    }

    /**
     * A playlist's header and videos. YouTube's browse id for a playlist is
     * "VL" + the playlist id (PL…, UU…, OL… all take the same prefix).
     */
    suspend fun playlist(playlistId: String): TubePlaylistPage? {
        return post("browse", TubeIdentity.WEB, "\"browseId\":${q("VL$playlistId")}")
            ?.let { parsePlaylist(it, playlistId) }
    }

    /** The next page of a playlist's videos: the browse continuation answer. */
    suspend fun playlistMore(continuation: String): TubeFeed? {
        return post("browse", TubeIdentity.WEB, "\"continuation\":${q(continuation)}")
            ?.let { parseBrowseContinuation(it) }
    }

    /** The next page of a channel's videos (or any browse grid): the browse continuation answer. */
    suspend fun channelMore(continuation: String): TubeFeed? {
        return post("browse", TubeIdentity.WEB, "\"continuation\":${q(continuation)}")
            ?.let { parseBrowseContinuation(it) }
    }

    /**
     * A channel's Shorts tab (the channel screen's Shorts tab): a browse
     * of the channel with the tab's own params — the params the channel
     * answer published ([TubeChannelPage.shortsParams]), the usual Shorts
     * params otherwise. The next pages ride [channelMore] on the token.
     * Null when the call does not answer or carries no channel tabs; an
     * answered tab with nothing in it is an empty feed, so the screen can
     * say "No Shorts found" instead of offering a Retry.
     */
    suspend fun channelShorts(channelId: String, params: String? = null): TubeFeed? {
        val useParams = params?.takeIf { it.isNotBlank() } ?: CHANNEL_SHORTS_PARAMS
        val extra = "\"browseId\":${q(channelId)},\"params\":${q(useParams)}"
        return post("browse", TubeIdentity.WEB, extra)?.let { parseChannelShorts(it) }
    }

    /**
     * Search inside one channel: a browse of the channel with its Search
     * tab's params and the words as the body's own `query` field — the
     * route youtube.com's channel search box takes. Pass the previous
     * page's token (and no words) for the next page; the token already
     * carries the search it came from. Null when the call does not answer
     * or carries no channel tabs at all; an answered search with nothing
     * in it is an empty feed, so the screen can say "no results" instead
     * of offering a Retry that would only ask the same thing again.
     */
    suspend fun channelSearch(
        channelId: String,
        query: String,
        continuation: String? = null,
    ): TubeFeed? {
        val extra = if (continuation == null) {
            "\"browseId\":${q(channelId)},\"params\":${q(CHANNEL_SEARCH_PARAMS)}," +
                "\"query\":${q(query)}"
        } else "\"continuation\":${q(continuation)}"
        return post("browse", TubeIdentity.WEB, extra)?.let { parseChannelSearch(it) }
    }

    /**
     * One Explore destination's landing page (the Categories screen, queue
     * step 5): a browse by its id, with the params the destination needs —
     * Gaming's Trending params, a News sub-tab's params — or none. The
     * channel destinations (Live, Sports, Learning, Fashion) are channel
     * browses under the skin; News is FEnews_destination with its tabs
     * read back out of the answer. The Music destination is NOT here: its
     * charts live on YouTube Music ([musicCharts]).
     */
    suspend fun exploreDestination(browseId: String, params: String? = null): TubeExplorePage? {
        val extra = buildString {
            append("\"browseId\":").append(q(browseId))
            if (params != null) append(",\"params\":").append(q(params))
        }
        return post("browse", TubeIdentity.WEB, extra)?.let { parseExplore(it) }
    }

    /**
     * One shelf's "see all" grid: the same browse as
     * [exploreDestination], with the shelf endpoint's own browse id and
     * params ([TubeExploreShelf.moreBrowseId] / [TubeExploreShelf.moreParams])
     * — the answer is a tabbed page like the destination's, so it parses
     * the same way, and its next pages ride [channelMore] on the token.
     */
    suspend fun exploreShelf(browseId: String, params: String): TubeExplorePage? =
        exploreDestination(browseId, params)

    /**
     * The Music destination's charts (browseId FEmusic_charts) as WEB_REMIX
     * on music.youtube.com — the step-2 study's music identity, and Flow's
     * note that the charts live on YouTube Music, not on youtube.com.
     * Parsed as a Music home ([parseMusicHome]): the chart shelves are
     * song shelves; an album card in one is dropped there, not shown as a
     * song.
     */
    suspend fun musicCharts(): TubeMusicHome? {
        // Flow's charts request: the charts params and the country as
        // the form's selected value, so the chart is the region's own.
        val extra = "\"browseId\":\"FEmusic_charts\"," +
            "\"params\":\"ggMGCgQIgAQ%3D\"," +
            "\"formData\":{\"selectedValues\":[" +
            q(TubeSettingsStore.trendingRegion) + "]}"
        val answer = post("browse", TubeIdentity.WEB_REMIX, extra, base = MUSIC_BASE)
        // Diag: the charts answer's real shape -- shelf titles and
        // the first row's column texts -- so the Trending duration
        // gap is fixed from the response, never guessed.
        if (answer != null) {
            val diag = musicSections(answer).orEmpty().map { el ->
                val o = el as? JsonObject
                val shelf = o?.obj("musicCarouselShelfRenderer")
                    ?: o?.obj("musicShelfRenderer")
                val title = shelf?.let { musicShelfTitle(it) } ?: "?"
                val items = shelf?.arr("contents").orEmpty()
                val first = (items.firstOrNull() as? JsonObject)
                    ?.obj("musicResponsiveListItemRenderer")
                fun cols(key: String) = first?.arr(key).orEmpty()
                    .mapNotNull { c ->
                        (c as? JsonObject)?.values
                            ?.firstNotNullOfOrNull { it as? JsonObject }
                            ?.obj("text")?.text()?.trim()
                    }
                title + " n=" + items.size +
                    " flex=" + cols("flexColumns") +
                    " fixed=" + cols("fixedColumns")
            }
            Log.i("MHDIAG", "musicCharts shelves=" + diag.joinToString(" | "))
        }
        return answer?.let { parseMusicHome(it, selfBrowseId = "FEmusic_charts") }
    }

    /**
     * A channel's community posts (the channel screen's Community tab,
     * queue step 5): a browse of the channel with the posts tab's own
     * params — the tab's params when the channel answer published them
     * ([TubeChannelPage.postsParams]), the usual posts params otherwise.
     * [fallbackName] / [fallbackAvatarUrl] stand in where a post leaves
     * its author fields out; the channel's own name and avatar are the
     * honest fallback, since the posts are its posts.
     */
    suspend fun communityPosts(
        channelId: String,
        fallbackName: String = "",
        fallbackAvatarUrl: String? = null,
        params: String? = null,
    ): TubeCommunityPage? {
        val useParams = params?.takeIf { it.isNotBlank() } ?: CHANNEL_POSTS_PARAMS
        val extra = "\"browseId\":${q(channelId)},\"params\":${q(useParams)}"
        return post("browse", TubeIdentity.WEB, extra)
            ?.let { parseCommunityPosts(it, fallbackName, fallbackAvatarUrl) }
    }

    /** The next page of a channel's community posts: the browse continuation answer. */
    suspend fun communityPostsContinuation(
        continuation: String,
        fallbackName: String = "",
        fallbackAvatarUrl: String? = null,
    ): TubeCommunityPage? {
        return post("browse", TubeIdentity.WEB, "\"continuation\":${q(continuation)}")
            ?.let { parseCommunityPosts(it, fallbackName, fallbackAvatarUrl) }
    }

    /**
     * One post from its /post/ link (Flow's PostScreen route, queue step
     * 5): resolve_url gives the FEpost_detail browse params for the link,
     * and the browse of those params holds the post. The answer also
     * carries the first token of the post's comments — the comments
     * themselves land with the watch page's comments work, so only the
     * post is kept here (its comment params are kept on it for that work).
     * Null when the link resolves to nothing, or the page holds no post.
     */
    suspend fun communityPost(postId: String): TubeCommunityPost? {
        val resolved = post(
            "navigation/resolve_url", TubeIdentity.WEB,
            "\"url\":${q("https://www.youtube.com/post/$postId")}",
        )?.obj("endpoint")?.obj("browseEndpoint")
        if (resolved?.str("browseId") != POST_DETAIL_BROWSE_ID) return null
        val params = resolved.str("params") ?: return null
        val page = post(
            "browse", TubeIdentity.WEB,
            "\"browseId\":${q(POST_DETAIL_BROWSE_ID)},\"params\":${q(params)}",
        )?.let { parseCommunityPosts(it, "", null) } ?: return null
        val post = page.posts.firstOrNull() ?: return null
        return post.copy(commentEndpointParams = post.commentEndpointParams ?: params)
    }

    /**
     * The Music home (browseId FEmusic_home) as WEB_REMIX on
     * music.youtube.com — the step-2 study's music identity. The shelves
     * are songs only; the artist and album pages ([musicArtist],
     * [musicAlbum]) are their own calls below.
     */
    suspend fun musicHome(continuation: String? = null): TubeMusicHome? {
        val extra = if (continuation == null) "\"browseId\":\"FEmusic_home\""
        else "\"continuation\":${q(continuation)}"
        return post("browse", TubeIdentity.WEB_REMIX, extra, base = MUSIC_BASE)
            ?.let { parseMusicHome(it, selfBrowseId = "FEmusic_home") }
    }

    /** The next page of the Music home's shelves: the browse continuation answer. */
    suspend fun musicHomeMore(continuation: String): TubeMusicHome? {
        return post("browse", TubeIdentity.WEB_REMIX, "\"continuation\":${q(continuation)}", base = MUSIC_BASE)
            ?.let { parseMusicHome(it, selfBrowseId = "FEmusic_home") }
    }

    /**
     * One Music home chip's page (Flow): the chip's browse door, whose
     * shelves replace the home's while the chip stands picked — this is
     * how a chip's Quick picks arrives. Parsed as a Music home.
     */
    suspend fun musicChipPage(chip: TubeMusicChip): TubeMusicHome? {
        val browseId = chip.browseId ?: return null
        val extra = "\"browseId\":${q(browseId)}" +
            (chip.params?.let { ",\"params\":${q(it)}" } ?: "")
        return post("browse", TubeIdentity.WEB_REMIX, extra, base = MUSIC_BASE)
            ?.let { parseMusicHome(it) }
    }

    /**
     * An artist's page as WEB_REMIX on music.youtube.com. The browse id is
     * the artist's channel id (UC…) — the id the song rows carry behind the
     * artist name. The answer's header sits at the root or in the section
     * list, the shelves under it.
     */
    suspend fun musicArtist(browseId: String): TubeMusicArtistPage? {
        return post("browse", TubeIdentity.WEB_REMIX, "\"browseId\":${q(browseId)}", base = MUSIC_BASE)
            ?.let { parseMusicArtist(it, browseId) }
    }

    /**
     * The next page of an artist's songs: the section-list continuation
     * answer, the same shape as the Music home's — parsed the same way,
     * and only its songs are kept (an album card in a later shelf is
     * dropped, not shown as a song).
     */
    suspend fun musicArtistMore(continuation: String): TubeMusicHome? {
        return post("browse", TubeIdentity.WEB_REMIX, "\"continuation\":${q(continuation)}", base = MUSIC_BASE)
            ?.let { parseMusicHome(it) }
    }

    /**
     * An album's page as WEB_REMIX on music.youtube.com. The browse id is
     * the album id (MPREb_…) — the id the song rows carry behind the album
     * name and the artist page's album cards carry behind the card.
     */
    suspend fun musicAlbum(browseId: String): TubeMusicAlbumPage? {
        return post("browse", TubeIdentity.WEB_REMIX, "\"browseId\":${q(browseId)}", base = MUSIC_BASE)
            ?.let { parseMusicAlbum(it, browseId) }
    }

    /**
     * The next page of an album's songs: the shelf continuation answer —
     * more list rows under `musicShelfContinuation`, with its own token.
     */
    suspend fun musicAlbumMore(continuation: String): Pair<List<TubeSong>, String?> {
        return post("browse", TubeIdentity.WEB_REMIX, "\"continuation\":${q(continuation)}", base = MUSIC_BASE)
            ?.let { parseMusicShelfContinuation(it) } ?: (emptyList<TubeSong>() to null)
    }

    /**
     * Search inside Music, as WEB_REMIX on music.youtube.com — the shell's
     * search searches videos on youtube.com, this one searches songs,
     * albums and artists where they live. No type filter is sent, so the
     * answer's own grouping (Songs / Albums / Artists shelves) is what
     * [parseMusicSearch] reads back. Pass the previous page's token (and
     * no query) for the next page.
     */
    suspend fun musicSearch(query: String, continuation: String? = null): TubeMusicSearchResult? {
        val extra = if (continuation == null) "\"query\":${q(query)}"
        else "\"continuation\":${q(continuation)}"
        return post("search", TubeIdentity.WEB_REMIX, extra, base = MUSIC_BASE)
            ?.let { parseMusicSearch(it) }
    }

    /**
     * Moods & genres (browseId FEmusic_moods_and_genres) as WEB_REMIX on
     * music.youtube.com — the categories of mood/genre buttons Flow's Music
     * part opens from its explore shelf. Each button carries its own browse
     * endpoint, which [musicBrowse] opens.
     */
    suspend fun musicMoods(): List<TubeMoodCategory>? {
        return post(
            "browse", TubeIdentity.WEB_REMIX,
            "\"browseId\":\"FEmusic_moods_and_genres\"", base = MUSIC_BASE,
        )?.let { parseMusicMoods(it) }
    }

    /**
     * One generic Music browse page — a mood button's endpoint ([musicMoods])
     * as WEB_REMIX on music.youtube.com. The answer is shelves of songs,
     * albums, artists and playlists, grouped by kind in [parseMusicBrowse];
     * [params] rides along only when the button carried one.
     */
    suspend fun musicBrowse(browseId: String, params: String? = null): TubeMusicBrowsePage? {
        val extra = if (params.isNullOrBlank()) "\"browseId\":${q(browseId)}"
        else "\"browseId\":${q(browseId)},\"params\":${q(params)}"
        return post("browse", TubeIdentity.WEB_REMIX, extra, base = MUSIC_BASE)
            ?.let {
                parseMusicBrowse(
                    it,
                    selfBrowseId = browseId,
                    selfParams = params?.takeIf { p -> p.isNotBlank() },
                )
            }
    }

    /** The next page of a Music browse page: the browse continuation answer. */
    suspend fun musicBrowseMore(continuation: String): TubeMusicBrowsePage? {
        return post(
            "browse", TubeIdentity.WEB_REMIX,
            "\"continuation\":${q(continuation)}", base = MUSIC_BASE,
        )?.let { parseMusicBrowse(it) }
    }

    /**
     * A song's radio (start radio / autoplay similar): the similar songs
     * YouTube Music queues behind [videoId], asked on the `next` door as
     * WEB_REMIX with the radio playlist id YouTube itself builds for a
     * song (RDAMVM + the video id) and audio-only set, so the panel holds
     * songs, not videos. Pass the previous page's token (and the same
     * [videoId]) for the next page — the token already carries the radio
     * it came from. Null means the call did not come back with a usable
     * panel; a panel with no songs is an empty page, said as such.
     */
    suspend fun musicRadio(videoId: String, continuation: String? = null): TubeMusicRadioPage? {
        val extra = if (continuation == null) {
            "\"videoId\":${q(videoId)},\"playlistId\":${q("RDAMVM$videoId")}," +
                "\"isAudioOnly\":true,\"params\":\"wAEB\""
        } else {
            "\"continuation\":${q(continuation)},\"isAudioOnly\":true"
        }
        return post("next", TubeIdentity.WEB_REMIX, extra, base = MUSIC_BASE)
            ?.let { parseMusicRadio(it) }
    }

    // Song-to-video answers kept for the session, found or none: the
    // switch asks once per song, however often it flips. A failure is
    // never kept — the next flip asks again.
    private val musicVideoKnown = LinkedHashMap<String, TubeSong?>()

    /**
     * The official video of [song], for the full player's Song/Video
     * switch: itself when the row already is a video, otherwise the
     * match [TubeMusicVideoMatch] picks out of one Music search for
     * the artist and title. [TubeMusicVideoLookup.None] when the
     * search answered with no official video of this song,
     * [TubeMusicVideoLookup.Failed] when the search itself did not
     * come back — the switch says which, and only a failure retries.
     */
    suspend fun musicVideoFor(song: TubeSong): TubeMusicVideoLookup {
        if (song.isVideo) return TubeMusicVideoLookup.Found(song)
        synchronized(musicVideoKnown) {
            if (song.videoId in musicVideoKnown) {
                return musicVideoKnown[song.videoId]
                    ?.let { TubeMusicVideoLookup.Found(it) }
                    ?: TubeMusicVideoLookup.None
            }
        }
        val query = listOf(
            TubeArtworkMatch.firstArtist(song.artist),
            TubeArtworkMatch.baseTitle(song.title),
        ).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return TubeMusicVideoLookup.None
        val result = musicSearch(query) ?: return TubeMusicVideoLookup.Failed
        val video = TubeMusicVideoMatch.pick(song, result.songs)
        synchronized(musicVideoKnown) {
            musicVideoKnown[song.videoId] = video
            if (musicVideoKnown.size > MUSIC_VIDEO_KNOWN_CAP) {
                musicVideoKnown.remove(musicVideoKnown.keys.first())
            }
        }
        return video?.let { TubeMusicVideoLookup.Found(it) }
            ?: TubeMusicVideoLookup.None
    }

    // ------------------------------------------------------- parsing (pure)

    /** The home browse answer: the first tab's rich grid, plus its next-page token. */
    fun parseHome(root: JsonObject): TubeFeed? {
        val tabs = root.obj("contents")?.obj("twoColumnBrowseResultsRenderer")?.arr("tabs")
            ?: return null
        for (tab in tabs) {
            val content = (tab as? JsonObject)?.obj("tabRenderer")?.obj("content") ?: continue
            content.obj("richGridRenderer")?.arr("contents")?.let { grid ->
                val (items, token) = parseContents(grid)
                return TubeFeed(items, token)
            }
            // Some browse answers carry a section list instead of a grid.
            content.obj("sectionListRenderer")?.arr("contents")?.let { sections ->
                val (items, token) = parseContents(sections)
                if (items.isNotEmpty()) return TubeFeed(items, token)
            }
        }
        return null
    }

    /**
     * The search answer: the section list's rows in YouTube's order,
     * plus its next-page token. Unlike the home feed, search keeps
     * the strips YouTube interleaves (a creator's uploads, Shorts,
     * community posts) as strips of their own, the way Flow does —
     * flattening them into plain rows loses the heading, the divider
     * fence and the collapsed count. The uploads strip directly
     * after a channel card folds into that card as its latest strip.
     */
    fun parseSearch(root: JsonObject): TubeSearchResult? {
        val primary = root.obj("contents")?.obj("twoColumnSearchResultsRenderer")
            ?.obj("primaryContents") ?: return null
        val sections = primary.obj("sectionListRenderer")?.arr("contents") ?: return null
        val rows = mutableListOf<TubeFeedItem>()
        var token: String? = null
        var shelfIndex = 0
        fun entry(el: JsonElement) {
            val o = el as? JsonObject ?: return
            when {
                o.containsKey("itemSectionRenderer") ->
                    o.obj("itemSectionRenderer")?.arr("contents")?.forEach(::entry)
                o.containsKey("richSectionRenderer") ->
                    o.obj("richSectionRenderer")?.obj("content")?.let { entry(it) }
                o.containsKey("continuationItemRenderer") -> {
                    if (token == null) token = o.obj("continuationItemRenderer")
                        ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
                }
                else -> parseSearchShelf(o, shelfIndex)?.let { shelf ->
                    shelfIndex++
                    rows += shelf
                } ?: run { rows += parseRenderer(o) }
            }
        }
        sections.forEach(::entry)
        val items = mutableListOf<TubeFeedItem>()
        var i = 0
        while (i < rows.size) {
            val row = rows[i]
            val latest = (row as? TubeFeedItem.Channel)?.let {
                (rows.getOrNull(i + 1) as? TubeFeedItem.Shelf)
                    ?.takeIf { it.kind == TubeShelfKind.VIDEOS }
            }
            if (row is TubeFeedItem.Channel && latest != null) {
                items += row.copy(
                    latestTitle = latest.title,
                    latestVideos = latest.videos,
                )
                i += 2
            } else {
                items += row
                i++
            }
        }
        return TubeSearchResult(items, token, parseSearchCorrection(sections))
    }

    /**
     * One search strip (`shelfRenderer`, `reelShelfRenderer`,
     * `richShelfRenderer`, `gridShelfViewModel`), or null when the
     * entry is not a strip or the strip parses to nothing. The rows
     * sit wherever that container keeps them: a vertical list (which
     * also says how many YouTube collapses it to), a horizontal or
     * expanded list, a grid, or directly under items/contents.
     * Community posts inside a strip stand as posts, never videos.
     */
    private fun parseSearchShelf(o: JsonObject, index: Int): TubeFeedItem.Shelf? {
        val grid = o.obj("gridShelfViewModel")
        val shelf = o.obj("shelfRenderer")
            ?: o.obj("reelShelfRenderer")
            ?: o.obj("richShelfRenderer")
        if (grid == null && shelf == null) return null
        val title = (shelf?.obj("title")?.text()
            ?: grid?.obj("header")?.obj("sectionHeaderViewModel")
                ?.obj("headline")?.text())?.takeIf { it.isNotBlank() }
        val content = shelf?.obj("content")
        val vertical = content?.obj("verticalListRenderer")
        val entries = vertical?.arr("items")
            ?: content?.obj("horizontalListRenderer")?.arr("items")
            ?: content?.obj("expandedShelfContentsRenderer")?.arr("items")
            ?: content?.obj("gridRenderer")?.arr("items")
            ?: shelf?.arr("items")
            ?: shelf?.arr("contents")
            ?: grid?.arr("contents")
            ?: return null
        val videos = mutableListOf<TubeVideo>()
        val posts = mutableListOf<TubeCommunityPost>()
        for (el in entries) {
            val entryObj = el as? JsonObject ?: continue
            val postRenderer = entryObj.obj("backstagePostThreadRenderer")
                ?.obj("post")?.obj("backstagePostRenderer")
                ?: entryObj.obj("postRenderer")
            if (postRenderer != null) {
                parseCommunityPost(postRenderer, "", null)?.let { posts += it }
                continue
            }
            val inner = entryObj.obj("richItemRenderer")?.obj("content") ?: entryObj
            for (item in parseRenderer(inner)) {
                if (item is TubeFeedItem.Video) videos += item.video
            }
        }
        val distinctVideos = videos.distinctBy { it.videoId }
        val distinctPosts = posts.distinctBy { it.id }
        if (distinctVideos.isEmpty() && distinctPosts.isEmpty()) return null
        val kind = when {
            distinctPosts.isNotEmpty() -> TubeShelfKind.POSTS
            grid != null || o.containsKey("reelShelfRenderer") ||
                distinctVideos.all { it.isShort } -> TubeShelfKind.SHORTS
            else -> TubeShelfKind.VIDEOS
        }
        return TubeFeedItem.Shelf(
            id = "shelf:$index:${title.orEmpty()}",
            title = title,
            kind = kind,
            videos = if (kind == TubeShelfKind.POSTS) emptyList() else distinctVideos,
            posts = distinctPosts,
            collapsedItemCount = vertical?.str("collapsedItemCount")?.toIntOrNull()
                ?: grid?.str("minCollapsedItemCount")?.toIntOrNull(),
        )
    }

    /**
     * The spelling correction standing among the first page's rows, if
     * YouTube sent one: `showingResultsForRenderer` (results already
     * for the corrected words, the typed words searchable exactly) or
     * `didYouMeanRenderer` (results for the typed words, the corrected
     * words offered). The corrected words keep YouTube's own italics
     * marks; the queries ride in the endpoints beside them.
     */
    private fun parseSearchCorrection(sections: JsonArray): TubeSearchCorrection? {
        fun correctionOf(entry: JsonObject): TubeSearchCorrection? {
            val (kind, renderer) = entry.obj("showingResultsForRenderer")
                ?.let { TubeSearchCorrection.Kind.SHOWING to it }
                ?: entry.obj("didYouMeanRenderer")
                    ?.let { TubeSearchCorrection.Kind.DID_YOU_MEAN to it }
                ?: return null
            val runs = renderer.obj("correctedQuery")?.arr("runs").orEmpty()
                .mapNotNull { run ->
                    val obj = run as? JsonObject ?: return@mapNotNull null
                    val text = obj.str("text")?.takeIf { it.isNotEmpty() }
                        ?: return@mapNotNull null
                    TubeSearchCorrectionRun(text, changed = obj.bool("italics") == true)
                }
            val corrected = renderer.obj("correctedQueryEndpoint")
                ?.obj("searchEndpoint")?.str("query")?.takeIf { it.isNotBlank() }
                ?: runs.joinToString("") { it.text }.takeIf { it.isNotBlank() }
                ?: return null
            val original = if (kind == TubeSearchCorrection.Kind.SHOWING) {
                renderer.obj("originalQueryEndpoint")
                    ?.obj("searchEndpoint")?.str("query")?.takeIf { it.isNotBlank() }
                    ?: renderer.obj("originalQuery")?.text()?.takeIf { it.isNotBlank() }
                    ?: return null
            } else null
            return TubeSearchCorrection(
                kind = kind,
                correctedQuery = corrected,
                runs = runs.ifEmpty { listOf(TubeSearchCorrectionRun(corrected, false)) },
                originalQuery = original,
            )
        }
        for (el in sections) {
            val entry = el as? JsonObject ?: continue
            correctionOf(entry)?.let { return it }
            val inner = entry.obj("itemSectionRenderer")?.arr("contents") ?: continue
            for (sub in inner) {
                (sub as? JsonObject)?.let { correctionOf(it) }?.let { return it }
            }
        }
        return null
    }

    /** The player answer: streams, or null when YouTube says the video cannot play. */
    fun parsePlayer(root: JsonObject): TubePlayback? {
        if (root.obj("playabilityStatus")?.str("status") != "OK") return null
        val details = root.obj("videoDetails") ?: return null
        val videoId = details.str("videoId") ?: return null
        val streaming = root.obj("streamingData") ?: return null
        val formats = (streaming.arr("formats") ?: emptyList()).mapNotNull { parseStream(it, muxed = true) } +
            (streaming.arr("adaptiveFormats") ?: emptyList()).mapNotNull { parseStream(it) }
        // Live now: the manifest a live answer carries, and the
        // broadcast details beside it. isLiveContent alone stays true
        // for the finished stream's recording, so it cannot say this.
        val hls = streaming.str("hlsManifestUrl")?.takeIf { it.isNotBlank() }
        val liveNow = root.obj("microformat")?.obj("playerMicroformatRenderer")
            ?.obj("liveBroadcastDetails")?.bool("isLiveNow") == true || hls != null
        return TubePlayback(
            videoId = videoId,
            title = details.str("title") ?: "",
            channelName = details.str("author") ?: "",
            channelId = details.str("channelId"),
            lengthSeconds = details.str("lengthSeconds")?.toLongOrNull() ?: 0,
            viewCount = details.str("viewCount")?.toLongOrNull() ?: 0,
            isLive = details.bool("isLiveContent") == true,
            streams = formats,
            // videoDetails carries the video's own poster thumbnails,
            // smallest first — the largest wins, like everywhere else.
            thumbnailUrl = details.obj("thumbnail")?.bestThumb(),
            captions = parseCaptionTracks(root),
            hlsManifestUrl = hls,
            isLiveNow = liveNow,
            description = details.str("shortDescription") ?: "",
            category = root.obj("microformat")
                ?.obj("playerMicroformatRenderer")?.str("category"),
            tags = details.arr("keywords").orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                .filter { it.isNotBlank() },
            audioLoudnessDb = root.obj("playerConfig")?.obj("audioConfig")
                ?.dbl("loudnessDb"),
            audioPerceptualLoudnessDb = root.obj("playerConfig")
                ?.obj("audioConfig")?.dbl("perceptualLoudnessDb"),
            audioLoudnessTargetLkfs = root.obj("playerConfig")
                ?.obj("audioConfig")?.dbl("loudnessTargetLkfs"),
            audioPerFormatLoudness = root.obj("playerConfig")
                ?.obj("audioConfig")?.bool("enablePerFormatLoudness"),
            audioTrackAbsoluteLoudnessLkfs = root.obj("playerConfig")
                ?.obj("audioConfig")?.dbl("trackAbsoluteLoudnessLkfs"),
            // The SABR session a web answer carries (Flow's
            // durable path): endpoint plus ustreamer config,
            // kept even when direct formats stand beside it.
            sabrStreamingUrl = streaming
                .str("serverAbrStreamingUrl")
                ?.takeIf { it.isNotBlank() },
            ustreamerConfig = root.obj("playerConfig")
                ?.obj("mediaCommonConfig")
                ?.obj("mediaUstreamerRequestConfig")
                ?.str("videoPlaybackUstreamerConfig")
                ?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * The caption tracks in a player answer
     * (`captions.playerCaptionsTracklistRenderer.captionTracks`): each
     * carries its timed-text address, language and printed name, and
     * `kind: "asr"` marks the auto-generated one. A track with no
     * address or no language is skipped, never fatal; no captions
     * block at all is an empty list, not an error.
     */
    private fun parseCaptionTracks(root: JsonObject): List<TubeCaptionTrack> {
        val renderer = root.obj("captions")
            ?.obj("playerCaptionsTracklistRenderer") ?: return emptyList()
        val raw = renderer.arr("captionTracks").orEmpty()
            .mapNotNull { it as? JsonObject }
        val tracks = raw.mapNotNull { t ->
            val url = t.str("baseUrl")?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val language = t.str("languageCode")?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            TubeCaptionTrack(
                languageCode = language,
                label = t.obj("name")?.text()?.takeIf { it.isNotBlank() } ?: language,
                url = url,
                isAutoGenerated = t.str("kind") == "asr",
            )
        }.distinctBy { it.languageCode to it.isAutoGenerated }
        // Flow's translated track: when the preferred subtitle
        // language has no track of its own but the answer offers it
        // as a translation language, one machine-translated track
        // joins the list (never all of them). The speech track is
        // the source, an auto-dub transcript passed over.
        val wanted = TubeSettingsStore.preferredSubtitleLanguage
            .takeIf { it.isNotBlank() && it != "none" } ?: return tracks
        fun base(tag: String) = tag.substringBefore('-')
            .substringBefore('_').lowercase()
        val offered = renderer.arr("translationLanguages").orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("languageCode") }
            .firstOrNull { base(it) == base(wanted) } ?: return tracks
        if (tracks.any { base(it.languageCode) == base(offered) }) {
            return tracks
        }
        val translatable = raw.filter { it.bool("isTranslatable") == true }
        fun isDub(t: JsonObject) =
            t.str("baseUrl")?.contains("variant=timing-optimized") == true
        val source = translatable.firstOrNull {
            it.str("kind") == "asr" && !isDub(it)
        } ?: translatable.firstOrNull { it.str("kind") != "asr" }
            ?: translatable.firstOrNull() ?: return tracks
        val sourceUrl = source.str("baseUrl")
            ?.takeIf { it.isNotBlank() } ?: return tracks
        val locale = java.util.Locale.forLanguageTag(
            offered.replace('_', '-'),
        )
        val label = locale.getDisplayLanguage(java.util.Locale.getDefault())
            .takeIf { it.isNotBlank() && !it.equals(offered, true) }
            ?.replaceFirstChar { it.titlecase() } ?: offered
        val vtt = TubeCaptionTrack(
            languageCode = offered, label = label, url = sourceUrl,
        ).vttUrl()
        return tracks + TubeCaptionTrack(
            languageCode = offered,
            label = label,
            url = "$vtt&tlang=$offered",
            isAutoGenerated = true,
            isTranslated = true,
        )
    }

    /**
     * The watch-next answer: related videos from either result column,
     * plus the engagement the same answer carries — the printed like
     * count, the printed comment count, and the token that opens the
     * comments. A related-videos page (a continuation answer) carries
     * none of the three, and they stay null there.
     */
    fun parseNext(
        root: JsonObject,
        ownVideoId: String? = null,
    ): TubeWatchNext? {
        val twoCol = root.obj("contents")?.obj("twoColumnWatchNextResults") ?: return null
        // The secondary (related) column carries its items under "results",
        // not "contents" — that is the real answer's shape, and the one the
        // parse test's fixture uses (CI run 48468634860 caught the mismatch).
        val secondary = twoCol.obj("secondaryResults")?.obj("secondaryResults")
        val contents = secondary?.let { it.arr("results") ?: it.arr("contents") }
            ?: twoCol.obj("results")?.obj("results")?.arr("contents")
            ?: return null
        val (related, collections, token) = parseRelated(contents)
        val (commentCount, commentsToken) = commentsEntry(root)
        val (chatToken, chatIsReplay) = liveChatEntry(root)
        return TubeWatchNext(
            related = related,
            continuation = token,
            collections = collections,
            likeCountText = likeCountText(root),
            commentCountText = commentCount,
            commentsContinuation = commentsToken,
            channelName = ownerEntry(root).first,
            channelId = ownerEntry(root).second,
            channelAvatarUrl = ownerEntry(root).third,
            viewsText = findObject(root, "videoPrimaryInfoRenderer")
                ?.obj("viewCount")?.obj("videoViewCountRenderer")
                ?.obj("viewCount")?.text(),
            publishedText = findObject(root, "videoPrimaryInfoRenderer")
                ?.obj("dateText")?.text(),
            subscriberText = findObject(root, "videoOwnerRenderer")
                ?.obj("subscriberCountText")?.text(),
            liveChatContinuation = chatToken,
            liveChatIsReplay = chatIsReplay,
            chapters = parseChapters(root),
            descriptionFactoids = descriptionItems(root).flatMap { item ->
                val header = item.obj("videoDescriptionHeaderRenderer")
                header?.arr("factoid").orEmpty().mapNotNull { entry ->
                    val wrapper = entry as? JsonObject ?: return@mapNotNull null
                    val renderer = wrapper.obj("factoidRenderer")
                        ?: wrapper.values.firstNotNullOfOrNull { nested ->
                            (nested as? JsonObject)?.obj("factoid")
                                ?.obj("factoidRenderer")
                        } ?: return@mapNotNull null
                    val value = renderer.obj("value")?.text()
                        ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    TubeDescriptionFactoid(
                        value, renderer.obj("label")?.text().orEmpty(),
                    )
                }
            },
            descriptionChannel = descriptionItems(root)
                .firstNotNullOfOrNull { item ->
                    val section = item
                        .obj("videoDescriptionInfocardsSectionRenderer")
                        ?: return@firstNotNullOfOrNull null
                    val name = section.obj("sectionTitle")?.text()
                        ?.takeIf { it.isNotBlank() }
                        ?: return@firstNotNullOfOrNull null
                    TubeDescriptionChannel(
                        name = name,
                        subscribersText = section.obj("sectionSubtitle")
                            ?.text().orEmpty(),
                        avatarUrl = section.obj("channelAvatar")
                            ?.bestThumb().orEmpty(),
                        channelId = section.obj("channelEndpoint")
                            ?.obj("browseEndpoint")?.str("browseId").orEmpty(),
                        links = section.arr("creatorCustomUrlButtons")
                            .orEmpty().mapNotNull { entry ->
                                val button = (entry as? JsonObject)
                                    ?.obj("buttonViewModel")
                                    ?: return@mapNotNull null
                                val title = button.str("title")
                                    ?.takeIf { it.isNotBlank() }
                                    ?: return@mapNotNull null
                                val raw = button.obj("onTap")
                                    ?.obj("innertubeCommand")
                                    ?.obj("urlEndpoint")?.str("url")
                                    ?: return@mapNotNull null
                                TubeDescriptionLink(
                                    title, unwrapRedirect(raw),
                                    button.obj("iconImage")?.str("url")
                                        .orEmpty(),
                                )
                            },
                    )
                },
            descriptionMusic = descriptionMusic(root),
            descriptionDisclosure = descriptionDisclosure(root, ownVideoId),
            descriptionAttributed = descriptionAttributed(root, ownVideoId),
        )
    }

    /**
     * The description's Music section (Flow): the panel's card list
     * of attributed items under the server's own title. A card opens
     * only when it names a destination; most carry none and stay
     * plain credits.
     */
    private fun descriptionMusic(root: JsonObject): TubeDescriptionMusic? {
        val list = descriptionItems(root).firstNotNullOfOrNull {
            it.obj("horizontalCardListRenderer")
        } ?: return null
        val songs = list.arr("cards").orEmpty().mapNotNull { entry ->
            val card = (entry as? JsonObject)
                ?.obj("videoAttributeViewModel") ?: return@mapNotNull null
            val title = card.obj("title")?.text()
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val command = card.obj("onTap")?.obj("innertubeCommand")
            val browseId = command?.obj("browseEndpoint")?.str("browseId")
            TubeDescriptionSong(
                title = title,
                artist = card.obj("subtitle")?.text().orEmpty(),
                album = card.obj("secondarySubtitle")?.text()
                    ?.takeIf { it.isNotBlank() },
                thumbnailUrl = card.obj("image")?.let { image ->
                    image.bestThumb()
                        ?: image.arr("sources").orEmpty()
                            .mapNotNull { it as? JsonObject }
                            .maxByOrNull { it.int("width") ?: 0 }
                            ?.str("url")
                        ?: image.str("url")
                }?.takeIf { it.isNotBlank() },
                videoId = command?.obj("watchEndpoint")?.str("videoId"),
                channelId = browseId?.takeIf { it.startsWith("UC") },
                playlistId = command?.obj("watchEndpoint")?.str("playlistId")
                    ?: browseId?.removePrefix("VL")
                        ?.takeIf { browseId.startsWith("VL") },
                url = command?.obj("urlEndpoint")?.str("url")
                    ?.let { unwrapRedirect(it) },
            )
        }
        if (songs.isEmpty()) return null
        return TubeDescriptionMusic(
            title = list.obj("header")?.obj("richListHeaderRenderer")
                ?.obj("title")?.text()?.takeIf { it.isNotBlank() },
            songs = songs,
        )
    }

    /**
     * The "How this was made" disclosure (Flow): an altered,
     * synthetic or auto-dubbed content notice, server-worded.
     */
    private fun descriptionDisclosure(
        root: JsonObject,
        ownVideoId: String?,
    ): TubeDescriptionDisclosure? {
        val section = descriptionItems(root).firstNotNullOfOrNull {
            it.obj("howThisWasMadeSectionViewModel")
        } ?: return null
        val header = section.obj("bodyHeader")?.text()
            ?.takeIf { it.isNotBlank() }
        // The body is attributed text: its words stand in "content"
        // and the server marks links, faces and chips in runs
        // beside them (Flow reads the same shape). The plain
        // simpleText/runs shape still reads through text().
        val bodyObj = section.obj("bodyText")
        val body = (bodyObj?.str("content") ?: bodyObj?.text())
            ?.takeIf { it.isNotBlank() }
        if (header == null && body == null) return null
        val (spans, styles, highlights) = if (body != null && bodyObj != null) {
            attributedRuns(bodyObj, body, ownVideoId)
        } else {
            Triple(emptyList(), emptyList(), emptyList())
        }
        return TubeDescriptionDisclosure(
            title = section.obj("sectionTitle")?.text()
                ?.takeIf { it.isNotBlank() },
            header = header,
            body = body,
            spans = spans,
            styles = styles,
            highlights = highlights,
        )
    }


    /**
     * The description body as the server marked it (Flow): the
     * secondary info's attributedDescription, else the structured
     * panel's attributed body text. Null when neither stands.
     */
    private fun descriptionAttributed(
        root: JsonObject,
        ownVideoId: String?,
    ): TubeDescriptionDisclosure? {
        val bodyObj = findObject(root, "videoSecondaryInfoRenderer")
            ?.obj("attributedDescription")
            ?: descriptionItems(root).firstNotNullOfOrNull { item ->
                item.obj("expandableVideoDescriptionBodyRenderer")
                    ?.obj("attributedDescriptionBodyText")
            }
            ?: return null
        val body = bodyObj.str("content")?.takeIf { it.isNotBlank() }
            ?: return null
        val (spans, styles, highlights) =
            attributedRuns(bodyObj, body, ownVideoId)
        return TubeDescriptionDisclosure(
            title = null,
            header = null,
            body = body,
            spans = spans,
            styles = styles,
            highlights = highlights,
        )
    }

    /** The marked runs of one attributed text: links, faces, chips. */
    private fun attributedRuns(
        bodyObj: JsonObject,
        body: String,
        ownVideoId: String?,
    ): Triple<
        List<TubeDisclosureSpan>,
        List<TubeDisclosureStyle>,
        List<Pair<Int, Int>>,
        > {
        val spans = mutableListOf<TubeDisclosureSpan>()
        val styles = mutableListOf<TubeDisclosureStyle>()
        val highlights = mutableListOf<Pair<Int, Int>>()
            fun range(run: JsonObject): Pair<Int, Int>? {
                val start = run.int("startIndex") ?: return null
                val length = run.int("length") ?: return null
                if (start < 0 || length <= 0 ||
                    start + length > body.length
                ) return null
                return start to length
            }
            bodyObj.arr("commandRuns").orEmpty().forEach { el ->
                val run = el as? JsonObject ?: return@forEach
                val (start, length) = range(run) ?: return@forEach
                val command = run.obj("onTap")
                    ?.obj("innertubeCommand") ?: return@forEach
                val span = disclosureSpan(
                    command, start, length, ownVideoId,
                ) ?: return@forEach
                spans += span
            }
            bodyObj.arr("styleRuns").orEmpty().forEach { el ->
                val run = el as? JsonObject ?: return@forEach
                val start = run.int("startIndex") ?: 0
                val length = run.int("length") ?: (body.length - start)
                if (start < 0 || length <= 0 ||
                    start + length > body.length
                ) return@forEach
                val bold = run.str("weightLabel") in setOf(
                    "FONT_WEIGHT_MEDIUM", "FONT_WEIGHT_SEMIBOLD",
                    "FONT_WEIGHT_BOLD", "FONT_WEIGHT_EXTRA_BOLD",
                    "FONT_WEIGHT_BLACK",
                )
                fun on(key: String): Boolean {
                    val v = run.str(key) ?: return false
                    return v == "true" ||
                        (v.startsWith("LINE_STYLE_") &&
                            v != "LINE_STYLE_NONE")
                }
                val italic = on("italic")
                val struck = on("strikethrough")
                if (!bold && !italic && !struck) return@forEach
                styles += TubeDisclosureStyle(
                    start, length, bold, italic, struck,
                )
            }
            bodyObj.arr("decorationRuns").orEmpty().forEach { el ->
                val run = el as? JsonObject ?: return@forEach
                val highlight = run.obj("textDecorator")
                    ?.obj("highlightTextDecorator") ?: return@forEach
                range(highlight)?.let { highlights += it }
            }
        return Triple(spans, styles, highlights)
    }

    /** Where one marked stretch of disclosure text leads (Flow). */
    private fun disclosureSpan(
        command: JsonObject,
        start: Int,
        length: Int,
        ownVideoId: String?,
    ): TubeDisclosureSpan? {
        command.obj("watchEndpoint")?.let { watch ->
            val videoId = watch.str("videoId") ?: return@let
            // The "0:00" chapter link carries no start time, only
            // continuePlayback.
            val startSeconds = watch.long("startTimeSeconds")
                ?: 0L.takeIf {
                    videoId == ownVideoId &&
                        watch.bool("continuePlayback") == true
                }
            return if (videoId == ownVideoId && startSeconds != null) {
                TubeDisclosureSpan(start, length, seekSeconds = startSeconds)
            } else {
                TubeDisclosureSpan(
                    start, length,
                    videoId = videoId,
                    videoStartSeconds = startSeconds,
                )
            }
        }
        command.obj("browseEndpoint")?.let { browse ->
            val browseId = browse.str("browseId") ?: return@let
            val canonical = browse.str("canonicalBaseUrl")
                ?: command.obj("commandMetadata")
                    ?.obj("webCommandMetadata")?.str("url")
            if (canonical != null && canonical.startsWith("/hashtag/")) {
                return TubeDisclosureSpan(
                    start, length,
                    hashtag = canonical.removePrefix("/hashtag/"),
                )
            }
            return if (browseId.startsWith("UC")) {
                TubeDisclosureSpan(start, length, channelId = browseId)
            } else {
                TubeDisclosureSpan(
                    start, length,
                    url = "https://www.youtube.com/browse/$browseId",
                )
            }
        }
        command.obj("urlEndpoint")?.str("url")?.let { raw ->
            return TubeDisclosureSpan(
                start, length, url = unwrapRedirect(raw),
            )
        }
        val webUrl = command.obj("commandMetadata")
            ?.obj("webCommandMetadata")?.str("url") ?: return null
        return TubeDisclosureSpan(
            start, length, url = unwrapRedirect(webUrl),
        )
    }

    /**
     * The related column in YouTube's own order: plain videos for the
     * list (and autoplay), and the playlists, Mixes and Shorts shelf
     * among them kept as collections at the place they were sent —
     * a Shorts shelf's rows are the shelf's, never loose related
     * videos. Any other shelf flattens into the list as before.
     */
    private fun parseRelated(
        contents: JsonArray,
    ): Triple<List<TubeVideo>, List<TubeRelatedCollection>, String?> {
        val videos = mutableListOf<TubeVideo>()
        val collections = mutableListOf<TubeRelatedCollection>()
        var token: String? = null
        contents.forEachIndexed { index, el ->
            val o = el as? JsonObject ?: return@forEachIndexed
            val shelfHolder = o.obj("richSectionRenderer")?.obj("content") ?: o
            val shelf = parseSearchShelf(shelfHolder, index)
            if (shelf != null && shelf.kind == TubeShelfKind.SHORTS) {
                collections += TubeRelatedCollection.ShortsShelf(
                    position = videos.size,
                    title = shelf.title,
                    shorts = shelf.videos,
                )
                return@forEachIndexed
            }
            val (items, tok) = parseContents(JsonArray(listOf(el)))
            if (token == null) token = tok
            for (item in items) {
                when (item) {
                    is TubeFeedItem.Video -> videos += item.video
                    is TubeFeedItem.Playlist -> collections +=
                        TubeRelatedCollection.PlaylistCard(videos.size, item.playlist)
                    else -> Unit
                }
            }
        }
        return Triple(videos, collections.distinctBy { it.key }, token)
    }

    /**
     * The video's chapters from the watch-next answer's engagement
     * panels: the uploader's own panel first, YouTube's generated one
     * only when the uploader set none. Each item's start stands in its
     * tap endpoint as whole or decimal seconds; the printed time beside
     * it is a locale display string and is never parsed. A shape this
     * does not read drops the chapters, never the page.
     */
    /** Items of the structured-description engagement panel. */
    private fun descriptionItems(root: JsonObject): List<JsonObject> =
        root.arr("engagementPanels").orEmpty()
            .mapNotNull { it as? JsonObject }
            .mapNotNull { panel ->
                panel.obj("engagementPanelSectionListRenderer")?.takeIf {
                    it.str("panelIdentifier") ==
                        "engagement-panel-structured-description" ||
                        it.str("targetId") ==
                        "engagement-panel-structured-description"
                }
            }.flatMap { section ->
                section.obj("content")
                    ?.obj("structuredDescriptionContentRenderer")
                    ?.arr("items").orEmpty()
                    .mapNotNull { it as? JsonObject }
            }

    /** YouTube wraps creator links in its redirect; unwrap it. */
    private fun unwrapRedirect(rawUrl: String): String {
        // A help link ("Learn more") comes protocol-relative,
        // which no browser intent can open (Flow).
        val url = if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
        if (!url.contains("/redirect")) return url
        val q = url.substringAfter("q=", "")
            .substringBefore("&")
        return if (q.isBlank()) url else runCatching {
            java.net.URLDecoder.decode(q, "UTF-8")
        }.getOrDefault(url)
    }

    private fun parseChapters(root: JsonObject): List<TubeChapter> {
        val panels = root.arr("engagementPanels") ?: return emptyList()
        for (panelId in listOf(
            "engagement-panel-macro-markers-description-chapters",
            "engagement-panel-macro-markers-auto-chapters",
        )) {
            val items = panels.mapNotNull { it as? JsonObject }
                .firstNotNullOfOrNull { panel ->
                    panel.obj("engagementPanelSectionListRenderer")
                        ?.takeIf { it.str("panelIdentifier") == panelId }
                        ?.obj("content")?.obj("macroMarkersListRenderer")
                        ?.arr("contents")
                } ?: continue
            val chapters = items.mapNotNull { el ->
                val item = (el as? JsonObject)
                    ?.obj("macroMarkersListItemRenderer")
                    ?: return@mapNotNull null
                val title = item.obj("title")?.text()
                    ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val start = item.obj("onTap")?.obj("watchEndpoint")
                    ?.let { (it["startTimeSeconds"] as? JsonPrimitive)?.content }
                    ?.toDoubleOrNull() ?: return@mapNotNull null
                TubeChapter(
                    title = title,
                    startSeconds = start.toLong().coerceAtLeast(0),
                    thumbnailUrl = item.obj("thumbnail")?.bestThumb(),
                )
            }.sortedBy { it.startSeconds }.distinctBy { it.startSeconds }
            if (chapters.isNotEmpty()) return chapters
        }
        return emptyList()
    }

    /**
     * Where the live chat opens from in a watch-next answer: the
     * conversation bar's `liveChatRenderer`, whose first
     * continuation is the seed token, and whether that chat is a
     * finished stream's replay. Both absent on an ordinary upload
     * — no chat is invented for one. The renderer is looked for
     * anywhere in the answer, because YouTube also parks it in an
     * engagement panel on some shapes; the first one found wins.
     */
    private fun liveChatEntry(root: JsonObject): Pair<String?, Boolean> {
        val renderer = findObject(root, "liveChatRenderer") ?: return null to false
        val seed = renderer.arr("continuations")
            ?.mapNotNull { it as? JsonObject }
            ?.firstNotNullOfOrNull { cont ->
                cont.obj("reloadContinuationData")?.str("continuation")
                    ?: cont.obj("timedContinuationData")?.str("continuation")
                    ?: cont.obj("invalidationContinuationData")?.str("continuation")
            }
            ?.takeIf { it.isNotBlank() }
        return seed to (renderer.bool("isReplay") == true)
    }

    /**
     * One live-chat page (live or replay — the answer's shape is
     * the same): `continuationContents.liveChatContinuation`
     * carries the next token, the wait YouTube asks for, and the
     * actions. A live line stands in an `addChatItemAction`; a
     * replay line stands one level deeper, in a
     * `replayChatItemAction` that also says where in the video it
     * was written. Lines of a shape we do not read (placeholders,
     * viewer-engagement prompts) are skipped, never fatal. An
     * answer with no chat continuation at all is an empty page
     * with no next token — the chat has ended, and the page says
     * so instead of asking forever.
     */
    fun parseLiveChat(root: JsonObject): TubeChatPage {
        val cont = root.obj("continuationContents")?.obj("liveChatContinuation")
            ?: return TubeChatPage(emptyList(), null)
        var token: String? = null
        var seekToken: String? = null
        var timeout: Long? = null
        for (el in cont.arr("continuations").orEmpty()) {
            val c = el as? JsonObject ?: continue
            // Live pages page by timed/invalidation/reload; replay
            // pages by their own continuation, with a seek token
            // beside it. The first token of any of those shapes is
            // the next page — a page carries only one kind.
            val data = c.obj("timedContinuationData")
                ?: c.obj("invalidationContinuationData")
                ?: c.obj("reloadContinuationData")
                ?: c.obj("liveChatReplayContinuationData")
            if (token == null) {
                token = data?.str("continuation")?.takeIf { it.isNotBlank() }
                timeout = data?.long("timeoutMs")
            }
            if (seekToken == null) {
                seekToken = c.obj("playerSeekContinuationData")
                    ?.str("continuation")?.takeIf { it.isNotBlank() }
            }
        }
        val messages = mutableListOf<TubeChatMessage>()
        fun collect(action: JsonObject, offsetMs: Long?) {
            action.obj("addChatItemAction")?.obj("item")?.let { item ->
                parseChatItem(item, offsetMs)?.let { messages += it }
            }
            action.obj("replayChatItemAction")?.let { replay ->
                val at = replay.str("videoOffsetTimeMsec")?.toLongOrNull()
                    ?: replay.long("videoOffsetTimeMsec")
                    ?: offsetMs
                replay.arr("actions")?.forEach { inner ->
                    (inner as? JsonObject)?.let { collect(it, at) }
                }
            }
        }
        cont.arr("actions")?.forEach { el ->
            (el as? JsonObject)?.let { collect(it, null) }
        }
        return TubeChatPage(
            messages = messages.distinctBy { it.messageId },
            continuation = token,
            timeoutMs = timeout,
            seekContinuation = seekToken,
        )
    }

    /** One chat item's renderer → a line, or null for a shape we do not show. */
    private fun parseChatItem(item: JsonObject, offsetMs: Long?): TubeChatMessage? {
        val (renderer, kind) = when {
            item.obj("liveChatTextMessageRenderer") != null ->
                item.obj("liveChatTextMessageRenderer")!! to TubeChatKind.TEXT
            item.obj("liveChatPaidMessageRenderer") != null ->
                item.obj("liveChatPaidMessageRenderer")!! to TubeChatKind.PAID
            item.obj("liveChatPaidStickerRenderer") != null ->
                item.obj("liveChatPaidStickerRenderer")!! to TubeChatKind.PAID
            item.obj("liveChatMembershipItemRenderer") != null ->
                item.obj("liveChatMembershipItemRenderer")!! to TubeChatKind.MEMBERSHIP
            else -> return null
        }
        val id = renderer.str("id")?.takeIf { it.isNotBlank() } ?: return null
        // A membership line's words sit in its header subtext when
        // it carries no message of its own; a paid sticker has no
        // words at all, only its amount — that line still shows.
        val text = renderer.obj("message")?.chatText()
            ?: renderer.obj("headerSubtext")?.chatText()
            ?: ""
        val amount = renderer.obj("purchaseAmountText")?.text()
            ?.takeIf { it.isNotBlank() }
        if (text.isBlank() && amount == null) return null
        val badge = renderer.arr("authorBadges")
            ?.mapNotNull { it as? JsonObject }
            ?.firstNotNullOfOrNull { b ->
                b.obj("liveChatAuthorBadgeRenderer")?.str("tooltip")
                    ?.takeIf { it.isNotBlank() }
            }
        return TubeChatMessage(
            messageId = id,
            authorName = renderer.obj("authorName")?.text().orEmpty(),
            authorChannelId = renderer.str("authorExternalChannelId")
                ?.takeIf { it.isNotBlank() },
            authorAvatarUrl = renderer.obj("authorPhoto")?.bestThumb(),
            text = text,
            timestampText = renderer.obj("timestampText")?.text().orEmpty(),
            kind = kind,
            amountText = amount,
            badgeText = badge,
            offsetMs = offsetMs,
        )
    }

    /**
     * A chat message's runs as plain text. A run is either words
     * or an emoji; an emoji run stands as its shortcut text
     * (":smile:") — the chat's own words, drawn as text like
     * everywhere else in the app, never as a picture we do not
     * have. A run with neither is skipped.
     */
    private fun JsonObject.chatText(): String? {
        str("simpleText")?.let { return it }
        val runs = arr("runs") ?: return null
        return runs.mapNotNull { el ->
            val run = el as? JsonObject ?: return@mapNotNull null
            run.str("text") ?: run.obj("emoji")?.arr("shortcuts")
                ?.mapNotNull { (it as? JsonPrimitive)?.content }
                ?.firstOrNull()
        }.joinToString("").takeIf { it.isNotBlank() }
    }

    /**
     * The printed like count, from the segmented like/dislike button in
     * either shape YouTube serves: the view-model button (its title is
     * the count) or the older toggle renderer (its default text). Only
     * the LIKE side is read — the dislike side carries no count for a
     * visitor, and none is invented. Null when neither shape is present.
     */

    /** Channel owner from watch-next secondary info: name, id, avatar. */
    private fun ownerEntry(root: JsonObject): Triple<String?, String?, String?> {
        val owner = findObject(root, "videoSecondaryInfoRenderer")
            ?.obj("owner")?.obj("videoOwnerRenderer") ?: return Triple(null, null, null)
        val name = owner.obj("title")?.text()
        val id = owner.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
        val avatar = owner.obj("thumbnail")?.bestThumb()
        return Triple(name, id, avatar)
    }

    private fun likeCountText(root: JsonObject): String? {
        val segmented = findObject(root, "segmentedLikeDislikeButtonViewModel")
            ?: findObject(root, "segmentedLikeDislikeButtonRenderer")
            ?: return null
        val likeSide = segmented.obj("likeButtonViewModel") ?: segmented.obj("likeButton")
            ?: return null
        // View-model shape: nested likeButtonViewModel -> toggle ->
        // default button -> title. Renderer shape: toggleButtonRenderer
        // -> defaultText. The first title/text found on the like side is
        // the count; the toggled (already-liked) side is never reached
        // first because "default" precedes it in both shapes' walks below.
        findObject(likeSide, "defaultButtonViewModel")
            ?.obj("buttonViewModel")?.str("title")
            ?.takeIf { it.isNotBlank() }?.let { return it }
        findObject(likeSide, "toggleButtonRenderer")
            ?.obj("defaultText")?.text()
            ?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    /**
     * Where the comments open from in a watch-next answer: the printed
     * comment count and the first comments token, either of which may be
     * absent (comments off, or a shape we do not read yet). The token is
     * read ONLY from a comments-scoped node — the comments item section
     * or the comments engagement panel — never from the related column,
     * whose token pages related videos, not comments.
     */
    private fun commentsEntry(root: JsonObject): Pair<String?, String?> {
        var count: String? = null
        var token: String? = null
        fun walk(el: JsonElement?) {
            when (el) {
                is JsonArray -> el.forEach(::walk)
                is JsonObject -> {
                    if (count == null) {
                        count = el.obj("commentsHeaderRenderer")?.obj("countText")?.text()
                            ?: el.obj("commentsEntryPointHeaderRenderer")
                                ?.obj("commentCount")?.text()
                    }
                    if (token == null) {
                        val section = el.obj("itemSectionRenderer")
                        val target = section?.str("targetId").orEmpty()
                        if (section != null && target.contains("comment", ignoreCase = true)) {
                            token = findContinuationToken(section)
                        }
                    }
                    if (token == null) {
                        val panel = el.obj("engagementPanelSectionListRenderer")
                        val panelId = panel?.str("panelIdentifier").orEmpty()
                        if (panel != null && panelId.contains("comment", ignoreCase = true)) {
                            token = findContinuationToken(panel)
                        }
                    }
                    el.values.forEach(::walk)
                }
                else -> Unit
            }
        }
        walk(root)
        return count?.takeIf { it.isNotBlank() } to token
    }

    /**
     * One comments page, in either shape YouTube serves. The older shape
     * carries each comment whole in a `commentRenderer` inside its
     * thread. The newer shape carries only a key in the thread and the
     * comment itself in a `commentEntityPayload` mutation elsewhere in
     * the answer — the two are joined by that key here. A comment with
     * no id or no text is skipped, never fatal. The next-page token is
     * the continuation item standing DIRECTLY in the page's item list —
     * a replies token nested inside a thread pages replies, not this
     * list, and is kept on its comment instead.
     */
    fun parseComments(root: JsonObject): TubeCommentsPage {
        val entities = mutableMapOf<String, JsonObject>()
        fun collectEntities(el: JsonElement?) {
            when (el) {
                is JsonArray -> el.forEach(::collectEntities)
                is JsonObject -> {
                    el.obj("commentEntityPayload")?.let { payload ->
                        payload.str("key")?.let { entities[it] = payload }
                    }
                    el.values.forEach(::collectEntities)
                }
                else -> Unit
            }
        }
        collectEntities(root)

        val comments = mutableListOf<TubeComment>()
        fun collectThreads(el: JsonElement?) {
            when (el) {
                is JsonArray -> el.forEach(::collectThreads)
                is JsonObject -> {
                    val thread = el.obj("commentThreadRenderer")
                    if (thread != null) {
                        parseCommentThread(thread, entities)?.let { comments += it }
                        return
                    }
                    el.values.forEach(::collectThreads)
                }
                else -> Unit
            }
        }
        collectThreads(root)

        var token: String? = null
        fun pageToken(el: JsonElement?) {
            if (token != null) return
            when (el) {
                is JsonArray -> el.forEach(::pageToken)
                is JsonObject -> {
                    el.arr("continuationItems")?.let { items ->
                        token = items.mapNotNull { it as? JsonObject }
                            .mapNotNull {
                                it.obj("continuationItemRenderer")
                                    ?.obj("continuationEndpoint")
                                    ?.obj("continuationCommand")?.str("token")
                            }
                            .lastOrNull()
                    }
                    if (token == null) el.values.forEach(::pageToken)
                }
                else -> Unit
            }
        }
        pageToken(root)

        val header = findObject(root, "commentsHeaderRenderer")
        return TubeCommentsPage(
            comments = comments.distinctBy { it.commentId },
            continuation = token,
            countText = header?.obj("countText")?.text()?.takeIf { it.isNotBlank() },
            sortOptions = parseCommentSortOptions(header),
        )
    }

    /**
     * The section's sort menu from its header: Top, then Newest, each
     * with the token that loads that order. Matched by position by
     * the caller, as Flow does — the names arrive in the request
     * language, the order does not change.
     */
    private fun parseCommentSortOptions(header: JsonObject?): List<TubeCommentSortOption> =
        header?.obj("sortMenu")?.obj("sortFilterSubMenuRenderer")
            ?.arr("subMenuItems").orEmpty()
            .mapNotNull { item ->
                val entry = item as? JsonObject ?: return@mapNotNull null
                val token = entry.obj("serviceEndpoint")
                    ?.obj("continuationCommand")?.str("token")
                    ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                TubeCommentSortOption(
                    title = entry.obj("title")?.text().orEmpty(),
                    token = token,
                    selected = entry.bool("selected") == true,
                )
            }

    /**
     * YouTube's Timed list: the sync entity holds the order and the
     * time each comment shows at; the comments themselves are the
     * ordinary entity payloads, found by id. The welcome entry is
     * not a comment and is skipped. Playback order out.
     */
    fun parseTimedComments(root: JsonObject): List<TubeComment> {
        val entities = mutableMapOf<String, JsonObject>()
        fun collectEntities(el: JsonElement?) {
            when (el) {
                is JsonArray -> el.forEach(::collectEntities)
                is JsonObject -> {
                    el.obj("commentEntityPayload")?.let { payload ->
                        payload.str("key")?.let { entities[it] = payload }
                    }
                    el.values.forEach(::collectEntities)
                }
                else -> Unit
            }
        }
        collectEntities(root)
        val byId = entities.values.mapNotNull { payload ->
            payload.obj("properties")?.str("commentId")?.let { it to payload }
        }.toMap()
        val sync = findObject(root, "timedMarkersListSyncEntity")
        val entries = sync?.obj("timedListData")?.arr("sections").orEmpty()
            .flatMap { section ->
                (section as? JsonObject)?.arr("timedSyncDataList").orEmpty()
            }
        return entries.mapNotNull { entry ->
            val item = entry as? JsonObject ?: return@mapNotNull null
            val id = item.str("syncItemId")
                ?.takeIf { it.isNotBlank() && it != "timed_comments_welcome_sync_id" }
                ?: return@mapNotNull null
            val atMs = item.str("videoTimeMs")?.toLongOrNull() ?: return@mapNotNull null
            val payload = byId[id] ?: return@mapNotNull null
            parseCommentEntity(payload, replyCount = "", repliesToken = null)
                ?.copy(timedAtMs = atMs)
        }.distinctBy { it.commentId }
    }

    /** One `commentEntityPayload` → a comment, or null when it carries nothing readable. */
    private fun parseCommentEntity(
        payload: JsonObject,
        replyCount: String,
        repliesToken: String?,
    ): TubeComment? {
        val properties = payload.obj("properties")
        val id = properties?.str("commentId")?.takeIf { it.isNotBlank() } ?: return null
        val text = properties?.obj("content")?.str("content")
            ?.takeIf { it.isNotBlank() } ?: return null
        val author = payload.obj("author")
        val toolbar = payload.obj("toolbar")
        return TubeComment(
            commentId = id,
            authorName = author?.str("displayName").orEmpty(),
            authorChannelId = author?.str("channelId"),
            authorAvatarUrl = author?.str("avatarThumbnailUrl"),
            text = text,
            publishedText = properties?.str("publishedTime").orEmpty(),
            likeCountText = toolbar?.str("likeCountNotliked").orEmpty(),
            replyCountText = replyCount.ifBlank { toolbar?.str("replyCount").orEmpty() },
            isPinned = properties?.bool("isPinned") == true,
            repliesContinuation = repliesToken,
        )
    }

    /** One `commentThreadRenderer` → a comment, or null when it carries nothing readable. */
    private fun parseCommentThread(
        thread: JsonObject,
        entities: Map<String, JsonObject>,
    ): TubeComment? {
        val replies = thread.obj("replies")?.obj("commentRepliesRenderer")
        val repliesToken = replies?.let { findContinuationToken(it) }
        val replyCount = replies?.obj("viewReplies")?.obj("buttonRenderer")
            ?.obj("text")?.text().orEmpty()

        thread.obj("comment")?.obj("commentRenderer")?.let { r ->
            val id = r.str("commentId")?.takeIf { it.isNotBlank() } ?: return null
            val text = r.obj("contentText")?.text()?.takeIf { it.isNotBlank() } ?: return null
            return TubeComment(
                commentId = id,
                authorName = r.obj("authorText")?.text().orEmpty(),
                authorChannelId = r.obj("authorEndpoint")?.obj("browseEndpoint")
                    ?.str("browseId") ?: r.obj("authorText")?.firstBrowseId(),
                authorAvatarUrl = r.obj("authorThumbnail")?.bestThumb(),
                text = text,
                publishedText = r.obj("publishedTimeText")?.text().orEmpty(),
                likeCountText = r.obj("voteCount")?.text().orEmpty(),
                replyCountText = replyCount,
                isPinned = r.obj("pinnedCommentBadge") != null,
                repliesContinuation = repliesToken,
            )
        }

        // The newer shape: the thread holds only the comment's key; the
        // comment itself is the entity payload under that key.
        val key = thread.obj("commentViewModel")?.obj("commentViewModel")?.str("commentKey")
            ?: thread.obj("comment")?.obj("commentViewModel")?.str("commentKey")
            ?: return null
        val payload = entities[key] ?: return null
        return parseCommentEntity(payload, replyCount, repliesToken)
    }

    /** The first object held under [key] anywhere under [el], or null. */
    private fun findObject(el: JsonElement?, key: String): JsonObject? {
        when (el) {
            is JsonArray -> for (e in el) findObject(e, key)?.let { return it }
            is JsonObject -> {
                el.obj(key)?.let { return it }
                for (v in el.values) findObject(v, key)?.let { return it }
            }
            else -> Unit
        }
        return null
    }

    /**
     * A browse continuation answer: `continuationContents` carries the next
     * page of a grid (a channel's videos), of a section list, or of a
     * playlist's video list, in the same shapes [parseContents] already
     * walks. Null when the answer carries no page at all — the caller then
     * just stops paging.
     */
    fun parseBrowseContinuation(root: JsonObject): TubeFeed? {
        // The newer answer shape: the next page arrives as an append
        // action's continuation items, with no continuationContents at
        // all. The items are the same rows [parseContents] walks, and
        // the page token stands among them as a continuation item.
        for (key in listOf("onResponseReceivedEndpoints", "onResponseReceivedActions")) {
            val actions = root.arr(key) ?: continue
            for (action in actions) {
                val items = (action as? JsonObject)
                    ?.obj("appendContinuationItemsAction")?.arr("continuationItems")
                    ?: continue
                val (parsed, token) = parseContents(items)
                return TubeFeed(parsed, token, posts = collectPosts(items))
            }
        }
        val cont = root.obj("continuationContents") ?: return null
        val grid = cont.obj("richGridContinuation")?.arr("contents")
        if (grid != null) {
            val (items, token) = parseContents(grid)
            return TubeFeed(items, token, posts = collectPosts(grid))
        }
        val section = cont.obj("itemSectionContinuation")?.arr("contents")
        if (section != null) {
            val (items, token) = parseContents(section)
            return TubeFeed(items, token, posts = collectPosts(section))
        }
        val list = cont.obj("sectionListContinuation")?.arr("contents")
        if (list != null) {
            val (items, token) = parseContents(list)
            return TubeFeed(items, token, posts = collectPosts(list))
        }
        val playlist = cont.obj("playlistVideoListContinuation")?.arr("contents")
        if (playlist != null) {
            val (items, token) = parseContents(playlist)
            return TubeFeed(items, token, posts = collectPosts(playlist))
        }
        return null
    }

    /**
     * An Explore destination browse answer: the title from the page
     * header, the tabs the answer publishes, and the selected tab's rows
     * — a rich grid or a section list, both walked by [parseContents].
     * The selected tab is the one YouTube marks selected, or the first
     * when it marks none. A carousel header above the grid is skipped by
     * the walk, never shown as a row. Null when the answer carries no
     * tabs at all — the caller then just shows the empty state.
     */
    fun parseExplore(root: JsonObject): TubeExplorePage? {
        val title = root.obj("header")?.obj("pageHeaderRenderer")?.obj("pageTitle")?.text()
        // One pass over the tabs, keeping each tab with its own content —
        // a tab whose renderer is neither shape is dropped with its
        // content, so the two lists can never drift apart.
        // A tab's title is read three ways, in order, because YouTube
        // serves all three shapes today (measured 2026-12-10): a bare
        // string ("Sports", the News tabs), {"simpleText"/"runs"} (the
        // older shape the tests were canned from), and NO title at all —
        // the channel destinations (Live, Sports, Learning, Fashion)
        // carry a single selected tab with no title key, so the tab
        // identifier (the browse id) stands in as its name. Before this
        // fix every one of those tabs was dropped and the whole page
        // came back null — the Categories screen's video destinations
        // would have failed live, and no fallback could be built on them.
        val tabbed = root.obj("contents")?.obj("twoColumnBrowseResultsRenderer")?.arr("tabs")
            ?.mapNotNull { tab ->
                val r = (tab as? JsonObject)?.obj("tabRenderer")
                    ?: (tab as? JsonObject)?.obj("expandableTabRenderer") ?: return@mapNotNull null
                val titleText = r.str("title")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: r.obj("title")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: r.str("tabIdentifier")?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val endpoint = r.obj("endpoint")?.obj("browseEndpoint")
                TubeExploreTab(
                    title = titleText,
                    browseId = endpoint?.str("browseId"),
                    params = endpoint?.str("params"),
                    selected = r.bool("selected") == true || r.str("selected") == "true",
                ) to r.obj("content")
            }.orEmpty()
        if (tabbed.isEmpty()) return null
        val (tabs, contents) = tabbed.unzip()
        val selectedIndex = tabs.indexOfFirst { it.selected }.takeIf { it >= 0 } ?: 0
        val content = contents[selectedIndex]
        val grid = content?.obj("richGridRenderer")?.arr("contents")
        val sections = content?.obj("sectionListRenderer")?.arr("contents")
        val (items, token) = when {
            grid != null -> parseContents(grid)
            sections != null -> parseContents(sections)
            else -> emptyList<TubeFeedItem>() to null
        }
        // Community posts stand in the same sections (News); they are
        // collected from the selected tab's content only, so an
        // unselected tab's posts never leak into this page.
        val posts = content?.let { collectPosts(it, title.orEmpty()) }.orEmpty()
        // The shelves the flat walk flattened, kept with their titles and
        // see-all doors — read from the selected tab only, like the posts.
        val shelves = content?.let { collectExploreShelves(it) }.orEmpty()
        return TubeExplorePage(title, tabs, items, token, posts, shelves)
    }

    /**
     * The shelves inside one Explore tab's content, in answer order. A
     * shelf arrives wrapped (`richSectionRenderer` around a
     * `richShelfRenderer` / `reelShelfRenderer`, an `itemSectionRenderer`
     * around a `shelfRenderer`) or standing on its own; its rows sit
     * under `contents` / `items`, or under `content`'s vertical /
     * horizontal / expanded / grid list. A shelf that parses to no rows
     * is dropped rather than shown as a bare heading. The see-all door
     * is the shelf endpoint's browse id + params, verbatim from the
     * answer — nothing is invented when it publishes none.
     */
    private fun collectExploreShelves(content: JsonObject): List<TubeExploreShelf> {
        val entries = content.obj("richGridRenderer")?.arr("contents")
            ?: content.obj("sectionListRenderer")?.arr("contents")
            ?: return emptyList()
        val shelves = mutableListOf<TubeExploreShelf>()
        fun shelfOf(holder: JsonObject): TubeExploreShelf? {
            // The channel trailer stands as its own shelf of one video,
            // no title (Flow's shelf parser marks it the same way). The
            // renderer names no channel — the destination is the channel
            // — so the row carries none rather than an invented one; its
            // poster is the renderer's own thumbnail where it gives one,
            // else the video's standard poster.
            holder.obj("channelVideoPlayerRenderer")?.let { trailer ->
                val videoId = trailer.str("videoId")?.takeIf { it.isNotBlank() }
                    ?: return null
                val title = trailer.obj("title")?.text()?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: return null
                return TubeExploreShelf(
                    title = null,
                    items = listOf(
                        TubeFeedItem.Video(
                            TubeVideo(
                                videoId = videoId,
                                title = title,
                                channelName = "",
                                channelId = null,
                                thumbnailUrl = trailer.obj("thumbnail")?.bestThumb()
                                    ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                                durationText = null,
                                viewCountText = trailer.obj("viewCountText")
                                    ?.text()?.trim()?.takeIf { it.isNotEmpty() },
                                publishedText = trailer.obj("publishedTimeText")
                                    ?.text()?.trim()?.takeIf { it.isNotEmpty() },
                            ),
                        ),
                    ),
                    style = TubeExploreShelfStyle.TRAILER,
                )
            }
            val shelf = holder.obj("richShelfRenderer")
                ?: holder.obj("shelfRenderer")
                ?: holder.obj("reelShelfRenderer")
            if (shelf != null) {
                val rows = shelfRows(shelf) ?: return null
                val items = parseContents(rows).first
                    .distinctBy { feedItemKey(it) }
                if (items.isEmpty()) return null
                val endpoint = shelf.obj("endpoint")?.obj("browseEndpoint")
                return TubeExploreShelf(
                    title = shelf.obj("title")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                        ?: shelf.str("title")?.trim()?.takeIf { it.isNotEmpty() },
                    items = items,
                    moreBrowseId = endpoint?.str("browseId")?.takeIf { it.isNotBlank() },
                    moreParams = endpoint?.str("params")?.takeIf { it.isNotBlank() },
                )
            }
            // The newer grid shelf: rows under `contents`, the title in
            // its section header, and no see-all endpoint of its own.
            val grid = holder.obj("gridShelfViewModel") ?: return null
            val rows = grid.arr("contents") ?: return null
            val items = parseContents(rows).first.distinctBy { feedItemKey(it) }
            if (items.isEmpty()) return null
            return TubeExploreShelf(
                title = grid.obj("header")?.obj("sectionHeaderViewModel")
                    ?.obj("headline")?.text()?.trim()?.takeIf { it.isNotEmpty() },
                items = items,
            )
        }
        for (entry in entries) {
            val o = entry as? JsonObject ?: continue
            val holders = when {
                o.obj("richSectionRenderer")?.obj("content") != null ->
                    listOf(o.obj("richSectionRenderer")!!.obj("content")!!)
                o.obj("itemSectionRenderer")?.arr("contents") != null ->
                    o.obj("itemSectionRenderer")!!.arr("contents")!!
                        .mapNotNull { it as? JsonObject }
                else -> listOf(o)
            }
            holders.mapNotNull { shelfOf(it) }.forEach { shelves += it }
        }
        return shelves
    }

    /** A shelf renderer's rows, wherever that shape keeps them. */
    private fun shelfRows(shelf: JsonObject): JsonArray? =
        shelf.arr("contents") ?: shelf.arr("items")
            ?: shelf.obj("content")?.let { inner ->
                inner.obj("verticalListRenderer")?.arr("items")
                    ?: inner.obj("horizontalListRenderer")?.arr("items")
                    ?: inner.obj("expandedShelfContentsRenderer")?.arr("items")
                    ?: inner.obj("gridRenderer")?.arr("items")
            }

    /** One feed row's identity, for dropping a shelf's repeated rows. */
    private fun feedItemKey(item: TubeFeedItem): String = when (item) {
        is TubeFeedItem.Video -> "v:" + item.video.videoId
        is TubeFeedItem.Channel -> "c:" + item.channel.channelId
        is TubeFeedItem.Playlist -> "p:" + item.playlist.playlistId
        is TubeFeedItem.Shelf -> item.id
    }

    /**
     * The community posts in a browse answer: `backstagePostThreadRenderer`
     * rows (the post sits under `post.backstagePostRenderer`) or bare
     * `postRenderer` rows, wherever they sit — the channel posts page, a
     * continuation answer, or the single-post page. The next-page token is
     * read only from the roots that hold the list (`contents` /
     * `onResponseReceivedEndpoints` / `onResponseReceivedActions` /
     * `continuationContents`): the header's About panel carries a
     * `continuationItemRenderer` of its own, and on the last page it is
     * the only one in the answer. A post without an id is skipped, like
     * every other renderer.
     */
    fun parseCommunityPosts(
        root: JsonObject,
        fallbackAuthorName: String,
        fallbackAuthorAvatarUrl: String?,
    ): TubeCommunityPage {
        val posts = collectPosts(root, fallbackAuthorName, fallbackAuthorAvatarUrl)
        var token: String? = null
        for (key in POST_LIST_ROOTS) {
            if (token == null) token = findContinuationToken(root[key])
        }
        return TubeCommunityPage(posts, token)
    }

    /**
     * Every community post under a node, de-duplicated by id — the
     * channel posts page, an Explore tab (News), or one continuation
     * page of either. A post without an id is skipped.
     */
    private fun collectPosts(
        node: JsonElement,
        fallbackAuthorName: String = "",
        fallbackAuthorAvatarUrl: String? = null,
    ): List<TubeCommunityPost> {
        val posts = mutableListOf<TubeCommunityPost>()
        fun collect(el: JsonElement?) {
            when (el) {
                is JsonArray -> el.forEach(::collect)
                is JsonObject -> {
                    val thread = el.obj("backstagePostThreadRenderer")
                    val renderer = thread?.obj("post")?.obj("backstagePostRenderer")
                        ?: el.obj("postRenderer")
                    if (renderer != null) {
                        parseCommunityPost(renderer, fallbackAuthorName, fallbackAuthorAvatarUrl)
                            ?.let { posts += it }
                        return
                    }
                    el.values.forEach(::collect)
                }
                else -> Unit
            }
        }
        collect(node)
        return posts.distinctBy { it.id }
    }

    /** The first continuation token under a node, or null when it holds none. */
    private fun findContinuationToken(el: JsonElement?): String? {
        when (el) {
            is JsonArray -> for (e in el) findContinuationToken(e)?.let { return it }
            is JsonObject -> {
                el.obj("continuationItemRenderer")?.obj("continuationEndpoint")
                    ?.obj("continuationCommand")?.str("token")?.let { return it }
                for (v in el.values) findContinuationToken(v)?.let { return it }
            }
            else -> Unit
        }
        return null
    }

    /** One `backstagePostRenderer` → a post, or null when it carries no id. */
    fun parseCommunityPost(
        r: JsonObject,
        fallbackAuthorName: String,
        fallbackAuthorAvatarUrl: String?,
    ): TubeCommunityPost? {
        val id = r.str("postId")?.takeIf { it.isNotBlank() } ?: return null
        val replyButton = r.obj("actionButtons")?.obj("commentActionButtonsRenderer")
            ?.obj("replyButton")?.obj("buttonRenderer")
        val nav = replyButton?.obj("navigationEndpoint")
        // The comments token behind the reply button — straight from the
        // browse endpoint, or from behind the sign-in endpoint when the
        // viewer is a visitor (Flow reads the same two places).
        val commentParams = nav?.obj("browseEndpoint")?.str("params")
            ?: nav?.obj("signInEndpoint")?.obj("nextEndpoint")
                ?.obj("browseEndpoint")?.str("params")
        // The author's channel: its own endpoint first, else the id behind
        // the author name's first run.
        val authorId = r.obj("authorEndpoint")?.obj("browseEndpoint")?.str("browseId")
            ?: r.obj("authorText")?.firstBrowseId()
        return TubeCommunityPost(
            id = id,
            authorName = r.obj("authorText")?.text()?.takeIf { it.isNotBlank() }
                ?: fallbackAuthorName,
            authorChannelId = authorId,
            authorAvatarUrl = r.obj("authorThumbnail")?.bestThumb() ?: fallbackAuthorAvatarUrl,
            text = r.obj("contentText")?.text().orEmpty(),
            attachment = r.obj("backstageAttachment")?.let { parsePostAttachment(it) },
            likeCountText = r.obj("voteCount")?.text().orEmpty(),
            commentCountText = replyButton?.obj("text")?.text().orEmpty(),
            commentEndpointParams = commentParams,
            publishedTimeText = r.obj("publishedTimeText")?.text().orEmpty(),
        )
    }

    /**
     * What a post carries besides its text. The multi-image case is tested
     * first on purpose: `postMultiImageRenderer` nests one
     * `backstageImageRenderer` per photo, so a search that stops at the
     * first image it finds returns photo one of N and silently drops the
     * rest (Flow's note, and the bug their app once had). Then a single
     * image, a poll, a shared video, a shared playlist. Null when the
     * attachment is a shape we do not show.
     */
    private fun parsePostAttachment(node: JsonObject): TubePostAttachment? {
        node.obj("postMultiImageRenderer")?.arr("images")?.let { images ->
            val urls = images.mapNotNull { entry ->
                (entry as? JsonObject)?.obj("backstageImageRenderer")
                    ?.obj("image")?.bestThumb()
            }
            if (urls.isNotEmpty()) return TubePostAttachment.Images(urls)
        }
        node.obj("backstageImageRenderer")?.obj("image")?.bestThumb()?.let {
            return TubePostAttachment.Images(listOf(it))
        }
        node.obj("pollRenderer")?.let { poll ->
            val choices = poll.arr("choices").orEmpty().mapNotNull { entry ->
                val choice = entry as? JsonObject ?: return@mapNotNull null
                val text = choice.obj("text")?.text()?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                TubePollChoice(
                    text = text,
                    voteRatio = (choice["voteRatioIfSelected"] as? JsonPrimitive)
                        ?.content?.toFloatOrNull(),
                    voteCountText = choice.obj("numVotes")?.text()
                        ?: choice.obj("votePercentageIfSelected")?.text(),
                    imageUrl = choice.obj("image")?.bestThumb(),
                )
            }
            if (choices.isNotEmpty()) {
                return TubePostAttachment.Poll(choices, poll.obj("totalVotes")?.text())
            }
        }
        // The attachment node itself carries the video/playlist renderer
        // keys, so the feed parsers take it as-is.
        parseVideoRenderer(node)?.let { return TubePostAttachment.SharedVideo(it) }
        parsePlaylistRenderer(node)?.let { return TubePostAttachment.SharedPlaylist(it) }
        return null
    }

    /** A channel browse answer: header from the metadata, videos from the first video tab. */
    fun parseChannel(root: JsonObject): TubeChannelPage? {
        val meta = root.obj("metadata")?.obj("channelMetadataRenderer")
        val header = root.obj("header")?.obj("c4TabbedHeaderRenderer")
        val id = meta?.str("externalId") ?: return null
        val channel = TubeChannel(
            channelId = id,
            name = meta.str("title") ?: "",
            thumbnailUrl = meta.obj("avatar")?.bestThumb()
                ?: header?.obj("avatar")?.bestThumb(),
            subscriberText = header?.obj("subscriberCountText")?.text(),
            videoCountText = null,
        )
        var videos: List<TubeVideo> = emptyList()
        var token: String? = null
        var postsParams: String? = null
        var shortsParams: String? = null
        val tabs = root.obj("contents")?.obj("twoColumnBrowseResultsRenderer")?.arr("tabs")
        if (tabs != null) {
            for (tab in tabs) {
                val r = (tab as? JsonObject)?.obj("tabRenderer")
                    ?: (tab as? JsonObject)?.obj("expandableTabRenderer") ?: continue
                // The Posts tab's own params: its kind is resolved from its
                // URL's last segment ("community" / "posts"), never its
                // title — the title arrives in the request locale (Flow's
                // note). The loop does not break on the first video grid:
                // the Posts tab usually sits after it, and its params are
                // what the community call needs.
                if (postsParams == null || shortsParams == null) {
                    val endpoint = r.obj("endpoint")
                    val url = endpoint?.obj("commandMetadata")
                        ?.obj("webCommandMetadata")?.str("url")
                    val segment = url?.substringBefore('?')?.trimEnd('/')
                        ?.substringAfterLast('/')?.lowercase()
                    if (postsParams == null &&
                        (segment == "community" || segment == "posts")
                    ) {
                        postsParams = endpoint?.obj("browseEndpoint")?.str("params")
                    }
                    // The Shorts tab the same way: only a tab the channel
                    // itself published earns a Shorts tab on the screen.
                    if (shortsParams == null && segment == "shorts") {
                        shortsParams = endpoint?.obj("browseEndpoint")?.str("params")
                    }
                }
                val content = r.obj("content") ?: continue
                val grid = content.obj("richGridRenderer")?.arr("contents") ?: continue
                if (videos.isNotEmpty()) continue
                val parsed = parseContents(grid)
                videos = parsed.first.filterIsInstance<TubeFeedItem.Video>().map { it.video }
                token = parsed.second
            }
        }
        return TubeChannelPage(channel, videos, token, postsParams, shortsParams)
    }

    /**
     * A channel-search answer ([channelSearch]): the channel's tabs, with
     * the Search tab's rows inside — a section list of item sections, or
     * a rich grid, both walked by [parseContents] — and the next page's
     * token among them. The Search tab is the one YouTube marks selected;
     * when it marks none, the tab whose own address ends in /search is
     * taken (never its title, which arrives in the request locale — the
     * Posts tab's rule in [parseChannel]). A continuation answer is read
     * by [parseBrowseContinuation]. Null when the answer carries no tabs
     * at all; tabs with no readable rows are an empty feed — the honest
     * "no results in this channel", not a failure.
     */
    fun parseChannelSearch(root: JsonObject): TubeFeed? =
        parseChannelTabFeed(root, "search")

    /**
     * A channel-Shorts answer ([channelShorts]): the same tab reading as
     * [parseChannelSearch], taking the tab whose own address ends in
     * /shorts when YouTube marks none selected.
     */
    fun parseChannelShorts(root: JsonObject): TubeFeed? =
        parseChannelTabFeed(root, "shorts")

    private fun parseChannelTabFeed(root: JsonObject, segmentName: String): TubeFeed? {
        if (root.obj("continuationContents") != null ||
            root.arr("onResponseReceivedEndpoints") != null ||
            root.arr("onResponseReceivedActions") != null
        ) {
            return parseBrowseContinuation(root)
        }
        val tabs = root.obj("contents")?.obj("twoColumnBrowseResultsRenderer")?.arr("tabs")
            ?: return null
        var selected: JsonObject? = null
        var namedTab: JsonObject? = null
        for (tab in tabs) {
            val r = (tab as? JsonObject)?.obj("tabRenderer")
                ?: (tab as? JsonObject)?.obj("expandableTabRenderer") ?: continue
            if (selected == null &&
                (r.bool("selected") == true || r.str("selected") == "true")
            ) {
                selected = r
            }
            if (namedTab == null) {
                val url = r.obj("endpoint")?.obj("commandMetadata")
                    ?.obj("webCommandMetadata")?.str("url")
                val segment = url?.substringBefore('?')?.trimEnd('/')
                    ?.substringAfterLast('/')?.lowercase()
                if (segment == segmentName) namedTab = r
            }
        }
        val content = (selected ?: namedTab)?.obj("content")
            ?: return TubeFeed(emptyList(), null)
        val grid = content.obj("richGridRenderer")?.arr("contents")
        val sections = content.obj("sectionListRenderer")?.arr("contents")
        val (items, token) = when {
            grid != null -> parseContents(grid)
            sections != null -> parseContents(sections)
            else -> emptyList<TubeFeedItem>() to null
        }
        return TubeFeed(items, token)
    }

    /**
     * A playlist browse answer: the header from `playlistHeaderRenderer`
     * (title, owner, video count) and the videos from the first tab's
     * section list. The answer carries no playlist id of its own, so the
     * requested id is the page's id. The cover is the first video's
     * thumbnail — the header carries no simple thumbnail of its own.
     */
    fun parsePlaylist(root: JsonObject, playlistId: String): TubePlaylistPage? {
        val header = root.obj("header")?.obj("playlistHeaderRenderer")
        var videos: List<TubeVideo> = emptyList()
        var token: String? = null
        val tabs = root.obj("contents")?.obj("twoColumnBrowseResultsRenderer")?.arr("tabs")
        if (tabs != null) {
            for (tab in tabs) {
                val content = (tab as? JsonObject)?.obj("tabRenderer")?.obj("content") ?: continue
                val sections = content.obj("sectionListRenderer")?.arr("contents") ?: continue
                val parsed = parseContents(sections)
                videos = parsed.first.filterIsInstance<TubeFeedItem.Video>().map { it.video }
                token = parsed.second
                if (videos.isNotEmpty()) break
            }
        }
        if (header == null && videos.isEmpty()) return null
        val playlist = TubePlaylist(
            playlistId = playlistId,
            title = header?.obj("title")?.text() ?: "",
            channelName = header?.obj("byline")?.text()
                ?: header?.obj("ownerText")?.text() ?: "",
            thumbnailUrl = videos.firstOrNull()?.thumbnailUrl,
            videoCountText = header?.obj("numVideosText")?.text(),
        )
        return TubePlaylistPage(playlist, videos, token)
    }

    private val DURATION_RE = Regex("^\\d+:\\d{2}(:\\d{2})?$")

    /**
     * The section list of a Music browse answer: the first tab's section
     * list, or a continuation answer's section-list continuation. Null
     * when the answer carries no section list at all.
     */
    private fun musicSections(root: JsonObject): JsonArray? =
        root.obj("contents")?.obj("singleColumnBrowseResultsRenderer")
            ?.arr("tabs")?.firstNotNullOfOrNull { tab ->
                (tab as? JsonObject)?.obj("tabRenderer")?.obj("content")
                    ?.obj("sectionListRenderer")?.arr("contents")
            }
            ?: root.obj("continuationContents")?.obj("sectionListContinuation")?.arr("contents")

    /**
     * The Music home answer: the single column's first tab, whose section
     * list holds the shelves — or a continuation answer, whose section-list
     * continuation holds the next shelves. Null when the answer carries no
     * section list at all — the caller then just shows the empty state.
     */
    fun parseMusicHome(
        root: JsonObject,
        selfBrowseId: String? = null,
    ): TubeMusicHome? {
        val sections = musicSections(root) ?: return null
        val shelves = mutableListOf<TubeMusicShelf>()
        var token: String? = null
        for (el in sections) {
            val o = el as? JsonObject ?: continue
            when {
                o.containsKey("musicCarouselShelfRenderer") ||
                    o.containsKey("musicShelfRenderer") -> {
                    parseMusicShelf(o, selfBrowseId)?.let { shelves += it }
                }
                o.containsKey("continuationItemRenderer") -> {
                    if (token == null) token = o.obj("continuationItemRenderer")
                        ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
                }
                // Anything else on the Music home (description shelves,
                // message renderers) is skipped, never fatal.
            }
        }
        return TubeMusicHome(shelves, token, parseMusicChips(root))
    }

    /**
     * The Music home's filter chips, from the section list's chip-cloud
     * header: each chip's word and its browse door. Empty when the
     * answer carries no chip cloud.
     */
    fun parseMusicChips(root: JsonObject): List<TubeMusicChip> {
        val cloud = findObject(root, "chipCloudRenderer") ?: return emptyList()
        val chips = cloud.arr("chips") ?: return emptyList()
        return chips.mapNotNull { el ->
            val chip = (el as? JsonObject)?.obj("chipCloudChipRenderer")
                ?: return@mapNotNull null
            val title = chip.obj("text")?.text()?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val endpoint = chip.obj("navigationEndpoint")?.obj("browseEndpoint")
            TubeMusicChip(
                title = title,
                browseId = endpoint?.str("browseId"),
                params = endpoint?.str("params"),
            )
        }
    }

    /**
     * One Music home shelf: a carousel shelf (two-row cards) or a plain
     * shelf (list rows). The header title sits in the carousel header for
     * one and in the shelf's own title for the other; the songs are list
     * rows or two-row cards, both parsed by [parseMusicSong]. The shelf's
     * see-all door ([musicShelfSeeAll]) rides along when published;
     * [selfBrowseId] is the page the shelf stands on, so a door back to
     * that same page is dropped.
     */
    fun parseMusicShelf(
        o: JsonObject,
        selfBrowseId: String? = null,
    ): TubeMusicShelf? {
        val carousel = o.obj("musicCarouselShelfRenderer")
        val shelf = o.obj("musicShelfRenderer")
        val r = carousel ?: shelf ?: return null
        val title = carousel
            ?.obj("header")?.obj("musicCarouselShelfBasicHeaderRenderer")?.obj("title")?.text()
            ?: shelf?.obj("title")?.text()
            ?: ""
        val contents = r.arr("contents") ?: return null
        // Every kind stands, as in Flow's home sections: a shelf of
        // albums, playlists or artists alone is kept, not dropped
        // for holding no song rows.
        val classified = classifyMusicShelf(
            title, contents, musicShelfSeeAll(o, selfBrowseId),
        ) ?: return null
        return TubeMusicShelf(
            title = classified.title,
            songs = classified.songs,
            seeAll = classified.seeAll,
            albums = classified.albums,
            artists = classified.artists,
            playlists = classified.playlists,
        )
    }

    /**
     * One song row, in either of its two shapes: a list row
     * (`musicResponsiveListItemRenderer` — title in flex column 0, the
     * artist • album • length line in flex column 1) or a two-row card
     * (`musicTwoRowItemRenderer` — title and a subtitle line). The second
     * line's runs are split on the " • " separators YouTube puts between
     * them: the first run is the artist, the last run is the length when
     * it looks like one, and the run between them (when there is one) is
     * the album. A row without a video id is skipped, like every other
     * renderer. The browse ids behind the artist and album names are kept
     * too ([musicSecondLineIds]) — a run with no navigation just leaves
     * its name as plain text.
     */
    fun parseMusicSong(el: JsonElement): TubeSong? {
        val o = el as? JsonObject ?: return null
        val listRow = o.obj("musicResponsiveListItemRenderer")
        val card = o.obj("musicTwoRowItemRenderer")
        if (listRow != null) {
            val columns = listRow.arr("flexColumns")
                ?.mapNotNull { (it as? JsonObject)?.obj("musicResponsiveListItemFlexColumnRenderer") }
                ?: emptyList()
            val title = columns.getOrNull(0)?.obj("text")?.text() ?: ""
            val secondRuns = dropMusicTypePrefix(
                columns.getOrNull(1)?.obj("text")?.arr("runs")
                    ?.mapNotNull { it as? JsonObject } ?: emptyList(),
            )
            val watch = listRow.obj("overlay")?.obj("musicItemThumbnailOverlayRenderer")
                ?.obj("content")?.obj("musicPlayButtonRenderer")
                ?.obj("playNavigationEndpoint")?.obj("watchEndpoint")
                ?: listRow.obj("navigationEndpoint")?.obj("watchEndpoint")
            // A chart row may carry its id only in
            // playlistItemData, with no watch endpoint on the row
            // at all (Flow reads that first); without it the
            // whole Trending shelf silently stood empty.
            val videoId = listRow.obj("playlistItemData")
                ?.str("videoId")?.takeIf { it.isNotBlank() }
                ?: watch?.str("videoId") ?: return null
            val (artist, album, lineDuration) = splitMusicSecondLine(secondRuns)
            // Chart rows keep the length in the fixed column, not
            // the second line (Flow reads fixedColumns the same way
            // on its album/playlist pages); without it Trending
            // rows showed no duration where Flow shows one.
            // 1ae11e9c: the fixed column alone yielded nothing on
            // chart rows. The remaining row places are the later
            // flex columns (rank/album) and the fixed columns under
            // either renderer name; the duration pattern gates all
            // of them, so rank or album text can never pass.
            val duration = lineDuration
                ?: (listRow.arr("fixedColumns")?.mapNotNull { el ->
                        (el as? JsonObject)?.let {
                            it.obj("musicResponsiveListItemFixedColumnRenderer")
                                ?: it.obj("musicResponsiveListItemFlexColumnRenderer")
                        }
                    }.orEmpty() + columns.drop(2))
                    .firstNotNullOfOrNull { col ->
                        col.obj("text")?.arr("runs")
                            ?.mapNotNull { (it as? JsonObject)?.str("text")?.trim() }
                            ?.firstOrNull { DURATION_RE.matches(it) }
                    }
            val (artistBrowseId, albumBrowseId) = musicSecondLineIds(secondRuns)
            return TubeSong(
                videoId = videoId,
                title = title,
                artist = artist,
                album = album,
                thumbnailUrl = listRow.obj("thumbnail")?.obj("musicThumbnailRenderer")
                    ?.obj("thumbnail")?.bestThumb(),
                durationText = duration,
                artistBrowseId = artistBrowseId,
                albumBrowseId = albumBrowseId,
                isVideo = watch.isMusicVideo(),
            )
        }
        if (card != null) {
            val subtitleRuns = dropMusicTypePrefix(
                card.obj("subtitle")?.arr("runs")
                    ?.mapNotNull { it as? JsonObject } ?: emptyList(),
            )
            val watch = card.obj("navigationEndpoint")?.obj("watchEndpoint")
            val videoId = watch?.str("videoId") ?: return null
            val (artist, album, duration) = splitMusicSecondLine(subtitleRuns)
            val (artistBrowseId, albumBrowseId) = musicSecondLineIds(subtitleRuns)
            return TubeSong(
                videoId = videoId,
                title = card.obj("title")?.text() ?: "",
                artist = artist,
                album = album,
                thumbnailUrl = card.obj("thumbnailRenderer")?.obj("musicThumbnailRenderer")
                    ?.obj("thumbnail")?.bestThumb(),
                durationText = duration,
                artistBrowseId = artistBrowseId,
                albumBrowseId = albumBrowseId,
                isVideo = watch.isMusicVideo(),
            )
        }
        return null
    }

    /**
     * Whether a watch endpoint is a video rather than a song: its music
     * config's own type — an official music video or an uploaded video
     * has a picture, an album track is the song alone. No config (or an
     * unknown type) reads as a song, so nothing is ever shown as a video
     * on a guess.
     */
    private fun JsonObject?.isMusicVideo(): Boolean =
        this?.obj("watchEndpointMusicSupportedConfigs")
            ?.obj("watchEndpointMusicConfig")?.str("musicVideoType") in
            setOf("MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_UGC")

    /**
     * The second line's runs → (artist, album, length), per [parseMusicSong].
     * Several artists stand before the first " • " joined by ", " / " & "
     * runs of their own (Flow reads the artists off their links and never
     * shows those joining marks); the marks are dropped here and the names
     * joined with ", ", so a duet never reads "Artist • &". What follows
     * the dot is the album or the play count; a trailing length is the
     * length. A line with no dot keeps the old reading: first name, then
     * album, then length.
     */
    private fun splitMusicSecondLine(runs: List<JsonObject>): Triple<String, String?, String?> {
        fun text(run: JsonObject) = run.str("text")?.trim().orEmpty()
        fun isMark(run: JsonObject) = text(run) in MUSIC_LINE_MARKS
        val dot = runs.indexOfFirst { text(it) == "•" }
        if (dot < 0) {
            val names = runs.filterNot { isMark(it) }.map { text(it) }.filter { it.isNotEmpty() }
            val duration = names.lastOrNull()?.takeIf { DURATION_RE.matches(it) }
            val middle = names.drop(1).filterNot { it == duration }
            return Triple(names.firstOrNull() ?: "", middle.firstOrNull(), duration)
        }
        val head = runs.take(dot).filterNot { isMark(it) }
        val linked = head.filter { it.runBrowseId()?.startsWith("UC") == true }
        val artist = (linked.ifEmpty { head }).map { text(it) }
            .filter { it.isNotEmpty() }.joinToString(", ")
        val tail = runs.drop(dot + 1).filterNot { isMark(it) }
            .map { text(it) }.filter { it.isNotEmpty() }
        val duration = tail.lastOrNull()?.takeIf { DURATION_RE.matches(it) }
        val album = tail.firstOrNull { it != duration }
        return Triple(artist, album, duration)
    }

    /** The joining marks a music second line puts between its names. */
    private val MUSIC_LINE_MARKS = setOf("•", ",", "&", "·")

    /**
     * The browse ids behind the second line's names: the first run's (the
     * artist — a UC… channel id), and the middle run's when it is an album
     * (MPREb_…). A run with no navigation, or an album run pointing
     * elsewhere, leaves that id null — the name is then just text.
     */
    private fun musicSecondLineIds(runs: List<JsonObject>): Pair<String?, String?> {
        val content = runs.filterNot { it.str("text")?.trim() in MUSIC_LINE_MARKS }
        val artistId = content.firstOrNull { it.runBrowseId()?.startsWith("UC") == true }
            ?.runBrowseId() ?: content.getOrNull(0)?.runBrowseId()
        val albumId = content.firstOrNull { it.runBrowseId()?.startsWith("MPREb_") == true }
            ?.runBrowseId()
        return artistId to albumId
    }

    /** The browse id behind one runs entry: navigationEndpoint.browseEndpoint.browseId. */
    private fun JsonObject.runBrowseId(): String? =
        obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")

    /**
     * One album as a two-row card: a card whose tap command browses to an
     * album (MPREb_…) rather than watching a video. A song card — watch
     * endpoint, no browse id — is not an album and returns null, so the
     * caller can try [parseMusicSong] on the same element instead.
     */
    fun parseMusicAlbumCard(el: JsonElement): TubeMusicAlbumCard? {
        val card = (el as? JsonObject)?.obj("musicTwoRowItemRenderer") ?: return null
        val browseId = card.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
            ?.takeIf { it.startsWith("MPREb_") } ?: return null
        return TubeMusicAlbumCard(
            browseId = browseId,
            title = card.obj("title")?.text() ?: "",
            subtitle = card.obj("subtitle")?.text() ?: "",
            thumbnailUrl = card.obj("thumbnailRenderer")?.obj("musicThumbnailRenderer")
                ?.obj("thumbnail")?.bestThumb(),
        )
    }

    /** A Music shelf's own title, wherever that shelf shape keeps it. */
    private fun musicShelfTitle(r: JsonObject): String =
        r.obj("header")?.obj("musicCarouselShelfBasicHeaderRenderer")?.obj("title")?.text()
            ?: r.obj("title")?.text()
            ?: r.obj("header")?.obj("musicCardShelfHeaderBasicRenderer")?.obj("title")?.text()
            ?: r.obj("header")?.obj("gridHeaderRenderer")?.obj("title")?.text()
            ?: ""

    /**
     * Whether a shelf title is a similar-to heading ("Fans might also
     * like", "You might also like", "Similar artists", "More like this",
     * "Related…") — the request locale is English, so the words are too.
     * Only a shelf the answer itself heads this way becomes a similar-to
     * section; no section is invented from an ordinary shelf.
     */
    private fun isMusicSimilarTitle(title: String): Boolean {
        val t = title.lowercase()
        return "also like" in t || "similar" in t || "more like" in t || "related" in t
    }

    /**
     * One Music shelf's rows classified by what their tap does, exactly
     * as in [parseMusicBrowse]: a watch endpoint is a song, an MPREb_
     * browse an album, a UC browse an artist, a VL… browse a playlist;
     * anything else is skipped, never shown as something it is not. A
     * shelf left with nothing showable is null, not a bare heading.
     */
    private fun classifyMusicShelf(
        title: String,
        items: JsonArray?,
        seeAll: TubeMusicBrowseDoor? = null,
    ): TubeMusicBrowseShelf? {
        if (items == null) return null
        val songs = mutableListOf<TubeSong>()
        val albums = mutableListOf<TubeMusicAlbumCard>()
        val artists = mutableListOf<TubeChannel>()
        val playlists = mutableListOf<TubePlaylist>()
        for (item in items) {
            val song = parseMusicSong(item)
            if (song != null) { songs += song; continue }
            val album = parseMusicAlbumCard(item)
            if (album != null) { albums += album; continue }
            val playlist = parseMusicPlaylistCard(item)
            if (playlist != null) { playlists += playlist; continue }
            when (val row = parseMusicBrowseRow(item)) {
                is TubeMusicAlbumCard -> albums += row
                is TubeChannel -> artists += row
                else -> Unit
            }
        }
        if (songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()) {
            return null
        }
        return TubeMusicBrowseShelf(
            title = title,
            songs = songs.distinctBy { it.videoId },
            albums = albums.distinctBy { it.browseId },
            artists = artists.distinctBy { it.channelId },
            playlists = playlists.distinctBy { it.playlistId },
            seeAll = seeAll,
        )
    }

    /**
     * One section element as a similar-to shelf, when it is a shelf or
     * grid the answer heads as similar-to ([isMusicSimilarTitle]);
     * null for every ordinary shelf, so the caller keeps its own
     * handling of those (top songs, albums, an album's tracks).
     */
    private fun musicSimilarShelf(
        o: JsonObject,
        selfBrowseId: String? = null,
        attachDoor: Boolean = true,
    ): TubeMusicBrowseShelf? {
        // The shelf's own see-all door rides on the section, unless the
        // caller already keeps every door in a list of its own (the
        // artist page does) — the same door never stands twice.
        val door = if (attachDoor) musicShelfSeeAll(o, selfBrowseId) else null
        val grid = o.obj("gridRenderer")
        if (grid != null) {
            val title = musicShelfTitle(grid)
            return if (isMusicSimilarTitle(title)) {
                classifyMusicShelf(title, grid.arr("items"), door)
            } else {
                null
            }
        }
        val r = o.obj("musicCarouselShelfRenderer")
            ?: o.obj("musicShelfRenderer")
            ?: o.obj("musicCardShelfRenderer")
            ?: return null
        val title = musicShelfTitle(r)
        return if (isMusicSimilarTitle(title)) {
            classifyMusicShelf(title, r.arr("contents"), door)
        } else {
            null
        }
    }

    /**
     * Similar-to shelves with what the page already shows taken out: a
     * top song, an album from the Albums shelf, or the artist/album
     * itself standing again under "also like" is a repeat, not a
     * recommendation. A shelf left empty does not stand.
     */
    private fun pruneMusicSimilar(
        similar: List<TubeMusicBrowseShelf>,
        songIds: Set<String>,
        albumIds: Set<String>,
        artistIds: Set<String>,
    ): List<TubeMusicBrowseShelf> = similar.map { shelf ->
        shelf.copy(
            songs = shelf.songs.filterNot { it.videoId in songIds },
            albums = shelf.albums.filterNot { it.browseId in albumIds },
            artists = shelf.artists.filterNot { it.channelId in artistIds },
        )
    }.filter {
        it.songs.isNotEmpty() || it.albums.isNotEmpty() ||
            it.artists.isNotEmpty() || it.playlists.isNotEmpty()
    }

    /**
     * One shelf's see-all door, when the shelf publishes one: the More
     * button in its header (`moreContentButton`, in whichever header
     * renderer the shelf shape uses), a `bottomEndpoint` on the shelf
     * itself, or the shelf title's own link — in that order, first
     * browse endpoint wins. The door is labelled with the shelf's own
     * title; a shelf with no title or no endpoint has no door, and a
     * door back to this same page ([selfBrowseId] with [selfParams]) is
     * no door at all (it would open the page the viewer is already on).
     * Row endpoints are never read here, so a song or album can never
     * pose as a door.
     */
    private fun musicShelfSeeAll(
        o: JsonObject,
        selfBrowseId: String?,
        selfParams: String? = null,
    ): TubeMusicBrowseDoor? {
        val r = o.obj("musicCarouselShelfRenderer")
            ?: o.obj("musicShelfRenderer")
            ?: o.obj("musicCardShelfRenderer")
            ?: o.obj("gridRenderer")
            ?: return null
        val title = musicShelfTitle(r).takeIf { it.isNotBlank() } ?: return null
        val headers = r.obj("header")?.values
            ?.mapNotNull { it as? JsonObject }.orEmpty()
        val candidates = mutableListOf<JsonObject?>()
        for (h in headers) {
            candidates += h.obj("moreContentButton")?.obj("buttonRenderer")
                ?.obj("navigationEndpoint")?.obj("browseEndpoint")
            candidates += h.obj("moreContentButton")?.obj("navigationEndpoint")
                ?.obj("browseEndpoint")
            candidates += h.obj("bottomEndpoint")?.obj("browseEndpoint")
        }
        candidates += r.obj("moreContentButton")?.obj("buttonRenderer")
            ?.obj("navigationEndpoint")?.obj("browseEndpoint")
        candidates += r.obj("bottomEndpoint")?.obj("browseEndpoint")
        for (h in headers) {
            val runs = h.obj("title")?.arr("runs")?.mapNotNull { it as? JsonObject }
                .orEmpty()
            candidates += runs.firstNotNullOfOrNull {
                it.obj("navigationEndpoint")?.obj("browseEndpoint")
            }
        }
        val endpoint = candidates.firstOrNull {
            !it?.str("browseId").isNullOrBlank()
        } ?: return null
        val browseId = endpoint.str("browseId")!!.trim()
        val params = endpoint.str("params")?.takeIf { it.isNotBlank() }
        if (browseId == selfBrowseId && params == selfParams) return null
        return TubeMusicBrowseDoor(title = title, browseId = browseId, params = params)
    }

    /**
     * An artist browse answer: the header (musicImmersiveHeaderRenderer,
     * at the root or in the section list — title, poster, subscriber line
     * best effort), then the shelves — every song row and every album card
     * in them, de-duplicated — plus the section list's continuation token.
     * A shelf the answer heads as similar-to ("Fans might also like")
     * stands as its own section instead of flattening into the top songs
     * or albums, with repeats of what the page already shows taken out.
     * Every shelf's see-all door ([musicShelfSeeAll]) is kept too,
     * de-duplicated by endpoint, similar shelves included.
     * Null when the answer carries no section list and no header at all.
     * The answer carries no artist id of its own, so the requested id is
     * the page's id.
     */
    fun parseMusicArtist(root: JsonObject, browseId: String): TubeMusicArtistPage? {
        val sections = musicSections(root)
        var header = root.obj("header")?.obj("musicImmersiveHeaderRenderer")
            ?: root.obj("header")?.obj("musicVisualHeaderRenderer")
        val songs = mutableListOf<TubeSong>()
        val albums = mutableListOf<TubeMusicAlbumCard>()
        val similar = mutableListOf<TubeMusicBrowseShelf>()
        val seeAll = mutableListOf<TubeMusicBrowseDoor>()
        var token: String? = null
        if (sections != null) {
            for (el in sections) {
                val o = el as? JsonObject ?: continue
                when {
                    o.containsKey("musicImmersiveHeaderRenderer") ||
                        o.containsKey("musicVisualHeaderRenderer") -> {
                        if (header == null) {
                            header = o.obj("musicImmersiveHeaderRenderer")
                                ?: o.obj("musicVisualHeaderRenderer")
                        }
                    }
                    o.containsKey("musicCarouselShelfRenderer") ||
                        o.containsKey("musicShelfRenderer") ||
                        o.containsKey("musicCardShelfRenderer") ||
                        o.containsKey("gridRenderer") -> {
                        musicShelfSeeAll(o, browseId)?.let { seeAll += it }
                        val sim = musicSimilarShelf(o, browseId, attachDoor = false)
                        if (sim != null) {
                            similar += sim
                        } else {
                            val r = o.obj("musicCarouselShelfRenderer")
                                ?: o.obj("musicShelfRenderer")
                            r?.arr("contents")?.forEach { item ->
                                parseMusicSong(item)?.let { songs += it }
                                parseMusicAlbumCard(item)?.let { albums += it }
                            }
                        }
                    }
                    o.containsKey("continuationItemRenderer") -> {
                        if (token == null) token = o.obj("continuationItemRenderer")
                            ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
                    }
                    // Anything else on an artist page (description shelves,
                    // message renderers) is skipped, never fatal.
                }
            }
        }
        if (header == null && songs.isEmpty() && albums.isEmpty() &&
            similar.isEmpty() && seeAll.isEmpty()
        ) {
            return null
        }
        val h = header
        val artist = TubeChannel(
            channelId = browseId,
            name = h?.obj("title")?.text() ?: "",
            thumbnailUrl = h?.obj("thumbnail")?.obj("musicThumbnailRenderer")
                ?.obj("thumbnail")?.bestThumb(),
            subscriberText = h?.obj("subscriptionButton")?.obj("subscribeButtonRenderer")
                ?.obj("subscriberCountText")?.text()
                ?: h?.obj("description")?.text(),
            videoCountText = null,
        )
        return TubeMusicArtistPage(
            artist = artist,
            songs = songs.distinctBy { it.videoId },
            albums = albums.distinctBy { it.browseId },
            continuation = token,
            similar = pruneMusicSimilar(
                similar = similar,
                songIds = songs.map { it.videoId }.toSet(),
                albumIds = albums.map { it.browseId }.toSet(),
                artistIds = setOf(browseId),
            ),
            seeAll = seeAll.distinctBy { it.browseId + "|" + (it.params ?: "") },
        )
    }

    /**
     * An album browse answer: the detail header (musicDetailHeaderRenderer
     * — title, the artist as the subtitle's first run, year / song count
     * after it, poster), then the shelf of songs in track order, plus the
     * shelf's (or the section list's) continuation token. A shelf the
     * answer heads as similar-to ("You might also like") stands as its
     * own section instead of joining the track list, with repeats of the
     * tracks and of this album itself taken out; its continuations are
     * not the track list's token and are never taken as one. Null when
     * the answer carries no header and no songs. The answer carries no
     * album id of its own, so the requested id is the page's id.
     */
    fun parseMusicAlbum(root: JsonObject, browseId: String): TubeMusicAlbumPage? {
        val sections = musicSections(root)
        var header = root.obj("header")?.obj("musicDetailHeaderRenderer")
        val songs = mutableListOf<TubeSong>()
        val similar = mutableListOf<TubeMusicBrowseShelf>()
        var token: String? = null
        if (sections != null) {
            for (el in sections) {
                val o = el as? JsonObject ?: continue
                when {
                    o.containsKey("musicDetailHeaderRenderer") -> {
                        if (header == null) header = o.obj("musicDetailHeaderRenderer")
                    }
                    o.containsKey("musicShelfRenderer") ||
                        o.containsKey("musicCarouselShelfRenderer") ||
                        o.containsKey("musicCardShelfRenderer") ||
                        o.containsKey("gridRenderer") -> {
                        val sim = musicSimilarShelf(o, browseId)
                        if (sim != null) {
                            similar += sim
                        } else {
                            val shelf = o.obj("musicShelfRenderer")
                            if (shelf != null) {
                                shelf.arr("contents")?.forEach { item ->
                                    parseMusicSong(item)?.let { songs += it }
                                }
                                if (token == null) token = shelf.arr("continuations")
                                    ?.firstNotNullOfOrNull { c ->
                                        (c as? JsonObject)?.obj("continuationItemRenderer")
                                            ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
                                    }
                            }
                        }
                    }
                    o.containsKey("continuationItemRenderer") -> {
                        if (token == null) token = o.obj("continuationItemRenderer")
                            ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
                    }
                }
            }
        }
        val h = header
        if (h == null && songs.isEmpty() && similar.isEmpty()) return null
        val subtitleRuns = h?.obj("subtitle")?.arr("runs")
            ?.mapNotNull { it as? JsonObject }.orEmpty()
        val subtitleTexts = subtitleRuns.mapNotNull { it.str("text") }
            .filterNot { it.trim() == "•" }
        return TubeMusicAlbumPage(
            browseId = browseId,
            title = h?.obj("title")?.text() ?: "",
            artistName = subtitleTexts.getOrNull(0) ?: "",
            artistBrowseId = subtitleRuns.getOrNull(0)?.runBrowseId(),
            subtitle = subtitleTexts.drop(1).joinToString(" • "),
            thumbnailUrl = h?.obj("thumbnail")?.obj("musicThumbnailRenderer")
                ?.obj("thumbnail")?.bestThumb(),
            songs = songs.distinctBy { it.videoId },
            continuation = token,
            similar = pruneMusicSimilar(
                similar = similar,
                songIds = songs.map { it.videoId }.toSet(),
                albumIds = setOf(browseId),
                artistIds = emptySet(),
            ),
        )
    }

    /**
     * A music shelf continuation answer: more song rows under
     * `musicShelfContinuation`, with the next token from its continuations
     * array. An empty pair when the answer carries no such continuation —
     * the caller then just stops paging.
     */
    fun parseMusicShelfContinuation(root: JsonObject): Pair<List<TubeSong>, String?> {
        val cont = root.obj("continuationContents")?.obj("musicShelfContinuation")
            ?: return emptyList<TubeSong>() to null
        val songs = cont.arr("contents")?.mapNotNull { parseMusicSong(it) }.orEmpty()
        val token = cont.arr("continuations")?.firstNotNullOfOrNull { c ->
            (c as? JsonObject)?.obj("continuationItemRenderer")
                ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
        }
        return songs to token
    }

    /**
     * The Moods & genres answer: the section list's grids, each a category
     * ("Moods", "Genres") of navigation buttons. A carousel shelf of the
     * same buttons (the explore answer's shape) reads as one category too.
     * A button with no title or no browse endpoint is skipped, never fatal;
     * a category left with no buttons is dropped. Null when the answer
     * carries no section list at all — the screen then offers Retry, which
     * is a different thing from an answer with no categories.
     */
    fun parseMusicMoods(root: JsonObject): List<TubeMoodCategory>? {
        val sections = musicSections(root) ?: return null
        val categories = mutableListOf<TubeMoodCategory>()
        for (el in sections) {
            val o = el as? JsonObject ?: continue
            val grid = o.obj("gridRenderer")
            val carousel = o.obj("musicCarouselShelfRenderer")
            when {
                grid != null -> {
                    val title = grid.obj("header")?.obj("gridHeaderRenderer")
                        ?.obj("title")?.text() ?: ""
                    val items = grid.arr("items")?.mapNotNull { parseMusicMoodItem(it) }
                        .orEmpty()
                    if (items.isNotEmpty()) categories += TubeMoodCategory(title, items)
                }
                carousel != null -> {
                    val title = carousel.obj("header")
                        ?.obj("musicCarouselShelfBasicHeaderRenderer")?.obj("title")?.text()
                        ?: ""
                    val items = carousel.arr("contents")?.mapNotNull { parseMusicMoodItem(it) }
                        .orEmpty()
                    if (items.isNotEmpty()) categories += TubeMoodCategory(title, items)
                }
                // Anything else (message renderers, continuations) is
                // skipped, never fatal.
            }
        }
        return categories
    }

    /**
     * One mood/genre button (`musicNavigationButtonRenderer`): the title,
     * the left stripe colour when the button carries one, and the browse
     * endpoint behind the tap. No title or no endpoint, no button.
     */
    fun parseMusicMoodItem(el: JsonElement): TubeMoodItem? {
        val r = (el as? JsonObject)?.obj("musicNavigationButtonRenderer") ?: return null
        val title = r.obj("buttonText")?.text()?.takeIf { it.isNotBlank() } ?: return null
        val endpoint = r.obj("clickCommand")?.obj("browseEndpoint") ?: return null
        val browseId = endpoint.str("browseId")?.takeIf { it.isNotBlank() } ?: return null
        return TubeMoodItem(
            title = title,
            stripeColor = r.obj("solid")?.long("leftStripeColor"),
            browseId = browseId,
            params = endpoint.str("params")?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * A generic Music browse answer (a mood's page): the header title when
     * the answer carries one, then the section list's shelves — grids and
     * carousel/plain shelves alike. Every row is classified by what its
     * tap does, exactly as in [parseMusicSearch], plus playlists: a watch
     * endpoint is a song, an MPREb_ browse an album, a UC browse an artist,
     * a VL… browse a playlist; anything else is skipped, never shown as
     * something it is not. A shelf left with nothing showable is dropped.
     * Null when the answer carries no section list at all.
     */
    fun parseMusicBrowse(
        root: JsonObject,
        selfBrowseId: String? = null,
        selfParams: String? = null,
    ): TubeMusicBrowsePage? {
        val sections = musicSections(root) ?: return null
        val header = root.obj("header")
        val title = header?.obj("musicHeaderRenderer")?.obj("title")?.text()
            ?: header?.obj("musicImmersiveHeaderRenderer")?.obj("title")?.text()
            ?: header?.obj("musicDetailHeaderRenderer")?.obj("title")?.text()
        val shelves = mutableListOf<TubeMusicBrowseShelf>()
        var token: String? = null

        fun shelfOf(
            title: String,
            items: JsonArray?,
            door: TubeMusicBrowseDoor? = null,
        ) {
            classifyMusicShelf(title, items, door)?.let { shelves += it }
        }

        fun tokenOf(r: JsonObject?) {
            if (token != null) return
            token = r?.arr("continuations")?.firstNotNullOfOrNull { c ->
                (c as? JsonObject)?.obj("continuationItemRenderer")
                    ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
            }
        }

        fun walk(items: JsonArray) {
            for (el in items) {
                val o = el as? JsonObject ?: continue
                when {
                    o.containsKey("gridRenderer") -> {
                        val grid = o.obj("gridRenderer")
                        shelfOf(
                            grid?.let { musicShelfTitle(it) } ?: "",
                            grid?.arr("items"),
                            musicShelfSeeAll(o, selfBrowseId, selfParams),
                        )
                    }
                    o.containsKey("musicCarouselShelfRenderer") ||
                        o.containsKey("musicShelfRenderer") ||
                        o.containsKey("musicCardShelfRenderer") -> {
                        val shelf = o.obj("musicCarouselShelfRenderer")
                            ?: o.obj("musicShelfRenderer")
                            ?: o.obj("musicCardShelfRenderer")
                        val shelfTitle = shelf?.let { musicShelfTitle(it) } ?: ""
                        shelfOf(
                            shelfTitle,
                            shelf?.arr("contents"),
                            musicShelfSeeAll(o, selfBrowseId, selfParams),
                        )
                        tokenOf(shelf)
                    }
                    o.containsKey("itemSectionRenderer") -> {
                        val inner = o.obj("itemSectionRenderer")?.arr("contents")
                        if (inner != null) {
                            // Shelves inside walk as shelves; bare rows
                            // stand as one untitled shelf.
                            val hasShelf = inner.any { item ->
                                val io = item as? JsonObject
                                io != null && (
                                    io.containsKey("gridRenderer") ||
                                        io.containsKey("musicCarouselShelfRenderer") ||
                                        io.containsKey("musicShelfRenderer") ||
                                        io.containsKey("musicCardShelfRenderer")
                                    )
                            }
                            if (hasShelf) walk(inner) else shelfOf("", inner)
                        }
                    }
                    o.containsKey("continuationItemRenderer") -> {
                        if (token == null) token = o.obj("continuationItemRenderer")
                            ?.obj("continuationEndpoint")?.obj("continuationCommand")
                            ?.str("token")
                    }
                    // Anything else is skipped, never fatal.
                }
            }
        }
        walk(sections)
        return TubeMusicBrowsePage(title, shelves, token)
    }

    /**
     * A radio answer: the watch-next panel (`playlistPanelRenderer`,
     * wherever the tabbed results keep it — [findObject] walks to it, so
     * a tab reshuffle cannot strand the radio) and its songs. A row is a
     * `playlistPanelVideoRenderer`, sometimes wrapped
     * (`playlistPanelVideoWrapperRenderer` around its primary row); a row
     * without a video id is skipped, never fatal, and repeats inside the
     * page stand once. The next page's token rides the panel's
     * continuations (`nextRadioContinuationData`, the plain
     * `nextContinuationData` behind it). Null when the answer carries no
     * panel at all — the caller then says the radio could not start,
     * instead of pretending an empty radio is playing.
     */
    fun parseMusicRadio(root: JsonObject): TubeMusicRadioPage? {
        val panel = findObject(root, "playlistPanelRenderer") ?: return null
        val songs = panel.arr("contents").orEmpty()
            .mapNotNull { parseMusicRadioSong(it) }
            .distinctBy { it.videoId }
        var token: String? = null
        for (c in panel.arr("continuations").orEmpty()) {
            val co = c as? JsonObject ?: continue
            token = co.obj("nextRadioContinuationData")?.str("continuation")
                ?: co.obj("nextContinuationData")?.str("continuation")
            if (token != null) break
        }
        return TubeMusicRadioPage(songs, token)
    }

    /**
     * One radio row: title, the long byline's artist • album line (the
     * browse ids behind the names kept, like [parseMusicSong]), the
     * length and the poster. The id stands on the row itself, with the
     * watch endpoint behind its tap as the fallback.
     */
    private fun parseMusicRadioSong(el: JsonElement): TubeSong? {
        val o = el as? JsonObject ?: return null
        val r = o.obj("playlistPanelVideoRenderer")
            ?: o.obj("playlistPanelVideoWrapperRenderer")
                ?.obj("primaryRenderer")?.obj("playlistPanelVideoRenderer")
            ?: return null
        val videoId = r.str("videoId")?.takeIf { it.isNotBlank() }
            ?: r.obj("navigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
                ?.takeIf { it.isNotBlank() }
            ?: return null
        val bylineRuns = dropMusicTypePrefix(
            r.obj("longBylineText")?.arr("runs")
                ?.mapNotNull { it as? JsonObject } ?: emptyList(),
        )
        val (artist, rawAlbum, _) = splitMusicSecondLine(bylineRuns)
        // The byline can end in the year instead of an album; a year is
        // not an album name and is not shown as one.
        val album = rawAlbum?.takeUnless { it.matches(Regex("\\d{4}")) }
        val (artistBrowseId, albumBrowseId) = musicSecondLineIds(bylineRuns)
        return TubeSong(
            videoId = videoId,
            title = r.obj("title")?.text() ?: "",
            artist = artist,
            album = album,
            thumbnailUrl = r.obj("thumbnail")?.bestThumb(),
            durationText = r.obj("lengthText")?.text(),
            artistBrowseId = artistBrowseId,
            albumBrowseId = albumBrowseId,
            isVideo = r.obj("navigationEndpoint")?.obj("watchEndpoint").isMusicVideo(),
        )
    }

    /**
     * One playlist as a Music card or list row: its tap browses to VL… —
     * the playlist id behind the VL prefix is the id the playlist screen
     * opens. The subtitle (kind word dropped) stands as the channel line;
     * a card with no VL browse is not a playlist and returns null.
     */
    fun parseMusicPlaylistCard(el: JsonElement): TubePlaylist? {
        val o = el as? JsonObject ?: return null
        val listRow = o.obj("musicResponsiveListItemRenderer")
        val card = o.obj("musicTwoRowItemRenderer")
        val browseId = (listRow ?: card)?.obj("navigationEndpoint")
            ?.obj("browseEndpoint")?.str("browseId") ?: return null
        if (!browseId.startsWith("VL") || browseId.length <= 2) return null
        val columns = listRow?.arr("flexColumns")
            ?.mapNotNull { (it as? JsonObject)?.obj("musicResponsiveListItemFlexColumnRenderer") }
            ?: emptyList()
        val title = columns.getOrNull(0)?.obj("text")?.text()
            ?: card?.obj("title")?.text() ?: ""
        if (title.isBlank()) return null
        val subtitleRuns = columns.getOrNull(1)?.obj("text")?.arr("runs")
            ?: card?.obj("subtitle")?.arr("runs")
        var parts = subtitleRuns?.mapNotNull { (it as? JsonObject)?.str("text") }
            ?.map { it.trim() }?.filter { it.isNotEmpty() && it !in MUSIC_LINE_MARKS }
            ?: emptyList()
        if (parts.size > 1 && parts.first() in MUSIC_BROWSE_KINDS) parts = parts.drop(1)
        val thumbnailUrl = listRow?.obj("thumbnail")?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")?.bestThumb()
            ?: card?.obj("thumbnailRenderer")?.obj("musicThumbnailRenderer")
                ?.obj("thumbnail")?.bestThumb()
        return TubePlaylist(
            playlistId = browseId.removePrefix("VL"),
            title = title,
            channelName = parts.joinToString(" • "),
            thumbnailUrl = thumbnailUrl,
            videoCountText = null,
        )
    }

    /**
     * Search rows lead their second line with the kind of thing they are
     * ("Song • Artist • Album • 3:45" — the request locale is English, so
     * the word is too). That word is not the artist: drop it when at
     * least an artist and one more run follow it, so a home row whose
     * artist is honestly called "Song" keeps its name.
     */
    private fun dropMusicTypePrefix(runs: List<JsonObject>): List<JsonObject> {
        val content = runs.filterNot { it.str("text")?.trim() in MUSIC_LINE_MARKS }
        val first = content.firstOrNull()?.str("text")?.trim()
        if (first != "Song" && first != "Video") return runs
        val kindAt = runs.indexOfFirst { it.str("text")?.trim() == first }
        val rest = runs.drop(kindAt + 1)
        return if (rest.firstOrNull()?.str("text")?.trim() == "•") rest.drop(1) else rest
    }

    /**
     * A Music search answer: the tabbed results' section list, whose
     * shelves group songs, albums and artists — or a continuation answer
     * (a section-list continuation, or one shelf's own continuation).
     * Every row is classified by what its tap does: a watch endpoint is
     * a song, an MPREb_ browse is an album, a UC browse is an artist;
     * anything else (a playlist, a plain video card with no song row)
     * is skipped, never shown as something it is not. Null when the
     * answer carries no results section at all; an empty result when it
     * carries one with nothing we can show — the screen tells those
     * apart (Retry vs "No results").
     */
    fun parseMusicSearch(root: JsonObject): TubeMusicSearchResult? {
        // One shelf's continuation page is songs only.
        if (root.obj("continuationContents")?.obj("musicShelfContinuation") != null) {
            val (songs, token) = parseMusicShelfContinuation(root)
            return TubeMusicSearchResult(songs.distinctBy { it.videoId }, emptyList(), emptyList(), token)
        }
        val sections = root.obj("contents")?.obj("tabbedSearchResultsRenderer")
            ?.arr("tabs")?.firstNotNullOfOrNull { tab ->
                (tab as? JsonObject)?.obj("tabRenderer")?.obj("content")
                    ?.obj("sectionListRenderer")?.arr("contents")
            }
            ?: root.obj("continuationContents")?.obj("sectionListContinuation")?.arr("contents")
            ?: return null
        val songs = mutableListOf<TubeSong>()
        val albums = mutableListOf<TubeMusicAlbumCard>()
        val artists = mutableListOf<TubeChannel>()
        var token: String? = null

        fun classify(item: JsonElement) {
            parseMusicSong(item)?.let { songs += it; return }
            parseMusicAlbumCard(item)?.let { albums += it; return }
            when (val row = parseMusicBrowseRow(item)) {
                is TubeMusicAlbumCard -> albums += row
                is TubeChannel -> artists += row
                else -> Unit
            }
        }

        fun walk(items: JsonArray?) {
            items?.forEach { el ->
                val o = el as? JsonObject ?: return@forEach
                when {
                    o.containsKey("musicShelfRenderer") ||
                        o.containsKey("musicCarouselShelfRenderer") ||
                        o.containsKey("musicCardShelfRenderer") -> {
                        val shelf = o.obj("musicShelfRenderer")
                            ?: o.obj("musicCarouselShelfRenderer")
                            ?: o.obj("musicCardShelfRenderer")
                        shelf?.arr("contents")?.forEach { classify(it) }
                        if (token == null) token = shelf?.arr("continuations")
                            ?.firstNotNullOfOrNull { c ->
                                (c as? JsonObject)?.obj("continuationItemRenderer")
                                    ?.obj("continuationEndpoint")?.obj("continuationCommand")
                                    ?.str("token")
                            }
                    }
                    o.containsKey("itemSectionRenderer") ->
                        walk(o.obj("itemSectionRenderer")?.arr("contents"))
                    o.containsKey("continuationItemRenderer") -> {
                        if (token == null) token = o.obj("continuationItemRenderer")
                            ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
                    }
                    else -> classify(el)
                }
            }
        }
        walk(sections)
        return TubeMusicSearchResult(
            songs = songs.distinctBy { it.videoId },
            albums = albums.distinctBy { it.browseId },
            artists = artists.distinctBy { it.channelId },
            continuation = token,
        )
    }

    /**
     * One search row that browses instead of playing: a list row (or
     * two-row card) whose tap opens an album (MPREb_…) or an artist
     * (UC…). The subtitle's leading kind word ("Album • Artist • 2024",
     * "Artist • 1.2M subscribers") is dropped — the section heading
     * already says which it is. Anything else returns null.
     */
    private fun parseMusicBrowseRow(el: JsonElement): Any? {
        val o = el as? JsonObject ?: return null
        val listRow = o.obj("musicResponsiveListItemRenderer")
        val card = o.obj("musicTwoRowItemRenderer")
        val browseId = (listRow ?: card)?.obj("navigationEndpoint")
            ?.obj("browseEndpoint")?.str("browseId") ?: return null
        val isAlbum = browseId.startsWith("MPREb_")
        if (!isAlbum && !browseId.startsWith("UC")) return null
        val columns = listRow?.arr("flexColumns")
            ?.mapNotNull { (it as? JsonObject)?.obj("musicResponsiveListItemFlexColumnRenderer") }
            ?: emptyList()
        val title = columns.getOrNull(0)?.obj("text")?.text()
            ?: card?.obj("title")?.text() ?: ""
        val subtitleRuns = columns.getOrNull(1)?.obj("text")?.arr("runs")
            ?: card?.obj("subtitle")?.arr("runs")
        var parts = subtitleRuns?.mapNotNull { (it as? JsonObject)?.str("text") }
            ?.map { it.trim() }?.filter { it.isNotEmpty() && it !in MUSIC_LINE_MARKS }
            ?: emptyList()
        if (parts.size > 1 && parts.first() in MUSIC_BROWSE_KINDS) parts = parts.drop(1)
        val subtitle = parts.joinToString(" • ")
        val thumbnailUrl = listRow?.obj("thumbnail")?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")?.bestThumb()
            ?: card?.obj("thumbnailRenderer")?.obj("musicThumbnailRenderer")
                ?.obj("thumbnail")?.bestThumb()
        return if (isAlbum) {
            TubeMusicAlbumCard(browseId, title, subtitle, thumbnailUrl)
        } else {
            TubeChannel(browseId, title, thumbnailUrl, subtitle.ifBlank { null }, null)
        }
    }

    /** The kind words a browse row's subtitle can lead with (English request locale). */
    private val MUSIC_BROWSE_KINDS = setOf("Album", "Artist", "Single", "EP", "Playlist", "Chart")

    /**
     * Walks a contents array (home grid, search section, watch-next column):
     * unwraps rich items, item sections and shelves, collects the rows and
     * the one continuation token. Unknown renderers are skipped, never fatal.
     */
    /**
     * A reel-chain answer ([shortsSequence]): `entries`, each naming its
     * short under `command.reelWatchEndpoint` with a poster and nothing
     * else — no title, channel or count on any identity, so those stay
     * empty for the player call to fill in. Ad creatives ride the chain
     * interleaved with real shorts and are dropped here, where they can
     * still be told apart (`videoType` on the app identities,
     * `adClientParams.isAd` on every one); to the player call they are
     * ordinary uploads. The next page's token stands bare on the app
     * identities and wrapped in an endpoint on the web ones — both are
     * read. A repeated id inside one page stands once.
     */
    fun parseShortsSequence(root: JsonObject): TubeShortsPage {
        val seen = mutableSetOf<String>()
        val shorts = root.arr("entries").orEmpty().mapNotNull { entry ->
            val endpoint = (entry as? JsonObject)?.obj("command")
                ?.obj("reelWatchEndpoint") ?: return@mapNotNull null
            if (endpoint.str("videoType") == "REEL_VIDEO_TYPE_AD") return@mapNotNull null
            if (endpoint.obj("adClientParams")?.bool("isAd") == true) return@mapNotNull null
            val id = endpoint.str("videoId")?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            if (!seen.add(id)) return@mapNotNull null
            TubeVideo(
                videoId = id,
                title = "",
                channelName = "",
                channelId = null,
                thumbnailUrl = endpoint.obj("thumbnail")?.bestThumb(),
                durationText = null,
                viewCountText = null,
                publishedText = null,
                isLive = false,
                isShort = true,
            )
        }
        val wrapped = root.obj("continuationEndpoint")
        val token = root.str("continuation")
            ?: wrapped?.obj("continuationCommand")?.str("token")
            ?: wrapped?.obj("reelWatchSequenceEndpoint")?.str("sequenceParams")
        return TubeShortsPage(shorts, token?.takeIf { it.isNotBlank() })
    }

    fun parseContents(contents: JsonArray): Pair<List<TubeFeedItem>, String?> {
        val items = mutableListOf<TubeFeedItem>()
        var token: String? = null
        for (el in contents) {
            val o = el as? JsonObject ?: continue
            when {
                o.containsKey("richItemRenderer") -> {
                    val content = o.obj("richItemRenderer")?.obj("content")
                    if (content != null) items += parseRenderer(content)
                }
                o.containsKey("itemSectionRenderer") -> {
                    val inner = o.obj("itemSectionRenderer")?.arr("contents")
                    if (inner != null) {
                        val (sub, tok) = parseContents(inner)
                        items += sub
                        if (token == null) token = tok
                    }
                }
                o.containsKey("richSectionRenderer") -> {
                    // A shelf inside a section: a plain shelf (richShelfRenderer)
                    // or a Shorts shelf (reelShelfRenderer — its rows live
                    // under "items", then "contents").
                    val content = o.obj("richSectionRenderer")?.obj("content")
                    val shelf = content?.let { holder ->
                        holder.obj("richShelfRenderer")?.let { shelfRows(it) }
                            ?: holder.obj("shelfRenderer")?.let { shelfRows(it) }
                            ?: holder.obj("reelShelfRenderer")?.let { shelfRows(it) }
                            ?: holder.obj("gridShelfViewModel")?.arr("contents")
                    }
                    if (shelf != null) {
                        val (sub, tok) = parseContents(shelf)
                        items += sub
                        if (token == null) token = tok
                    }
                }
                o.containsKey("reelShelfRenderer") || o.containsKey("shelfRenderer") ||
                    o.containsKey("richShelfRenderer") ||
                    o.containsKey("gridShelfViewModel") -> {
                    // A shelf standing on its own in the grid.
                    val shelf = o.obj("reelShelfRenderer")?.let { shelfRows(it) }
                        ?: o.obj("shelfRenderer")?.let { shelfRows(it) }
                        ?: o.obj("richShelfRenderer")?.let { shelfRows(it) }
                        ?: o.obj("gridShelfViewModel")?.arr("contents")
                    if (shelf != null) {
                        val (sub, tok) = parseContents(shelf)
                        items += sub
                        if (token == null) token = tok
                    }
                }
                o.containsKey("continuationItemRenderer") -> {
                    if (token == null) token = o.obj("continuationItemRenderer")
                        ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
                }
                else -> items += parseRenderer(o)
            }
        }
        return items to token
    }

    /** One renderer object → its feed row, or nothing when it is not a row we show. */
    private fun parseRenderer(o: JsonObject): List<TubeFeedItem> = when {
        o.containsKey("videoRenderer") ->
            listOfNotNull(parseVideoRenderer(o)?.let { TubeFeedItem.Video(it) })
        o.containsKey("channelRenderer") ->
            listOfNotNull(parseChannelRenderer(o)?.let { TubeFeedItem.Channel(it) })
        o.containsKey("playlistRenderer") ->
            listOfNotNull(parsePlaylistRenderer(o)?.let { TubeFeedItem.Playlist(it) })
        o.containsKey("reelItemRenderer") ->
            listOfNotNull(parseReelItem(o)?.let { TubeFeedItem.Video(it) })
        o.containsKey("shortsLockupViewModel") ->
            listOfNotNull(parseShortsLockup(o)?.let { TubeFeedItem.Video(it) })
        o.containsKey("lockupViewModel") ->
            listOfNotNull(parseLockupViewModel(o))
        o.containsKey("playlistVideoRenderer") ->
            listOfNotNull(parsePlaylistVideoRenderer(o)?.let { TubeFeedItem.Video(it) })
        else -> emptyList()
    }

    fun parseVideoRenderer(el: JsonElement): TubeVideo? {
        val r = (el as? JsonObject)?.obj("videoRenderer") ?: return null
        val id = r.str("videoId") ?: return null
        val owner = r.obj("ownerText") ?: r.obj("longBylineText")
        val isLive = r.arr("badges")?.any {
            (it as? JsonObject)?.obj("metadataBadgeRenderer")?.str("label") == "LIVE"
        } == true
        return TubeVideo(
            videoId = id,
            title = r.obj("title")?.text() ?: "",
            channelName = owner?.text() ?: "",
            channelId = owner?.firstBrowseId(),
            thumbnailUrl = r.obj("thumbnail")?.bestThumb(),
            durationText = if (isLive) null else r.obj("lengthText")?.text(),
            viewCountText = r.obj("viewCountText")?.text(),
            publishedText = r.obj("publishedTimeText")?.text(),
            isLive = isLive,
            isShort = false,
            channelAvatarUrl = channelAvatarUrl(r),
        )
    }

    /**
     * The channel avatar a video row carries beside its title (Flow parity
     * gap 1, 2026-12-11): the classic supported-renderer thumbnail first,
     * then the newer decorated-avatar view model's image sources. Null when
     * the row carries neither — the row then draws the channel's initial,
     * never a borrowed picture.
     */
    private fun channelAvatarUrl(r: JsonObject): String? {
        r.obj("channelThumbnailSupportedRenderers")
            ?.obj("channelThumbnailWithLinkRenderer")?.obj("thumbnail")
            ?.bestThumb()?.let { return it }
        val sources = r.obj("avatar")?.obj("decoratedAvatarViewModel")
            ?.obj("avatar")?.obj("avatarViewModel")?.obj("image")?.arr("sources")
            ?: return null
        return sources.mapNotNull { it as? JsonObject }
            .maxByOrNull { it.int("width") ?: 0 }
            ?.str("url")
    }

    fun parseChannelRenderer(el: JsonElement): TubeChannel? {
        val r = (el as? JsonObject)?.obj("channelRenderer") ?: return null
        val id = r.str("channelId") ?: return null
        // The two count labels are not reliably in the field their
        // name implies: a live channelRenderer puts "@handle" under
        // subscriberCountText and "16.9M subscribers" under
        // videoCountText (Flow's finding). Only the handle can be
        // told apart by what it says, so when one label is the handle
        // the other is the subscriber count and there is no video
        // count; without a handle each field holds what its name says.
        val first = r.obj("subscriberCountText")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val second = r.obj("videoCountText")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val handle = listOfNotNull(first, second).firstOrNull { it.startsWith("@") }
            ?: r.obj("navigationEndpoint")?.obj("browseEndpoint")
                ?.str("canonicalBaseUrl")?.takeIf { it.startsWith("/@") }?.drop(1)
        val (subscribers, videos) = when (handle) {
            null -> first to second
            first -> second to null
            else -> first to null
        }
        return TubeChannel(
            channelId = id,
            name = r.obj("title")?.text() ?: "",
            thumbnailUrl = r.obj("thumbnail")?.bestThumb(),
            subscriberText = subscribers,
            videoCountText = videos,
            handle = handle,
            isVerified = r.arr("ownerBadges")?.any { badge ->
                (badge as? JsonObject)?.obj("metadataBadgeRenderer")
                    ?.str("style")?.contains("VERIFIED") == true
            } == true,
        )
    }

    fun parsePlaylistRenderer(el: JsonElement): TubePlaylist? {
        val r = (el as? JsonObject)?.obj("playlistRenderer") ?: return null
        val id = r.str("playlistId") ?: return null
        return TubePlaylist(
            playlistId = id,
            title = r.obj("title")?.text() ?: "",
            channelName = r.obj("longBylineText")?.text() ?: "",
            thumbnailUrl = r.obj("thumbnail")?.bestThumb(),
            videoCountText = r.obj("videoCountText")?.text(),
        )
    }

    fun parseReelItem(el: JsonElement): TubeVideo? {
        val r = (el as? JsonObject)?.obj("reelItemRenderer") ?: return null
        val id = r.str("videoId") ?: return null
        return TubeVideo(
            videoId = id,
            title = r.obj("headline")?.text() ?: "",
            channelName = "",
            channelId = null,
            thumbnailUrl = r.obj("thumbnail")?.bestThumb(),
            durationText = null,
            viewCountText = r.obj("viewCountText")?.text(),
            publishedText = null,
            isLive = false,
            isShort = true,
        )
    }

    /**
     * The newer Shorts row: `shortsLockupViewModel`. The id sits in the tap
     * command's `reelWatchEndpoint` (a /shorts/ web URL is the fallback);
     * the title and views sit in the overlay's plain-text `content` fields —
     * not in simpleText/runs, so [JsonObject.text] does not apply here.
     * Like [parseReelItem] it carries no channel — the player call fills
     * that in when the short opens.
     */
    fun parseShortsLockup(el: JsonElement): TubeVideo? {
        val lockup = (el as? JsonObject)?.obj("shortsLockupViewModel") ?: return null
        val command = lockup.obj("onTap")?.obj("innertubeCommand")
        val reelWatch = command?.obj("reelWatchEndpoint")
        val id = reelWatch?.str("videoId")
            ?: command?.obj("commandMetadata")?.obj("webCommandMetadata")?.str("url")
                ?.substringAfter("/shorts/", "")?.substringBefore("?")?.takeIf { it.isNotBlank() }
            ?: return null
        val overlay = lockup.obj("overlayMetadata")
        return TubeVideo(
            videoId = id,
            title = overlay?.obj("primaryText")?.str("content") ?: "",
            channelName = "",
            channelId = null,
            thumbnailUrl = lockup.obj("thumbnailViewModel")?.obj("thumbnailViewModel")
                ?.obj("image")?.bestThumb(),
            durationText = null,
            viewCountText = overlay?.obj("secondaryText")?.str("content"),
            publishedText = null,
            isLive = false,
            isShort = true,
        )
    }

    /**
     * The newer feed row: `lockupViewModel`, which YouTube now serves in
     * place of `videoRenderer` / `compactVideoRenderer` on parts of Home,
     * channel grids and the watch page's related column (measured
     * 2026-12-11 against a captured watch-next answer's shape). Without
     * this, such a row was skipped whole — no title, and no channel
     * avatar beside it. The id and kind stand at the top (`contentId` /
     * `contentType`); the title, the channel avatar and the metadata
     * rows sit under `metadata.lockupMetadataViewModel`; the poster and
     * its duration/LIVE badge under `contentImage.thumbnailViewModel`.
     * Only the kinds this app has a screen for stand (video, Shorts,
     * playlist, channel); every other kind is skipped, never fatal.
     */
    fun parseLockupViewModel(el: JsonElement): TubeFeedItem? {
        val lockup = (el as? JsonObject)?.obj("lockupViewModel") ?: return null
        val id = lockup.str("contentId")?.takeIf { it.isNotBlank() } ?: return null
        val meta = lockup.obj("metadata")?.obj("lockupMetadataViewModel")
        val title = meta?.obj("title")?.str("content") ?: ""
        // The channel avatar beside the title, and the channel id behind
        // its tap — the byline text itself carries no navigation.
        val avatar = meta?.obj("image")?.obj("decoratedAvatarViewModel")
        val avatarUrl = avatar?.obj("avatar")?.obj("avatarViewModel")
            ?.obj("image")?.bestSourceUrl()
        val channelId = avatar?.obj("rendererContext")?.obj("commandContext")
            ?.obj("onTap")?.obj("innertubeCommand")?.obj("browseEndpoint")
            ?.str("browseId")?.takeIf { it.isNotBlank() }
        // A playlist or Mix poster can stand one level deeper, under
        // the collection thumbnail's primary picture.
        val poster = lockup.obj("contentImage")?.obj("thumbnailViewModel")
            ?: lockup.obj("contentImage")?.obj("collectionThumbnailViewModel")
                ?.obj("primaryThumbnail")?.obj("thumbnailViewModel")
        val thumbnailUrl = poster?.obj("image")?.bestSourceUrl()
        // Metadata rows: [channel], [views (play-arrow icon), age], and a
        // badges row. A channel grid's row drops the channel and starts
        // at the views, so the channel is only the first row's first part
        // when that row is not the views row.
        val rows = meta?.obj("metadata")?.obj("contentMetadataViewModel")
            ?.arr("metadataRows").orEmpty()
            .mapNotNull { row ->
                (row as? JsonObject)?.arr("metadataParts")
                    ?.mapNotNull { it as? JsonObject }
                    ?.takeIf { it.isNotEmpty() }
            }
        fun partText(part: JsonObject): String? =
            part.obj("text")?.str("content")?.takeIf { it.isNotBlank() }
        fun isViews(part: JsonObject): Boolean =
            part.obj("leadingIcon")?.str("name") == "PLAY_ARROW_OUTLINED" ||
                partText(part)?.let {
                    it.contains("view", ignoreCase = true) ||
                        it.contains("watching", ignoreCase = true)
                } == true
        val viewsRow = rows.firstOrNull { row -> row.any { isViews(it) } }
        val viewsPart = viewsRow?.firstOrNull { isViews(it) }
        val channelName = rows.firstOrNull()
            ?.takeIf { it !== viewsRow }
            ?.firstOrNull()?.let { partText(it) } ?: ""
        // The thumbnail badge: a length, or LIVE by its style (its text
        // can be a localised word, so the style decides, not the text).
        val badges = poster?.arr("overlays").orEmpty()
            .mapNotNull { it as? JsonObject }
            .flatMap { overlay ->
                // The badge row stands in either overlay shape.
                (overlay.obj("thumbnailBottomOverlayViewModel")?.arr("badges")
                    ?: overlay.obj("thumbnailOverlayBadgeViewModel")
                        ?.arr("thumbnailBadges"))
                    .orEmpty().mapNotNull { it as? JsonObject }
            }
            .mapNotNull { it.obj("thumbnailBadgeViewModel") }
        val isLive = badges.any {
            it.str("badgeStyle") == "THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE"
        } || viewsPart?.let { partText(it) }
            ?.contains("watching", ignoreCase = true) == true
        val durationText = if (isLive) null else badges.firstNotNullOfOrNull {
            it.str("text")?.takeIf { text -> text.contains(":") }
        }
        // The part beside the views is the age — except on a live row,
        // where it repeats the live state and is not a published time.
        val publishedText = if (isLive) null else viewsRow
            ?.dropWhile { it !== viewsPart }?.getOrNull(1)
            ?.let { partText(it) }
        val allParts = rows.flatten().mapNotNull { partText(it) }
        // A playlist or Mix's printed labels: the first metadata part
        // is the byline (the channel, or the artists a Mix draws on),
        // the rest are its details. The "View full playlist" part
        // links to the playlist page the whole card opens, so it is
        // left out whatever the language — told by its link, whose
        // browse id carries the playlist-page prefix.
        fun linksToPlaylistPage(part: JsonObject): Boolean =
            part.obj("text")?.arr("commandRuns")?.firstOrNull()
                ?.let { it as? JsonObject }?.obj("onTap")
                ?.obj("innertubeCommand")?.obj("browseEndpoint")
                ?.str("browseId")?.startsWith("VL") == true
        val labelParts = rows.flatten()
            .filterNot { linksToPlaylistPage(it) }
            .mapNotNull { partText(it) }
        val delimiter = meta?.obj("metadata")
            ?.obj("contentMetadataViewModel")?.str("delimiter") ?: " \u2022 "
        return when (lockup.str("contentType")) {
            "LOCKUP_CONTENT_TYPE_VIDEO", "LOCKUP_CONTENT_TYPE_SHORTS" ->
                TubeFeedItem.Video(
                    TubeVideo(
                        videoId = id,
                        title = title,
                        channelName = channelName,
                        channelId = channelId,
                        thumbnailUrl = thumbnailUrl,
                        durationText = durationText,
                        viewCountText = viewsPart?.let { partText(it) },
                        publishedText = publishedText,
                        isLive = isLive,
                        isShort = lockup.str("contentType") == "LOCKUP_CONTENT_TYPE_SHORTS",
                        channelAvatarUrl = avatarUrl,
                    ),
                )
            "LOCKUP_CONTENT_TYPE_PLAYLIST", "LOCKUP_CONTENT_TYPE_SHOW",
            "LOCKUP_CONTENT_TYPE_STATION", "LOCKUP_CONTENT_TYPE_PODCAST",
            "LOCKUP_CONTENT_TYPE_ALBUM", "LOCKUP_CONTENT_TYPE_COURSE" ->
                TubeFeedItem.Playlist(
                    TubePlaylist(
                        playlistId = id,
                        title = title,
                        channelName = labelParts.firstOrNull()
                            ?: channelName,
                        thumbnailUrl = thumbnailUrl,
                        videoCountText = allParts.firstOrNull {
                            it.contains("video", ignoreCase = true)
                        },
                        badgeText = badges.firstNotNullOfOrNull {
                            it.str("text")?.takeIf { text ->
                                text.isNotBlank()
                            }
                        },
                        detailsText = labelParts.drop(1)
                            .joinToString(delimiter)
                            .takeIf { it.isNotEmpty() },
                    ),
                )
            "LOCKUP_CONTENT_TYPE_CHANNEL" -> TubeFeedItem.Channel(
                TubeChannel(
                    channelId = id,
                    name = title,
                    thumbnailUrl = avatarUrl ?: thumbnailUrl,
                    subscriberText = allParts.firstOrNull {
                        it.contains("subscriber", ignoreCase = true)
                    },
                    videoCountText = allParts.firstOrNull {
                        it.contains("video", ignoreCase = true)
                    },
                ),
            )
            else -> null
        }
    }

    /** An image view model's `sources`, largest width wins — [bestThumb]'s twin for the newer shape. */
    private fun JsonObject?.bestSourceUrl(): String? {
        val sources = this?.arr("sources") ?: return null
        return sources.mapNotNull { it as? JsonObject }
            .maxByOrNull { it.int("width") ?: 0 }
            ?.str("url")?.takeIf { it.isNotBlank() }
    }

    /**
     * One row of a playlist: `playlistVideoRenderer` — same video shape as
     * a feed row, but the channel sits in `shortBylineText` and the views /
     * published time in `videoInfo`'s runs ("1.2M views • 2 years ago").
     * A row without an id is skipped, like every other renderer.
     */
    fun parsePlaylistVideoRenderer(el: JsonElement): TubeVideo? {
        val r = (el as? JsonObject)?.obj("playlistVideoRenderer") ?: return null
        val id = r.str("videoId") ?: return null
        val infoRuns = r.obj("videoInfo")?.arr("runs")
            ?.mapNotNull { (it as? JsonObject)?.str("text") } ?: emptyList()
        return TubeVideo(
            videoId = id,
            title = r.obj("title")?.text() ?: "",
            channelName = r.obj("shortBylineText")?.text()
                ?: r.obj("longBylineText")?.text() ?: "",
            channelId = (r.obj("shortBylineText") ?: r.obj("longBylineText"))?.firstBrowseId(),
            thumbnailUrl = r.obj("thumbnail")?.bestThumb(),
            durationText = r.obj("lengthText")?.text(),
            viewCountText = infoRuns.firstOrNull { it.contains("view", ignoreCase = true) },
            publishedText = infoRuns.filterNot { it.contains("view", ignoreCase = true) }
                .filterNot { it.trim() == "•" }.lastOrNull(),
            isLive = false,
            isShort = false,
        )
    }

    fun parseStream(el: JsonElement, muxed: Boolean = false): TubeStream? {
        val o = el as? JsonObject ?: return null
        val itag = o.int("itag") ?: return null
        val mime = o.str("mimeType") ?: return null
        val tags = decodeAudioTags(o.str("xtags"))
        val track = o.obj("audioTrack")
        return TubeStream(
            itag = itag,
            mimeType = mime,
            qualityLabel = o.str("qualityLabel"),
            bitrate = o.int("bitrate") ?: 0,
            width = o.int("width") ?: 0,
            height = o.int("height") ?: 0,
            url = o.str("url"),
            cipher = o.str("signatureCipher") ?: o.str("cipher"),
            isAudioOnly = mime.startsWith("audio/"),
            isMuxed = muxed,
            isHdr = o.obj("colorInfo")?.str("transferCharacteristics") in setOf(
                "COLOR_TRANSFER_CHARACTERISTICS_SMPTEST2084",
                "COLOR_TRANSFER_CHARACTERISTICS_ARIB_STD_B67",
            ),
            loudnessDb = o.dbl("loudnessDb"),
            trackAbsoluteLoudnessLkfs = o.dbl("trackAbsoluteLoudnessLkfs"),
            audioTrackId = track?.str("id")?.takeIf { it.isNotBlank() },
            audioTrackName = track?.str("displayName")
                ?.takeIf { it.isNotBlank() },
            audioIsDefault = track?.bool("audioIsDefault"),
            isAutoDubbed = track?.bool("isAutoDubbed"),
            audioContent = tags["acont"]?.takeIf { it.isNotBlank() },
            audioLanguageTag = tags["lang"]?.takeIf { it.isNotBlank() }
                ?: track?.str("id")
                    ?.substringBeforeLast('.', missingDelimiterValue = "")
                    ?.takeIf { it.isNotBlank() },
            isDrc = o.bool("isDrc") == true || tags["drc"] == "1",
            audioTagKeys = tags.keys,
            audioSampleRate = o.int("audioSampleRate"),
            contentLength = o.long("contentLength"),
            lastModified = o.long("lastModified"),
            xtags = o.str("xtags")?.takeIf { it.isNotBlank() },
            approxDurationMs = o.str("approxDurationMs")
                ?.toLongOrNull(),
        )
    }

    /**
     * The `xtags` blob on an adaptive audio format: a base64url
     * protobuf of repeated key/value string pairs (`acont`,
     * `drc`, `lang` in practice) — the only signal separating a
     * DRC copy from its plain twin. Read directly, in our own
     * code; anything malformed reads as no tags.
     */
    private fun decodeAudioTags(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val bytes = runCatching {
            android.util.Base64.decode(
                raw, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP,
            )
        }.getOrNull() ?: return emptyMap()
        fun varint(at: Int): Pair<Int, Int>? {
            var result = 0
            var shift = 0
            var i = at
            while (i < bytes.size && shift <= 28) {
                val b = bytes[i].toInt() and 0xFF
                result = result or ((b and 0x7F) shl shift)
                i++
                if (b and 0x80 == 0) return result to i
                shift += 7
            }
            return null
        }
        val tags = mutableMapOf<String, String>()
        var offset = 0
        while (offset < bytes.size) {
            if (bytes[offset].toInt() and 0xFF != 0x0A) break
            val (length, start) = varint(offset + 1) ?: break
            val end = start + length
            if (end > bytes.size) break
            var i = start
            var key: String? = null
            var value: String? = null
            var ok = true
            while (i < end) {
                val field = bytes[i].toInt() and 0xFF
                if (field != 0x0A && field != 0x12) { ok = false; break }
                val parsed = varint(i + 1)
                if (parsed == null) { ok = false; break }
                val (len, at) = parsed
                if (at + len > end) { ok = false; break }
                val text = String(bytes, at, len, Charsets.UTF_8)
                if (field == 0x0A) key = text else value = text
                i = at + len
            }
            if (ok && key != null && value != null) tags[key] = value
            offset = end
        }
        return tags
    }

    // ------------------------------------------------------------ json helpers

    private fun JsonObject.obj(key: String): JsonObject? = get(key) as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = get(key) as? JsonArray
    private fun JsonObject.str(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.int(key: String): Int? =
        (get(key) as? JsonPrimitive)?.content?.toIntOrNull()

    private fun JsonObject.long(key: String): Long? =
        (get(key) as? JsonPrimitive)?.content?.toLongOrNull()

    private fun JsonObject.bool(key: String): Boolean? =
        (get(key) as? JsonPrimitive)?.content?.toBooleanStrictOrNull()

    private fun JsonObject.dbl(key: String): Double? =
        (get(key) as? JsonPrimitive)?.content?.toDoubleOrNull()

    /** {"simpleText": "..."} or {"runs": [{"text": "..."}]} → the plain text. */
    private fun JsonObject?.text(): String? {
        if (this == null) return null
        str("simpleText")?.let { return it }
        val runs = arr("runs") ?: return null
        return runs.mapNotNull { (it as? JsonObject)?.str("text") }
            .joinToString("").takeIf { it.isNotEmpty() }
    }

    /** Thumbnails arrive smallest-first; take the largest URL. */
    private fun JsonObject?.bestThumb(): String? {
        val thumbs = this?.arr("thumbnails") ?: return null
        return thumbs.mapNotNull { it as? JsonObject }
            .maxByOrNull { it.int("width") ?: 0 }
            ?.str("url")
    }

    /** The channel id behind a byline: runs[0].navigationEndpoint.browseEndpoint.browseId. */
    private fun JsonObject?.firstBrowseId(): String? {
        val runs = this?.arr("runs") ?: return null
        val first = runs.firstOrNull() as? JsonObject ?: return null
        return first.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
    }
}

