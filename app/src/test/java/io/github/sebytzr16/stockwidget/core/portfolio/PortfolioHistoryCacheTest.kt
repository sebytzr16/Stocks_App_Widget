package io.github.sebytzr16.stockwidget.core.portfolio

import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.ledger.Ledger
import io.github.sebytzr16.stockwidget.core.ledger.Transaction
import io.github.sebytzr16.stockwidget.core.ledger.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class PortfolioHistoryCacheTest {

    private val day = LocalDate.of(2026, 12, 20)
    private val start = day.minusDays(1)
    private val opening = start.toEpochDay() * 86_400_000L
    private val midday = day.toEpochDay() * 86_400_000L + 12 * 3_600_000L
    private val trade = Transaction(
        "t1", "ABC", TransactionType.BUY, opening,
        quantity = BigDecimal.ONE, unitPrice = BigDecimal.TEN, currency = "USD",
    )
    private val inputs = PortfolioHistoryInputs(
        from = start,
        closes = mapOf("ABC" to listOf(PricePoint(opening, 10.0))),
        fx = emptyMap(),
        chartCurrency = mapOf("ABC" to "USD"),
        chartSplits = emptyMap(),
        provisionalLastBars = emptyMap(),
    )

    private fun quote(price: Double) = Quote(
        symbol = "ABC", price = price, currency = "USD", marketTime = midday, fetchedAt = midday,
    )

    @Test
    fun liveTicksWithinTheSameDayReuseCachedHistoricalInputsAndRecomputeTheEndpoint() {
        val cache = PortfolioHistoryCache()
        val key = PortfolioHistoryKey(ChartRange.M3, Ledger(transactions = listOf(trade)), "USD", day)
        cache.put(key, inputs)
        val reused = cache.get(key)?.value
        assertNotNull(reused)
        assertEquals(inputs, reused)
        assertEquals(inputs, cache.get(key.copy(day = day))?.value)

        val first = reused!!.rebuild(listOf(trade), mapOf("ABC" to quote(20.0)), "USD", day, emptyMap(), now = midday)
        val second = reused.rebuild(listOf(trade), mapOf("ABC" to quote(30.0)), "USD", day, emptyMap(), now = midday)
        assertEquals(0, BigDecimal("20").compareTo(first.points.last().marketValue))
        assertEquals(0, BigDecimal("1").compareTo(first.performance.twr))
        assertEquals(0, BigDecimal("30").compareTo(second.points.last().marketValue))
        assertEquals(0, BigDecimal("2").compareTo(second.performance.twr))
    }

    @Test
    fun missingPricesAndFxAreRetriedWithinTheSameDay() {
        val cache = PortfolioHistoryCache()
        val key = PortfolioHistoryKey(ChartRange.M3, Ledger(listOf(trade)), "USD", day)
        cache.put(key, inputs.copy(requestedSymbols = setOf("ABC", "XYZ")))
        assertNull(cache.get(key))
        val partial = inputs.copy(requestedCurrencies = listOf("USD", "GBp"))
        cache.put(key, partial)
        assertNull(cache.get(key))
        cache.put(key, partial.copy(fx = mapOf("GBP" to emptyList())))
        assertNull(cache.get(key))
        val complete = partial.copy(fx = mapOf("GBP" to listOf(PricePoint(opening, 1.3))))
        cache.put(key, complete)
        assertEquals(complete, cache.get(key)?.value)
    }

    @Test
    fun keyChangesWithRangeLedgerHomeAndDay() {
        val ledger = Ledger(transactions = listOf(trade))
        val base = PortfolioHistoryKey(ChartRange.M3, ledger, "USD", day)
        val cache = PortfolioHistoryCache()
        cache.put(base, inputs)
        assertNull(cache.get(base.copy(range = ChartRange.M1)))
        assertNull(cache.get(base.copy(home = "CAD")))
        assertNull(cache.get(base.copy(day = day.plusDays(1))))
        assertNull(cache.get(base.copy(ledger = Ledger(transactions = listOf(trade.copy(quantity = BigDecimal("2")))))))
        assertEquals(inputs, cache.get(base.copy(ledger = Ledger(transactions = listOf(trade))))?.value)
    }

    @Test
    fun nullableResultsAreCachedAndEntriesAreBounded() {
        val cache = PortfolioHistoryCache(maxEntries = 2)
        val first = PortfolioHistoryKey(ChartRange.M3, Ledger(), "USD", day)
        val second = first.copy(range = ChartRange.M1)
        val third = first.copy(range = ChartRange.YTD)
        cache.put(first, null)
        assertNotNull(cache.get(first))
        assertNull(cache.get(first)?.value)
        cache.put(second, inputs)
        cache.put(third, inputs)
        // The least recently used entry is evicted once the cache is full.
        assertNull(cache.get(first))
        assertEquals(inputs, cache.get(second)?.value)
    }
}
