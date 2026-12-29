package `in`.codelif.jportal.feature.subject

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import `in`.codelif.jportal.R
import `in`.codelif.jportal.domain.Tally
import `in`.codelif.jportal.domain.shownPercent
import `in`.codelif.jportal.ui.components.Ic
import `in`.codelif.jportal.ui.theme.LocalExtraColors
import kotlin.math.abs

// more than any subject has left in a semester
private const val MAX_PLANNED = 99

private enum class Tone { Good, Warn, Bad }

/** the banner under the counters: how the projected tally stands against the target */
private class Outlook(val tone: Tone, val text: String)

private fun outlook(projected: Tally, target: Int): Outlook {
    val need = projected.mustAttend(target)
    val spare = projected.canMiss(target)
    return when {
        need == Int.MAX_VALUE -> Outlook(Tone.Bad, "Can't reach $target% from here")
        need > 0 -> Outlook(Tone.Bad, "Below $target% · Attend $need more")
        spare > 0 -> Outlook(Tone.Good, "Safe · Can still miss $spare")
        // nothing to spare yet not under
        else -> Outlook(Tone.Warn, "On the line · Next absence drops you under")
    }
}

@Composable
private fun Tone.color(): Color = when (this) {
    Tone.Good -> LocalExtraColors.current.good
    Tone.Warn -> LocalExtraColors.current.warn
    Tone.Bad -> MaterialTheme.colorScheme.error
}

/**
 * where the percentage lands after attending and missing some of the classes still to come.
 * [portal] is the portal's own percentage when it disagrees with the class list this counts from
 */
@Composable
fun Predict(tally: Tally, target: Int, portal: Double? = null) {
    var attend by rememberSaveable { mutableIntStateOf(0) }
    var miss by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf(false) }
    val planned = attend > 0 || miss > 0
    val projected = tally.simulate(attend, miss)
    val outlook = outlook(projected, target)
    val color by animateColorAsState(outlook.tone.color(), label = "tone")
    val edge by animateColorAsState(if (planned) color.copy(alpha = 0.5f) else Color.Transparent, label = "edge")

    Header(open, onToggle = { open = !open }, canReset = planned) { attend = 0; miss = 0 }
    AnimatedVisibility(open) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, edge),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Summary(tally, projected, target, planned, color)
                Spacer(Modifier.height(16.dp))
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column {
                        Counter("+", LocalExtraColors.current.good, "Classes to attend", attend) { attend = it }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Counter("−", MaterialTheme.colorScheme.error, "Classes to miss", miss) { miss = it }
                    }
                }
                AnimatedVisibility(planned) { Banner(outlook, color) }
                if (portal != null) {
                    Text(
                        "Counted from your class list, ${tally.attended} of ${tally.total}. The portal's own figure is ${shownPercent(portal, target)}%.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
                    )
                }
            }
        }
    }
}

