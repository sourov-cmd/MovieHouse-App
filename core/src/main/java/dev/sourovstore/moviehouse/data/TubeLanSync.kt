package dev.sourovstore.moviehouse.data

import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * MH TUBE — LIVE QR / LAN SYNC, THE PURE PIECE (owner, 2026-12-11 — night
 * queue 1, QR/LAN sync)
 * =============================================================================
 * The file copy in [TubeSyncCodec] works, but Flow pairs two devices live:
 * one shows a QR code, the other scans it on the same Wi-Fi, both screens
 * show a 6-digit check code, and the lists merge both ways. This file is
 * that pairing's pure core — the QR payload, the check code, the wire
 * messages and the session encryption — in our own code; the socket and
 * the camera live in the Sync screen (ui/mode/MhTubeLanSync.kt). Flow's
 * GPL code is not copied; only the behaviour (QR + check code + consent
 * before merging) is followed.
 *
 * How a session runs:
 * 1. The host opens a one-time listening socket on the LAN and shows a QR
 *    carrying its private IPv4 address, the port, a fresh 128-bit token
 *    and its device name ([TubeLanPairing]). The token exists only in
 *    that QR (and the copyable pairing code under it) and dies with the
 *    session — the host accepts exactly one connection.
 * 2. The guest scans, sees the same 6-digit check code the host shows
 *    ([checkCode], derived from the token), and only connects on the
 *    viewer's tap. A pairing pointing outside the local network is
 *    refused outright ([decodePairing] accepts private / link-local
 *    IPv4 only), so a stray QR can never send a backup to the internet.
 * 3. Both sides swap ephemeral P-256 public keys ([TubeLanHandshake])
 *    and derive the session keys from the ECDH secret AND the token, so
 *    only the device that saw the QR can open what follows. Backups
 *    travel sealed: AES-256-CBC under a random IV, HMAC-SHA256 over
 *    IV + ciphertext checked before any decryption, separate keys per
 *    direction so a reflected message never opens. A wrong token fails
 *    the MAC — that failure IS the token check; no token is ever sent.
 * 4. The guest sends its backup first. The host shows what it would add
 *    (the file copy's consent plan) and merges only on Allow; then it
 *    sends its merged copy back, and the guest shows its own plan and
 *    merges only on its viewer's tap. Both devices end with the union.
 *
 * Everything here is plain JCE + kotlinx.serialization — no Android — so
 * the pairing, the check code and the seal/open round-trip are checked
 * by plain unit tests.
 */

/** What the host's QR code carries. */
data class TubeLanPairing(
    val host: String,
    val port: Int,
    val token: String,
    val deviceName: String,
)

/** One side's hello: who it is and its ephemeral public key (hex). */
data class TubeLanHello(val deviceName: String, val publicKeyHex: String)

/** A sealed message, opened: the other device's backup, or its refusal. */
sealed interface TubeLanMessage {
    data class Backup(val backupJson: String) : TubeLanMessage
    data object Declined : TubeLanMessage
}

object TubeLanSync {
    const val SCHEME = "mhtube://sync/1"
    private const val TOKEN_BYTES = 16

    /** A fresh one-time pairing token (128 bits, hex). */
    fun newToken(): String =
        ByteArray(TOKEN_BYTES).also { SecureRandom().nextBytes(it) }.toHex()

    /** The QR / pairing-code text for [pairing]. */
    fun encodePairing(pairing: TubeLanPairing): String =
        SCHEME + "?h=" + pairing.host +
            "&p=" + pairing.port +
            "&t=" + pairing.token +
            "&n=" + URLEncoder.encode(pairing.deviceName, "UTF-8")

    /**
     * Reads a scanned pairing back. Null for anything that is not ours,
     * carries a short token, a privileged port, or an address outside
     * the local network — a sync backup only ever goes to a private /
     * link-local IPv4 address on this Wi-Fi.
     */
    fun decodePairing(text: String): TubeLanPairing? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("$SCHEME?")) return null
        val fields = trimmed.substring(SCHEME.length + 1)
            .split('&')
            .mapNotNull { part ->
                val eq = part.indexOf('=')
                if (eq <= 0) null else part.substring(0, eq) to part.substring(eq + 1)
            }
            .toMap()
        val host = fields["h"]?.takeIf { isLocalIpv4(it) } ?: return null
        val port = fields["p"]?.toIntOrNull()?.takeIf { it in 1024..65535 } ?: return null
        val token = fields["t"]?.lowercase()
            ?.takeIf { it.length == TOKEN_BYTES * 2 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
            ?: return null
        val name = fields["n"]?.let {
            runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull()
        }?.take(40)?.ifBlank { null } ?: "Another device"
        return TubeLanPairing(host, port, token, name)
    }

    /** Private (10/8, 172.16/12, 192.168/16) or link-local (169.254/16) IPv4. */
    fun isLocalIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val nums = parts.map { part ->
            if (part.isEmpty() || part.length > 3 || !part.all { it.isDigit() }) return false
            part.toIntOrNull()?.takeIf { it in 0..255 } ?: return false
        }
        return when {
            nums[0] == 10 -> true
            nums[0] == 172 && nums[1] in 16..31 -> true
            nums[0] == 192 && nums[1] == 168 -> true
            nums[0] == 169 && nums[1] == 254 -> true
            else -> false
        }
    }

    /**
     * The 6-digit code both screens show ("123 456"), derived from the
     * token — the viewer checks the two screens agree before anything
     * is sent or merged.
     */
    fun checkCode(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(("mh-tube-sync-check:" + token.lowercase()).toByteArray(Charsets.UTF_8))
        var value = 0L
        for (i in 0 until 4) value = (value shl 8) or (digest[i].toLong() and 0xFF)
        val code = (value % 1_000_000L).toString().padStart(6, '0')
        return code.substring(0, 3) + " " + code.substring(3)
    }

    /** The hello line one side sends first (no secret in it). */
    fun encodeHello(hello: TubeLanHello): String = buildJsonObject {
        put("type", "hello")
        put("v", 1)
        put("name", hello.deviceName.take(40))
        put("pub", hello.publicKeyHex)
    }.toString()

    fun decodeHello(text: String): TubeLanHello? {
        val root = parseObject(text) ?: return null
        if (root.str("type") != "hello") return null
        val pub = root.str("pub")
            ?.takeIf { it.length in 100..400 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
            ?: return null
        val name = root.str("name")?.take(40)?.ifBlank { null } ?: "Another device"
        return TubeLanHello(name, pub)
    }

    /** The sealed payload carrying a [TubeSyncCodec] backup. */
    fun encodeBackupMessage(backupJson: String): String = buildJsonObject {
        put("type", "backup")
        put("backup", backupJson)
    }.toString()

    /** The sealed payload for "the other viewer said no". */
    fun encodeDeclinedMessage(): String = buildJsonObject {
        put("type", "declined")
    }.toString()

    fun decodeMessage(text: String): TubeLanMessage? {
        val root = parseObject(text) ?: return null
        return when (root.str("type")) {
            "backup" -> root.str("backup")?.let { TubeLanMessage.Backup(it) }
            "declined" -> TubeLanMessage.Declined
            else -> null
        }
    }

    private fun parseObject(text: String): JsonObject? =
        runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? =
        (get(key) as? JsonPrimitive)?.content
}

