package io.github.sebytzr16.stockwidget.ui.detail

import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.RangeSeries
import io.github.sebytzr16.stockwidget.core.chart.ChartBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailScrubTest {

    @Test
    fun scrubFollowsTheReloadedSeriesAndUsesItsNewPrice() {
        val oldPoint = PricePoint(2_000L, 10.0)
        val reloaded = RangeSeries(
            points = listOf(PricePoint(1_000L, 9.0), PricePoint(2_000L, 11.0)),
            reference = 9.0,
            bars = listOf(
                ChartBar(time = 1_000L, open = 9.0, high = 9.5, low = 8.5, close = 9.0),
                ChartBar(time = 2_000L, open = 10.0, high = 11.5, low = 9.5, close = 11.0),
            ),
        )
        assertEquals(PricePoint(2_000L, 11.0), reconcileScrub(oldPoint, reloaded, adjustedPrices = false))
    }

    @Test
    fun scrubIsClearedWhenItsTimestampIsMissingOrTheChartIsNotReady() {
        val stale = PricePoint(3_000L, 10.0)
        val reloaded = RangeSeries(
            points = listOf(PricePoint(1_000L, 9.0), PricePoint(2_000L, 11.0)),
            reference = 9.0,
        )
        assertNull(reconcileScrub(stale, reloaded, adjustedPrices = false))
        assertNull(reconcileScrub(stale, null, adjustedPrices = false))
        assertNull(reconcileScrub(null, reloaded, adjustedPrices = false))
    }

    @Test
    fun scrubMatchesAMergedBarClosingTime() {
        val merged = RangeSeries(
            points = listOf(PricePoint(1_000L, 10.0), PricePoint(2_000L, 12.0)),
            reference = 9.0,
            bars = listOf(
                ChartBar(time = 1_000L, open = 10.0, high = 12.0, low = 9.5, close = 12.0, endTime = 2_000L),
            ),
        )
        assertEquals(
            PricePoint(2_000L, 12.0),
            reconcileScrub(PricePoint(2_000L, 11.0), merged, adjustedPrices = false),
        )
    }
}
