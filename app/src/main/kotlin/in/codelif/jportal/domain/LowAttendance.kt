package `in`.codelif.jportal.domain

data class Reading(val id: String, val name: String, val percent: Double)

data class Verdict(val fresh: List<Reading>, val notified: Set<String>)

object LowAttendance {
    const val MAX_AGE_MS = 7 * 24 * 60 * 60_000L

    fun usable(fetchedAt: Long, now: Long) = now - fetchedAt <= MAX_AGE_MS

    /** [fresh] just dropped below [target]. a subject is forgotten only once it's seen back at or above it */
    fun decide(readings: List<Reading>, target: Int, notified: Set<String>): Verdict {
        val (low, fine) = readings.partition { it.percent < target }
        val fresh = low.filter { it.id !in notified }.sortedBy { it.percent }
        return Verdict(fresh, notified - fine.map { it.id }.toSet() + fresh.map { it.id })
    }
}
