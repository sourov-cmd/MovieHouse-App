package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/**
 * PROFILES (owner, 2026-12-10 — the My Space spec, Netflix as the reference)
 * =============================================================================
 * MovieHouse gains Netflix-style profiles, entered through the existing My
 * Space tab: My Space -> MovieHouse -> profiles -> that profile's own intro ->
 * the app under that profile. MH Tube has no profiles (owner's ruling).
 *
 * The kinds, and the rules the owner set:
 *  - [ProfileKind.MAIN] and [ProfileKind.KIDS] are defaults: they always
 *    exist and can never be deleted (Netflix likewise protects its first
 *    profile).
 *  - [ProfileKind.CUSTOM] profiles are the viewer's own creations: at most
 *    [ProfileStore.MAX_CUSTOM] of them (Netflix's limit too), and only these
 *    can be deleted.
 *  - [ProfileKind.PRIVATE] is the special one: it stays sealed until the
 *    owner activates it with a PIN, and entering it always needs that PIN.
 *    It can never be deleted.
 *  - [ProfileKind.GUEST] is the self-cleaning profile (beyond Netflix,
 *    owner's go-ahead 2026-12-10): leaving it wipes its activity, so lending
 *    the phone leaves no trace.
 *  - Any custom profile can be locked with a 4-digit PIN. Setting or
 *    changing a PIN is gated by the account password in the UI layer
 *    (Netflix's rule), so nobody can lock the owner out of their own
 *    profile; this store only keeps the salted hash.
 *
 * Data separation: every per-profile store keys its data by [scopeKey].
 * MAIN's scope key is the empty string, so the main profile's stored data
 * keeps exactly the keys it has today — an existing user who never touches
 * profiles sees no change at all. Other profiles get their own prefixed
 * keys, so one profile's list/history/preferences can never leak into
 * another's.
 *
 * Profiles live on this phone for now. The account server does not know
 * profiles yet, so the MAIN profile keeps its server mirror (list/history
 * sync) exactly as today, while other profiles keep their data local until
 * the server learns profiles (the later phase named in the design report).
 */
enum class ProfileKind {
    MAIN, KIDS, CUSTOM, PRIVATE, GUEST,
}

@Serializable
data class MhProfile(
    val id: String,
    val name: String,
    val kind: ProfileKind,
    /** Avatar colour (ARGB) from the brand-family palette. */
    val colourArgb: Long,
    /** Avatar icon key; the UI maps it to an official Material icon. */
    val icon: String,
    /** Salted SHA-256 of the 4-digit PIN, or null when unlocked. */
    val pinSalt: String? = null,
    val pinHash: String? = null,
    val createdAt: Long = 0L,
    /**
     * Daily watch-time limit in minutes (owner, 2026-12-10 — beyond
     * Netflix's parental controls): 0 means no limit. Set for Kids or any
     * custom profile; changing it is gated by the account password in the
     * UI, so the child cannot raise their own limit.
     */
    val dailyLimitMinutes: Int = 0,
) {
    val locked: Boolean get() = pinHash != null
    val deletable: Boolean get() = kind == ProfileKind.CUSTOM
}

object ProfileStore {

    const val MAX_CUSTOM = 5
    const val MAIN_ID = "main"
    const val KIDS_ID = "kids"
    const val PRIVATE_ID = "private"
    const val GUEST_ID = "guest"

    /** Brand-family avatar colours (deep reds first — our colour, not others'). */
    val PALETTE: List<Long> = listOf(
        0xFFE50914, // MovieHouse red
        0xFFB00610, // deep red
        0xFF7A0C14, // wine
        0xFF1F6FEB, // blue
        0xFF0E7A5F, // teal green
        0xFFB8860B, // gold
        0xFF6C3FA0, // violet
        0xFF3E4A5A, // slate
    )

    /** Avatar icon keys; the UI renders these as official Material icons. */
    val ICONS: List<String> = listOf(
        "person", "star", "movie", "music", "sports", "kids", "heart", "bolt",
    )

