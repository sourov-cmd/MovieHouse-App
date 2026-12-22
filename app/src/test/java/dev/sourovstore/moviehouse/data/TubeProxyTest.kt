package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Flow's Network rules, checked directly: local hosts stay direct,
 * a proxy is usable only when on, named and ported, a VPN pauses it
 * only when asked, and the stream-client pick leads our ladder
 * without repeating itself or leaking web clients where Flow
 * skips them.
 */
class TubeProxyTest {

    @Test
    fun `local hosts stay direct, remote hosts do not`() {
        for (host in listOf(
            "localhost", "printer.local", "::1", "[::1]",
            "fe80::1", "fd00::1", "fc12:3456::1",
            "10.0.0.5", "127.0.0.1", "169.254.1.2",
            "172.16.0.9", "172.31.255.1", "192.168.1.1",
        )) {
            assertTrue(host, TubeProxy.isLocalHost(host))
        }
        for (host in listOf(
            "www.youtube.com", "8.8.8.8", "172.32.0.1",
            "192.169.1.1", "11.0.0.1", "example.local.com",
        )) {
            assertFalse(host, TubeProxy.isLocalHost(host))
        }
    }

    @Test
    fun `usable needs enabled, host and a real port`() {
        assertFalse(TubeProxyConfig().usable)
        assertFalse(
            TubeProxyConfig(enabled = true, host = " ").usable,
        )
        assertFalse(
            TubeProxyConfig(enabled = true, host = "p", port = 0).usable,
        )
        assertFalse(
            TubeProxyConfig(enabled = true, host = "p", port = 65536)
                .usable,
        )
        assertTrue(
            TubeProxyConfig(enabled = true, host = "p", port = 8080)
                .usable,
        )
    }

    @Test
    fun `vpn pauses only when skip on vpn stands`() {
        val plain = TubeProxyConfig(enabled = true, host = "p")
        assertTrue(plain.effective(vpnActive = true))
        assertFalse(plain.pausedByVpn(vpnActive = true))
        val skipping = plain.copy(bypassOnVpn = true)
        assertTrue(skipping.effective(vpnActive = false))
        assertFalse(skipping.effective(vpnActive = true))
        assertTrue(skipping.pausedByVpn(vpnActive = true))
    }

    @Test
    fun `automatic keeps our ladder, picks lead without repeats`() {
        val vrBuilds = listOf(
            "ANDROID_VR", "ANDROID_VR_1_61_48",
            "ANDROID_VR_NO_AUTH", "ANDROID_VR_1_43_32",
        )
        val base = listOf("VISIONOS") + vrBuilds +
            listOf("IOS", "MOBILE")
        assertEquals(base, TubeStreamClient.AUTOMATIC.ladderNames(true))
        assertEquals(
            base,
            TubeStreamClient.VISIONOS.ladderNames(true),
        )
        assertEquals(
            vrBuilds + listOf("VISIONOS", "IOS", "MOBILE"),
            TubeStreamClient.ANDROID_VR.ladderNames(true),
        )
        assertEquals(
            listOf("TVHTML5") + base,
            TubeStreamClient.TV.ladderNames(true),
        )
        assertEquals(
            listOf("VISIONOS_1_06") + base,
            TubeStreamClient.VISIONOS_EXPERIMENTAL.ladderNames(true),
        )
    }

    @Test
    fun `web clients are asked only where they can play`() {
        val vrBuilds = listOf(
            "ANDROID_VR", "ANDROID_VR_1_61_48",
            "ANDROID_VR_NO_AUTH", "ANDROID_VR_1_43_32",
        )
        val base = listOf("VISIONOS") + vrBuilds +
            listOf("IOS", "MOBILE")
        assertEquals(
            listOf("MWEB") + base,
            TubeStreamClient.MOBILE_WEB.ladderNames(includeWeb = true),
        )
        assertEquals(
            base,
            TubeStreamClient.MOBILE_WEB.ladderNames(includeWeb = false),
        )
        assertEquals(
            base,
            TubeStreamClient.WEB.ladderNames(includeWeb = false),
        )
    }

    @Test
    fun `unknown stream client key falls back to automatic`() {
        assertEquals(
            TubeStreamClient.AUTOMATIC, TubeStreamClient.fromKey("nope"),
        )
        assertEquals(
            TubeStreamClient.TV_SIMPLY, TubeStreamClient.fromKey("tv_simply"),
        )
    }
}
