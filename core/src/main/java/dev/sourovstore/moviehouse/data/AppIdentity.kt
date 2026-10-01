package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.core.BuildConfig

/**
 * WHO IS CALLING — ONE PLACE FOR EVERY CLIENT (2026-10-01, TV app)
 * -------------------------------------------------------------------------
 * The shared code used to read the phone app's own BuildConfig. Now that the phone and the
 * TV build both run this code, the identity lives here.
 *
 * What the servers see is the capability of THIS shared code, not the box it runs on:
 * the gateway hands out recipe rows by the version in `User-Agent`
 * (`atLeast(request, 1, 2, 3)` in gateway/worker.js) and mh-account gates /v1/auth,
 * /v1/progress and /v1/downloads on `X-App-Version` (account/app.js mhVersionGate). Both
 * describe what the parser and resolver understand, and that is the same code in both
 * apps. So both default to the phone's own numbers from version.properties, which keeps
 * every phone request byte-for-byte what 1.2.39 sends today.
 *
 * A non-phone client only ADDS a suffix and two headers that the servers can read later
 * ([variant], [clientVersionCode]); nothing that is live today depends on them.
 */
object AppIdentity {
    /** The shared code's version, as the servers know it (phone line, version.properties). */
    val apiVersionName: String = BuildConfig.CORE_VERSION_NAME
    val apiVersionCode: Int = BuildConfig.CORE_VERSION_CODE

    /** "android" for the phone, "tv" for the TV build. Set once, before the first request. */
    @Volatile var variant: String = "android"; private set
    /** The running app's own versionCode / versionName (the TV line has its own numbers). */
    @Volatile var clientVersionCode: Int = apiVersionCode; private set
    @Volatile var clientVersionName: String = apiVersionName; private set

    fun init(variant: String, versionCode: Int, versionName: String) {
        this.variant = variant
        clientVersionCode = versionCode
        clientVersionName = versionName
    }

    val isTv: Boolean get() = variant == "tv"

    /** Exactly "MovieHouse-Android/1.2.39" on the phone; "MovieHouse-Android/1.2.39 TV/1.0.0" on TV. */
    val userAgent: String
        get() = "MovieHouse-Android/" + apiVersionName + if (isTv) " TV/$clientVersionName" else ""

    /** Extra headers only a non-phone build sends. Empty on the phone. */
    fun extraHeaders(): Map<String, String> =
        if (isTv) mapOf("X-App-Variant" to "tv", "X-Client-Version" to clientVersionCode.toString())
        else emptyMap()

    val apiBase: String get() = BuildConfig.API_BASE
    val accountBase: String get() = BuildConfig.ACCOUNT_BASE
    val debug: Boolean get() = BuildConfig.DEBUG
}