    private const val PREF = "moviehouse_profiles"
    private const val K_PROFILES = "profiles_json"
    private const val K_ACTIVE = "active_profile"
    private const val K_PRIVATE_ON = "private_activated"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }
    private lateinit var sp: SharedPreferences

    /** All profiles, defaults first, then customs in creation order. */
    var profiles: List<MhProfile> by mutableStateOf(emptyList())
        private set

    /** The profile the app is currently running under. */
    var active: MhProfile? by mutableStateOf(null)
        private set

    /** True once the Private profile has been activated with its PIN. */
    var privateActivated: Boolean by mutableStateOf(false)
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val stored = sp.getString(K_PROFILES, null)?.let {
            runCatching { json.decodeFromString<List<MhProfile>>(it) }.getOrNull()
        }.orEmpty()
        profiles = withDefaults(stored)
        privateActivated = sp.getBoolean(K_PRIVATE_ON, false)
        val activeId = sp.getString(K_ACTIVE, MAIN_ID) ?: MAIN_ID
        active = profiles.firstOrNull { it.id == activeId } ?: profiles.first { it.kind == ProfileKind.MAIN }
        persist()
    }

    /** The defaults always exist, whatever an older stored list says. */
    private fun withDefaults(stored: List<MhProfile>): List<MhProfile> {
        val byId = stored.associateBy { it.id }
        val defaults = listOf(
            byId[MAIN_ID] ?: MhProfile(MAIN_ID, "Main", ProfileKind.MAIN, PALETTE[0], "person"),
            byId[KIDS_ID] ?: MhProfile(KIDS_ID, "Kids", ProfileKind.KIDS, PALETTE[5], "kids"),
            byId[GUEST_ID] ?: MhProfile(GUEST_ID, "Guest", ProfileKind.GUEST, PALETTE[7], "bolt"),
            byId[PRIVATE_ID] ?: MhProfile(PRIVATE_ID, "Private", ProfileKind.PRIVATE, PALETTE[2], "heart"),
        )
        val customs = stored.filter { it.kind == ProfileKind.CUSTOM }
        return defaults + customs
    }

    fun byId(id: String): MhProfile? = profiles.firstOrNull { it.id == id }

    fun customCount(): Int = profiles.count { it.kind == ProfileKind.CUSTOM }

    fun canCreateCustom(): Boolean = customCount() < MAX_CUSTOM

    /**
     * Creates a custom profile, or returns null when the limit is reached.
     * The name is trimmed; a blank name is refused.
     */
    fun createCustom(name: String, colourArgb: Long, icon: String): MhProfile? {
        val clean = name.trim()
        if (clean.isEmpty() || !canCreateCustom()) return null
        val profile = MhProfile(
            id = "p-" + UUID.randomUUID().toString().take(12),
            name = clean,
            kind = ProfileKind.CUSTOM,
            colourArgb = colourArgb,
            icon = icon,
            createdAt = System.currentTimeMillis(),
        )
        profiles = profiles + profile
        persist()
        return profile
    }

    /** Renames/recolours a profile. Defaults may be renamed too (Netflix allows it). */
    fun update(id: String, name: String? = null, colourArgb: Long? = null, icon: String? = null) {
        profiles = profiles.map { p ->
            if (p.id != id) p else p.copy(
                name = name?.trim()?.takeIf { it.isNotEmpty() } ?: p.name,
                colourArgb = colourArgb ?: p.colourArgb,
                icon = icon ?: p.icon,
            )
        }
        refreshActive()
        persist()
    }

    /**
     * Deletes a custom profile and returns it (so the caller can wipe its
     * scoped data), or null when the profile is a default/Private/Guest —
     * those can never be deleted. Deleting the active profile falls back
     * to MAIN.
     */
    fun delete(id: String): MhProfile? {
        val target = byId(id) ?: return null
        if (!target.deletable) return null
        profiles = profiles.filterNot { it.id == id }
        if (active?.id == id) {
            active = profiles.first { it.kind == ProfileKind.MAIN }
            sp.edit().putString(K_ACTIVE, MAIN_ID).apply()
        }
        persist()
        return target
    }

    // ------------------------------------------------------------------ PIN

    fun isValidPin(pin: String): Boolean = pin.length == 4 && pin.all { it.isDigit() }

    /** Sets (or replaces) a profile's PIN. The UI gates this with the account password. */
    fun setPin(id: String, pin: String): Boolean {
        if (!isValidPin(pin)) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
        profiles = profiles.map { p ->
            if (p.id != id) p else p.copy(pinSalt = salt, pinHash = hashPin(salt, pin))
        }
        refreshActive()
        persist()
        return true
    }

    fun clearPin(id: String) {
        profiles = profiles.map { p ->
            if (p.id != id) p else p.copy(pinSalt = null, pinHash = null)
        }
        refreshActive()
        persist()
    }

    fun verifyPin(id: String, pin: String): Boolean {
        val p = byId(id) ?: return false
        val salt = p.pinSalt ?: return false
        val hash = p.pinHash ?: return false
        return hashPin(salt, pin) == hash
    }

    private fun hashPin(salt: String, pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8)).toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    // ------------------------------------------------------------- entering

    /**
     * Whether [profile] may be entered right now: locked profiles need their
     * PIN first (the UI collects it), and the Private profile additionally
     * needs to have been activated.
     */
    fun needsPin(profile: MhProfile): Boolean =
        profile.locked || profile.kind == ProfileKind.PRIVATE

    /**
     * Activates the Private profile with its first PIN. Only possible once;
     * afterwards the PIN is changed like any other lock.
     */
    fun activatePrivate(pin: String): Boolean {
        if (privateActivated || !isValidPin(pin)) return false
        if (!setPin(PRIVATE_ID, pin)) return false
        privateActivated = true
        sp.edit().putBoolean(K_PRIVATE_ON, true).apply()
        return true
    }

    /** Makes [id] the active profile. The caller has already checked any PIN. */
    fun enter(id: String): MhProfile? {
        val target = byId(id) ?: return null
        active = target
        sp.edit().putString(K_ACTIVE, id).apply()
        return target
    }

    /**
     * The data-scope key for a profile: MAIN keeps the empty key so its
     * stored data keeps today's exact keys; every other profile is prefixed.
     */
    fun scopeKey(profile: MhProfile): String =
        if (profile.kind == ProfileKind.MAIN) "" else "prof:${profile.id}:"

    fun activeScopeKey(): String = active?.let { scopeKey(it) } ?: ""

    // ------------------------------------------------------- watch limits

    fun setDailyLimit(id: String, minutes: Int) {
        profiles = profiles.map { p ->
            if (p.id != id) p else p.copy(dailyLimitMinutes = minutes.coerceAtLeast(0))
        }
        refreshActive()
        persist()
    }

    private fun watchKey(profileId: String): String {
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date())
        return "watch:$profileId:$day"
    }

    /** Seconds watched today under this profile. */
    fun watchSecondsToday(profileId: String): Int =
        if (::sp.isInitialized) sp.getInt(watchKey(profileId), 0) else 0

    fun addWatchSeconds(profileId: String, seconds: Int) {
        if (!::sp.isInitialized || seconds <= 0) return
        val key = watchKey(profileId)
        sp.edit().putInt(key, sp.getInt(key, 0) + seconds).apply()
    }

    /** True when this profile has used up today's limit. */
    fun limitReached(profile: MhProfile): Boolean =
        profile.dailyLimitMinutes > 0 &&
            watchSecondsToday(profile.id) >= profile.dailyLimitMinutes * 60

    private fun refreshActive() {
        val id = active?.id ?: return
        active = profiles.firstOrNull { it.id == id } ?: active
    }

    private fun persist() {
        if (!::sp.isInitialized) return
        sp.edit().putString(K_PROFILES, json.encodeToString(profiles)).apply()
    }
}
