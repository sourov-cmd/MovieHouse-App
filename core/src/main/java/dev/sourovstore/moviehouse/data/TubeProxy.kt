package dev.sourovstore.moviehouse.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.security.KeyStore
import java.util.Collections
import java.util.WeakHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import okhttp3.Authenticator
import okhttp3.Credentials
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient

/**
 * MH TUBE — NETWORK: PROXY + STREAM CLIENT (Flow's Network system)
 * =============================================================================
 * Flow's Network page routes its remote traffic through an HTTP or
 * SOCKS5 proxy the viewer configures, and lets the viewer pick which
 * YouTube client the video ladder asks first. This file is that
 * system's core in our own code: the saved proxy shape, the live
 * selector every MH Tube HTTP client asks per connection, the two
 * sign-in paths (HTTP Basic header, SOCKS5 JVM authenticator), local
 * hosts always direct, and the stream-client choice with the ladder
 * order it produces. Defaults are Flow's: proxy off, HTTP, port
 * 8080, no sign-in, VPN skip off, stream client Automatic — so with
 * the page untouched nothing about the network changes.
 *
 * Only MH Tube's own clients are wired through here. MovieHouse's
 * main traffic (movies, account, Live) never takes an MH Tube
 * setting, and local devices stay direct, as Flow's notice promises.
 */

/** Which kind of proxy the viewer configured (Flow's two picks). */
enum class TubeProxyType { HTTP, SOCKS5 }

/**
 * The saved proxy, exactly Flow's fields and defaults. Host and
 * username stand trimmed; the password stands as typed.
 */
data class TubeProxyConfig(
    val enabled: Boolean = false,
    val type: TubeProxyType = TubeProxyType.HTTP,
    val host: String = "",
    val port: Int = 8080,
    val username: String = "",
    val password: String = "",
    val bypassOnVpn: Boolean = false,
) {
    /** A proxy that can actually be used: on, named, port in range. */
    val usable: Boolean
        get() = enabled && host.isNotBlank() && port in 1..65535

    /** Saved and usable, but paused because a VPN is on (Flow's row). */
    fun pausedByVpn(vpnActive: Boolean): Boolean =
        usable && bypassOnVpn && vpnActive

    /** Whether remote traffic really goes through the proxy now. */
    fun effective(vpnActive: Boolean): Boolean =
        usable && !pausedByVpn(vpnActive)
}

/**
 * The client the video ladder asks first (Flow's eight picks, stored
 * by [key]). Automatic keeps our own order; any other pick is asked
 * before it and the usual order follows when it fails.
 */
enum class TubeStreamClient(val key: String) {
    AUTOMATIC("automatic"),
    VISIONOS("visionos"),
    VISIONOS_EXPERIMENTAL("visionos_experimental"),
    MOBILE_WEB("mweb"),
    WEB("web"),
    TV("tv"),
    TV_SIMPLY("tv_simply"),
    ANDROID_VR("android_vr"),
    ;

    /**
     * The identity names to ask, in order. Our ladder stands
     * VISIONOS first like Flow (direct URLs, no PO Token),
     * then the solved TV step (inserted by the caller),
     * the ANDROID_VR builds, IOS, and MOBILE last; a
     * pick moves its identity to the front without repeating it.
     * The web clients answer with signed, ciphered formats our
     * direct-URL player usually cannot open, so they are only asked
     * where [includeWeb] stands (the watch page); Shorts, music and
     * downloads skip them, as Flow's dialog says. A pick whose
     * answer holds nothing playable falls through to the next.
     */
    fun ladderNames(includeWeb: Boolean): List<String> {
        val preferred = when (this) {
            AUTOMATIC -> null
            VISIONOS -> "VISIONOS"
            VISIONOS_EXPERIMENTAL -> "VISIONOS_1_06"
            MOBILE_WEB -> "MWEB".takeIf { includeWeb }
            WEB -> "WEB".takeIf { includeWeb }
            TV -> "TVHTML5"
            TV_SIMPLY -> "TVHTML5_SIMPLY"
            ANDROID_VR -> "ANDROID_VR"
        }
        val vrBuilds = listOf(
            "ANDROID_VR", "ANDROID_VR_1_61_48",
            "ANDROID_VR_NO_AUTH", "ANDROID_VR_1_43_32",
        )
        val base = listOf("VISIONOS") + vrBuilds +
            listOf("IOS", "MOBILE")
        return when {
            preferred == null -> base
            preferred == "ANDROID_VR" ->
                vrBuilds + base.filter { it !in vrBuilds }
            else ->
                listOf(preferred) + base.filter { it != preferred }
        }
    }

    companion object {
        fun fromKey(key: String?): TubeStreamClient =
            entries.find { it.key == key } ?: AUTOMATIC
    }
}

