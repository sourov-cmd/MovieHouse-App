package dev.sourovstore.moviehouse.data

import android.content.Context
import android.util.Base64
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * BotGuard PO-token minting for the web-family player step,
 * written for this app from the protocol YouTube's own web
 * client speaks (the route Flow's session follows, none of
 * its code): a hidden WebView loads our asset page, the
 * Create endpoint hands back a BotGuard challenge, the page
 * runs its interpreter and snapshots, GenerateIT trades the
 * snapshot for an integrity token, and the page builds a
 * minter from it once. The minter then stamps tokens bound
 * to an identifier: the videoId for the player request, the
 * 11-character visitor ID for the stream URLs.
 *
 * One shared session, serialised: attestation is main-thread
 * WebView work and a second one would only compete with the
 * player. A streaming token shorter than 110 characters is
 * a cold, low-trust attestation the stream server honours
 * only briefly, so it is re-attested (three attempts) rather
 * than pinned. Null means minting is unavailable here - no
 * WebView, a broken renderer, a refused challenge - and the
 * caller walks on unattested, exactly as before this step
 * existed.
 */
object TubePoToken {

    /** The pair one attested web answer needs. */
    data class Minted(
        val playerToken: String,
        val streamingToken: String,
    )

    private const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Safari/537.36"
    private const val MIN_TRUSTED_LENGTH = 110
    private const val ATTEST_ATTEMPTS = 3
    private const val MINT_TIMEOUT_MS = 30_000L

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val mutex = Mutex()

    private var webView: WebView? = null
    private var boundVisitor: String? = null
    private var streamingToken: String? = null
    private var streamingLowTrust = true
    private var expiryMs = 0L
    private var sessionValid = false

    // One in-flight stage at a time (the mutex sees to that):
    // page load, BotGuard snapshot, minter creation. Mints are
    // keyed by identifier so a late answer cannot resume the
    // wrong wait.
    private val stage =
        AtomicReference<Continuation<String>?>(null)
    private val mintWaits =
        ConcurrentHashMap<String, Continuation<String>>()

    private fun resumeStage(value: String) {
        stage.getAndSet(null)?.resume(value)
    }

    private fun failStage(error: Throwable) {
        stage.getAndSet(null)?.resumeWithException(error)
        val waits = mintWaits.values.toList()
        mintWaits.clear()
        waits.forEach { it.resumeWithException(error) }
    }

    private val bridge = object {
        @JavascriptInterface
        fun onBotGuard(response: String) = resumeStage(response)

        @JavascriptInterface
        fun onMinter() = resumeStage("")

        @JavascriptInterface
        fun onError(message: String) =
            failStage(IllegalStateException(message))

        @JavascriptInterface
        fun onMinted(identifier: String, bytesCsv: String) {
            mintWaits.remove(identifier)?.resume(bytesCsv)
        }

        @JavascriptInterface
        fun onMintError(identifier: String, message: String) {
            mintWaits.remove(identifier)?.resumeWithException(
                IllegalStateException(message),
            )
        }
    }

    /**
     * The token pair for [videoId] under [visitorData], or
     * null when minting cannot be done on this device now.
     * [forceFresh] re-runs attestation and replaces the
     * held token: after the server cuts media for
     * attestation, handing back the token it just refused
     * only draws the same refusal (Flow's refresh).
     */
    suspend fun mint(
        context: Context,
        videoId: String,
        visitorData: String,
        apiKey: String,
        forceFresh: Boolean = false,
    ): Minted? = mutex.withLock {
        val minted = withTimeoutOrNull(MINT_TIMEOUT_MS) {
            runCatching {
                mintLocked(
                    context.applicationContext,
                    videoId, visitorData, apiKey, forceFresh,
                )
            }.getOrNull()
        }
        if (minted == null) sessionValid = false
        minted
    }

