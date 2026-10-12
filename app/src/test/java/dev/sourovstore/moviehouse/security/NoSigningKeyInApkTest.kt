package dev.sourovstore.moviehouse.security

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 1.2.49 (owner, 2026-10-12: someone pulled the app's insides out and showed them to him).
 * The recipe shipped inside the APK keeps the shape of Home for the first frame, but no longer
 * the signing key: that comes only from the gateway, to a signed-in phone. And the player can
 * tell "MovieBox sent only its advert" apart from "no internet".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoSigningKeyInApkTest {

    private fun asset(): JSONObject = JSONObject(
        listOf("../core/src/main/assets/mb_recipe.json", "core/src/main/assets/mb_recipe.json")
            .map { File(it) }.first { it.exists() }.readText()
    )

    @Test
    fun `the shipped recipe carries no signing key`() {
        val j = asset()
        for (block in listOf("mobile", "tv")) {
            assertTrue("$block block still there (decoy rules, hosts)", j.has(block))
            assertTrue("$block signKey must be empty in the APK", j.getJSONObject(block).optString("signKey").isBlank())
            assertFalse("a key-less block is never used", MovieBoxMobile.Cfg(j.getJSONObject(block)).usable)
        }
        assertTrue("the Home shape is still shipped", j.getJSONArray("tabs").length() > 0 && j.getJSONArray("rails").length() > 0)
    }

    @Test
    fun `the advert is remembered for the resolve that just failed, and forgotten after`() {
        val cfg = MovieBoxMobile.Cfg(asset().getJSONObject("mobile"))
        assertTrue(MovieBoxMobile.isDecoy("https://macdn.aoneroom.com/other/2026/10/10/80da52722ee7de7a4303290af6783424.mp4", cfg))
        val at = MovieBoxMobile.lastDecoyAt
        assertTrue(MovieBoxMobile.decoySeenRecently(now = at + 10_000))
        assertFalse(MovieBoxMobile.decoySeenRecently(now = at + 10 * 60_000))
    }
}