object TubeProxy {

    @Volatile
    var config: TubeProxyConfig = TubeProxyConfig()
        private set

    /** Whether the phone's own default network is a VPN right now. */
    @Volatile
    var vpnActive: Boolean = false
        private set

    /** True while the saved proxy stands paused by a VPN. */
    val pausedByVpn: Boolean get() = config.pausedByVpn(vpnActive)

    private val liveClients: MutableSet<OkHttpClient> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<OkHttpClient, Boolean>()),
        )

    /**
     * A new saved proxy takes over at once: the selector reads
     * [config] per connection, the SOCKS5 sign-in is reinstalled,
     * and live pools are emptied so no old direct connection is
     * quietly reused under the new setting (Flow's rule).
     */
    fun update(next: TubeProxyConfig) {
        config = next
        installSocksSignIn()
        evictPools()
    }

    /** The VPN came or went; pools empty only if routing changed. */
    fun setVpnActive(active: Boolean) {
        if (vpnActive == active) return
        val before = config.effective(vpnActive)
        vpnActive = active
        if (config.effective(vpnActive) != before) evictPools()
    }

    private fun evictPools() {
        synchronized(liveClients) {
            liveClients.forEach { it.connectionPool.evictAll() }
        }
    }

    private fun installSocksSignIn() {
        val cfg = config
        if (cfg.type == TubeProxyType.SOCKS5 && cfg.username.isNotEmpty()) {
            java.net.Authenticator.setDefault(object : java.net.Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication? {
                    val now = config
                    if (now.type != TubeProxyType.SOCKS5 ||
                        now.username.isEmpty()
                    ) {
                        return null
                    }
                    // Only the configured proxy may ask for these.
                    if (!requestingHost.equals(now.host, ignoreCase = true) ||
                        requestingPort != now.port
                    ) {
                        return null
                    }
                    return PasswordAuthentication(
                        now.username, now.password.toCharArray(),
                    )
                }
            })
        } else {
            java.net.Authenticator.setDefault(null)
        }
    }

    /**
     * Local hosts never take the proxy (Flow's list, literal hosts
     * only — no DNS lookup decides this): localhost, .local names,
     * loopback, link-local and private ranges.
     */
    fun isLocalHost(rawHost: String?): Boolean {
        val host = rawHost?.trim()?.lowercase()
            ?.removeSurrounding("[", "]") ?: return true
        if (host.isEmpty() || host == "localhost" ||
            host.endsWith(".local")
        ) {
            return true
        }
        if (host == "::1" || host.startsWith("fe80:") ||
            Regex("^f[cd][0-9a-f]{0,2}:").containsMatchIn(host)
        ) {
            return true
        }
        val parts = host.split(".")
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        val (a, b) = nums
        return a == 10 || a == 127 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
    }

    /** Picks per connection from the live config; local stays direct. */
    val selector: ProxySelector = object : ProxySelector() {
        override fun select(uri: URI?): MutableList<Proxy> {
            val cfg = config
            if (!cfg.effective(vpnActive) || isLocalHost(uri?.host)) {
                return mutableListOf(Proxy.NO_PROXY)
            }
            val kind = if (cfg.type == TubeProxyType.SOCKS5) {
                Proxy.Type.SOCKS
            } else {
                Proxy.Type.HTTP
            }
            return mutableListOf(
                Proxy(kind, InetSocketAddress(cfg.host, cfg.port)),
            )
        }

        override fun connectFailed(
            uri: URI?,
            sa: SocketAddress?,
            ioe: java.io.IOException?,
        ) = Unit
    }

    /**
     * HTTP proxy sign-in: one Basic header, and never a retry loop
     * when the same header was already refused (Flow's rule).
     */
    val httpAuthenticator: Authenticator = Authenticator { route, response ->
        val cfg = config
        when {
            cfg.type != TubeProxyType.HTTP || cfg.username.isEmpty() -> null
            route?.proxy?.type() != Proxy.Type.HTTP -> null
            response.request.header("Proxy-Authorization") != null -> null
            else -> response.request.newBuilder()
                .header(
                    "Proxy-Authorization",
                    Credentials.basic(cfg.username, cfg.password),
                )
                .build()
        }
    }

    internal fun register(client: OkHttpClient) {
        liveClients.add(client)
    }

    private var watchingVpn = false

    /**
     * Watches the phone's own default network for a VPN (Flow's
     * rule: a split-tunnel exclusion counts as off, because the
     * default network then carries no VPN transport). Losing the
     * default network reads as no VPN.
     */
    fun install(context: Context) {
        if (watchingVpn) return
        watchingVpn = true
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return
        fun refresh() {
            val caps = manager.activeNetwork?.let {
                manager.getNetworkCapabilities(it)
            }
            setVpnActive(
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
            )
        }
        refresh()
        manager.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(
                    network: Network,
                    caps: NetworkCapabilities,
                ) {
                    setVpnActive(
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
                    )
                }

                override fun onLost(network: Network) = setVpnActive(false)
            },
        )
    }

    /**
     * The client player bytes open through, so a saved proxy
     * carries the stream itself and not only the asking (Flow
     * opens its player over a proxy-aware OkHttp source too).
     */
    private val playerClient: OkHttpClient by lazy {
        OkHttpClient.Builder().tubeProxy()
    }

    /**
     * The user agent a stream is fetched with: the one of the
     * client that minted its URL. A mismatch is a known cause
     * of googlevideo refusing the bytes (Flow fetches each
     * client's URLs as that client). Null keeps OkHttp's own.
     */
    private fun streamUserAgent(mintingClient: String?): String? =
        when (mintingClient?.uppercase()) {
            "VISIONOS" -> TubeClient.TubeIdentity.VISIONOS.userAgent
            "ANDROID_VR", "ANDROID_VR_1_61_48",
            "ANDROID_VR_NO_AUTH", "ANDROID_VR_1_43_32" ->
                "com.google.android.apps.youtube.vr.oculus/1.61.48 " +
                    "(Linux; U; Android 12; en_US; Quest 3; " +
                    "Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)"
            "IOS" ->
                "com.google.ios.youtube/21.03.3 (iPad7,6; U; " +
                    "CPU iPadOS 17_7_10 like Mac OS X; en-US)"
            "ANDROID" -> TubeClient.TubeIdentity.ANDROID.userAgent
            "MOBILE" -> TubeClient.TubeIdentity.MOBILE.userAgent
            "MWEB" -> TubeClient.TubeIdentity.MWEB.userAgent
            "TVHTML5" -> TubeClient.TubeIdentity.TVHTML5.userAgent
            "TVHTML5_SIMPLY" ->
                TubeClient.TubeIdentity.TVHTML5_SIMPLY.userAgent
            "WEB", "WEB_REMIX" ->
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) " +
                    "Gecko/20100101 Firefox/140.0"
            else -> null
        }

    private val webFamilyClients = setOf(
        "WEB", "MWEB", "WEB_REMIX", "TVHTML5", "TVHTML5_SIMPLY",
    )

    fun httpDataSourceFactory(
        mintingClient: String? = null,
    ): OkHttpDataSource.Factory {
        val factory = OkHttpDataSource.Factory(playerClient)
        streamUserAgent(mintingClient)?.let { factory.setUserAgent(it) }
        // Media is already compressed and served in byte ranges,
        // so identity keeps the range arithmetic exact. The
        // browser triple goes only on URLs a web client minted:
        // a real visionOS or VR client sends none of it.
        val headers = linkedMapOf(
            "Accept-Encoding" to "identity",
            "Accept" to "*/*",
        )
        val client = mintingClient?.uppercase()
        if (client == null || client in webFamilyClients) {
            headers["Origin"] = "https://www.youtube.com"
            headers["Referer"] = "https://www.youtube.com/"
            headers["Sec-Fetch-Dest"] = "empty"
            headers["Sec-Fetch-Mode"] = "cors"
            headers["Sec-Fetch-Site"] = "cross-site"
        }
        factory.setDefaultRequestProperties(headers)
        return factory
    }
}

/**
 * Builds an MH Tube HTTP client wired to the live proxy: selector
 * and HTTP sign-in attached, and the built client remembered so a
 * proxy change can empty its pool.
 */
fun OkHttpClient.Builder.tubeProxy(): OkHttpClient =
    proxySelector(TubeProxy.selector)
        .proxyAuthenticator(TubeProxy.httpAuthenticator)
        .build()
        .also { TubeProxy.register(it) }

/**
 * The proxy password at rest: sealed with an AndroidKeyStore
 * AES-GCM key, never plain in SharedPreferences (Flow seals it
 * too). A value that cannot be opened reads as empty rather than
 * breaking the settings page.
 */
object TubeSecretBox {
    private const val ALIAS = "mh_tube_proxy_password"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore",
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    fun seal(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val sealed = cipher.iv + cipher.doFinal(plain.toByteArray())
            Base64.encodeToString(sealed, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun unseal(stored: String): String {
        if (stored.isEmpty()) return ""
        return runCatching {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE, key(),
                GCMParameterSpec(128, raw.copyOfRange(0, 12)),
            )
            String(cipher.doFinal(raw.copyOfRange(12, raw.size)))
        }.getOrDefault("")
    }
}
