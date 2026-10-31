package dev.sourovstore.moviehouse.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminSystemTest {
    @Test fun refillOnThePhonesClock() {
        assertEquals("06:28", AdminSystem.refillLocal("00:28", 360))
        assertEquals("23:30", AdminSystem.refillLocal("01:30", -120))
        assertEquals("00:10", AdminSystem.refillLocal("23:40", 30))
        assertNull(AdminSystem.refillLocal(null, 360))
        assertNull(AdminSystem.refillLocal("soon", 360))
    }

    @Test fun countdownText() {
        assertEquals("now", AdminSystem.inText(0))
        assertEquals("22h 51m", AdminSystem.inText(82_268_637))
        assertEquals("1m", AdminSystem.inText(10_000))
    }

    @Test fun quietSource() {
        val now = 1_793_409_146L
        assertTrue(AdminSystem.quiet(LibSource(newestAt = 1_792_829_362), now))
        assertFalse(AdminSystem.quiet(LibSource(newestAt = 1_793_398_923), now))
        assertEquals("6d ago", AdminSystem.agoSec(1_792_829_362, now))
    }

    @Test fun decodesTheLiveAnswers() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
        val mail = json.decodeFromString<MailStatus>(
            """{"ok":true,"mode":0,"off":[],"accounts":[{"slot":5,"from":"no-reply@moviehouse.cyou","key":"…g4dr","creditsLeft":300,"off":false,"refillUtc":"00:28"},{"slot":1,"from":"a@b.c","key":"…x","creditsLeft":0,"off":false,"refillUtc":null}],"totalLeft":597,"reserve":5,"usableSlots":[3,4,5],"nextRefillInMs":82268637,"alert":{"level":"ok","message":""}}"""
        )
        assertEquals(2, mail.accounts.size)
        assertEquals("00:28", mail.accounts[0].refillUtc)
        val lib = json.decodeFromString<LibHealth>(
            """{"ok":true,"build":"mh-lib-2026-10-31-cf2","updatedAt":1793405095,"sources":[{"name":"cinefreak","titles":11107,"playable":3510,"hidden":6137,"dead":1460,"adult":220,"newestAt":1792829362,"touchedAt":1793405095,"new24h":0,"updated24h":652}],"hosts":[{"host":"r2","files":44017}],"at":1793409146}"""
        )
        assertEquals(3510, lib.sources[0].playable)
    }
}
