package io.github.sebytzr16.stockwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class DataStatusTest {
    private val now = Instant.parse("2026-10-26T15:00:00Z").toEpochMilli()
    private val minute = 60_000L
    private val quote = Quote(
        "AAPL", price = 100.0, marketTime = now - minute, fetchedAt = now,
        regular = Session(now - 90 * minute, now + 300 * minute),
    )

    @Test
    fun evaluatesTradeAndFetchAgeIndependentlyDuringOpenHours() {
        assertEquals(DataStatus.CURRENT, quoteDataStatus(quote, now, refreshMinutes = 30))
        assertEquals(DataStatus.CURRENT, quoteDataStatus(quote.copy(marketTime = now - 15 * minute), now, refreshMinutes = 30))
        assertEquals(DataStatus.STALE, quoteDataStatus(quote.copy(marketTime = now - 31 * minute), now, refreshMinutes = 30))
        assertEquals(DataStatus.STALE, quoteDataStatus(quote.copy(fetchedAt = now - 31 * minute), now, refreshMinutes = 30))
        assertEquals(DataStatus.CURRENT, quoteDataStatus(quote.copy(marketTime = 0L), now, refreshMinutes = 30))
    }

    @Test
    fun openMarketStalenessFollowsTheConfiguredRefreshInterval() {
        val scheduled = quote.copy(marketTime = now - 46 * minute, fetchedAt = now - 45 * minute)
        assertEquals(DataStatus.CURRENT, quoteDataStatus(scheduled, now, refreshMinutes = 60))
        assertEquals(DataStatus.STALE, quoteDataStatus(scheduled, now, refreshMinutes = 30))
    }

    @Test
    fun recentClosingQuoteRemainsAvailableOnWeekend() {
        val day = 86_400_000L
        val saturday = now + 5 * day
        val friday = now + 4 * day
        val closingQuote = quote.copy(marketTime = friday, fetchedAt = friday)
        assertEquals(DataStatus.CURRENT, quoteDataStatus(closingQuote, saturday, refreshMinutes = 30))
        assertEquals(DataStatus.STALE, quoteDataStatus(quote, saturday, refreshMinutes = 30))
    }

    @Test
    fun handlesAlwaysOpenMarketsAndMissingPrices() {
        val crypto = quote.copy(type = "CRYPTOCURRENCY", regular = null)
        assertEquals(DataStatus.CURRENT, quoteDataStatus(crypto, now, refreshMinutes = 30))
        assertEquals(DataStatus.UNAVAILABLE, quoteDataStatus(quote.copy(price = 0.0), now, refreshMinutes = 30))
        assertEquals(DataStatus.UNAVAILABLE, quoteDataStatus(null, now, refreshMinutes = 30))
    }

    @Test
    fun liveQuoteRequiresFreshTradeAndFetchStampsWhileMarketOpen() {
        val live = quote.copy(type = "CRYPTOCURRENCY", regular = null, marketTime = now - 5_000L, fetchedAt = now)
        assertTrue(isLiveQuote(live, now, refreshMinutes = RefreshSchedule.LIVE))
        assertTrue(isLiveQuote(quote, now, refreshMinutes = RefreshSchedule.LIVE))

        // A failed refresh (old fetch time) or a halted/delayed feed (old trade time) is not live.
        assertFalse(isLiveQuote(live.copy(fetchedAt = now - 9 * minute), now, refreshMinutes = RefreshSchedule.LIVE))
        assertFalse(isLiveQuote(live.copy(marketTime = now - 9 * minute), now, refreshMinutes = RefreshSchedule.LIVE))
        assertFalse(isLiveQuote(quote.copy(marketTime = now - 9 * minute), now, refreshMinutes = RefreshSchedule.LIVE))

        // Missing or future stamps cannot prove a trade is live.
        assertFalse(isLiveQuote(live.copy(marketTime = 0L), now, refreshMinutes = RefreshSchedule.LIVE))
        assertFalse(isLiveQuote(live.copy(fetchedAt = 0L), now, refreshMinutes = RefreshSchedule.LIVE))
        assertFalse(isLiveQuote(live.copy(marketTime = now + minute), now, refreshMinutes = RefreshSchedule.LIVE))

        // Closed markets and missing/zero prices never show Live.
        val closed = quote.copy(regular = Session(now - 10 * 3_600_000L, now - 9 * 3_600_000L))
        assertFalse(isLiveQuote(closed, now, refreshMinutes = RefreshSchedule.LIVE))
        assertFalse(isLiveQuote(live.copy(price = 0.0), now, refreshMinutes = RefreshSchedule.LIVE))
        assertFalse(isLiveQuote(null, now, refreshMinutes = RefreshSchedule.LIVE))
    }
}
