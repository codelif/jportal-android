package `in`.codelif.jportal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LowAttendanceTest {
    private fun r(id: String, percent: Double) = Reading(id, id, percent)
    private fun ids(v: Verdict) = v.fresh.map { it.id }

    @Test
    fun onlyBelowTargetLowestFirst() {
        val v = LowAttendance.decide(listOf(r("a", 74.9), r("b", 75.0), r("c", 40.0)), 75, emptySet())
        assertEquals(listOf("c", "a"), ids(v))
        assertEquals(setOf("a", "c"), v.notified)
    }

    @Test
    fun sameSubjectStaysQuiet() {
        val v = LowAttendance.decide(listOf(r("a", 60.0)), 75, setOf("a"))
        assertTrue(v.fresh.isEmpty())
        assertEquals(setOf("a"), v.notified)
    }

    @Test
    fun recoveryRearms() {
        val up = LowAttendance.decide(listOf(r("a", 80.0)), 75, setOf("a"))
        assertTrue(up.notified.isEmpty())
        assertEquals(listOf("a"), ids(LowAttendance.decide(listOf(r("a", 70.0)), 75, up.notified)))
    }

    @Test
    fun missingSubjectIsRemembered() {
        assertEquals(setOf("a"), LowAttendance.decide(emptyList(), 75, setOf("a")).notified)
    }

    @Test
    fun weekOldDataIsTheLimit() {
        assertTrue(LowAttendance.usable(0, LowAttendance.MAX_AGE_MS))
        assertFalse(LowAttendance.usable(0, LowAttendance.MAX_AGE_MS + 1))
    }
}
