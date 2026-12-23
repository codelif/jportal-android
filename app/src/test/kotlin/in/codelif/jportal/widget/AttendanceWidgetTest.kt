package `in`.codelif.jportal.widget

import `in`.codelif.jportal.AppGraph
import `in`.codelif.jportal.R
import `in`.codelif.jportal.data.Palette
import `in`.codelif.jportal.data.ThemeMode
import `in`.codelif.jportal.demo.Demo
import `in`.codelif.jportal.domain.Tally
import `in`.codelif.ktjiit.http.Transport
import `in`.codelif.ktjiit.model.AttendanceDetail
import `in`.codelif.ktjiit.model.AttendanceMeta
import `in`.codelif.ktjiit.model.ClassRecord
import `in`.codelif.ktjiit.model.DailyAttendance
import `in`.codelif.ktjiit.model.Semester
import `in`.codelif.ktjiit.model.SubjectAttendance
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Parcel
import android.util.SizeF
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h880dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AttendanceWidgetTest {
    private val data = AttendanceData(85, listOf(
        Subject("Cloud Computing Lab", 76.0, Tally(13, 17)),
        Subject("Machine Learning and Data Mining", 84.0, Tally(16, 19)),
        Subject("Cloud Computing", 70.0, Tally(7, 10)),
        Subject("Networks", 95.0, Tally(61, 64)),
    ))

    @Test fun weightsByClassesAndExcludesSubjectsAtTarget() {
        val short = Subject("Short", 100.0, Tally(3, 3))
        val long = Subject("Long", 75.0, Tally(30, 40))
        val result = AttendanceData(75, listOf(short, long))
        assertEquals(Tally(33, 43), result.overall)
        assertTrue(result.below.isEmpty())
        assertNull(AttendanceData(75, listOf(short, long.copy(tally = null))).overall)
        assertNull(AttendanceData(75, emptyList()).overall)
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun compose(renderer: WidgetRenderer, width: Int, height: Int) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        GlanceRemoteViews().compose(context, DpSize(width.dp, height.dp)) { renderer.Content() }.remoteViews
    }

    @Test @Config(sdk = [33])
    fun launcherResizesWithStaleLandscapeBounds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val updates = AppGraph(context, demo = true).widgets
        val renderer = WidgetRenderer(context, data, ThemeMode.Dark, true)
        val options = Bundle().apply {
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES,
                arrayListOf(SizeF(360f, 95f), SizeF(265f, 280f)))
        }
        val views = runBlocking { updates.views(renderer, options) }
        val host = AppWidgetHostView(context)
        host.setPadding(0, 0, 0, 0)
        // the robolectric shadow reapplies one layout without the host's size selection
        Shadow.directlyOn<Unit, AppWidgetHostView>(host, AppWidgetHostView::class.java, "updateAppWidget",
            ClassParameter.from(RemoteViews::class.java, views))
        fun resize(w: Int, h: Int, compact: Boolean = false): Float {
            val width = (w * context.resources.displayMetrics.density).toInt()
            val height = (h * context.resources.displayMetrics.density).toInt()
            host.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
            host.layout(0, 0, width, height)
            val rows = host.findViewById<LinearLayout>(R.id.widget_rows)
            assertEquals(compact, host.findViewById<View>(R.id.widget_header).visibility == View.GONE)
            if (!compact) {
                assertTrue(rows.childCount > 0)
                assertTrue(rows.bottom <= height)
                assertEquals("Cloud Computing", rows.findViewById<TextView>(R.id.widget_name).text.toString())
            }
            return host.findViewById<TextView>(R.id.widget_title).textSize
        }
        val full = resize(320, 270)
        val fullRing = host.findViewById<View>(R.id.widget_ring).width
        val fullLogo = host.findViewById<View>(R.id.widget_logo).width
        assertEquals(full, resize(250, 240), 0.01f)
        assertEquals(full, resize(320, 240), 0.01f)
        assertEquals(fullRing, host.findViewById<View>(R.id.widget_ring).width)
        assertEquals(fullLogo, host.findViewById<View>(R.id.widget_logo).width)
        assertEquals(full, resize(250, 270), 0.01f)
        resize(236, 240)
        assertEquals(full, resize(320, 240), 0.01f)
        assertEquals(fullRing, host.findViewById<View>(R.id.widget_ring).width)
        assertEquals(fullLogo, host.findViewById<View>(R.id.widget_logo).width)
        resize(185, 240)
        resize(210, 90, compact = true)
        resize(250, 240)
        assertEquals(full, resize(320, 270), 0.01f)
        assertEquals(fullRing, host.findViewById<View>(R.id.widget_ring).width)
        assertEquals(fullLogo, host.findViewById<View>(R.id.widget_logo).width)
        assertTrue(resize(320, 350) >= full)
    }

    private fun layout(
        w: Int, h: Int, theme: ThemeMode, font: Float = 1f,
        sample: AttendanceData = data, amoled: Boolean = false, palette: Palette = Palette.JPortal,
    ): View {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val ctx = base.createConfigurationContext(Configuration(base.resources.configuration).apply { fontScale = font })
        val views = compose(WidgetRenderer(ctx, sample, theme, true, amoled, palette), w, h)
        // parcel the nested rows as a launcher would
        val parcel = Parcel.obtain()
        val card = try {
            views.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            RemoteViews.CREATOR.createFromParcel(parcel).apply(ctx, FrameLayout(ctx))
        } finally {
            parcel.recycle()
        }
        val density = ctx.resources.displayMetrics.density
        fun exact(dp: Int) = MeasureSpec.makeMeasureSpec((dp * density).toInt(), MeasureSpec.EXACTLY)
        card.measure(exact(w), exact(h))
        card.layout(0, 0, card.measuredWidth, card.measuredHeight)
        val rows = card.findViewById<LinearLayout>(R.id.widget_rows)
        assertTrue("$w x $h @ $font", rows.bottom <= card.height)
        assertTrue(card.findViewById<View>(R.id.widget_logo).width > 0)
        assertTrue(card.findViewById<View>(R.id.widget_card).hasOnClickListeners())
        assertEquals("${Math.round(checkNotNull(sample.overall).percent)}%", card.findViewById<TextView>(R.id.widget_percent).text.toString())
        val compact = card.findViewById<View>(R.id.widget_header).visibility == View.GONE
        val status = card.findViewById<TextView>(if (compact) R.id.widget_count else R.id.widget_status)
        assertEquals("${sample.below.size} below target", status.text.toString())
        assertTrue(status.height > 0)
        assertTrue(status.layout.getEllipsisCount(0) == 0)
        assertTrue(card.findViewById<TextView>(R.id.widget_label).layout.getEllipsisCount(0) == 0)
        return card
    }

    @Test @Config(sdk = [26, 31, 33, 35])
    fun resizingAndLargeFonts() {
        for (scale in listOf(.85f, 1f, 1.3f, 2f)) {
            for ((w, h) in listOf(160 to 72, 219 to 135, 220 to 150, 280 to 120, 252 to 272, 319 to 272, 319 to 330, 315 to 270, 410 to 110)) {
                layout(w, h, ThemeMode.Dark, scale)
            }
        }
    }

    @Test fun reportedZeroNeedsClassRecordsBeforeCountingOverall() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), demo = true)
        val json = Transport.json
        val semester = Semester("s", "current")
        val subjects = listOf(
            SubjectAttendance("a", title = "Networks", practicalPercent = 80.0),
            SubjectAttendance("b", title = "Math", practicalPercent = 0.0),
            SubjectAttendance("c", title = "Unreported"),
        )
        graph.cache.put("att_meta", json.encodeToString(AttendanceMeta(semesters = listOf(semester))))
        graph.cache.put("att:s", json.encodeToString(AttendanceDetail(subjects)))
        val attended = ClassRecord(present = "Present")
        val missed = ClassRecord(present = "Absent")
        graph.cache.put("daily:s:a", json.encodeToString(DailyAttendance(List(8) { attended } + List(2) { missed })))

        val missing = checkNotNull(graph.cachedAttendance())
        assertEquals(listOf(Subject("Math", 0.0, null)), missing.below)
        assertNull(missing.overall)

        graph.cache.put("daily:s:b", json.encodeToString(DailyAttendance()))
        // the third subject still has no daily entry
        assertNull(checkNotNull(graph.cachedAttendance()).overall)
        graph.cache.put("daily:s:c", json.encodeToString(DailyAttendance()))
        val unstarted = checkNotNull(graph.cachedAttendance())
        assertTrue(unstarted.below.isEmpty())
        assertEquals(Tally(8, 10), unstarted.overall)

        graph.cache.put("daily:s:b", json.encodeToString(DailyAttendance(listOf(missed))))
        val started = checkNotNull(graph.cachedAttendance())
        assertEquals(listOf(Subject("Math", 0.0, Tally(0, 1))), started.below)
        assertEquals(Tally(8, 11), started.overall)

        val refreshed = AttendanceDetail(listOf(subjects.first().copy(practicalPercent = 66.67)))
        val later = System.currentTimeMillis() + 1000
        graph.cache.put("att:s", json.encodeToString(refreshed), later)
        val waiting = checkNotNull(graph.cachedAttendance())
        assertNull(waiting.overall)
        assertEquals(66.67, waiting.below.single().percent, 0.01)
        graph.cache.put("daily:s:a", json.encodeToString(DailyAttendance(List(8) { attended } + List(4) { missed })), later + 1)
        assertEquals(Tally(8, 12), checkNotNull(graph.cachedAttendance()).overall)
    }

    @Test fun staleDailyRecordsCannotConfirmUnchangedPercentagesOrAnEmptySubject() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), demo = true)
        val json = Transport.json
        val detail = AttendanceDetail(listOf(
            SubjectAttendance("a", title = "Networks", practicalPercent = 50.0),
            SubjectAttendance("b", title = "Math", practicalPercent = 0.0),
        ))
        val pair = listOf(ClassRecord(present = "Present"), ClassRecord(present = "Absent"))
        fun daily(id: String, classes: List<ClassRecord>, time: Long) {
            graph.cache.put("daily:s:$id", json.encodeToString(DailyAttendance(classes)), time)
        }
        val meta = AttendanceMeta(semesters = listOf(Semester("s", "current")))
        graph.cache.put("att_meta", json.encodeToString(meta))
        daily("a", pair, 1L)
        daily("b", emptyList(), 1L)
        graph.cache.put("att:s", json.encodeToString(detail), 2L)
        val waiting = checkNotNull(graph.cachedAttendance())
        assertEquals(listOf("Math", "Networks"), waiting.below.map { it.name })
        assertTrue(waiting.below.all { it.tally == null })
        daily("b", listOf(pair.last()), 3L)
        assertNull(checkNotNull(graph.cachedAttendance()).overall)
        daily("a", pair + pair, 4L)
        assertEquals(Tally(2, 5), checkNotNull(graph.cachedAttendance()).overall)
    }

    @Test fun usesAppCacheAndPinnedTarget() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), demo = true)
        Demo.seed(graph.cache)
        graph.prefs.setTarget(85)
        val snapshot = checkNotNull(graph.cachedAttendance())
        assertEquals(85, snapshot.target)
        assertTrue(checkNotNull(snapshot.overall).total > 0)
        graph.sessions.signOut()
        assertNull(graph.cachedAttendance())
    }

    @Test @Config(sdk = [33])
    fun previewLayoutUsesLightSurfaceTextColorsInNightMode() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val night = base.createConfigurationContext(Configuration(base.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        })
        val preview = android.view.LayoutInflater.from(night).inflate(R.layout.attendance_widget, FrameLayout(night), false)
        assertEquals(base.getColor(R.color.widget_on_surface_light), preview.findViewById<TextView>(R.id.widget_title).currentTextColor)
        assertEquals(base.getColor(R.color.widget_on_surface_light), preview.findViewById<TextView>(R.id.widget_label).currentTextColor)
        assertEquals(base.getColor(R.color.widget_on_surface_variant_light), preview.findViewById<TextView>(R.id.widget_count).currentTextColor)
    }

    @Test fun signedOutPrompt() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val renderer = WidgetRenderer(ctx, null, ThemeMode.System, false)
        for ((w, h) in listOf(315 to 270, 400 to 120, 160 to 72)) {
            val card = compose(renderer, w, h).apply(ctx, FrameLayout(ctx))
            assertEquals("Sign in to JPortal", card.findViewById<TextView>(R.id.widget_count).text.toString())
        }
    }

    @Test @Config(sdk = [31, 33, 35])
    fun wallpaperFollowsTheAppTheme() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val scheme = if (mode == ThemeMode.Dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            val view = layout(315, 270, mode, palette = Palette.Wallpaper)
            assertEquals(scheme.primary.toArgb(), view.findViewById<TextView>(R.id.widget_status).currentTextColor)
            assertEquals(scheme.surface.toArgb(), view.findViewById<View>(R.id.widget_card).backgroundTintList?.defaultColor)
            assertEquals(scheme.primaryContainer.toArgb(), view.findViewById<View>(R.id.widget_target).backgroundTintList?.defaultColor)
        }
        val black = layout(315, 270, ThemeMode.Dark, amoled = true, palette = Palette.Wallpaper)
        assertNull(black.findViewById<View>(R.id.widget_card).backgroundTintList)
    }

    @Test fun pureBlackOnlyAppliesInDarkMode() {
        fun background(mode: ThemeMode, amoled: Boolean): Int {
            val card = layout(315, 270, mode, amoled = amoled)
            val shape = card.findViewById<View>(R.id.widget_card).background as android.graphics.drawable.GradientDrawable
            return checkNotNull(shape.color).defaultColor
        }
        assertEquals(0xff191c20.toInt(), background(ThemeMode.Dark, false))
        assertEquals(android.graphics.Color.BLACK, background(ThemeMode.Dark, true))
        assertEquals(background(ThemeMode.Light, false), background(ThemeMode.Light, true))
    }

    @Test fun screenshots() {
        fun capture(name: String, card: View) {
            val bitmap = Bitmap.createBitmap(card.width, card.height, Bitmap.Config.ARGB_8888)
            card.draw(Canvas(bitmap))
            val file = File("build/reports/widget/$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        for (theme in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val card = layout(315, 270, theme)
            assertEquals(3, card.findViewById<LinearLayout>(R.id.widget_rows).childCount)
            capture(theme.name, card)
        }
        capture("Wallpaper", layout(315, 270, ThemeMode.Light, palette = Palette.Wallpaper))
        capture("PureBlack", layout(315, 270, ThemeMode.Dark, amoled = true))
        val phone = AttendanceData(75, listOf(
            Subject("Discrete Mathematical Structures", 72.0, Tally(36, 50)),
            Subject("Mathematical Foundations of Probability and Statistics", 74.0, Tally(37, 50)),
            Subject("Other classes", 79.0, Tally(176, 223)),
        ))
        val card = layout(252, 214, ThemeMode.Dark, sample = phone)
        val rows = card.findViewById<LinearLayout>(R.id.widget_rows)
        assertEquals(2, rows.childCount)
        val name = rows.getChildAt(1).findViewById<TextView>(R.id.widget_name)
        assertEquals(2, name.lineCount)
        assertEquals(0, name.layout.getEllipsisCount(1))
        capture("Phone", card)
        val four = layout(252, 272, ThemeMode.Dark, sample = phone)
        val five = layout(319, 272, ThemeMode.Dark, sample = phone)
        val full = layout(319, 330, ThemeMode.Dark, sample = phone)
        capture("FourColumns", four)
        capture("FiveColumns", five)
        capture("TallGrid", full)
        for (view in listOf(four, five, full)) {
            val labels = view.findViewById<LinearLayout>(R.id.widget_rows)
            assertEquals(2, labels.childCount)
            assertEquals(0, view.findViewById<TextView>(R.id.widget_count).layout.getEllipsisCount(0))
            for (i in 0 until labels.childCount) {
                val text = labels.getChildAt(i).findViewById<TextView>(R.id.widget_name)
                assertEquals(0, text.layout.getEllipsisCount(text.lineCount - 1))
            }
        }
        assertTrue(four.findViewById<TextView>(R.id.widget_title).textSize >=
            .9f * five.findViewById<TextView>(R.id.widget_title).textSize)
        val three = AttendanceData(76, phone.subjects + Subject("Networks", 75.0, Tally(39, 52)))
        val taller = layout(252, 230, ThemeMode.Dark, sample = three)
        val subjects = taller.findViewById<LinearLayout>(R.id.widget_rows)
        assertEquals(3, subjects.childCount)
        val middle = subjects.getChildAt(1)
        val wrapped = middle.findViewById<TextView>(R.id.widget_name)
        val score = middle.findViewById<TextView>(R.id.widget_score)
        assertEquals(2, wrapped.lineCount)
        assertEquals((wrapped.top + wrapped.bottom) / 2f, (score.top + score.bottom) / 2f, 0.5f)
        capture("ThreeSubjects", taller)
        capture("Compact", layout(219, 135, ThemeMode.Dark))
    }
}
