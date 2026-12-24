package `in`.codelif.jportal.feature.academics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import `in`.codelif.jportal.data.Repository
import `in`.codelif.jportal.data.Resource
import `in`.codelif.ktjiit.model.GradeEntry
import `in`.codelif.ktjiit.model.SemesterResult
import `in`.codelif.ktjiit.model.SubjectFaculty

/** one semester as the academics tab sees it, stitched from results, grade cards and registrations */
data class SemesterInfo(
    val code: String,
    val number: Int?,
    val result: SemesterResult?,
    val grades: List<GradeEntry>,
    val subjects: List<SubjectInfo>,
    val current: Boolean,
    val isGradeCardComplete: Boolean? = null,
) {
    val partial: Boolean get() = isGradeCardComplete == false && grades.isNotEmpty()
}

/** a registered subject, its L/T/P rows folded into one */
data class SubjectInfo(
    val semesterCode: String,
    val code: String,
    val name: String,
    val credits: Double,
    /** component letter to teacher, in L, T, P order */
    val teachers: List<Pair<String, String>>,
    val audit: Boolean,
    val grade: String?,
) {
    val lab: Boolean get() = teachers.isNotEmpty() && teachers.all { it.first == "P" }
}

class Academics(
    val semesters: List<SemesterInfo>,
    val results: Resource<List<SemesterResult>>,
    val currentCode: String?,
    /** true while any of the lists behind this are still on their way with nothing cached */
    val loading: Boolean,
    /** forces every store behind this */
    val refresh: () -> Unit,
) {
    fun semester(code: String) = semesters.firstOrNull { it.code == code }
}

private fun fold(semesterCode: String, rows: List<SubjectFaculty>, grades: List<GradeEntry>): List<SubjectInfo> =
    rows.groupBy { it.code }.map { (code, parts) ->
        val order = listOf("L", "T", "P")
        SubjectInfo(
            semesterCode = semesterCode,
            code = code,
            name = parts.first().name,
            credits = parts.maxOf { it.credits },
            teachers = parts.filter { it.facultyName.isNotBlank() }.sortedBy { order.indexOf(it.component).let { i -> if (i < 0) 9 else i } }
                .map { it.component to it.facultyName }.distinct(),
            audit = parts.any { it.isAudit },
            grade = grades.firstOrNull { it.code == code }?.grade?.takeIf { it.isNotBlank() },
        )
    }

/** where a regular term sits in time: 2025EVESEM (january) comes right before 2025ODDSEM (july). summer terms get no number */
private val TERM = Regex("""(\d{4})(ODD|EVE|EVEN)SEM""")

fun term(code: String): Int? {
    val m = TERM.find(code.uppercase()) ?: return null
    return m.groupValues[1].toInt() * 2 + if (m.groupValues[2] == "ODD") 1 else 0
}

private val SUMMER = Regex("""(\d{4})(?:SUM|SUMMER)SEM""", RegexOption.IGNORE_CASE)

internal fun List<SemesterInfo>.gradeCards(): List<SemesterInfo> =
    filter { it.result != null || it.grades.isNotEmpty() }.sortedByDescending { semester ->
        // leave a slot between even and odd for summer without numbering it
        term(semester.code)?.let { it * 2 }
            ?: SUMMER.find(semester.code)?.let { it.groupValues[1].toInt() * 4 + 1 }
    }

internal fun semesters(
    results: List<SemesterResult>,
    grades: Map<String, List<GradeEntry>>,
    rows: Map<String, List<SubjectFaculty>>,
    currentCode: String?,
    currentNumber: String,
    gradeCardCompleteness: Map<String, Boolean?> = emptyMap(),
): List<SemesterInfo> {
    val byNumber = results.associateBy { it.semester }
    // the grade card's stynumber is just today's semester on every card, so count terms back from the current one instead
    val anchor = currentCode?.let(::term)
    val anchorNumber = currentNumber.toIntOrNull()
    fun numberOf(code: String): Int? {
        val t = term(code) ?: return null
        return if (anchor != null && anchorNumber != null) (anchorNumber - (anchor - t)).takeIf { it > 0 } else null
    }
    val codes = (listOfNotNull(currentCode) + rows.keys + grades.keys + gradeCardCompleteness.keys).distinct()
    return codes.map { code ->
        val g = grades[code].orEmpty().filter { it.grade.isNotBlank() }
        val number = numberOf(code)
        SemesterInfo(
            code = code,
            number = number,
            result = number?.let { byNumber[it] },
            grades = g,
            subjects = fold(code, rows[code].orEmpty(), g),
            current = code == currentCode,
            isGradeCardComplete = gradeCardCompleteness[code],
        )
    }.sortedWith(compareByDescending<SemesterInfo> { it.current }.thenByDescending { term(it.code) ?: 0 })
}

/**
 * everything the academics tab and the grade card page need. every grade card
 * is fetched so the subject list can show grades, they're small and cached
 * for half a day.
 */
@Composable
fun rememberAcademics(repo: Repository): Academics {
    val meta by repo.attendanceMeta.state.collectAsState()
    val currentNumber = meta.data?.header?.semesterNumber.orEmpty()
    val currentCode = meta.data?.semesters?.firstOrNull()?.code
    val resultsStore = remember(currentNumber) { repo.results(currentNumber) }
    val results by resultsStore.state.collectAsState()
    val gradeSems by repo.gradeSemesters.state.collectAsState()
    val subjSems by repo.subjectSemesters.state.collectAsState()
    LaunchedEffect(currentNumber) {
        repo.attendanceMeta.refresh()
        if (currentNumber.isNotEmpty()) resultsStore.refresh()
        repo.gradeSemesters.refresh()
        repo.subjectSemesters.refresh()
    }

    val gradeStores = gradeSems.data.orEmpty().map { s -> key("gcs", s.id) { remember { repo.gradeCard(s) } } }
    val regStores = subjSems.data.orEmpty().map { s -> key("rss", s.id) { remember { repo.subjects(s) } } }
    val cards = gradeSems.data.orEmpty().associate { s ->
        s.code to key("gc", s.id) {
            val st = remember { repo.gradeCard(s) }
            LaunchedEffect(st) { st.refresh() }
            st.state.collectAsState().value
        }
    }
    val regs = subjSems.data.orEmpty().associate { s ->
        s.code to key("rs", s.id) {
            val st = remember { repo.subjects(s) }
            LaunchedEffect(st) { st.refresh() }
            st.state.collectAsState().value
        }
    }

    // the subjects tab recomposes on every keystroke, folding every semester again each time was most of the typing lag
    val grades = cards.mapValues { it.value.data?.entries.orEmpty() }
    val rows = regs.mapValues { it.value.data?.rows.orEmpty() }
    val completeness = gradeSems.data.orEmpty().associate { it.code to it.isGradeCardComplete }
    val semesters = remember(results.data, grades, rows, currentCode, currentNumber, completeness) {
        semesters(results.data.orEmpty(), grades, rows, currentCode, currentNumber, completeness)
    }

    val loading = listOf(meta, gradeSems, subjSems).any { it.data == null && it.error == null } ||
        (regs.values + cards.values).any { it.data == null && it.error == null }
    val refresh = {
        repo.attendanceMeta.refresh(force = true)
        resultsStore.refresh(force = true)
        repo.gradeSemesters.refresh(force = true)
        repo.subjectSemesters.refresh(force = true)
        (gradeStores + regStores).forEach { it.refresh(force = true) }
        Unit
    }
    return Academics(semesters, results, currentCode, loading, refresh)
}
