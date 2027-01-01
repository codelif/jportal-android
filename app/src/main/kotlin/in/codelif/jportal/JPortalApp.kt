package `in`.codelif.jportal

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.staticCompositionLocalOf
import `in`.codelif.jportal.data.Cache
import `in`.codelif.jportal.data.CalendarSync
import `in`.codelif.jportal.demo.Demo
import `in`.codelif.jportal.reminder.Reminders
import `in`.codelif.jportal.data.Prefs
import `in`.codelif.jportal.data.Repository
import `in`.codelif.jportal.data.TimetableSource
import `in`.codelif.jportal.data.Updates
import `in`.codelif.jportal.session.SessionManager
import `in`.codelif.jportal.session.SessionStore
import `in`.codelif.jportal.widget.WidgetUpdates
import `in`.codelif.ktjiit.http.Transport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext

/** the app's few singletons, built once and handed down through [LocalGraph] */
class AppGraph(context: Context, demo: Boolean = BuildConfig.DEMO) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = Prefs(context)
    val transport = Transport()
    val sessions = SessionManager(SessionStore(context), transport, if (demo) Demo.session else null)
    val cache: Cache = Cache(context) { widgets.cacheChanged(it) }
    val repo = Repository(cache, sessions, scope) { !this.demo }
    val reminders = Reminders(context.applicationContext, prefs)
    val updates = Updates(context, scope, prefs)
    val calendar = CalendarSync(context, prefs, repo, scope)
    val timetable = TimetableSource(context, scope) { if (this.demo) Demo.timetable else null }

    internal val widgets = WidgetUpdates(context.applicationContext, this)

    /** the made up student is signed in, nothing may touch the portal */
    val demo: Boolean get() = Demo.owns(sessions.session)

    /** signs the made up student in, from the sign-in screen's button */
    suspend fun startDemo() {
        withContext(Dispatchers.IO) { Demo.seed(cache) }
        sessions.signedIn(Demo.session)
    }

    fun signOut() {
        calendar.forget()
        reminders.forget()
        sessions.signOut()
        repo.wipe()
        prefs.clearAccountBits()
    }
}

class JPortalApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        graph.widgets.request()
    }

    override fun onCreate() {
        super.onCreate()
        val fresh = BuildConfig.DEMO && !getDatabasePath("cache.db").exists()
        graph = AppGraph(this)
        // a restored backup has the setting but no job
        graph.reminders.sync()
        if (fresh) Demo.seed(graph.cache)
    }
}

val Context.graph: AppGraph get() = (applicationContext as JPortalApp).graph

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("no app graph") }