/** the whole row opens and closes the card, closed it is all the section takes of the page */
@Composable
private fun Header(open: Boolean, onToggle: () -> Unit, canReset: Boolean, onReset: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Surface(onClick = onToggle, color = Color.Transparent, modifier = Modifier.padding(top = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().semantics {
                heading()
                stateDescription = if (open) "expanded" else "collapsed"
            }.heightIn(min = 48.dp).padding(start = 20.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Predict", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            if (open) TextButton(onClick = onReset, enabled = canReset) { Text("Reset") }
            Ic(R.drawable.ic_expand_more, null, Modifier.rotate(turn), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Summary(now: Tally, projected: Tally, target: Int, planned: Boolean, color: Color) {
    // attended extras can push the count past the total, a prediction over 100 only reads as a bug
    val percent = projected.percent.coerceAtMost(100.0)
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        // with nothing planned there is no projection yet, only the count it would start from
        AnimatedVisibility(planned) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 16.dp).widthIn(min = 52.dp)) {
                Tint(color) {
                    Text("${shownPercent(percent, target)}%", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = color, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
                Spacer(Modifier.height(4.dp))
                Gauge(percent.toFloat() / 100f, target / 100f, color)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Projected", style = MaterialTheme.typography.titleMedium)
            Text(
                buildAnnotatedString {
                    append("Now ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)) { append("${now.attended}") }
                    append("\u00A0/\u00A0${now.total}")
                    if (planned) {
                        append("  →  ")
                        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append("${projected.attended}\u00A0/\u00A0${projected.total}") }
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AnimatedVisibility(planned) { Delta(percent - now.percent.coerceAtMost(100.0)) }
            AnimatedVisibility(!planned) {
                Text("Add classes below to see where you'd land", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** a tall pill that fills to the projected percentage, with a dashed line where the target sits */
@Composable
private fun Gauge(fraction: Float, target: Float, color: Color) {
    val fill by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "gauge")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val line = MaterialTheme.colorScheme.outline
    Canvas(Modifier.size(width = 32.dp, height = 72.dp).clearAndSetSemantics {}) {
        val inset = 4.dp.toPx()
        drawRoundRect(track, cornerRadius = CornerRadius(size.width / 2))
        val w = size.width - 2 * inset
        val room = size.height - 2 * inset
        // never shorter than it is wide, so a low percentage is still a pill and not a sliver
        val h = (room * fill).coerceAtLeast(if (fill > 0f) w else 0f)
        drawRoundRect(color, Offset(inset, size.height - inset - h), Size(w, h), CornerRadius(w / 2))
        if (target > 0f && target < 1f) {
            val y = size.height - inset - room * target
            drawLine(line, Offset(inset, y), Offset(size.width - inset, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
        }
    }
}

@Composable
private fun Delta(points: Double) {
    val flat = abs(points) < 0.05
    val color = when {
        flat -> MaterialTheme.colorScheme.onSurfaceVariant
        points > 0 -> LocalExtraColors.current.good
        else -> MaterialTheme.colorScheme.error
    }
    // a box so the chip hugs its text instead of stretching across the column
    Box {
        Tint(color) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!flat) {
                    Ic(R.drawable.ic_trending_up, null, Modifier.size(16.dp).graphicsLayer { scaleY = if (points < 0) -1f else 1f }, color)
                    Spacer(Modifier.width(4.dp))
                }
                Text("${if (flat) "" else if (points > 0) "+" else "−"}${"%.1f".format(abs(points))}%", style = MaterialTheme.typography.labelLarge, color = color)
            }
        }
    }
}

@Composable
private fun Banner(outlook: Outlook, color: Color) {
    Surface(shape = MaterialTheme.shapes.large, color = color.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Ic(if (outlook.tone == Tone.Good) R.drawable.ic_check_circle else R.drawable.ic_warning, null, Modifier.size(18.dp), color)
            Spacer(Modifier.width(8.dp))
            Text(outlook.text, style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}

/** the app's verdict look: the colour itself as text, a wash of it behind */
@Composable
private fun Tint(color: Color, content: @Composable () -> Unit) = Surface(shape = CircleShape, color = color.copy(alpha = 0.14f), content = content)

@Composable
private fun Counter(sign: String, color: Color, label: String, value: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tint(color) {
            Box(Modifier.size(28.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                Text(sign, style = MaterialTheme.typography.titleMedium, color = color)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Step("−", "One less, $label", enabled = value > 0) { onChange(value - 1) }
                Text(
                    "$value",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 28.dp).semantics { contentDescription = "$label, $value" },
                )
                Step("+", "One more, $label", enabled = value < MAX_PLANNED) { onChange(value + 1) }
            }
        }
    }
}

@Composable
private fun Step(sign: String, said: String, enabled: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    IconButton(
        onClick = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onClick() },
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = said },
    ) {
        // talkback reads the button's label, not the sign
        Text(sign, style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics {})
    }
}
