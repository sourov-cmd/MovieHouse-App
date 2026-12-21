package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The MH Tube backup file, checked directly: every value type
 * survives the round trip, secrets never enter the file, and a
 * file that is not ours is refused.
 */
class TubeBackupTest {

    @Test
    fun `every value type survives the round trip`() {
        val snapshot = mapOf(
            "mh_tube_settings" to mapOf<String, Any>(
                "quality" to "720p",
                "loop_shorts" to true,
                "columns" to 2,
                "last_opened" to 1234567890123L,
                "speed" to 1.25f,
            ),
            "mh_tube_follows" to mapOf<String, Any>(
                "ids" to setOf("UCa", "UCb"),
            ),
        )
        val back = TubeBackup.decode(TubeBackup.encode(snapshot, 42L))
        assertEquals(snapshot, back)
    }

    @Test
    fun `secrets never enter the file and never restore`() {
        val snapshot = mapOf(
            "mh_tube_settings" to mapOf<String, Any>(
                "quality" to "720p",
                "network_proxy_password" to "sealed-value",
                "listenbrainz_token" to "tok",
                "lastfm_secret" to "sec",
                "lastfm_session" to "ses",
                "translation_api_key" to "key",
                "scrobble_webhook" to "https://example.invalid/hook",
                "download_location_tree" to "content://tree",
            ),
        )
        val text = TubeBackup.encode(snapshot, 42L)
        assertFalse("sealed-value" in text)
        assertFalse("tok" in text)
        val back = TubeBackup.decode(text)
        assertEquals(
            mapOf("quality" to "720p"),
            back?.get("mh_tube_settings"),
        )
    }

    @Test
    fun `secret keys are named by their words`() {
        assertTrue(TubeBackup.isExcludedKey("network_proxy_password"))
        assertTrue(TubeBackup.isExcludedKey("listenbrainz_token"))
        assertTrue(TubeBackup.isExcludedKey("download_location_name"))
        assertFalse(TubeBackup.isExcludedKey("preferred_quality"))
        assertFalse(TubeBackup.isExcludedKey("app_lock_enabled"))
    }

    @Test
    fun `another app or version is refused`() {
        assertNull(TubeBackup.decode("""{"app":"flow","version":1,"prefs":{}}"""))
        assertNull(TubeBackup.decode("""{"app":"mh_tube","version":99,"prefs":{}}"""))
        assertNull(TubeBackup.decode("not json"))
        assertNull(TubeBackup.decode("""{"app":"mh_tube","version":1}"""))
    }

    @Test
    fun `unknown stores inside the file are dropped`() {
        val text = """{"app":"mh_tube","version":1,"prefs":""" +
            """{"mh_tube_settings":{"quality":{"t":"s","v":"480p"}},""" +
            """"someone_elses":{"x":{"t":"s","v":"y"}}}}"""
        val back = TubeBackup.decode(text)
        assertEquals(setOf("mh_tube_settings"), back?.keys)
    }

    @Test
    fun `engine and music files hold only their own stores`() {
        val snapshot = mapOf(
            "mh_tube_settings" to mapOf<String, Any>("quality" to "720p"),
            "mh_tube_interest" to mapOf<String, Any>("marks" to setOf("A\u00011")),
            "mh_tube_music_saves" to mapOf<String, Any>("liked" to "song1"),
        )
        val engine = TubeBackup.encodeKind(
            snapshot, TubeBackup.KIND_ENGINE, 42L,
        )
        assertEquals(
            setOf("mh_tube_interest"),
            TubeBackup.decodeKind(engine, TubeBackup.KIND_ENGINE)?.keys,
        )
        assertNull(TubeBackup.decodeKind(engine, TubeBackup.KIND_APP_DATA))
        assertNull(TubeBackup.decodeKind(engine, TubeBackup.KIND_MUSIC))
        val music = TubeBackup.encodeKind(
            snapshot, TubeBackup.KIND_MUSIC, 42L,
        )
        assertEquals(
            setOf("mh_tube_music_saves"),
            TubeBackup.decodeKind(music, TubeBackup.KIND_MUSIC)?.keys,
        )
        // A pre-kind app-data file still reads as app data only.
        val old = TubeBackup.encode(snapshot, 42L)
        assertEquals(
            snapshot.keys,
            TubeBackup.decodeKind(old, TubeBackup.KIND_APP_DATA)?.keys,
        )
        assertNull(TubeBackup.decodeKind(old, TubeBackup.KIND_ENGINE))
    }

    @Test
    fun `master zip round trips every leg`() {
        val snapshot = mapOf(
            "mh_tube_settings" to mapOf<String, Any>("quality" to "720p"),
            "mh_tube_interest" to mapOf<String, Any>("marks" to setOf("A\u00011")),
            "mh_tube_music_saves" to mapOf<String, Any>("liked" to "song1"),
        )
        val back = TubeBackup.decodeMaster(
            TubeBackup.encodeMaster(snapshot, 42L),
        )
        assertEquals(snapshot, back)
        assertNull(TubeBackup.decodeMaster("not a zip".toByteArray()))
    }
}
