import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// রিলিজ ভার্সন এক জায়গায়: version.properties। CI-তে env দিয়ে ওভাররাইড করা যায়,
// কিন্তু কোনো env না থাকলেও (লোকাল ক্লোন, ফর্ক) সংখ্যাটা ঠিক থাকে — আগে env না
// থাকলে versionCode চুপচাপ 2 হয়ে যেত, যা লাইভ ভার্সনের চেয়ে পিছিয়ে।
val mhVersion = Properties().apply {
    val f = rootProject.file("version.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val mhVersionCode = (System.getenv("MH_VERSION_CODE") ?: mhVersion.getProperty("versionCode") ?: "1").trim().toInt()
val mhVersionName = (System.getenv("MH_VERSION_NAME") ?: mhVersion.getProperty("versionName") ?: "1.0.0").trim()

android {
    namespace = "dev.sourovstore.moviehouse"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.sourovstore.moviehouse"
        minSdk = 24
        targetSdk = 36
        // ফোর্স আপডেটের পুরো ব্যবস্থাটা এই সংখ্যার উপরেই দাঁড়িয়ে আছে।
        versionCode = mhVersionCode
        versionName = mhVersionName
        buildConfigField("String", "API_BASE", "\"https://api.sourovstore.dev\"")
        buildConfigField("String", "ACCOUNT_BASE", "\"https://account.sourovstore.dev\"")
        // "কী কী নতুন" পাতার লেখা ও স্ক্রিনশট এখান থেকে আসে। আলাদা পাবলিক রিপো,
        // কারণ অ্যাপের সোর্স রিপো প্রাইভেট — raw.githubusercontent টোকেন ছাড়া পড়তে পারে না।
        buildConfigField(
            "String", "WHATSNEW_URL",
            "\"https://raw.githubusercontent.com/sourov-cmd/moviehouse-releases/main/whatsnew.json\"",
        )
        // সাপোর্ট — the channels live in :core (SupportLinks.DEFAULT, verified 2026-10-03) and in the
        // public whatsnew.json `support` block. These two constants are kept only so nothing
        // that reads BuildConfig breaks; both earlier values (…/moviehousebdpro) were dead links.
        buildConfigField("String", "SUPPORT_TELEGRAM", "\"https://t.me/moviehouse_release\"")
        buildConfigField("String", "SUPPORT_FACEBOOK", "\"https://www.facebook.com/moviehousebangladesh\"")
    }

    // Release signing.
    //
    // CI decodes the keystore from the SIGNING_KEYSTORE_BASE64 secret into
    // app/release.keystore and passes the passwords through the environment
    // (see .github/workflows/android.yml). When the keystore is absent — a plain
    // local clone with no secrets — the release build simply falls back to the
    // debug signature so `assembleRelease` never breaks.
    val releaseStoreFile = rootProject.file("app/release.keystore")
    val hasReleaseKeystore = releaseStoreFile.exists() &&
        !System.getenv("KEYSTORE_PASSWORD").isNullOrBlank()

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "moviehouse"
                keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            // ডিবাগ বিল্ডে সিগনেচার চেক বন্ধ (খালি মান = চেক নেই)
            buildConfigField("String", "CERT_SHA256", "\"\"")
            // টেস্ট বিল্ড আলাদা প্যাকেজে বসে, তাই লাইভ অ্যাপটা আনইনস্টল না করেই
            // পাশাপাশি দুটোই রাখা যায় — মালিকের শর্ত: প্রমাণ না হওয়া পর্যন্ত লাইভে কিছু নয়।
            // FileProvider authority আগে থেকেই ${applicationId} ব্যবহার করে, তাই সংঘর্ষ নেই।
            applicationIdSuffix = ".test"
        }
        release {
            // রিলিজ APK-র সাইনিং সার্টিফিকেটের SHA-256। কেউ APK বদলে নিজের
            // চাবিতে সাইন করলে এই মান আর মিলবে না, অ্যাপ চলতেই দেবে না।
            buildConfigField("String", "CERT_SHA256", "\"05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577\"")
            isMinifyEnabled = true
            isShrinkResources = true
            // phones and Android TVs are ARM; the x86 copies of the FFmpeg decoder would only add 3 MB
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Roborazzi writes the read-out images out when recording is on.
        unitTests.all {
            it.systemProperty("roborazzi.test.record", "true")
            // A failure on a CI runner has to be readable from the log alone: the
            // test-report HTML is not kept anywhere, and "IllegalArgumentException at
            // InlineClassHelper.kt:36" with no stack (run 36201743202) cost an hour of
            // guessing. Full stack, every time.
            it.testLogging {
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                events("failed")
                showStackTraces = true
            }
        }
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.datastore)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.datasource)
    implementation(libs.media3.database)
    implementation(libs.media3.session)
    implementation(libs.media3.muxer)
    // E-AC3 / AC-3 / DTS / TrueHD sound on every phone (2026-10-10): 94 of the Library's 98 4K files carry
    // Dolby or DTS audio, which many phones have no decoder for (the picture played in silence). Media3's own
    // FFmpeg audio extension, built for 1.11.0 (ops/ffmpeg/build_media3_ffmpeg.sh); used only when the phone's
    // own decoders cannot open a track.
    implementation(files("libs/media3-decoder-ffmpeg-1.11.0.aar"))
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.androidx.palette)
    implementation(libs.compose.reorderable)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    // "Sign in on TV" (2026-10-05): the camera reads the TV's QR code inside the app.
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.zxing.core)

    // The gesture engine is driven for real through Compose's own pointer pipeline on the
    // JVM, so volume, brightness, pinch and double tap are proved without a device.
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.androidx.ui.test.manifest)
}
