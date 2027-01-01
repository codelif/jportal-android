package `in`.codelif.jportal.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.Intent
import `in`.codelif.jportal.AppGraph
import `in`.codelif.jportal.MainActivity
import `in`.codelif.jportal.R
import `in`.codelif.jportal.debug.DebugLog
import `in`.codelif.jportal.domain.LowAttendance
import `in`.codelif.jportal.domain.Reading
import `in`.codelif.jportal.feature.attendance.titleCase
import `in`.codelif.jportal.graph
import `in`.codelif.ktjiit.http.Transport
import `in`.codelif.ktjiit.model.AttendanceDetail
import `in`.codelif.ktjiit.model.AttendanceMeta
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReminderJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = graph.scope.launch {
            try {
                check(graph)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.record("reminder", e)
            }
            jobFinished(params, false)
        }
        return true
    }

    // tomorrow's run will do, no retry
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return false
    }

    private suspend fun check(graph: AppGraph) {
        if (!graph.prefs.lowAttendanceState.value || graph.demo || graph.sessions.session == null) return
        val meta = withContext(Dispatchers.IO) {
            graph.cache.get("att_meta")?.let { Transport.json.decodeFromString<AttendanceMeta>(it.json) }
        } ?: return
        val sem = meta.semesters.firstOrNull() ?: return
        val number = meta.header?.semesterNumber.orEmpty()
        // at most one request, and none once the session is gone
        if (number.isNotEmpty()) graph.repo.attendance(sem, number).refreshQuietly()

        // signed out or switched off while we waited
        if (!graph.prefs.lowAttendanceState.value || graph.sessions.session == null) return
        val entry = withContext(Dispatchers.IO) { graph.cache.get("att:${sem.id}") } ?: return
        if (!LowAttendance.usable(entry.fetchedAt, System.currentTimeMillis())) return
        val readings = Transport.json.decodeFromString<AttendanceDetail>(entry.json).subjects.mapNotNull { s ->
            // a bare 0 can just mean no classes yet
            val percent = s.percent?.takeIf { it.isFinite() && it > 0 } ?: return@mapNotNull null
            Reading("${sem.id}/${s.subjectId}", s.name.titleCase(), percent)
        }
        val verdict = LowAttendance.decide(readings, graph.prefs.targetState.value, graph.reminders.notified)
        if (verdict.fresh.isNotEmpty() && !post(verdict.fresh, entry.fetchedAt)) return
        graph.reminders.notified = verdict.notified
    }

    private fun post(low: List<Reading>, fetchedAt: Long): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Low attendance", NotificationManager.IMPORTANCE_DEFAULT))
        if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(CHANNEL).importance == NotificationManager.IMPORTANCE_NONE) return false
        val asOf = "As of " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(fetchedAt))
        // rounded down, so 74.6 never reads as 75
        val lines = low.joinToString("\n") { "${it.name}: ${it.percent.toInt()}%" }
        val title = if (low.size == 1) "A subject is below your goal" else "${low.size} subjects are below your goal"
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            // a new drop shouldn't replace one you haven't read
            fetchedAt.hashCode() + low.hashCode(),
            Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_flag)
                .setContentTitle(title)
                .setContentText(asOf)
                .setStyle(Notification.BigTextStyle().bigText("$lines\n$asOf"))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        return true
    }

    private companion object {
        const val CHANNEL = "low_attendance"
    }
}
