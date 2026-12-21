package io.github.sebytzr16.stockwidget.ui.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.sebytzr16.stockwidget.R
import io.github.sebytzr16.stockwidget.ui.components.rememberAppHaptics
import io.github.sebytzr16.stockwidget.ui.components.rememberReducedMotion
import io.github.sebytzr16.stockwidget.ui.theme.Motion
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.Fmt
import io.github.sebytzr16.stockwidget.core.RangeSeries
import io.github.sebytzr16.stockwidget.core.chart.chartPrices
import io.github.sebytzr16.stockwidget.core.exchangeZone
import io.github.sebytzr16.stockwidget.ui.AppViewModel
import io.github.sebytzr16.stockwidget.ui.DetailUi
import io.github.sebytzr16.stockwidget.ui.components.trendColor
import java.io.IOException
import java.time.Instant
import kotlin.math.abs

/** One cached daily history supplies all horizons. Never substitute a listing date for a missing period. */
@Composable
internal fun PerformanceStrip(vm: AppViewModel, detail: DetailUi, adjusted: Boolean, onSelectRange: (ChartRange) -> Unit = {}) {
    val quote = detail.quote?.takeIf { it.hasPrice } ?: return
    val zone = exchangeZone(quote)
    fun date(time: Long) = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    val today = date(quote.marketTime.takeIf { it > 0 } ?: quote.fetchedAt)
    var history by remember(detail.symbol, today) { mutableStateOf<RangeSeries?>(null) }
    LaunchedEffect(detail.symbol, today) {
        history = try {
            vm.data.range(detail.symbol, ChartRange.Y1)
        } catch (_: IOException) {
            null
        }
    }
    val series = history ?: return
    val prices = remember(series, adjusted) { series.chartPrices(adjusted) }
    val current = prices.livePrice(quote.price)?.takeIf { it.isFinite() } ?: return
    val returns = remember(prices, today, current, zone) {
        val closes = prices.bars.map { date(it.time) to it.close }
        val dates = listOf(
            ChartRange.W1 to today.minusWeeks(1),
            ChartRange.M1 to today.minusMonths(1),
            ChartRange.M3 to today.minusMonths(3),
            ChartRange.YTD to today.withDayOfYear(1).minusDays(1),
            ChartRange.Y1 to today.minusYears(1),
        )
        dates.map { (range, target) ->
            val close = closes.lastOrNull { it.first <= target && it.first >= target.minusDays(7) }?.second
                ?: prices.reference?.takeIf { range == ChartRange.Y1 && closes.firstOrNull()?.first?.isBefore(target.plusDays(8)) == true }
            range to close?.takeIf { it.isFinite() && it > 0 }?.let { (current / it - 1) * 100 }
        }
    }
    val max = returns.mapNotNull { it.second?.let { change -> abs(change) } }.maxOrNull() ?: return
    val haptics = rememberAppHaptics()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        returns.forEachIndexed { index, (range, change) ->
            val name = stringResource(periodName(range))
            val amount = Fmt.percent(change)
            val description = when {
                change == null -> stringResource(R.string.perf_unavailable, name)
                change > 0.0 -> stringResource(R.string.perf_up, name, Fmt.percent(change, signed = false))
                change < 0.0 -> stringResource(R.string.perf_down, name, Fmt.percent(abs(change), signed = false))
                else -> stringResource(R.string.perf_flat, name)
            }
            val color = if (change == null || change == 0.0) MaterialTheme.colorScheme.onSurfaceVariant else trendColor(change > 0)
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) {
                        haptics.tap()
                        onSelectRange(range)
                    }
                    .semantics(mergeDescendants = true) { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(range.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DivergingBar(
                    fraction = (abs(change ?: 0.0) / max.coerceAtLeast(0.001)).toFloat().coerceIn(0f, 1f),
                    gain = (change ?: 0.0) >= 0.0,
                    nonZero = change != null && change != 0.0,
                    color = color,
                    index = index,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                )
                Text(
                    amount,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    color = color,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun periodName(range: ChartRange): Int = when (range) {
    ChartRange.W1 -> R.string.perf_period_1w
    ChartRange.M1 -> R.string.perf_period_1m
    ChartRange.M3 -> R.string.perf_period_3m
    ChartRange.YTD -> R.string.perf_period_ytd
    else -> R.string.perf_period_1y
}

/**
 * A thin track with a centre tick at 0%; the fill starts at the tick and grows right for gains and
 * left for losses. Non-zero values keep at least 4dp. Grows from the centre once, staggered by [index].
 */
@Composable
private fun DivergingBar(fraction: Float, gain: Boolean, nonZero: Boolean, color: Color, index: Int, modifier: Modifier) {
    val reduced = rememberReducedMotion()
    var played by rememberSaveable { mutableStateOf(false) }
    val grow = remember { Animatable(if (played || reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!played && !reduced) {
            delay(index * 60L)
            grow.animateTo(1f, tween(900, easing = Motion.EmphasizedDecelerate))
        }
        played = true
    }
    val track = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.height(8.dp).clearAndSetSemantics { }) {
        val centre = size.width / 2f
        val barHeight = 4.dp.toPx()
        val top = (size.height - barHeight) / 2f
        val round = CornerRadius(barHeight / 2f)
        drawRoundRect(track.copy(alpha = 0.22f), Offset(0f, top), Size(size.width, barHeight), round)
        if (nonZero) {
            val half = centre
            val length = (fraction * half).coerceAtLeast(4.dp.toPx()).coerceAtMost(half) * grow.value
            val left = if (gain) centre else centre - length
            drawRoundRect(color, Offset(left, top), Size(length, barHeight), round)
        }
        drawLine(track, Offset(centre, 0f), Offset(centre, size.height), 1.5.dp.toPx())
    }
}
