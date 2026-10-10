import java.util.Properties

/*
 * :tv — MovieHouse for Android TV / Google TV (2026-10-01).
 * Its own applicationId and its own version line (tv/version.properties), signed with the
 * same release keystore as the phone app. All data, account and playback rules come from
 * :core, so the TV can never disagree with the phone about what a title is or how it plays.
 */
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val tvVersion = Properties().apply {
    val f = project.file("version.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val tvVersionCode = (System.getenv("MH_TV_VERSION_CODE") ?: tvVersion.getProperty("versionCode") ?: "1").trim().toInt()
val tvVersionName = (System.getenv("MH_TV_VERSION_NAME") ?: tvVersion.getProperty("versionName") ?: "1.0.0").trim()

android {
    namespace = "dev.sourovstore.moviehouse.tv"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.sourovstore.moviehouse.tv"
        // Android TV 7.0+ covers essentially every TV box sold since 2017. Google Play's
        // TV rules ask for target API 34+, and this targets 36 like the phone.
        minSdk = 24
        targetSdk = 36
        versionCode = tvVersionCode
        versionName = tvVersionName
        buildConfigField("String", "ACCOUNT_BASE", "\"https://account.sourovstore.dev\"")
    }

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
            applicationIdSuffix = ".test"
            buildConfigField("String", "CERT_SHA256", "\"\"")
        }
        release {
            // Same release certificate as the phone (see app/build.gradle.kts): a re-signed
            // APK will not run.
            // A local release build without the keystore (lab verification) is signed with the
            // debug key, so it carries no expected certificate; CI always has the keystore.
            buildConfigField(
                "String", "CERT_SHA256",
                if (hasReleaseKeystore) "\"05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577\"" else "\"\"",
            )
            isMinifyEnabled = true
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKeystore) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("roborazzi.test.record", "true")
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
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.tv.material)
    implementation(libs.media3.ui)
    // E-AC3 / AC-3 / DTS / TrueHD sound where the TV has no decoder for it (see app/build.gradle.kts)
    implementation(files("libs/media3-decoder-ffmpeg-1.11.0.aar"))
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.androidx.ui.test.manifest)
}
