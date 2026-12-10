package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The onboarding topic rules, checked directly — no Android, no network:
 * the catalogue and its pick rules are pure logic, so the tests run on
 * the plain JUnit runner.
 */
class TubeOnboardingTest {

    @Test
    fun `first run needs three picks, editing may save any number`() {
        assertFalse(TubeTopics.canContinue(0, editing = false))
        assertFalse(TubeTopics.canContinue(2, editing = false))
        assertTrue(TubeTopics.canContinue(3, editing = false))
        assertTrue(TubeTopics.canContinue(0, editing = true))
        assertTrue(TubeTopics.canContinue(1, editing = true))
    }

    @Test
    fun `stored names decode back and unknown names are dropped`() {
        assertEquals(
            setOf(TubeTopic.CRICKET, TubeTopic.MUSIC),
            TubeTopics.decode(listOf("MUSIC", "CRICKET", "NOT_A_TOPIC", "")),
        )
        assertEquals(emptySet<TubeTopic>(), TubeTopics.decode(emptyList()))
    }

    @Test
    fun `picks come back in catalogue order however they were picked`() {
        assertEquals(
            listOf(TubeTopic.MOVIES, TubeTopic.CRICKET, TubeTopic.COOKING),
            TubeTopics.inOrder(setOf(TubeTopic.COOKING, TubeTopic.MOVIES, TubeTopic.CRICKET)),
        )
    }

    @Test
    fun `every topic carries a label and a query, and sections cover the catalogue`() {
        for (topic in TubeTopic.entries) {
            assertTrue(topic.label.isNotBlank())
            assertTrue(topic.query.isNotBlank())
        }
        val sectioned = TubeTopics.sections.flatMap { it.second }
        assertEquals(TubeTopic.entries.toList(), sectioned)
        // No two topics ask YouTube the same thing.
        assertEquals(
            TubeTopic.entries.size,
            TubeTopic.entries.map { it.query }.toSet().size,
        )
    }
}
