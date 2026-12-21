package io.github.sebytzr16.stockwidget.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sebytzr16.stockwidget.core.MarketPhase
import io.github.sebytzr16.stockwidget.ui.theme.LocalPalette
import io.github.sebytzr16.stockwidget.ui.theme.Motion
import io.github.sebytzr16.stockwidget.ui.theme.cardBorder

@Composable
fun trendColor(up: Boolean): Color = if (up) LocalPalette.current.up else LocalPalette.current.down

/** Shared daily percentage for watchlist prices and news filters. */
@Composable
internal fun TrendPercentPill(percent: String, up: Boolean, compact: Boolean = false) {
    val color = trendColor(up)
    val pad = if (compact) 4.dp else 6.dp
    val style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
    Box(Modifier.background(color.copy(alpha = 0.16f), RoundedCornerShape(if (compact) 6.dp else 8.dp)).padding(horizontal = pad, vertical = 1.dp)) {
        AnimatedNumber(percent, style = style, color = color, fontWeight = FontWeight.SemiBold)
    }
}

/** The market-status dot: green while open, red while closed, the accent before and after hours. */
@Composable
fun marketDotColor(phase: MarketPhase?): Color = when (phase) {
    MarketPhase.OPEN, MarketPhase.ALWAYS -> LocalPalette.current.up
    MarketPhase.PRE, MarketPhase.POST -> MaterialTheme.colorScheme.primary
    MarketPhase.CLOSED -> LocalPalette.current.down
    null -> LocalPalette.current.text3
}

@Composable
fun AppIcon(@DrawableRes icon: Int, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(painterResource(icon), contentDescription, modifier.size(22.dp), tint = tint)
}

/** A rounded neutral container for a group of related content. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    animateSize: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = cardBorder(),
    ) {
        val padded = Modifier.padding(contentPadding)
        val body = if (animateSize) padded.animateContentSize(Motion.gentle(rememberReducedMotion())) else padded
        Column(body, content = content)
    }
}

/** A card heading with an optional trailing action (e.g. "Edit"). */
@Composable
fun CardTitle(text: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

/** A label above a value, used in stats and position grids. */
@Composable
fun LabeledValue(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A settings row with a switch; the whole row toggles. */
@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val haptics = rememberAppHaptics()
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Switch) {
                haptics.toggle(!checked)
                onChange(!checked)
            }
            .heightIn(min = 40.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** A settings row that opens something; shows its current value. */
@Composable
fun ValueRow(title: String, subtitle: String?, value: String?, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The value keeps its measured width, capped at 45% of the row, so a short value such as
        // "CAD" no longer eats half the row while a long one still wraps instead of overflowing.
        val valueCap = maxWidth * 0.45f
        Row(
            Modifier.fillMaxWidth()
                .clickable {
                    haptics.tap()
                    onClick()
                }
                .heightIn(min = 40.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            icon?.let { AppIcon(it, null, Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            value?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = valueCap),
                )
            }
        }
    }
}

/**
 * A compact single-choice segmented control. The selected fill is one pill that slides between
 * the segments with a gentle spring (instant when animations are removed) and each change ticks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val haptics = rememberAppHaptics()
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val position by animateFloatAsState(index.toFloat(), Motion.gentle(reduced), label = "segmentIndicator")
    val fill = MaterialTheme.colorScheme.secondaryContainer
    SingleChoiceSegmentedButtonRow(
        modifier.clip(RoundedCornerShape(50)).drawBehind {
            // Segments share the row's width equally, so the pill is one slot wide.
            val slot = size.width / options.size.coerceAtLeast(1)
            val visualIndex = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) {
                options.lastIndex - position
            } else position
            // Inset by the segment border so the fill sits inside the outline, never over it.
            // The row is taller than the outlined buttons (48dp touch target vs 40dp buttons),
            // so centre the fill on the buttons' height, not the row's.
            val inset = 1.dp.toPx()
            val buttonHeight = minOf(size.height, 40.dp.toPx())
            val top = (size.height - buttonHeight) / 2f + inset
            val bottom = top + buttonHeight - 2 * inset
            val inner = RoundRect(
                left = inset,
                top = top,
                right = size.width - inset,
                bottom = bottom,
                cornerRadius = CornerRadius((bottom - top) / 2f),
            )
            clipPath(Path().apply { addRoundRect(inner) }) {
                drawRect(fill, Offset(visualIndex * slot, 0f), Size(slot, size.height))
            }
        },
    ) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = {
                    if (value != selected) haptics.tick()
                    onSelect(value)
                },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                colors = SegmentedButtonDefaults.colors(activeContainerColor = Color.Transparent),
                icon = {},
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A thin rule between rows inside a card. */
@Composable
fun RowDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

/** A small section label above a card. */
@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, top = 16.dp, bottom = 6.dp),
    )
}

/** Width helper so wide layouts don't stretch content edge to edge. */
/** Shared side margin for cards and content on every screen. */
val ScreenGutter = 12.dp
val ContentMaxWidth = 720.dp

/**
 * The moving highlight used by loading skeletons: a soft low-contrast sweep (1.2s loop) across the
 * container colour. Static when animations are removed. Prefer [shimmer], which animates without
 * recomposing.
 */
@Composable
fun shimmerBrush(): Brush {
    val reduced = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerProgress",
    )
    val base = MaterialTheme.colorScheme.surfaceContainer
    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    if (reduced) return Brush.linearGradient(listOf(base, base))
    val sweep = 600f
    val x = -sweep + progress * sweep * 2f
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(x, 0f),
        end = Offset(x + sweep, sweep),
    )
}

/**
 * Paints a subtle shimmer behind the content: the container tone with a soft highlight sweeping
 * across every 1.2s. The animation state is read while drawing, so nothing recomposes per frame;
 * with animations removed it is a static tone. Apply it to a placeholder box (after clip).
 */
@Composable
fun Modifier.shimmer(): Modifier {
    val reduced = rememberReducedMotion()
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    if (reduced) return this.background(base)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_200, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerProgress",
    )
    return this.drawWithCache {
        val sweep = size.width.coerceAtLeast(1f)
        onDrawBehind {
            drawRect(base)
            val x = -sweep + progress.value * sweep * 2f
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, highlight, Color.Transparent),
                    start = Offset(x, 0f),
                    end = Offset(x + sweep, sweep * 0.3f),
                ),
            )
        }
    }
}

/** A placeholder block shown while real content loads, instead of an indefinite spinner. */
@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    Box(modifier.clip(shape).shimmer())
}