/** Which end of the session this device is — keys are split by direction. */
enum class TubeLanDirection { HOST, GUEST }

/**
 * One side's ephemeral key pair. [publicKeyHex] goes in the hello;
 * [complete] with the other side's public key derives the session.
 * The token is mixed into the derivation, so a device that never saw
 * the QR derives different keys and its messages fail the MAC.
 */
class TubeLanHandshake(
    private val token: String,
    private val direction: TubeLanDirection,
) {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
    }.generateKeyPair()

    val publicKeyHex: String = keyPair.public.encoded.toHex()

    fun complete(peerPublicKeyHex: String): TubeLanSession? = runCatching {
        val peer = KeyFactory.getInstance("EC").generatePublic(
            X509EncodedKeySpec(peerPublicKeyHex.hexToBytes()),
        )
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(keyPair.private)
        agreement.doPhase(peer, true)
        val shared = agreement.generateSecret()
        val master = sha256(shared + token.lowercase().hexToBytes() + LABEL)
        TubeLanSession(master, direction)
    }.getOrNull()

    private companion object {
        val LABEL = "mh-tube-sync/1".toByteArray(Charsets.UTF_8)
    }
}

/**
 * The derived session: [seal] what this side sends, [open] what the
 * other side sent. Sealed form is "v1.<iv>.<ciphertext>.<mac>", all hex;
 * the MAC is checked (constant-time) before decryption, and a message
 * sealed by this same direction never opens here.
 */
class TubeLanSession internal constructor(
    private val master: ByteArray,
    private val direction: TubeLanDirection,
) {
    fun seal(plain: String): String {
        val iv = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(keyFor(direction, "enc"), "AES"),
            IvParameterSpec(iv),
        )
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val mac = hmac(keyFor(direction, "mac"), iv + ct)
        return "v1." + iv.toHex() + "." + ct.toHex() + "." + mac.toHex()
    }

    fun open(sealed: String): String? {
        val parts = sealed.trim().split('.')
        if (parts.size != 4 || parts[0] != "v1") return null
        val peer = if (direction == TubeLanDirection.HOST) {
            TubeLanDirection.GUEST
        } else {
            TubeLanDirection.HOST
        }
        val iv = runCatching { parts[1].hexToBytes() }.getOrNull()
            ?.takeIf { it.size == 16 } ?: return null
        val ct = runCatching { parts[2].hexToBytes() }.getOrNull()
            ?.takeIf { it.isNotEmpty() && it.size % 16 == 0 } ?: return null
        val mac = runCatching { parts[3].hexToBytes() }.getOrNull() ?: return null
        val expected = hmac(keyFor(peer, "mac"), iv + ct)
        if (!MessageDigest.isEqual(expected, mac)) return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyFor(peer, "enc"), "AES"),
                IvParameterSpec(iv),
            )
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun keyFor(dir: TubeLanDirection, purpose: String): ByteArray =
        sha256(master + (dir.name + ":" + purpose).toByteArray(Charsets.UTF_8))
}

private fun sha256(bytes: ByteArray): ByteArray =
    MessageDigest.getInstance("SHA-256").digest(bytes)

private fun hmac(key: ByteArray, bytes: ByteArray): ByteArray =
    Mac.getInstance("HmacSHA256").apply {
        init(SecretKeySpec(key, "HmacSHA256"))
    }.doFinal(bytes)

private fun ByteArray.toHex(): String =
    joinToString("") { "%02x".format(it) }

private fun String.hexToBytes(): ByteArray {
    require(length % 2 == 0) { "odd hex length" }
    return ByteArray(length / 2) { i ->
        val hi = Character.digit(this[i * 2], 16)
        val lo = Character.digit(this[i * 2 + 1], 16)
        require(hi >= 0 && lo >= 0) { "not hex" }
        ((hi shl 4) or lo).toByte()
    }
}
