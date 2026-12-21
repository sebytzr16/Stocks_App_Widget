package io.github.sebytzr16.stockwidget.ui.detail

import androidx.compose.foundation.layout.Arrangement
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
import io.github.sebytzr16.stockwidget.ui.components.InsightBar
import io.github.sebytzr16.stockwidget.ui.components.trendColor
import java.io.IOException
import java.time.Instant
import kotlin.math.abs

/** One cached daily history supplies all horizons. Never substitute a listing date for a missing period. */
@Composable
internal fun PerformanceStrip(vm: AppViewModel, detail: DetailUi, adjusted: Boolean) {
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
            range.label to close?.takeIf { it.isFinite() && it > 0 }?.let { (current / it - 1) * 100 }
        }
    }
    val max = returns.mapNotNull { it.second?.let { change -> abs(change) } }.maxOrNull() ?: return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        returns.forEach { (label, change) ->
            val color = if (change == null || change == 0.0) MaterialTheme.colorScheme.onSurfaceVariant else trendColor(change > 0)
            val amount = Fmt.percent(change)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.labelMedium)
                InsightBar(
                    (abs(change ?: 0.0) / max.coerceAtLeast(0.001)).toFloat(),
                    color, "$label $amount", Modifier.fillMaxWidth(), baseline = 0f,
                )
                Text(amount, style = MaterialTheme.typography.labelSmall, color = color)
            }
        }
    }
}
