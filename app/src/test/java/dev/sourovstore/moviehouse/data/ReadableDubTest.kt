package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The audio sheet prints what the library says — except where the library sent a code.
 *
 * Measured 2026-09-27 on Unabomber: their own `dubs` list carries `lanName` "esla dub"
 * with `lanCode` "esla", and "ptbr dub" with "ptbr". Every other row is a real name.
 */
class ReadableDubTest {

    @Test fun `a real name is never touched`() {
        assertEquals("Hindi dub", MovieBoxMobile.readableDub("Hindi dub", "hi"))
        assertEquals("Original Audio", MovieBoxMobile.readableDub("Original Audio", "en"))
        assertEquals("Tamil dub", MovieBoxMobile.readableDub("Tamil dub", "ta"))
        assertEquals("Filipino dub", MovieBoxMobile.readableDub("Filipino dub", "fil"))
    }

    @Test fun `a bare code becomes a name`() {
        assertEquals("Spanish (Latin America) dub", MovieBoxMobile.readableDub("esla dub", "esla"))
        assertEquals("Portuguese (Brazil) dub", MovieBoxMobile.readableDub("ptbr dub", "ptbr"))
    }

    @Test fun `an unknown code is left exactly as it arrived`() {
        assertEquals("xyz dub", MovieBoxMobile.readableDub("xyz dub", "xyz"))
        assertEquals("", MovieBoxMobile.readableDub("", ""))
    }
}
