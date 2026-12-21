package io.github.sebytzr16.stockwidget.core.alerts

import io.github.sebytzr16.stockwidget.core.AlertHistoryEntry
import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.MAX_ALERT_HISTORY
import io.github.sebytzr16.stockwidget.core.PORTFOLIO_SYMBOL
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.Quote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class AlertHistoryTest {

    private fun quote(symbol: String = "AAPL", price: Double = 130.0) =
        Quote(symbol, price = price, fetchedAt = 1000L, marketTime = 1000L)

    private fun hit(alert: PriceAlert, q: Quote, portfolioValue: Double? = null) =
        AlertHit(alert, q, portfolioValue = portfolioValue)

    @Test
    fun appendTurnsCommittedHitsIntoNewestFirstRowsWithThresholdAndPrice() {
        val first = PriceAlert(1, "AAPL", AlertKind.ABOVE, 120.0, lastFiredAt = 2000L)
        val second = PriceAlert(2, "MSFT", AlertKind.BELOW, 80.0, lastFiredAt = 1000L)
        val updated = listOf(first, second)
        val history = appendAlertHistory(
            emptyList(),
            listOf(hit(first, quote("AAPL", 130.0)), hit(second, quote("MSFT", 79.0))),
            updated,
            now = 9999L,
        )
        assertEquals(listOf(1L, 2L), history.map { it.alertId })
        assertEquals(listOf("AAPL", "MSFT"), history.map { it.symbol })
        assertEquals(AlertKind.ABOVE, history[0].kind)
        assertEquals(120.0, history[0].threshold, 0.0)
        assertEquals(130.0, history[0].price!!, 0.0)
        assertEquals(2000L, history[0].at)
        assertEquals(1000L, history[1].at)
        assertEquals(79.0, history[1].price!!, 0.0)
    }

    @Test
    fun portfolioHitsRecordThePortfolioValueAndUnknownPriceStaysNull() {
        val alert = PriceAlert(3, PORTFOLIO_SYMBOL, AlertKind.PORTFOLIO_ABOVE, 10_000.0, lastFiredAt = 5000L)
        val q = Quote(PORTFOLIO_SYMBOL, price = 10_500.0, fetchedAt = 5000L, marketTime = 5000L)
        val history = appendAlertHistory(
            emptyList(),
            listOf(AlertHit(alert, q, portfolioValue = 12_345.0)),
            listOf(alert),
            9999L,
        )
        assertEquals(PORTFOLIO_SYMBOL, history.single().symbol)
        assertEquals(12_345.0, history.single().price!!, 0.0)
        val missing = appendAlertHistory(emptyList(), listOf(AlertHit(alert, q)), listOf(alert), 9999L)
        assertNull(missing.single().price)
    }

    @Test
    fun zeroPortfolioTotalIsPreservedAsAValue() {
        val alert = PriceAlert(12, PORTFOLIO_SYMBOL, AlertKind.PORTFOLIO_BELOW, 100.0, lastFiredAt = 5000L)
        val q = Quote(PORTFOLIO_SYMBOL, price = 0.0, fetchedAt = 5000L, marketTime = 5000L)
        val history = appendAlertHistory(
            emptyList(),
            listOf(AlertHit(alert, q, portfolioValue = 0.0)),
            listOf(alert),
            9999L,
        )
        assertEquals(0.0, history.single().price!!, 0.0)

        // A zero quote price for a normal symbol is unavailable, not a real value.
        val above = PriceAlert(13, "AAPL", AlertKind.ABOVE, 10.0, lastFiredAt = 5000L)
        val zeroQuote = appendAlertHistory(
            emptyList(),
            listOf(hit(above, quote(price = 0.0))),
            listOf(above),
            9999L,
        )
        assertNull(zeroQuote.single().price)
    }

    @Test
    fun hitWithoutAStoredFiringTimeFallsBackToNow() {
        val alert = PriceAlert(4, "AAPL", AlertKind.MOVE, 2.0)
        val history = appendAlertHistory(emptyList(), listOf(hit(alert, quote())), emptyList(), now = 4321L)
        assertEquals(4321L, history.single().at)
    }

    @Test
    fun historyUsesTheUpdatedAlertsFiringTimeNotTheHitsSnapshot() {
        val hitAlert = PriceAlert(9, "AAPL", AlertKind.ABOVE, 120.0, lastFiredAt = 0L)
        val updated = hitAlert.copy(lastFiredAt = 7777L)
        val history = appendAlertHistory(
            emptyList(),
            listOf(hit(hitAlert, quote())),
            listOf(updated),
            now = 4321L,
        )
        assertEquals(7777L, history.single().at)
    }

    @Test
    fun new52WeekExtremeRecordsTheTriggeringExtremeAsThreshold() {
        val highAlert = PriceAlert(10, "AAPL", AlertKind.HIGH_52W, 0.0, lastFiredAt = 500L)
        val highQuote = Quote("AAPL", price = 101.0, fetchedAt = 1000L, marketTime = 1000L, yearHigh = 101.0)
        val high = appendAlertHistory(
            emptyList(),
            listOf(AlertHit(highAlert, highQuote, percent = 101.0)),
            listOf(highAlert),
            now = 9999L,
        )
        assertEquals(101.0, high.single().threshold, 0.0)

        val lowAlert = PriceAlert(11, "AAPL", AlertKind.LOW_52W, 0.0, lastFiredAt = 500L)
        val lowQuote = Quote("AAPL", price = 59.0, fetchedAt = 1000L, marketTime = 1000L, yearLow = 59.0)
        val low = appendAlertHistory(
            emptyList(),
            listOf(AlertHit(lowAlert, lowQuote, percent = 59.0)),
            listOf(lowAlert),
            now = 9999L,
        )
        assertEquals(59.0, low.single().threshold, 0.0)
    }

    @Test
    fun portfolioHistoryRecordsTheCurrencyAtFiringTime() {
        val alert = PriceAlert(15, PORTFOLIO_SYMBOL, AlertKind.PORTFOLIO_ABOVE, 10_000.0, lastFiredAt = 5000L)
        val q = Quote(PORTFOLIO_SYMBOL, price = 10_500.0, currency = "EUR", fetchedAt = 5000L, marketTime = 5000L)
        val history = appendAlertHistory(
            emptyList(),
            listOf(AlertHit(alert, q, portfolioValue = 10_500.0)),
            listOf(alert),
            9999L,
        )
        assertEquals("EUR", history.single().currency)
    }

    @Test
    fun reminderHistoryRecordsPeriodDaysEvenWhenLegacyValueIsZero() {
        for (kind in listOf(AlertKind.EARNINGS, AlertKind.DIVIDEND)) {
            val alert = PriceAlert(14, "AAPL", kind, 0.0, periodDays = 3, lastFiredAt = 5000L)
            val history = appendAlertHistory(
                emptyList(),
                listOf(hit(alert, quote())),
                listOf(alert),
                9999L,
            )
            assertEquals("$kind lead days", 3.0, history.single().threshold, 0.0)
        }
    }

    @Test
    fun appendDropsEntriesAlreadyRecordedForTheSameAlertAndFiring() {
        val alert = PriceAlert(5, "AAPL", AlertKind.ABOVE, 120.0, lastFiredAt = 2000L)
        val existing = listOf(AlertHistoryEntry(5, "AAPL", AlertKind.ABOVE, 120.0, 130.0, 2000L))
        // A second foreground/background pass with the same committed hit must not duplicate it.
        val again = appendAlertHistory(
            existing,
            listOf(hit(alert, quote()), hit(alert, quote())),
            listOf(alert),
            9999L,
        )
        assertEquals(existing, again)
    }

    @Test
    fun appendAndMergeKeepOnlyTheNewestTwoHundred() {
        val count = MAX_ALERT_HISTORY + 5
        val updated = (1..count).map {
            PriceAlert(it.toLong(), "AAPL", AlertKind.ABOVE, 100.0, lastFiredAt = it * 10L)
        }
        val hits = updated.map { AlertHit(it, quote()) }
        val history = appendAlertHistory(emptyList(), hits, updated, 9999L)
        assertEquals(MAX_ALERT_HISTORY, history.size)
        assertEquals(count.toLong(), history.first().alertId)
        assertEquals(6L, history.last().alertId)
        assertEquals(history.map { it.at }.sortedDescending(), history.map { it.at })

        val local = (1..150).map { AlertHistoryEntry(it.toLong(), "AAPL", AlertKind.ABOVE, 100.0, 100.0, it * 10L) }
        val incoming = (100..250).map { AlertHistoryEntry(it.toLong(), "AAPL", AlertKind.ABOVE, 100.0, 100.0, it * 10L) }
        val merged = mergeAlertHistory(local, incoming)
        assertEquals(MAX_ALERT_HISTORY, merged.size)
        assertEquals(250L, merged.first().alertId)
        assertEquals(51L, merged.last().alertId)
        assertEquals(merged.size, merged.map { it.alertId to it.at }.distinct().size)
    }

    @Test
    fun sameAlertFiringTwiceAtDifferentTimesKeepsBothEntries() {
        val older = AlertHistoryEntry(7L, "AAPL", AlertKind.ABOVE, 100.0, 101.0, 1000L)
        val newer = older.copy(price = 102.0, at = 2000L)
        val others = (1..MAX_ALERT_HISTORY - 2).map {
            AlertHistoryEntry(it.toLong() + 100L, "MSFT", AlertKind.ABOVE, 100.0, 100.0, 10_000L + it)
        }
        val history = mergeAlertHistory(listOf(older) + others, listOf(newer))
        assertEquals(MAX_ALERT_HISTORY, history.size)
        assertEquals(listOf(newer, older), history.takeLast(2))
        assertTrue(history.any { it.alertId == 7L && it.at == 1000L })
        assertTrue(history.any { it.alertId == 7L && it.at == 2000L })
        // The exact same (alertId, at) pair is still deduplicated.
        val again = mergeAlertHistory(history, listOf(older, newer))
        assertEquals(history, again)
        assertEquals(history.size, again.map { it.alertId to it.at }.distinct().size)
    }
}
