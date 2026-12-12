package dev.sourovstore.moviehouse.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import java.io.File
import java.security.MessageDigest

/**
 * অ্যাপ থেকে কেউ যেন কিছু বের করে নিতে না পারে — ক্লায়েন্ট-সাইড প্রতিরক্ষা।
 * =============================================================================
 * সৎ কথা আগে: কোনো অ্যাপই ১০০% অভেদ্য নয়, কারণ APK ব্যবহারকারীর ফোনেই থাকে।
 * তাই আসল প্রতিরক্ষা সার্ভারে (৪ মিনিটে মরে যাওয়া লিংক, ডিভাইস-বাঁধা সেশন,
 * রেট লিমিট, অ্যাডমিন প্যানেল থেকে তাৎক্ষণিক ব্যান)। এই ফাইলটা তার উপরে
 * বসানো স্তর — যাতে সাধারণ টুল দিয়ে (Frida, বদলানো APK, root করা ফোন,
 * প্রক্সি) কেউ সহজে ভেতরে ঢুকতে না পারে।
 *
 * এখানে যা ঠেকানো হয়:
 *   • root করা ফোন / su বাইনারি / Magisk
 *   • Frida, Xposed, LSPosed-এর মতো hooking টুল
 *   • ডিবাগার জুড়ে দেওয়া
 *   • APK-তে হাত দিয়ে আবার সাইন করা (signature hash মিলিয়ে দেখা)
 *   • emulator-এ চালিয়ে ট্রাফিক পড়া
 *
 * এর বাইরেও আছে (build ও manifest-এ):
 *   • R8 full mode + resource shrinking — কোড ছোট ও অপাঠ্য
 *   • network_security_config — user CA অচল, তাই সাধারণ প্রক্সি দিয়ে HTTPS পড়া যায় না
 *   • allowBackup=false — adb backup দিয়ে সেশন বের করা যায় না
 *   • কোনো API key APK-তে নেই — সব সিক্রেট সার্ভারে
 */
object Guard {

    /** প্রথম রান-এ একবার হিসাব হয়ে ক্যাশ হয় — প্রতিবার খরচ করার দরকার নেই */
    private var cached: Verdict? = null

    data class Verdict(
        val rooted: Boolean,
        val hooked: Boolean,
        val debugged: Boolean,
        val emulator: Boolean,
        val repackaged: Boolean,
    ) {
        /** কঠিন লঙ্ঘন — অ্যাপ চালানো ঠিক হবে না */
        val hostile: Boolean get() = rooted || hooked || repackaged || debugged
        val reason: String
            get() = when {
                repackaged -> "This copy of MovieHouse has been modified. Install the official app."
                hooked -> "A debugging tool was detected on this device."
                rooted -> "MovieHouse does not run on a rooted device."
                else -> ""
            }
    }

    fun check(ctx: Context, expectedSignature: String?): Verdict {
        cached?.let { return it }
        val emu = isEmulator()
        // CI emulator যাচাইয়ের ছাড় (2026-11-19): debug (.test) বিল্ড emulator-এ
        // চললে তার test-keys/su দেখে "rooted" ধরা পড়ে, তাই emulator-এর UI
        // যাচাই অসম্ভব হয়ে যায়। শুধু debuggable বিল্ড + emulator — এই দুই
        // শর্ত একসঙ্গে মিললেই rooted রায়টা খাটে না। Release বিল্ড কখনোই
        // debuggable হয় না, তাই এই ছাড় ব্যবহারকারীর অ্যাপে পৌঁছাতে পারে না;
        // hooked ও repackaged যাচাই সব বিল্ডেই পুরোপুরি চালু থাকে।
        val debuggable = ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val v = Verdict(
            rooted = isRooted() && !(debuggable && emu),
            hooked = isHooked(),
            debugged = Debug.isDebuggerConnected(),
            emulator = emu,
            // সিগনেচার পড়া না গেলে কাউকে দোষী ধরা হয় না — শুধু পড়া গিয়ে না মিললে
            repackaged = run {
                val sig = signatureSha256(ctx)
                expectedSignature != null && sig != null && !sig.equals(expectedSignature, ignoreCase = true)
            },
        )
        cached = v
        return v
    }

    // ------------------------------------------------------------------ root
    private val ROOT_PATHS = arrayOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/app/Superuser.apk",
        "/system/etc/init.d/99SuperSUDaemon", "/dev/com.koushikdutta.superuser.daemon/",
        "/system/xbin/daemonsu", "/data/adb/magisk", "/sbin/.magisk", "/data/adb/modules",
    )

    private fun isRooted(): Boolean {
        if (ROOT_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) }) return true
        // test-keys দিয়ে বানানো বিল্ড প্রায় সবসময়ই কাস্টম ROM
        if (Build.TAGS?.contains("test-keys") == true) return true
        return runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("which", "su"))
            val out = p.inputStream.bufferedReader().readText().trim()
            p.destroy()
            out.isNotEmpty()
        }.getOrDefault(false)
    }

    // --------------------------------------------------------------- hooking
    private fun isHooked(): Boolean {
        // Frida-র ডিফল্ট পোর্ট ও লাইব্রেরি, Xposed-এর ক্লাস
        val libs = runCatching { File("/proc/self/maps").readText() }.getOrDefault("")
        if (libs.contains("frida", true) || libs.contains("xposed", true) ||
            libs.contains("substrate", true) || libs.contains("lsposed", true)
        ) return true
        return runCatching {
            Class.forName("de.robv.android.xposed.XposedBridge")
            true
        }.getOrDefault(false)
    }

    // -------------------------------------------------------------- emulator
    private fun isEmulator(): Boolean {
        val f = Build.FINGERPRINT ?: ""
        return f.startsWith("generic") || f.contains("vbox") || f.contains("emulator", true) ||
            Build.MODEL.contains("Emulator") || Build.MODEL.contains("Android SDK built for") ||
            Build.MANUFACTURER.contains("Genymotion") || Build.PRODUCT == "sdk" ||
            Build.HARDWARE.contains("goldfish") || Build.HARDWARE.contains("ranchu")
    }

    // ------------------------------------------------------------- signature
    /**
     * APK-র সাইনিং সার্টিফিকেটের SHA-256। কেউ APK ভেঙে, কোড বদলে, নিজের চাবিতে
     * সাইন করলে এই মান বদলে যায় — তখন অ্যাপ চলবে না।
     */
    @Suppress("DEPRECATION")
    fun signatureSha256(ctx: Context): String? = runCatching {
        val pm = ctx.packageManager
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners
        } else {
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val first = sigs?.firstOrNull() ?: return null
        MessageDigest.getInstance("SHA-256").digest(first.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }.getOrNull()
}
