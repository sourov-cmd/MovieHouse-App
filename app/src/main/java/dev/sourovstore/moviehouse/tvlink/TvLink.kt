package dev.sourovstore.moviehouse.tvlink

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * SIGN IN ON TV, FROM THE PHONE (owner, 2026-10-05)
 * =============================================================================================
 * *"সরাসরি App এর ভিতরেই QR Code Scan করার সিস্টেম এবংকি Code বসানোর সিস্টেম থাকবে ফলে
 * মোবাইলে একাউন্ট করেও TV তে কষ্ট না করেও Scan এবংকি Code দিয়েই Login করতে পারবে"*.
 *
 * The TV shows a QR code and an 8-character code. This phone, signed in already, reads the
 * QR inside the app (or the viewer types the code), the app shows which TV it is and asks
 * once — "Sign in Living room TV as you@…?" — and the TV signs in. No e-mail, no password
 * on the phone: the phone's own session is the proof (Account.linkApprove).
 *
 * Three ways in, one page:
 *   - Profile → "Sign in on TV" (scan or type);
 *   - the QR scanned with ANY camera: the link is a verified App Link
 *     (`https://account.sourovstore.dev/link?c=CODE`) and lands here with the code;
 *   - the web page's "Open it in the app" button (`moviehouse://link?c=CODE`).
 * Not signed in yet? The usual sign-in comes first, then this page with the same code.
 * Without the app the very same link is the web page, so nobody is locked out.
 */
object TvLink {
    const val HOST = "account.sourovstore.dev"
    private val CODE = Regex("^[A-HJ-NP-Z2-9]{8}$")

    /** A code a link asked to open, consumed once by the shell (see MainActivity). */
    var pending by mutableStateOf<String?>(null)

    /** "abcd-2345", "ABCD 2345" → "ABCD2345"; anything else → "". Same rule as the server. */
    fun normalize(raw: String?): String {
        val s = (raw ?: "").uppercase().replace(Regex("[\\s-]"), "")
        return if (CODE.matches(s)) s else ""
    }

    /** The code inside a tapped link — ours only — or null. */
    fun parse(uri: Uri?): String? {
        if (uri == null) return null
        val ours = (uri.scheme == "https" && uri.host.equals(HOST, true) && uri.path?.trimEnd('/') == "/link") ||
            (uri.scheme == "moviehouse" && uri.host == "link")
        if (!ours) return null
        return normalize(uri.getQueryParameter("c")).ifBlank { null }
    }

    /**
     * What a scanned QR says → the code, or "". Our link, or the bare code itself (a viewer
     * may show a photo of the TV); any other QR is ignored, never opened.
     */
    fun fromScan(text: String?): String {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return ""
        normalize(t).let { if (it.isNotEmpty()) return it }
        val uri = runCatching { Uri.parse(t) }.getOrNull() ?: return ""
        return parse(uri) ?: ""
    }
}
