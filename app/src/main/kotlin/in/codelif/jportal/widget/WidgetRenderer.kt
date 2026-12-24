package `in`.codelif.jportal.widget

import `in`.codelif.jportal.MainActivity
import `in`.codelif.jportal.R
import `in`.codelif.jportal.data.Palette
import `in`.codelif.jportal.data.ThemeMode
import `in`.codelif.jportal.ui.theme.WidgetColors
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.fillMaxSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal class WidgetRenderer(
    private val context: Context,
    private val data: AttendanceData?,
    theme: ThemeMode,
    signedIn: Boolean,
    amoled: Boolean = false,
    palette: Palette = Palette.JPortal,
) {
    private val config = context.resources.configuration
    private val dark = when (theme) {
        ThemeMode.System -> config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
    }
    private val background = when {
        !dark -> R.drawable.attendance_light
        amoled -> R.drawable.attendance_black
        else -> R.drawable.attendance_dark
    }
    private val colors = WidgetColors(context, palette, dark, amoled)
    private val prompt = context.getString(if (signedIn) R.string.widget_refresh else R.string.widget_sign_in)
    private val open = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private val openTemplate = PendingIntent.getActivity(
        context, 1,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
    )

    private fun color(percent: Double, target: Int) = when {
        percent >= target -> colors.accent
        percent >= target - 10 -> colors.warn
        else -> colors.error
    }

    @Composable
    fun Content(appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID) {
        val size = LocalSize.current
        val card = remember(this, size, appWidgetId) {
            render(
                size.width.value.takeIf { it > 0 } ?: 250f,
                size.height.value.takeIf { it > 0 } ?: 180f,
                appWidgetId,
            )
        }
        AndroidRemoteViews(card, GlanceModifier.fillMaxSize())
    }

    private fun px(dp: Float) = (dp * context.resources.displayMetrics.density).roundToInt()

    internal fun render(width: Float, height: Float, appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID): RemoteViews {
        val compact = height < 100 || (width <= 222 && height < 140)
        val below = data?.below.orEmpty()
        // when only 0-2 subjects are below target on a tall card, grow the hero & spacing so there's no empty slab
        val sparse = !compact && below.size <= 2 && height >= 165
        // a launcher can remove a column without changing the height
        val unit = if (compact) (width / 219).coerceIn(.72f, 1.15f) else {
            val wide = minOf(width / 315, height / 235)
            val tall = minOf(width / 266, height / 270)
            (maxOf(wide, tall) * (if (sparse) 1.12f else 1f)).coerceIn(.72f, if (sparse) 1.25f else 1.15f)
        }
        val pad = if (compact) 6 * unit else minOf((if (sparse) 16 else 14) * unit, height * .07f)
        val gap = minOf((if (sparse) 14 else 10) * unit, height * (if (sparse) .065f else .04f))
        val ring = if (compact) minOf(49 * unit, height - pad * 2).coerceAtLeast(1f)
            else if (sparse) minOf(96 * unit, height * .42f, width * .32f)
            else minOf(76 * unit, height * .34f, width * .27f)
        // reserve space for numbers and the logo before scaling text
        val scale = config.fontScale.coerceIn(.85f, 1.6f)
        // keep text steady when only the ring and spacing need to shrink
        val type = if (compact) minOf(unit * scale, width / 186f, height / 43f)
            else if (sparse) minOf(scale * 1.12f, width / 235f, height / 165f)
            else minOf(scale, width / 245f, height / 160f)
        val target = data?.target ?: 75
        val total = data?.overall
        val hasSubjects = data != null && data.subjects.isNotEmpty()
        val status = if (!hasSubjects) prompt else context.getString(R.string.widget_below, below.size)
        val count = total?.let { context.getString(R.string.widget_classes, it.attended, it.total) } ?: prompt
        val card = RemoteViews(context.packageName, R.layout.attendance_widget)
        fun RemoteViews.text(id: Int, value: CharSequence, size: Float, color: Int) {
            setTextViewText(id, value)
            setTextColor(id, color)
            setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size)
        }
        with(card) {
            setOnClickPendingIntent(R.id.widget_card, open)
            setInt(R.id.widget_card, "setBackgroundResource", background)
            setViewPadding(R.id.widget_card, px(pad), px(pad), px(pad), px(pad))
            setViewVisibility(R.id.widget_header, if (compact) View.GONE else View.VISIBLE)
            text(R.id.widget_title, context.getString(R.string.widget_heading), 19 * type, colors.onSurface)
            setViewVisibility(R.id.widget_target, if (data == null) View.GONE else View.VISIBLE)
            setInt(R.id.widget_target, "setBackgroundResource",
                if (dark) R.drawable.attendance_badge_dark else R.drawable.attendance_badge_light)
            setViewPadding(R.id.widget_target, px(9 * unit), px(5 * unit), px(9 * unit), px(5 * unit))
            if (Build.VERSION.SDK_INT >= 31) {
                setColorStateList(R.id.widget_card, "setBackgroundTintList", colors.surfaceTint?.let(ColorStateList::valueOf))
                setColorStateList(R.id.widget_target, "setBackgroundTintList",
                    colors.badgeTint?.let(ColorStateList::valueOf))
            }
            text(R.id.widget_target, context.getString(R.string.widget_target, target), 13 * type,
                colors.onBadge)
            setViewPadding(R.id.widget_summary, 0, if (compact) 0 else px(gap), 0, 0)
            setImageViewBitmap(R.id.widget_ring, ringBitmap(px(ring).coerceAtLeast(1), total?.percent, target))
            val percent = total?.let { "${it.percent.roundToInt()}%" } ?: "–"
            text(R.id.widget_percent, percent, ring * (if (percent.length > 3) .21f else .25f), colors.onSurface)
            val inset = if (compact) 9 * unit else minOf(15 * unit, width * .04f)
            setViewPadding(R.id.widget_copy, px(inset), 0, 0, 0)
            text(R.id.widget_label, context.getString(if (compact) R.string.widget_heading else R.string.widget_overall),
                (if (compact) 14 else 17) * type, colors.onSurface)
            val compactStatus = SpannableString(status).apply {
                setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            val logoDp = if (compact) 36 * unit
                else if (sparse) minOf(56 * unit, width * .18f)
                else minOf(50 * unit, width * .16f)
            val copyWidth = width - 2 * pad - ring - inset - logoDp
            val measure = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = px(14 * type).toFloat() }
            val countSize = 14 * type * (px(copyWidth - 2) / measure.measureText(count)).coerceIn(.8f, 1f)
            text(R.id.widget_count, if (compact) compactStatus else count, if (compact) 11 * type else countSize,
                if (compact) colors.accent else colors.onSurfaceVariant)
            val logo = px(logoDp).coerceAtLeast(1)
            val frog = Bitmap.createBitmap(logo, logo, Bitmap.Config.ARGB_8888)
            context.getDrawable(R.drawable.ic_launcher_foreground)?.apply {
                setBounds(0, 0, logo, logo)
                draw(Canvas(frog))
            }
            setImageViewBitmap(R.id.widget_logo, frog)
            setViewVisibility(R.id.widget_status_row, if (compact || !hasSubjects) View.GONE else View.VISIBLE)
            text(R.id.widget_status, status, 13 * type, colors.accent)
            setViewPadding(R.id.widget_status_row, 0, px(gap), 0, px((4 * unit).coerceAtLeast(2f)))
            setViewVisibility(R.id.widget_list, if (compact || below.isEmpty()) View.GONE else View.VISIBLE)
            if (!compact) {
                val used = 2 * pad + 2 * gap + maxOf(21 * type, 15 * type + 10 * unit) +
                    maxOf(ring, 38 * type, logoDp) + 15 * type + 4 * unit
                val available = (height - used).coerceAtLeast(0f)
                val rowSize = 14.5f * type
                val basePadV = (7.5f * unit).coerceAtLeast(5f)
                val baseRowH = 16.5f * type + 2 * basePadV + 1f
                // small tolerance avoids showing Scroll when the last row barely fits
                val visibleCount = ((available + 3f) / baseRowH).toInt().coerceAtLeast(1)
                val canScroll = below.size > visibleCount
                // spread rows evenly when all subjects fit so the bottom isn't left empty
                val padV = if (!canScroll && below.isNotEmpty()) {
                    ((available - below.size * (16.5f * type + 1f)) / (2f * below.size))
                        .coerceIn(basePadV, (if (sparse) 20f else 16f) * unit)
                } else {
                    basePadV
                }
                setViewVisibility(R.id.widget_scroll, if (canScroll) View.VISIBLE else View.GONE)
                text(R.id.widget_scroll, context.getString(R.string.widget_scroll), 11.5f * type, colors.onSurfaceVariant)
                if (Build.VERSION.SDK_INT >= 31) {
                    val items = RemoteViews.RemoteCollectionItems.Builder().apply {
                        setHasStableIds(true)
                        setViewTypeCount(1)
                        val dividerColor = context.getColor(
                            if (dark) R.color.widget_divider_dark else R.color.widget_divider_light,
                        )
                        for ((index, subject) in below.withIndex()) {
                            val row = RemoteViews(context.packageName, R.layout.attendance_subject).apply {
                                setViewPadding(R.id.widget_subject_row, 0, px(padV), 0, px(padV))
                                setTextViewText(R.id.widget_name, subject.name)
                                setTextColor(R.id.widget_name, colors.onSurface)
                                setTextViewTextSize(R.id.widget_name, TypedValue.COMPLEX_UNIT_DIP, rowSize)
                                setTextViewText(R.id.widget_score, "${subject.percent.roundToInt()}%")
                                setTextColor(R.id.widget_score, color(subject.percent, target))
                                setTextViewTextSize(R.id.widget_score, TypedValue.COMPLEX_UNIT_DIP, rowSize)
                                setViewVisibility(
                                    R.id.widget_divider,
                                    if (index < below.lastIndex) View.VISIBLE else View.GONE,
                                )
                                setInt(R.id.widget_divider, "setBackgroundColor", dividerColor)
                                setOnClickFillInIntent(R.id.widget_subject, Intent())
                            }
                            addItem(index.toLong(), row)
                        }
                    }.build()
                    setRemoteAdapter(R.id.widget_list, items)
                } else {
                    val adapterIntent = Intent(context, AttendanceSubjectsService::class.java).apply {
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        putExtra(AttendanceSubjectsService.EXTRA_ROW_SIZE, rowSize)
                        putExtra(AttendanceSubjectsService.EXTRA_PAD_V, padV)
                        // unique data URI so launcher keeps separate factories per widget/size bucket
                        data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                    }
                    @Suppress("DEPRECATION")
                    setRemoteAdapter(R.id.widget_list, adapterIntent)
                }
                setPendingIntentTemplate(R.id.widget_list, openTemplate)
            } else {
                setViewVisibility(R.id.widget_scroll, View.GONE)
            }
        }
        return card
    }

    private fun ringBitmap(size: Int, percent: Double?, target: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * .10f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = if (percent == null) colors.onSurfaceVariant else color(percent, target)
        }
        val end = ((percent ?: 100.0) / 100).coerceIn(0.0, 1.0)
        val wave = if (percent != null && percent >= target) .024 else 0.0
        val path = Path()
        for (step in 0..180) {
            val angle = step * end * 2 * PI / 180
            val radius = size * (.425 + wave * sin(8 * angle))
            val x = (size / 2f + radius * sin(angle)).toFloat()
            val y = (size / 2f - radius * cos(angle)).toFloat()
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        Canvas(bitmap).drawPath(path, paint)
        return bitmap
    }
}
