package io.github.sebytzr16.stockwidget.ui

import io.github.sebytzr16.stockwidget.core.Fmt
import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.Quote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TickerChipTest {
    @Test
    fun newsOnlyShowsSymbolAndChangeWhileHomeKeepsPriceAndSparkline() {
        val quote = Quote(
            symbol = "ABC", name = "ABC Corporation", shortName = "ABC Corp",
            price = 95.0, previousClose = 100.0,
            intraday = listOf(PricePoint(1L, 99.0), PricePoint(2L, 95.0)),
        )
        val news = Ui.tickerChip(quote.symbol, quote, index = false)
        val home = Ui.tickerChip(quote.symbol, quote, index = true)
        assertEquals(quote.symbol, news.name)
        assertEquals(Fmt.UNAVAILABLE, news.value)
        assertEquals(null, news.priceValue)
        assertEquals(quote.price, home.priceValue)
        assertEquals(Fmt.percent(-5.0), news.change)
        assertFalse(news.up)
        assertFalse(news.holidayHint)
        assertEquals(listOf(99.0, 95.0), home.spark)
        assertTrue(news.spark.isEmpty())
    }

    @Test
    fun missingQuoteKeepsTheFilterWithoutInventingPrices() {
        val news = Ui.tickerChip("ABC", null, index = false)
        assertEquals("ABC", news.symbol)
        assertEquals("ABC", news.name)
        assertFalse(news.hasPrice)
        assertEquals(Fmt.UNAVAILABLE, news.value)
        assertTrue(news.spark.isEmpty())
    }
}
