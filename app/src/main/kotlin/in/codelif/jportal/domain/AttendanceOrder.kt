package `in`.codelif.jportal.domain

import `in`.codelif.jportal.feature.attendance.SubjectLine

enum class SortMode { Portal, Name, LowToHigh, HighToLow, ClassesNeeded }

/** subjects without numbers go last in every mode, ties keep the portal's order */
fun List<SubjectLine>.ordered(mode: SortMode, target: Int): List<SubjectLine> {
    val (started, blank) = partition { it.started }
    val sorted = when (mode) {
        SortMode.Portal -> started
        SortMode.Name -> started.sortedBy { it.subject.name.lowercase() }
        SortMode.LowToHigh -> started.sortedBy { it.percent }
        SortMode.HighToLow -> started.sortedByDescending { it.percent }
        // -1 puts a subject with no counts behind every counted one
        SortMode.ClassesNeeded -> started.sortedByDescending { it.tally?.mustAttend(target) ?: -1 }
    }
    return sorted + blank
}