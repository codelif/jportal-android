package `in`.codelif.jportal.domain

import `in`.codelif.ktjiit.model.ClassRecord
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** attended / total with the target-driven verdicts jportal users know */
data class Tally(val attended: Int, val total: Int) {
    val percent: Double get() = if (total == 0) 0.0 else attended * 100.0 / total

    /** classes you can skip and still sit at or above [target]% */
    fun canMiss(target: Int): Int {
        if (target <= 0 || total == 0) return 0
        return floor((100.0 * attended - target * total) / target).toInt().coerceAtLeast(0)
    }

    /** classes in a row you need to climb back to [target]% */
    fun mustAttend(target: Int): Int {
        if (target >= 100) return if (attended < total) Int.MAX_VALUE else 0
        return ceil((target * total - 100.0 * attended) / (100 - target)).toInt().coerceAtLeast(0)
    }

    /** projected tally after attending and skipping future classes */
    fun simulate(attend: Int, miss: Int): Tally {
        val a = attend.coerceAtLeast(0)
        val m = miss.coerceAtLeast(0)
        return Tally(attended = attended + a, total = total + a + m)
    }

    companion object {
        val ZERO = Tally(0, 0)
    }
}

/** whole number for the screen, never rounded up onto [target]: 74.6 reads 74, not a 75 flagged as short */
fun shownPercent(percent: Double, target: Int): Int {
    val r = percent.roundToInt()
    return if (percent < target && r >= target) r - 1 else r
}

enum class DayMark { Present, Absent, Mixed }

object AttendanceMath {
    /** the portal's rule: every present class over the regular ones, an extra can only help */
    fun tally(classes: List<ClassRecord>) = Tally(classes.count { it.isPresent }, classes.count { !it.isExtra })

    /** counted minus the portal's number, or null when they agree. the portal rounds to one decimal, so only a gap past 0.1 means the rule moved */
    fun drift(server: Double?, classes: List<ClassRecord>): Double? {
        val t = tally(classes)
        if (server == null || t.total == 0) return null
        return (t.percent - server).takeIf { abs(it) > 0.1 }
    }

    /** per day: all present, all absent, or a split day */
    fun calendar(classes: List<ClassRecord>): Map<LocalDate, DayMark> =
        classes.filter { it.date != null }.groupBy { it.date!! }.mapValues { (_, day) ->
            val p = day.count { it.isPresent }
            when (p) {
                day.size -> DayMark.Present
                0 -> DayMark.Absent
                else -> DayMark.Mixed
            }
        }

    /** running percentage after each class, oldest first, for the trend line */
    fun trend(classes: List<ClassRecord>): List<Pair<LocalDate, Double>> {
        val sorted = classes.filter { it.date != null }.sortedWith(compareBy({ it.date }, { it.start }))
        var present = 0
        var regular = 0
        return sorted.mapNotNull { c ->
            if (c.isPresent) present++
            if (!c.isExtra) regular++
            // an extra before any regular class has no bottom to divide by yet
            if (regular == 0) null else c.date!! to present * 100.0 / regular
        }
    }
}
