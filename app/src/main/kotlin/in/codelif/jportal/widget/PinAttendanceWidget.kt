package `in`.codelif.jportal.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/** Request the narrower default so four-column launchers can place it, too. */
internal fun requestAttendanceWidget(context: Context): Boolean {
    val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
    return try {
        manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(context, AttendanceWidget::class.java), null, null)
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