    private suspend fun mintLocked(
        context: Context,
        videoId: String,
        visitorData: String,
        apiKey: String,
        forceFresh: Boolean = false,
    ): Minted {
        val binding = visitorBinding(visitorData)
        val reusable = !forceFresh && sessionValid &&
            boundVisitor == visitorData &&
            streamingToken != null &&
            !streamingLowTrust &&
            System.currentTimeMillis() < expiryMs
        if (!reusable) {
            if (boundVisitor != null &&
                boundVisitor != visitorData
            ) {
                // A new visitor is a new identity to grade:
                // the browsing state the old one built up in
                // the WebView goes with it.
                withContext(Dispatchers.Main) {
                    runCatching {
                        android.webkit.CookieManager
                            .getInstance()
                            .removeAllCookies(null)
                        android.webkit.WebStorage.getInstance()
                            .deleteAllData()
                    }
                }
            }
            var attempt = 0
            while (true) {
                attempt++
                attest(context, apiKey)
                val token = mintOne(binding)
                streamingToken = token
                streamingLowTrust =
                    token.trimEnd('=').length <
                        MIN_TRUSTED_LENGTH
                if (!streamingLowTrust ||
                    attempt >= ATTEST_ATTEMPTS
                ) {
                    break
                }
            }
            boundVisitor = visitorData
            sessionValid = true
        }
        return Minted(
            playerToken = mintOne(videoId),
            streamingToken = streamingToken
                ?: error("no streaming token"),
        )
    }

    /** One full attestation: challenge, snapshot, minter. */
    private suspend fun attest(context: Context, apiKey: String) {
        val view = ensureWebView(context)
        val html = withContext(Dispatchers.IO) {
            context.assets.open("tube_potoken.html")
                .bufferedReader().use { it.readText() }
        }
        awaitStage { cont ->
            stage.set(cont)
            view.loadDataWithBaseURL(
                "https://www.youtube.com", html,
                "text/html", "utf-8", null,
            )
        }
        val challengeBody = jnn(
            "Create", "[\"$REQUEST_KEY\"]", apiKey,
        ) ?: error("BotGuard Create refused")
        val challenge = challengeJson(challengeBody)
        val snapshot = awaitStage { cont ->
            stage.set(cont)
            view.evaluateJavascript("mhStart($challenge)", null)
        }
        val integrityBody = jnn(
            "GenerateIT",
            "[\"$REQUEST_KEY\"," +
                JsonPrimitive(snapshot).toString() + "]",
            apiKey,
        ) ?: error("BotGuard GenerateIT refused")
        val (tokenBytes, ttlSeconds) =
            integrityToken(integrityBody)
        expiryMs = System.currentTimeMillis() +
            maxOf(ttlSeconds - 600, 60) * 1000
        val literal = tokenBytes.joinToString(",") {
            (it.toInt() and 0xFF).toString()
        }
        awaitStage { cont ->
            stage.set(cont)
            view.evaluateJavascript(
                "mhMinter(new Uint8Array([$literal]))", null,
            )
        }
    }

