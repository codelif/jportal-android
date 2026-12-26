package `in`.codelif.jportal.widget

import `in`.codelif.jportal.data.ThemeMode
import `in`.codelif.jportal.graph
import `in`.codelif.jportal.ui.theme.WidgetColors
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class AttendanceSubjectsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = SubjectsFactory(applicationContext, intent)

    companion object {
        const val EXTRA_ROW_SIZE = "row_size"
        const val EXTRA_PAD_V = "pad_v"
    }
}

private class SubjectsFactory(
    private val context: Context,
    intent: Intent,
) : RemoteViewsService.RemoteViewsFactory {
    private val rowSize = intent.getFloatExtra(AttendanceSubjectsService.EXTRA_ROW_SIZE, 14.5f)
    private val padV = intent.getFloatExtra(AttendanceSubjectsService.EXTRA_PAD_V, 8f)

    private var subjects: List<Subject> = emptyList()
    private var target = 75
    private var dark = false
    private var colors: WidgetColors? = null

    override fun onCreate() {
        loadData()
    }

    override fun onDataSetChanged() {
        loadData()
    }

    private fun loadData() {
        val graph = context.graph
        val data = graph.cachedAttendance()
        target = data?.target ?: graph.prefs.targetState.value
        subjects = data?.below.orEmpty()
        dark = when (graph.prefs.themeModeState.value) {
            ThemeMode.System -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            ThemeMode.Dark -> true
            ThemeMode.Light -> false
        }
        colors = WidgetColors(context, graph.prefs.paletteState.value, dark, graph.prefs.amoledState.value)
    }

    override fun onDestroy() {
        subjects = emptyList()
    }

    override fun getCount(): Int = subjects.size

    override fun getViewAt(position: Int): RemoteViews? {
        val subject = subjects.getOrNull(position) ?: return null
        val palette = colors ?: return null
        return subjectRow(context, subject, position, subjects.lastIndex, target, palette, dark, rowSize, padV)
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = position.toLong()

    override fun hasStableIds(): Boolean = false
}
