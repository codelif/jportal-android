package `in`.codelif.jportal.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PinAttendanceWidgetTest {
    @Test fun pinsOnlyTheFourColumnWidget() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = AppWidgetManager.getInstance(context)
        shadowOf(manager).setRequestPinAppWidgetSupported(true)
        assertTrue(requestAttendanceWidget(context))
        assertEquals(1, manager.getAppWidgetIds(ComponentName(context, AttendanceWidget::class.java)).size)
        assertEquals(0, manager.getAppWidgetIds(ComponentName(context, WideAttendanceWidget::class.java)).size)
    }

    @Test fun fallsBackToManualInstructionsWithoutPinSupport() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(AppWidgetManager.getInstance(context)).setRequestPinAppWidgetSupported(false)
        assertFalse(requestAttendanceWidget(context))
    }
}
