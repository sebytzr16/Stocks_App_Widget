package io.github.sebytzr16.stockwidget.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import io.github.sebytzr16.stockwidget.ui.components.rememberAppHaptics
import io.github.sebytzr16.stockwidget.ui.components.rememberReducedMotion
import io.github.sebytzr16.stockwidget.ui.theme.Motion
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sebytzr16.stockwidget.R
import io.github.sebytzr16.stockwidget.core.IndexTickerSpeed
import io.github.sebytzr16.stockwidget.ui.MoverItemUi
import io.github.sebytzr16.stockwidget.ui.MoversUi
import io.github.sebytzr16.stockwidget.ui.components.AppIcon
import io.github.sebytzr16.stockwidget.ui.components.AutoTicker
import io.github.sebytzr16.stockwidget.ui.components.MoversTickerHeight
import io.github.sebytzr16.stockwidget.ui.components.trendColor
import io.github.sebytzr16.stockwidget.ui.theme.LocalPalette
import io.github.sebytzr16.stockwidget.ui.theme.cardBorder

/**
 * The slim movers strip under the watchlist. It keeps a stable height (growing only with the font
 * scale, never with a refresh), hides itself when disabled or before the first list is cached, and
 * shows the data timestamp instead of an empty placeholder while offline. The chips scroll slowly
 * like the index ticker, and tapping the label cycles through the categories the user picked.
 */
@Composable
fun MoversStrip(
    movers: List<MoversUi>,
    enabled: Boolean,
    speed: IndexTickerSpeed,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    onChoose: () -> Unit,
) {
    if (!enabled || movers.isEmpty()) return
    var index by rememberSaveable(movers.map { it.key }) { mutableStateOf(0) }
    var info by rememberSaveable { mutableStateOf(false) }
    var turns by rememberSaveable { mutableStateOf(0) }
    val current = movers[index.coerceIn(0, movers.lastIndex)]
    val next = movers[(index.coerceIn(0, movers.lastIndex) + 1) % movers.size]
    val haptics = rememberAppHaptics()
    val reduced = rememberReducedMotion()
    val shift = with(LocalDensity.current) { 24.dp.roundToPx() }
    val cycle: () -> Unit = {
        haptics.tick()
        index = (index + 1) % movers.size
        turns += 1
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(start = HomeGutter, bottom = 4.dp)) {
            MoversHeader(
                label = label(current),
                nextLabel = next.categoryLabel,
                turns = turns,
                canCycle = movers.size > 1,
                onCycle = cycle,
                onChoose = onChoose,
                onInfo = { info = true },
            )
            // Looked up by key so a data refresh updates the chips without replaying the slide.
            AnimatedContent(
                targetState = current.key,
                modifier = Modifier.fillMaxWidth().padding(end = HomeGutter).height(MoversTickerHeight),
                transitionSpec = {
                    if (reduced) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(tween(350, easing = Motion.EmphasizedDecelerate)) +
                            slideInHorizontally(tween(350, easing = Motion.EmphasizedDecelerate)) { shift }) togetherWith
                            (fadeOut(tween(200, easing = Motion.EmphasizedDecelerate)) +
                                slideOutHorizontally(tween(350, easing = Motion.EmphasizedDecelerate)) { -shift }) using
                            SizeTransform(clip = false) { _, _ -> snap() }
                    }
                },
                label = "moversChips",
            ) { key ->
                val shown = movers.firstOrNull { it.key == key } ?: current
                AutoTicker(
                    items = shown.items,
                    key = { it.symbol },
                    speedDpPerSec = speed.dpPerSecond,
                    enabled = enabled,
                    onItemClick = { onOpen(it.symbol) },
                    modifier = Modifier.fillMaxWidth(),
                    height = MoversTickerHeight,
                    itemSpacing = 4.dp,
                ) { item -> MoverChip(item) }
            }
        }
    }

    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            title = { Text(stringResource(R.string.movers_title)) },
            text = { Text(stringResource(R.string.movers_disclaimer)) },
            confirmButton = { TextButton(onClick = { info = false }) { Text(stringResource(R.string.done)) } },
        )
    }
}

private fun label(movers: MoversUi): String =
    listOfNotNull(movers.categoryLabel, movers.universeLabel, movers.updated).joinToString(" · ")

@Composable
private fun MoversHeader(
    label: String,
    nextLabel: String,
    turns: Int,
    canCycle: Boolean,
    onCycle: () -> Unit,
    onChoose: () -> Unit,
    onInfo: () -> Unit,
) {
    val reduced = rememberReducedMotion()
    val next = stringResource(R.string.movers_next_category)
    val switchDescription = stringResource(R.string.movers_switch_to, nextLabel)
    val rotation by animateFloatAsState(
        targetValue = turns * 180f,
        animationSpec = Motion.gentle(reduced),
        label = "moversSwitchRotation",
    )
    // The final target reaches the screen edge: shift the row so the info circle lines up with the
    // ticker inset, with every icon centred in its own ripple.
    val actionWidth = 48.dp
    val infoSize = 13.dp
    val endShift = actionWidth / 2 - HomeGutter - infoSize * (10f / 24f)
    val heading = if (label.isEmpty()) stringResource(R.string.movers_title) else label
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 22.dp)
                .then(if (canCycle) Modifier.clickable(onClick = onCycle).semantics { contentDescription = next } else Modifier),
        ) {
            Crossfade(targetState = heading, animationSpec = Motion.tween(Motion.Short, Motion.Standard, reduced = reduced), label = "moversLabel") { text ->
                Text(
                    text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // The final target reaches the screen edge. Align the visible circle (20 of the
        // vector's 24 units) with the ticker inset, including in RTL layouts.
        val action = Modifier.size(actionWidth, 24.dp).minimumInteractiveComponentSize()
        Row(Modifier.offset(x = endShift), verticalAlignment = Alignment.CenterVertically) {
            if (canCycle) IconButton(onClick = onCycle, modifier = action) {
                AppIcon(
                    R.drawable.ic_swap_horiz,
                    switchDescription,
                    Modifier.size(17.dp).graphicsLayer { rotationZ = rotation },
                    tint = LocalPalette.current.text3,
                )
            }
            IconButton(onClick = onChoose, modifier = action) {
                AppIcon(R.drawable.ic_arrow_down, stringResource(R.string.movers_categories), Modifier.size(17.dp), tint = LocalPalette.current.text3)
            }
            IconButton(onClick = onInfo, modifier = action) {
                AppIcon(R.drawable.ic_info, stringResource(R.string.movers_disclaimer), Modifier.size(infoSize), tint = LocalPalette.current.text3)
            }
        }
    }
}

@Composable
private fun MoverChip(item: MoverItemUi) {
    val arrow = when (item.up) {
        true -> "▲"
        false -> "▼"
        null -> null
    }
    val tint = item.up?.let { trendColor(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        border = cardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.padding(vertical = 3.dp).fillMaxHeight(),
    ) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(item.display + "  ", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(arrow, item.change).joinToString(" "),
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    maxLines = 1,
                )
                item.price?.let {
                    Text(
                        " · $it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
