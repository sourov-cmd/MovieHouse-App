import java.util.Properties

/*
 * :core — THE SHARED BRAIN (2026-10-01)
 * ---------------------------------------------------------------------------
 * Everything the phone app and the TV app both need and that draws nothing on screen:
 * the API and account clients, the library resolver, models, settings, history, My List,
 * and the pure player helpers (quality ladder, best copy, audio labels, media factories).
 * Moved here verbatim from :app with the SAME package names, so the phone's own code did
 * not change a single import. The one real change is [dev.sourovstore.moviehouse.data.AppIdentity],
 * which replaces the phone's BuildConfig for version / User-Agent and defaults to exactly
 * the phone's numbers from version.properties.
 */
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

val mhVersion = Properties().apply {
    val f = rootProject.file("version.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val coreVersionCode = (System.getenv("MH_VERSION_CODE") ?: mhVersion.getProperty("versionCode") ?: "1").trim().toInt()
val coreVersionName = (System.getenv("MH_VERSION_NAME") ?: mhVersion.getProperty("versionName") ?: "1.0.0").trim()

android {
    namespace = "dev.sourovstore.moviehouse.core"
    compileSdk = 36
    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
        buildConfigField("String", "API_BASE", "\"https://api.sourovstore.dev\"")
        buildConfigField("String", "ACCOUNT_BASE", "\"https://account.sourovstore.dev\"")
        buildConfigField("int", "CORE_VERSION_CODE", coreVersionCode.toString())
        buildConfigField("String", "CORE_VERSION_NAME", "\"$coreVersionName\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { buildConfig = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.core.ktx)
    api(libs.androidx.lifecycle.runtime.ktx)
    api(libs.androidx.compose.runtime)
    api(libs.media3.exoplayer)
    api(libs.media3.exoplayer.hls)
    api(libs.media3.exoplayer.dash)
    api(libs.media3.datasource)
    api(libs.media3.datasource.okhttp)
    api(libs.okhttp)
    api(libs.bouncycastle.bcprov)
    api(libs.androidx.work.runtime.ktx)
    api(libs.kotlinx.serialization.json)
}

