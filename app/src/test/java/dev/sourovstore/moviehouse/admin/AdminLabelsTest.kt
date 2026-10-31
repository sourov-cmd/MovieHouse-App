package dev.sourovstore.moviehouse.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The admin panel's labels (audit 2026-10-12): every build has a name, dates never collide, averages use real days. */
class AdminLabelsTest {
    @Test fun everyPhoneBuildHasItsName() {
        assertEquals("1.0.3", phoneVersionName(5))
        assertEquals("1.0.9", phoneVersionName(11))
        assertEquals("1.1.0", phoneVersionName(12))
        assertEquals("1.1.9", phoneVersionName(21))
        assertEquals("1.2.0", phoneVersionName(22))
        assertEquals("1.2.4", phoneVersionName(26))
        assertEquals("1.2.43", phoneVersionName(65))
        assertEquals("1.2.47", phoneVersionName(69))
        assertEquals("1.2.48", phoneVersionName(70))
        assertNull(phoneVersionName(0))
        assertEquals("Phone 1.2.4 (26)", versionLabel("android", 26))
    }

    @Test fun tvBuilds() {
        assertEquals("1.0.0", tvVersionName(1)); assertEquals("1.1.0", tvVersionName(2)); assertEquals("1.2.0", tvVersionName(3))
        assertEquals("1.2.6", tvVersionName(9)); assertEquals("1.2.7", tvVersionName(10))
        assertEquals("TV 1.2.7 (10)", versionLabel("tv", 10))
    }

    @Test fun labelsCountBackFromTheNewestBar() {
        val shown = (0 until 30).filter { showLabel(it, 30, 7) }
        assertEquals(listOf(1, 8, 15, 22, 29), shown)
        assertEquals(listOf(0, 1, 2, 3), (0 until 4).filter { showLabel(it, 4, labelStep(4)) })
    }

    @Test fun chartsStartOnTheFirstRecordedDay() {
        val days = listOf("2026-10-07", "2026-10-08", "2026-10-09", "2026-10-10")
        assertEquals(listOf("2026-10-09", "2026-10-10"), daysWithData(days, "2026-10-09") { it })
        assertEquals(days, daysWithData(days, null) { it })
        assertEquals(days, daysWithData(days, "2026-09-01") { it })
    }
}
