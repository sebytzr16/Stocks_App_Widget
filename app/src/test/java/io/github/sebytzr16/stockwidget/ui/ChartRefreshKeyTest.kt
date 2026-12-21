package io.github.sebytzr16.stockwidget.ui

import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.MarketData
import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.RangeSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ChartRefreshKeyTest {

    @Test
    fun nonDayRangesReloadOnFullRefreshButNotOnLiveQuoteTicks() {
        val request = ChartRequest("AAPL", ChartRange.M1)
        val base = MarketData(lastSuccess = 100L, lastAttempt = 100L)
        val liveTick = base.copy(
            quotes = mapOf("AAPL" to Quote("AAPL", price = 101.0, fetchedAt = 200L, marketTime = 200L)),
        )
        assertEquals(chartRefreshKey(request, base), chartRefreshKey(request, liveTick))

        val refreshed = base.copy(lastSuccess = 300L, lastAttempt = 300L)
        assertNotEquals(chartRefreshKey(request, base), chartRefreshKey(request, refreshed))

        // A failed full refresh still retries the chart load.
        val retried = base.copy(lastAttempt = 150L)
        assertNotEquals(chartRefreshKey(request, base), chartRefreshKey(request, retried))
    }

    @Test
    fun dayRangeStillFollowsItsQuoteSeries() {
        val request = ChartRequest("AAPL", ChartRange.D1)
        val first = RangeSeries(listOf(PricePoint(1_000L, 10.0), PricePoint(2_000L, 11.0)), 9.0)
        val second = RangeSeries(listOf(PricePoint(1_000L, 10.0), PricePoint(2_000L, 12.0)), 9.0)
        val market = MarketData(lastSuccess = 100L, lastAttempt = 100L)
        val withFirst = market.copy(quotes = mapOf("AAPL" to Quote("AAPL", price = 11.0, dayChart = first)))
        val withSecond = market.copy(quotes = mapOf("AAPL" to Quote("AAPL", price = 12.0, dayChart = second)))
        assertNotEquals(chartRefreshKey(request, withFirst), chartRefreshKey(request, withSecond))
        assertEquals(
            chartRefreshKey(request, withFirst),
            chartRefreshKey(request, withFirst.copy(lastSuccess = 200L, lastAttempt = 200L)),
        )
    }
}