    /** Runs [start] on the main thread, waits for the page. */
    private suspend fun awaitStage(
        start: (Continuation<String>) -> Unit,
    ): String = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            stage.compareAndSet(cont, null)
        }
        // The page callbacks arrive on a binder thread; the
        // WebView itself is only touched on the main thread.
        android.os.Handler(android.os.Looper.getMainLooper())
            .post { start(cont) }
    }

    /** One token bound to [identifier], base64url as served. */
    private suspend fun mintOne(identifier: String): String {
        val view = webView ?: error("no BotGuard WebView")
        val csv = suspendCancellableCoroutine<String> { cont ->
            mintWaits[identifier] = cont
            cont.invokeOnCancellation {
                mintWaits.remove(identifier)
            }
            val literal = JsonPrimitive(identifier).toString()
            android.os.Handler(
                android.os.Looper.getMainLooper(),
            ).post {
                view.evaluateJavascript(
                    "mhMint($literal)", null,
                )
            }
        }
        val bytes = csv.split(",")
            .map { it.trim().toInt().toByte() }
            .toByteArray()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
            .replace('+', '-')
            .replace('/', '_')
    }

    private suspend fun ensureWebView(
        context: Context,
    ): WebView {
        webView?.let { return it }
        val view = withContext(Dispatchers.Main) {
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.userAgentString = DESKTOP_UA
                settings.blockNetworkLoads = true
                addJavascriptInterface(bridge, "mhBridge")
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(
                        message: ConsoleMessage,
                    ): Boolean {
                        if (message.message()
                                .contains("Uncaught")
                        ) {
                            sessionValid = false
                            failStage(
                                IllegalStateException(
                                    message.message(),
                                ),
                            )
                        }
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(
                        view: WebView,
                        url: String,
                    ) {
                        resumeStage("")
                    }

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: RenderProcessGoneDetail,
                    ): Boolean {
                        // A dead renderer takes the session
                        // with it; the next mint rebuilds.
                        if (webView === view) webView = null
                        sessionValid = false
                        failStage(
                            IllegalStateException(
                                "BotGuard renderer gone",
                            ),
                        )
                        return true
                    }
                }
            }
        }
        webView = view
        return view
    }

    /** One BotGuard service call; null on any refusal. */
    private suspend fun jnn(
        endpoint: String,
        body: String,
        apiKey: String,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(
                    "https://www.youtube.com/api/jnn/v1/" +
                        endpoint,
                )
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "application/json")
                .header(
                    "Content-Type",
                    "application/json+protobuf",
                )
                .header("x-goog-api-key", apiKey)
                .header("x-user-agent", "grpc-web-javascript/0.1")
                .post(
                    body.toRequestBody(
                        "application/json".toMediaType(),
                    ),
                )
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    null
                } else {
                    response.body?.string()
                }
            }
        }.getOrNull()
    }

    /**
     * The Create answer as the object the page runs: either
     * the challenge array itself, or a scrambled string that
     * base64-decodes and shifts back by 97 a byte. Field
     * positions are YouTube's own.
     */
    private fun challengeJson(raw: String): String {
        val outer = Json.parseToJsonElement(raw).jsonArray
        val challenge: JsonArray =
            if (outer.size > 1 &&
                outer[1] is JsonPrimitive &&
                (outer[1] as JsonPrimitive).isString
            ) {
                val scrambled = decodeBase64(
                    outer[1].jsonPrimitive.content,
                )
                val plain = scrambled
                    .map { (it + 97).toByte() }
                    .toByteArray()
                Json.parseToJsonElement(
                    plain.decodeToString(),
                ).jsonArray
            } else {
                outer[0].jsonArray
            }
        fun textAt(index: Int): JsonPrimitive =
            challenge[index].jsonPrimitive
        fun wrappedAt(index: Int): JsonPrimitive? {
            val node = challenge.getOrNull(index)
            if (node == null || node is JsonNull) return null
            return (node as? JsonArray)
                ?.firstOrNull {
                    it is JsonPrimitive && it.isString
                } as? JsonPrimitive
        }
        return JsonObject(
            mapOf(
                "messageId" to textAt(0),
                "interpreterJavascript" to JsonObject(
                    mapOf(
                        "privateDoNotAccessOrElse" +
                            "SafeScriptWrappedValue" to
                            (wrappedAt(1) ?: JsonNull),
                        "privateDoNotAccessOrElse" +
                            "TrustedResourceUrlWrappedValue" to
                            (wrappedAt(2) ?: JsonNull),
                    ),
                ),
                "interpreterHash" to textAt(3),
                "program" to textAt(4),
                "globalName" to textAt(5),
                "clientExperimentsStateBlob" to textAt(7),
            ),
        ).toString()
    }

    /** GenerateIT's answer: token bytes and its lifetime. */
    private fun integrityToken(raw: String): Pair<ByteArray, Long> {
        val parts = Json.parseToJsonElement(raw).jsonArray
        require(parts.size >= 2) { "no integrity token" }
        val token = parts[0].jsonPrimitive.content
        val ttl = parts[1].jsonPrimitive.content.toLong()
        require(token.isNotBlank() && ttl > 0) {
            "degraded integrity answer"
        }
        return decodeBase64(token) to ttl
    }

    /** YouTube's base64 flavour: -_ for +/, . for padding. */
    private fun decodeBase64(value: String): ByteArray {
        var cleaned = value
            .replace('-', '+')
            .replace('_', '/')
            .replace('.', '=')
            .trimEnd('=')
        while (cleaned.length % 4 != 0) cleaned += "="
        return Base64.decode(cleaned, Base64.DEFAULT)
    }

    /**
     * What a streaming token binds to: the 11-character
     * visitor ID in visitorData's first protobuf field, not
     * the whole blob - a token bound to the blob is refused
     * once enforcement starts. The blob stands when the ID
     * cannot be read.
     */
    private fun visitorBinding(visitorData: String): String {
        val id = runCatching {
            val decoded = URLDecoder.decode(
                visitorData, "UTF-8",
            )
            val bytes = decodeBase64(decoded)
            if (bytes.size < 13) return@runCatching null
            String(bytes, 2, 11, Charsets.UTF_8)
                .takeIf {
                    it.all { c ->
                        c.isLetterOrDigit() || c == '-' ||
                            c == '_'
                    }
                }
        }.getOrNull()
        return id ?: visitorData
    }
}
