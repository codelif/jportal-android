package `in`.codelif.jportal.reminder

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import `in`.codelif.jportal.data.Prefs

/** the daily job and what it has already told you about */
class Reminders(private val context: Context, private val prefs: Prefs) {
    // its own file, so subject ids stay out of backups
    private val sp = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val jobs get() = context.getSystemService(JobScheduler::class.java)

    var notified: Set<String>
        get() = sp.getStringSet("notified", null)?.toSet().orEmpty()
        set(v) = sp.edit().putStringSet("notified", v).apply()

    fun set(on: Boolean) {
        prefs.setLowAttendance(on)
        sync()
    }

    fun sync() {
        if (!prefs.lowAttendanceState.value) return jobs.cancel(JOB)
        // scheduling again would restart the period
        if (jobs.getPendingJob(JOB) != null) return
        jobs.schedule(
            JobInfo.Builder(JOB, ComponentName(context, ReminderJob::class.java))
                .setPeriodic(24 * 60 * 60_000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setPersisted(true)
                .build(),
        )
    }

    fun forget() {
        set(false)
        sp.edit().clear().apply()
    }

    private companion object {
        const val JOB = 1601
    }
}
