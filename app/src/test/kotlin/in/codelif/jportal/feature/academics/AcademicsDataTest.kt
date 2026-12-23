package `in`.codelif.jportal.feature.academics

import `in`.codelif.ktjiit.model.GradeEntry
import `in`.codelif.ktjiit.model.SemesterResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AcademicsDataTest {
    @Test
    fun `partial grades remain visible without a semester result`() {
        val grade = GradeEntry(code = "TEST101", name = "TEST SUBJECT", grade = "A+", credits = 2.0)
        val data = semesters(
            results = emptyList(),
            grades = mapOf("2026ODDSEM" to listOf(grade)),
            rows = emptyMap(),
            currentCode = "2026ODDSEM",
            currentNumber = "5",
            gradeCardCompleteness = mapOf("2026ODDSEM" to false),
        )
        val semester = data.single()
        assertEquals(5, semester.number)
        assertEquals(listOf(grade), semester.grades)
        assertEquals(false, semester.isGradeCardComplete)
        assertNull(semester.result)
        assertTrue(semester.current)
    }

    @Test
    fun `partial candidate exists even before grades or registrations arrive`() {
        val data = semesters(
            results = emptyList(),
            grades = emptyMap(),
            rows = emptyMap(),
            currentCode = null,
            currentNumber = "",
            gradeCardCompleteness = mapOf("2026ODDSEM" to false),
        )
        val semester = data.single()
        assertEquals("2026ODDSEM", semester.code)
        assertEquals(false, semester.isGradeCardComplete)
        assertTrue(semester.grades.isEmpty())
        assertNull(semester.result)
    }

    @Test
    fun `official grades keep their published result separate from partial grades`() {
        val result = SemesterResult(4, sgpa = 8.5, cgpa = 8.0)
        val data = semesters(
            results = listOf(result),
            grades = mapOf("2026EVESEM" to listOf(GradeEntry(grade = "A"))),
            rows = emptyMap(),
            currentCode = "2026ODDSEM",
            currentNumber = "5",
            gradeCardCompleteness = mapOf("2026ODDSEM" to false, "2026EVESEM" to true),
        )
        val current = data.first()
        assertNull(current.result)
        assertEquals(false, current.isGradeCardComplete)
        val previous = data.last()
        assertEquals(result, previous.result)
        assertEquals(true, previous.isGradeCardComplete)
        assertFalse(previous.current)
    }

    @Test
    fun `semester without grade card metadata has unknown completeness`() {
        val data = semesters(emptyList(), emptyMap(), emptyMap(), "2026ODDSEM", "5")
        assertNull(data.single().isGradeCardComplete)
    }
}
