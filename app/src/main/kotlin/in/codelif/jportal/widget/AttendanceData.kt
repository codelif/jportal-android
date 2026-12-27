package `in`.codelif.jportal.widget

import `in`.codelif.jportal.AppGraph
import `in`.codelif.jportal.data.Cache
import `in`.codelif.jportal.domain.AttendanceMath
import `in`.codelif.jportal.domain.Tally
import `in`.codelif.jportal.feature.attendance.titleCase
import `in`.codelif.ktjiit.http.Transport
import `in`.codelif.ktjiit.model.AttendanceDetail
import `in`.codelif.ktjiit.model.AttendanceMeta
import `in`.codelif.ktjiit.model.DailyAttendance
import kotlinx.serialization.SerializationException

internal data class Subject(val name: String, val percent: Double, val tally: Tally?)

internal data class AttendanceData(
    val target: Int,
    val subjects: List<Subject>,
    private val incomplete: Boolean = false,
) {
    // never present a partial semester as the overall percentage
    val overall = if (incomplete || subjects.any { it.tally == null }) null else {
        val counts = subjects.mapNotNull { it.tally }
        Tally(counts.sumOf { it.attended }, counts.sumOf { it.total }).takeIf { it.total > 0 }
    }
    val below = subjects.filter { it.percent < target }.sortedBy { it.percent }
}

private inline fun <reified T> Cache.Entry.decode(): T? {
    return try {
        Transport.json.decodeFromString<T>(json)
    } catch (_: SerializationException) {
        null
    }
}

internal fun AppGraph.cachedAttendance(): AttendanceData? {
    if (sessions.session == null) return null
    val semesters = cache.get("att_meta")?.decode<AttendanceMeta>()?.semesters ?: return null
    val sem = semesters.firstOrNull { it.code == prefs.semesterState.value } ?: semesters.firstOrNull() ?: return null
    val entry = cache.get("att:${sem.id}") ?: return null
    val detail = entry.decode<AttendanceDetail>() ?: return null
    var incomplete = false
    val subjects = detail.subjects.mapNotNull { subject ->
        // unchanged percentages can still hide new classes
        val daily = cache.get("daily:${sem.id}:${subject.subjectId}")
            ?.takeIf { it.fetchedAt >= entry.fetchedAt }
            ?.decode<DailyAttendance>()
        val reported = subject.percent?.takeIf { it.isFinite() }
        if (daily == null) incomplete = true
        val tally = daily?.let { AttendanceMath.tally(it.classes) }?.takeIf { it.total > 0 }
        val percent = reported ?: tally?.percent ?: return@mapNotNull null
        // only a current empty list rules out a real 0%
        if (percent == 0.0 && daily?.classes?.isEmpty() == true) return@mapNotNull null
        Subject(subject.name.titleCase(), percent, tally)
    }
    return AttendanceData(prefs.targetState.value, subjects, incomplete)
}
