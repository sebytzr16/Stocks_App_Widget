package io.github.sebytzr16.stockwidget.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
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
import java.text.NumberFormat

/** Keep punctuation, currency, and signs in the original locale. Only digits roll. */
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
    animate: Boolean = true,
) {
    val type = style.copy(fontFeatureSettings = "tnum", fontWeight = fontWeight ?: style.fontWeight)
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
                progress.animateTo(1f, tween(450))
                counted = true
            }
            Text(countUp(progress.value), accessible, color, style = type, maxLines = maxLines, overflow = overflow)
            return
        }
    }
    if (!animate || reduced || masked || !numeric) {
        Text(text, modifier, color, style = type, maxLines = maxLines, overflow = overflow)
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
    val slots = mutableMapOf<String, InlineTextContent>()
    val label = buildAnnotatedString {
        text.forEachIndexed { i, c ->
            if (!c.isDigit()) {
                append(c)
            } else {
                val id = (text.length - i).toString()
                appendInlineContent(id, c.toString())
                slots[id] = InlineTextContent(slot) { digit ->
                    AnimatedContent(
                        targetState = digit,
                        modifier = Modifier.clipToBounds(),
                        transitionSpec = {
                            slideInVertically(tween(300)) { it * direction } togetherWith
                                slideOutVertically(tween(300)) { -it * direction }
                        },
                        label = "Digit",
                    ) {
                        Text(it, color = color, style = type, softWrap = false, maxLines = 1)
                    }
                }
            }
        }
    }
    Text(label, accessible, color, style = type, inlineContent = slots, maxLines = maxLines, overflow = overflow)
}
