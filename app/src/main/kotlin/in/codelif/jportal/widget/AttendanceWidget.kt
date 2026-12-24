package `in`.codelif.jportal.widget

import `in`.codelif.jportal.AppGraph
import `in`.codelif.jportal.R
import `in`.codelif.jportal.graph
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

open class AttendanceWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AppWidgetManager.ACTION_APPWIDGET_UPDATE &&
            intent.action != AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED &&
            intent.action != AppWidgetManager.ACTION_APPWIDGET_RESTORED
        ) {
            super.onReceive(context, intent)
            return
        }
        val pending = goAsync()
        context.graph.scope.launch(Dispatchers.IO) {
            try {
                context.graph.widgets.publish()
            } finally {
                pending.finish()
            }
        }
    }
}

class WideAttendanceWidget : AttendanceWidget()

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
internal class WidgetUpdates(private val context: Context, private val graph: AppGraph) {
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val lock = Mutex()

    private val glance by lazy { GlanceRemoteViews() }

    init {
        graph.scope.launch(Dispatchers.IO) {
            with(graph.prefs) {
                listOf(targetState, semesterState, themeModeState, paletteState, amoledState, graph.sessions.state)
                    .forEach { it.drop(1).onEach { request() }.launchIn(this@launch) }
            }
            for (change in changes) {
                // one refresh writes a separate response per subject
                do { delay(300) } while (changes.tryReceive().isSuccess)
                publish()
            }
        }
    }

    fun cacheChanged(key: String) {
        if (key == "att_meta" || key.startsWith("att:") || key.startsWith("daily:")) request()
    }

    fun request() {
        changes.trySend(Unit)
    }

    suspend fun publish() = lock.withLock {
        try {
            val manager = AppWidgetManager.getInstance(context)
            val ids = listOf(AttendanceWidget::class.java, WideAttendanceWidget::class.java)
                .flatMap { manager.getAppWidgetIds(ComponentName(context, it)).asList() }
            if (ids.isEmpty()) return@withLock
            val data = graph.cachedAttendance()
            val renderer = WidgetRenderer(
                context, data, graph.prefs.themeModeState.value,
                signedIn = graph.sessions.session != null,
                amoled = graph.prefs.amoledState.value,
                palette = graph.prefs.paletteState.value,
            )
            ids.forEach { id ->
                manager.updateAppWidget(id, views(renderer, manager.getAppWidgetOptions(id), id))
            }
            if (Build.VERSION.SDK_INT < 31) {
                @Suppress("DEPRECATION")
                manager.notifyAppWidgetViewDataChanged(ids.toIntArray(), R.id.widget_list)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AttendanceWidget", "Could not update home screen", e)
        }
    }

    internal suspend fun views(
        renderer: WidgetRenderer,
        options: Bundle,
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    ): RemoteViews {
        fun render(width: Float, height: Float) = renderer.render(width, height, appWidgetId)

        if (Build.VERSION.SDK_INT >= 31) {
            // matching height steps prevent a wider widget selecting a shorter layout.
            // keep the same 16 choices even when the launcher sends new size hints.
            val sizes = buildList {
                add(SizeF(150f, 72f))
                for (width in listOf(150f, 185f, 212f, 245f, 300f)) {
                    for (height in listOf(140f, 190f, 235f)) add(SizeF(width, height))
                }
            }
            return RemoteViews(sizes.associateWith { render(it.width, it.height) })
        }
        // older launchers report opposite corners of the portrait/landscape size range
        fun dimension(key: String, fallback: Float) = options.getInt(key).takeIf { it > 0 }?.toFloat() ?: fallback
        val w = dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250f)
        val h = dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 180f)
        val landscape = render(dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w),
            dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h))
        return RemoteViews(landscape, render(w, h))
    }
}
