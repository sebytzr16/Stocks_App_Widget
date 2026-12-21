package io.github.sebytzr16.stockwidget.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import io.github.sebytzr16.stockwidget.core.Privacy
import io.github.sebytzr16.stockwidget.ui.theme.Motion
import kotlinx.coroutines.delay
import java.text.NumberFormat

/** A roll that settles with a ~3% overshoot (control point y1 = 1.3), well under 4% of the glyph. */
private val RollEasing = CubicBezierEasing(0.34f, 1.3f, 0.64f, 1f)
private const val ROLL_MS = 600
private const val STAGGER_MS = 25L

/**
 * A number whose changed digits roll up (increase) or down (decrease), right to left with a 25ms
 * stagger. Punctuation, currency and signs stay put; only digits roll, and unchanged digits do not
 * move. Each digit has a fixed tabular slot so the text never changes width mid-roll, and the roll
 * animates graphicsLayer translation/alpha only (no layout work per frame). With [countUp] the
 * first load counts up once over 1.2s. Skipped for masked text, [animate] = false, or when the
 * system removes animations. [color] defaults to the style's colour, else onSurface (never a muted tone).
 */
@Composable
internal fun AnimatedNumber(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Clip,
    countUp: ((Float) -> String)? = null,
    // Rows and lists default to a plain tabular Text. Heroes opt in via countUp or animate.
    animate: Boolean = countUp != null,
) {
    val type = style.copy(fontFeatureSettings = "tnum", fontWeight = fontWeight ?: style.fontWeight)
    val ink = if (color != Color.Unspecified) color
    else if (style.color != Color.Unspecified) style.color
    else MaterialTheme.colorScheme.onSurface
    val reduced = rememberReducedMotion()
    val masked = Privacy.MASK in text
    val numeric = text.any { it.isDigit() }
    val accessible = modifier.clearAndSetSemantics { contentDescription = text }
    if (countUp != null) {
        // Keep this outside the animation branch so scrubbing, masking and lazy reuse
        // cannot restart the initial count. Never save the amount itself.
        var counted by rememberSaveable { mutableStateOf(false) }
        if (masked || reduced || !animate) {
            SideEffect { counted = true }
        } else if (numeric && !counted) {
            val progress = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                progress.animateTo(1f, tween(Motion.ExtraLong, easing = Motion.EmphasizedDecelerate))
                counted = true
            }
            Text(countUp(progress.value), accessible, ink, style = type, maxLines = maxLines, overflow = overflow)
            return
        }
    }
    if (!animate || reduced || masked || !numeric) {
        Text(text, modifier, ink, style = type, maxLines = maxLines, overflow = overflow)
        return
    }

    val value = remember(text) {
        val start = text.indexOfFirst { it.isDigit() }
        val amount = NumberFormat.getNumberInstance().parse(text.substring(start), java.text.ParsePosition(0))?.toDouble() ?: 0.0
        if (text.take(start).any { it == '-' || it == '−' }) -amount else amount
    }
    val last = remember { doubleArrayOf(value) }
    val direction = remember(text) { if (value < last[0]) -1 else 1 }
    SideEffect { last[0] = value }

    // Inline slots let Text handle ordinary line breaking, ellipsis and intrinsic measurements.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val slot = remember(measurer, type, density) {
        val width = measurer.measure("0000000000", type, softWrap = false).size.width / 10f
        Placeholder(with(density) { width.toDp().toSp() }, type.lineHeight, PlaceholderVerticalAlign.Center)
    }
    val built = remember(text, ink, type, slot, direction) {
        // A digit's slot id is its position from the right, so ids survive a change in digit count.
        val rank = IntArray(text.length)
        var digitsRight = 0
        for (i in text.indices.reversed()) {
            rank[i] = digitsRight
            if (text[i].isDigit()) digitsRight++
        }
        val slots = HashMap<String, InlineTextContent>()
        val label = buildAnnotatedString {
            text.forEachIndexed { i, c ->
                if (!c.isDigit()) {
                    append(c)
                } else {
                    val id = (text.length - i).toString()
                    val delayMs = rank[i] * STAGGER_MS
                    appendInlineContent(id, c.toString())
                    slots[id] = InlineTextContent(slot) { digit ->
                        RollingDigit(digit, direction, delayMs, type, ink)
                    }
                }
            }
        }
        label to slots
    }
    Text(built.first, accessible, ink, style = type, inlineContent = built.second, maxLines = maxLines, overflow = overflow)
}

/** One digit slot: when [digit] changes, the old glyph leaves and the new one arrives, in [direction]. */
@Composable
private fun RollingDigit(digit: String, direction: Int, delayMs: Long, type: TextStyle, color: Color) {
    var previous by remember { mutableStateOf(digit) }
    if (previous == digit) {
        Text(digit, color = color, style = type, softWrap = false, maxLines = 1)
    } else {
        RollingChange(previous, digit, direction, delayMs, type, color) { previous = digit }
    }
}

@Composable
private fun RollingChange(
    previous: String, current: String, direction: Int, delayMs: Long,
    type: TextStyle, color: Color, onSettled: () -> Unit,
) {
    val progress = remember(current) { Animatable(0f) }
    LaunchedEffect(current) {
        if (delayMs > 0) delay(delayMs)
        progress.animateTo(1f, tween(ROLL_MS, easing = RollEasing))
        onSettled()
    }
    Box(Modifier.clipToBounds()) {
        Text(
            previous, color = color, style = type, softWrap = false, maxLines = 1,
            modifier = Modifier.graphicsLayer {
                val p = progress.value.coerceIn(0f, 1f)
                translationY = -direction * size.height * p
                alpha = 1f - p
            },
        )
        Text(
            current, color = color, style = type, softWrap = false, maxLines = 1,
            modifier = Modifier.graphicsLayer {
                val p = progress.value
                translationY = direction * size.height * (1f - p)
                alpha = p.coerceIn(0f, 1f)
            },
        )
    }
}
