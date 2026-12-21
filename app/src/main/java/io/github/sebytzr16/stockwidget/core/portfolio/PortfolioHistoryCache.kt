package io.github.sebytzr16.stockwidget.core.portfolio

import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.Currencies
import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.ledger.Ledger
import io.github.sebytzr16.stockwidget.core.ledger.Transaction
import io.github.sebytzr16.stockwidget.core.tools.SplitEvent
import java.time.LocalDate

/** Identifies one dashboard history build. Live quote and FX ticks within the UTC day reuse it. */
internal data class PortfolioHistoryKey(
    val range: ChartRange,
    val ledger: Ledger,
    val home: String,
    val day: LocalDate,
)

/** Historical inputs only; the live endpoint and performance are recomputed on every request. */
internal data class PortfolioHistoryInputs(
    val from: LocalDate,
    val closes: Map<String, List<PricePoint>>,
    val fx: Map<String, List<PricePoint>>,
    val chartCurrency: Map<String, String>,
    val chartSplits: Map<String, List<SplitEvent>>,
    val provisionalLastBars: Map<String, Long>,
    val requestedSymbols: Set<String> = closes.keys,
    val requestedCurrencies: Collection<String> = fx.keys,
) {
    fun completeFor(home: String): Boolean {
        val target = Currencies.unit(home).major
        return requestedSymbols.all { !closes[it].isNullOrEmpty() } &&
            requestedCurrencies.all {
                val major = Currencies.unit(it).major
                major.isBlank() || major == target || !fx[major].isNullOrEmpty()
            }
    }

    fun rebuild(
        transactions: List<Transaction>,
        quotes: Map<String, Quote>,
        home: String,
        today: LocalDate,
        liveFx: Map<String, Double>,
        maxPoints: Int = PortfolioAnalytics.MAX_HISTORY_POINTS,
        now: Long = System.currentTimeMillis(),
    ): PortfolioHistory = PortfolioAnalytics.history(
        transactions, closes, quotes, fx, home, from, today,
        maxPoints = maxPoints,
        chartCurrency = chartCurrency,
        chartSplits = chartSplits,
        now = now,
        provisionalLastBars = provisionalLastBars,
        liveFx = liveFx,
    )
}

internal class CachedPortfolioHistoryInputs(val value: PortfolioHistoryInputs?)

/** Small bounded cache so recompositions and Live ticks do not refetch the historical series. */
internal class PortfolioHistoryCache(private val maxEntries: Int = 8) {
    private val entries = LinkedHashMap<PortfolioHistoryKey, CachedPortfolioHistoryInputs>(maxEntries + 1, 0.75f, true)

    @Synchronized
    fun get(key: PortfolioHistoryKey): CachedPortfolioHistoryInputs? = entries[key]

    @Synchronized
    fun put(key: PortfolioHistoryKey, value: PortfolioHistoryInputs?) {
        // Return partial data to this caller, but let the next request retry missing series.
        if (value != null && !value.completeFor(key.home)) return
        entries[key] = CachedPortfolioHistoryInputs(value)
        while (entries.size > maxEntries) {
            val eldest = entries.entries.iterator()
            if (eldest.hasNext()) {
                eldest.next()
                eldest.remove()
            } else {
                break
            }
        }
    }
}
