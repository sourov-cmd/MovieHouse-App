package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The live QR/LAN sync core, checked directly — no Android, no socket:
 * the pairing payload, the check code, the handshake and the seal/open
 * round-trip are pure JCE, so the tests run on the plain JUnit runner.
 * The socket and camera around them are the Sync screen's, proved live.
 */
class TubeLanSyncTest {

    private val token = "0123456789abcdef0123456789abcdef"

    @Test
    fun `a pairing round-trips through the QR text`() {
        val pairing = TubeLanPairing("192.168.1.20", 51234, token, "Pixel 8 Pro")
        val decoded = TubeLanSync.decodePairing(TubeLanSync.encodePairing(pairing))
        assertEquals(pairing, decoded)
    }

    @Test
    fun `a pairing outside the local network is refused`() {
        assertNull(
            TubeLanSync.decodePairing(
                "mhtube://sync/1?h=8.8.8.8&p=51234&t=$token&n=Phone",
            ),
        )
        assertNull(
            TubeLanSync.decodePairing(
                "mhtube://sync/1?h=127.0.0.1&p=51234&t=$token&n=Phone",
            ),
        )
        assertTrue(TubeLanSync.isLocalIpv4("10.0.0.5"))
        assertTrue(TubeLanSync.isLocalIpv4("172.16.0.5"))
        assertTrue(TubeLanSync.isLocalIpv4("172.31.255.1"))
        assertTrue(!TubeLanSync.isLocalIpv4("172.32.0.5"))
        assertTrue(TubeLanSync.isLocalIpv4("169.254.1.2"))
        assertTrue(!TubeLanSync.isLocalIpv4("192.168.1"))
        assertTrue(!TubeLanSync.isLocalIpv4("192.168.1.999"))
    }

    @Test
    fun `a broken pairing is refused`() {
        assertNull(TubeLanSync.decodePairing("https://example.com/sync"))
        assertNull(
            TubeLanSync.decodePairing(
                "mhtube://sync/1?h=192.168.1.20&p=80&t=$token&n=Phone",
            ),
        )
        assertNull(
            TubeLanSync.decodePairing(
                "mhtube://sync/1?h=192.168.1.20&p=51234&t=short&n=Phone",
            ),
        )
        assertNull(TubeLanSync.decodePairing(""))
    }

    @Test
    fun `the check code is six digits and follows the token`() {
        val code = TubeLanSync.checkCode(token)
        assertEquals(7, code.length)
        assertEquals(' ', code[3])
        assertTrue(code.removeRange(3, 4).all { it.isDigit() })
        assertEquals(code, TubeLanSync.checkCode(token))
        assertNotEquals(code, TubeLanSync.checkCode(TubeLanSync.newToken()))
        assertEquals(32, TubeLanSync.newToken().length)
    }

    @Test
    fun `both sides seal and open each other's backup`() {
        val host = TubeLanHandshake(token, TubeLanDirection.HOST)
        val guest = TubeLanHandshake(token, TubeLanDirection.GUEST)
        val hostSession = host.complete(guest.publicKeyHex)!!
        val guestSession = guest.complete(host.publicKeyHex)!!

        val backupJson = TubeLanSync.encodeBackupMessage("{\"app\":\"mh-tube-sync\"}\n")
        val fromGuest = guestSession.seal(backupJson)
        assertEquals(backupJson, hostSession.open(fromGuest))
        val message = TubeLanSync.decodeMessage(hostSession.open(fromGuest)!!)
        assertTrue(message is TubeLanMessage.Backup)

        val fromHost = hostSession.seal(TubeLanSync.encodeDeclinedMessage())
        assertEquals(
            TubeLanMessage.Declined,
            TubeLanSync.decodeMessage(guestSession.open(fromHost)!!),
        )
    }

    @Test
    fun `a device that never saw the QR cannot open the backup`() {
        val host = TubeLanHandshake(token, TubeLanDirection.HOST)
        val guest = TubeLanHandshake(token, TubeLanDirection.GUEST)
        val stranger = TubeLanHandshake(
            "ffffffffffffffffffffffffffffffff",
            TubeLanDirection.GUEST,
        )
        val hostSession = host.complete(guest.publicKeyHex)!!
        // The stranger completes the handshake with the host's public key
        // but derives with the wrong token — its sealed backup must fail.
        val strangerSession = stranger.complete(host.publicKeyHex)!!
        val sealed = strangerSession.seal(TubeLanSync.encodeBackupMessage("{}"))
        assertNull(hostSession.open(sealed))
    }

    @Test
    fun `a tampered or reflected message does not open`() {
        val host = TubeLanHandshake(token, TubeLanDirection.HOST)
        val guest = TubeLanHandshake(token, TubeLanDirection.GUEST)
        val hostSession = host.complete(guest.publicKeyHex)!!
        val guestSession = guest.complete(host.publicKeyHex)!!
        val sealed = guestSession.seal("hello")
        // Reflected back at its own sender.
        assertNull(guestSession.open(sealed))
        // One hex digit of the ciphertext changed.
        val parts = sealed.split('.').toMutableList()
        val ct = parts[2]
        parts[2] = (if (ct[0] == '0') '1' else '0') + ct.substring(1)
        assertNull(hostSession.open(parts.joinToString(".")))
        assertNull(hostSession.open("v1.not.hex.at.all"))
        assertNull(hostSession.open(""))
    }

    @Test
    fun `a hello round-trips and a broken one is refused`() {
        val handshake = TubeLanHandshake(token, TubeLanDirection.GUEST)
        val hello = TubeLanHello("Galaxy Tab", handshake.publicKeyHex)
        assertEquals(hello, TubeLanSync.decodeHello(TubeLanSync.encodeHello(hello)))
        assertNull(TubeLanSync.decodeHello("{\"type\":\"hello\",\"pub\":\"zz\"}"))
        assertNull(TubeLanSync.decodeHello("not json"))
        assertNull(TubeLanSync.decodeMessage("{\"type\":\"surprise\"}"))
    }
}
