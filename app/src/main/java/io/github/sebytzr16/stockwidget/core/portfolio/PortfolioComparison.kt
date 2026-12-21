package io.github.sebytzr16.stockwidget.core.portfolio

import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.tools.CompareSeries
import java.math.BigDecimal
import java.time.LocalDate

data class PortfolioComparison(val portfolio: List<Double?>, val benchmark: List<Double?>) {
    companion object {
        /**
         * Put both lines on the portfolio's daily timeline and use a common base. A benchmark
         * close carries across non-trading days, including the requested starting date. When
         * [displayDates] is supplied, the daily return chain is computed first and then sampled
         * onto those chart dates, so skipped days cannot drop dividends, fees or cash flows.
         */
        fun normalize(
            history: List<PortfolioHistoryPoint>,
            benchmark: List<PricePoint>,
            displayDates: List<LocalDate>? = null,
        ): PortfolioComparison? {
            val (first, last) = PortfolioReturns.returnWindow(history) ?: return null
            val closes = benchmark.filter { it.price.isFinite() && it.price > 0.0 }
                .sortedBy { it.time }
                .filter { PortfolioAnalytics.utcDate(it.time) <= history[last].date }
            val dated = closes.map { PortfolioAnalytics.utcDate(it.time) }
            var closeIndex = -1
            var baseDay = -1
            var baseClose = -1
            val matched = history.mapIndexed { index, point ->
                while (closeIndex < dated.lastIndex && dated[closeIndex + 1] <= point.date) closeIndex++
                if (baseDay == -1 && index in first until last && closeIndex >= 0 &&
                    point.marketValue?.signum() == 1 && point.contributions != null
                ) {
                    baseDay = index
                    baseClose = closeIndex
                }
                closeIndex
            }
            if (baseDay == -1) return null
            val normalized = CompareSeries.normalize(closes.subList(baseClose, closes.size)) ?: return null
            // Compare like with like: the portfolio line is the cash-flow-adjusted return
            // chain, not the raw value change that deposits and withdrawals would inflate.
            val growth = PortfolioReturns.growthChain(history.subList(baseDay, last + 1)).series
            val indexByDate = history.indices.associateBy { history[it].date }
            val displayed = displayDates?.map { indexByDate[it] ?: -1 } ?: history.indices.toList()
            val hundred = BigDecimal.valueOf(100)
            val portfolio = displayed.map { index ->
                if (index < 0) null else growth.getOrNull(index - baseDay)?.let { factor ->
                    (factor.subtract(BigDecimal.ONE) * hundred)
                        .toDouble().takeIf(Double::isFinite)
                }
            }
            val benchmarkLine = displayed.map { index ->
                if (index !in baseDay..last) null else {
                    val close = matched[index]
                    if (close < 0) null else normalized.percent[close - baseClose].takeIf(Double::isFinite)
                }
            }
            return PortfolioComparison(portfolio, benchmarkLine)
        }
    }
}
