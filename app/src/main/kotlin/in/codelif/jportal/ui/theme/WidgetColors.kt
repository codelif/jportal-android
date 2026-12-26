package `in`.codelif.jportal.ui.theme

import `in`.codelif.jportal.R
import `in`.codelif.jportal.data.Palette
import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb

// remote views are inflated by the launcher, outside the app's composition
internal class WidgetColors(context: Context, palette: Palette, dark: Boolean, amoled: Boolean) {
    private val dynamic = when {
        palette != Palette.Wallpaper || Build.VERSION.SDK_INT < 31 -> null
        dark -> dynamicDarkColorScheme(context)
        else -> dynamicLightColorScheme(context)
    }

    val surfaceTint = if (dark && amoled) null else dynamic?.surface?.toArgb()
    val badgeTint = dynamic?.primaryContainer?.toArgb()
    val onSurface = dynamic?.onSurface?.toArgb()
        ?: context.getColor(if (dark) R.color.widget_on_surface_dark else R.color.widget_on_surface_light)
    val onSurfaceVariant = dynamic?.onSurfaceVariant?.toArgb()
        ?: context.getColor(if (dark) R.color.widget_on_surface_variant_dark else R.color.widget_on_surface_variant_light)
    val onBadge = dynamic?.onPrimaryContainer?.toArgb()
        ?: context.getColor(if (dark) R.color.widget_on_badge_dark else R.color.widget_on_badge_light)
    val accent = dynamic?.primary?.toArgb()
        ?: context.getColor(if (dark) R.color.widget_accent_dark else R.color.widget_accent_light)
    val warn = context.getColor(if (dark) R.color.widget_warn_dark else R.color.widget_warn_light)
    val error = context.getColor(if (dark) R.color.widget_error_dark else R.color.widget_error_light)
}
