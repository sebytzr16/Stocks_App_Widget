package io.github.sebytzr16.stockwidget.ui

import io.github.sebytzr16.stockwidget.core.Holding
import io.github.sebytzr16.stockwidget.core.MarketData
import io.github.sebytzr16.stockwidget.core.MarketPhase
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.Session
import io.github.sebytzr16.stockwidget.core.Settings
import io.github.sebytzr16.stockwidget.core.UserData
import io.github.sebytzr16.stockwidget.core.Watchlist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant

class FollowedMarketsTest {
    @Test
    fun openFirstWithStableOrderAcrossIndicesListsAndHoldings() {
        val user = UserData(
            settings = Settings(indices = listOf("^FTSE", "^IXIC")),
            watchlists = listOf(
                Watchlist("a", "First", listOf("AAPL", "IBM", "BTC-USD")),
                Watchlist("b", "Second", listOf("IBM", "ETH-USD", "SHOP.TO")),
            ),
            holdings = mapOf("7203.T" to Holding(1.0, 100.0)),
        )
        val quotes = listOf(
            Quote("^FTSE", exchange = "London"),
            Quote("^IXIC", exchange = "NMS"),
            Quote("AAPL", exchange = "NASDAQ"),
            Quote("IBM", exchange = "NYSE"),
            Quote("BTC-USD", exchange = "CCC"),
            Quote("ETH-USD", exchange = "CCC", type = "CRYPTOCURRENCY"),
            Quote("SHOP.TO", exchange = "Toronto (TSX)"),
            Quote("7203.T", exchange = "Tokyo"),
            Quote("UNTRACKED", exchange = "ASX"),
        )
        // London and Tokyo are closed. The US and Canada are still trading.
        val now = Instant.parse("2026-06-09T18:00:00Z").toEpochMilli()
        val markets = followedMarkets(user, MarketData(quotes.associateBy { it.symbol }), now)
        assertEquals(listOf("US", "CCC", "TSX", "LSE", "TYO"), markets.map { it.exchange })
        assertEquals(listOf(true, true, true, false, false), markets.map { it.open })
    }

    @Test
    fun defaultIndicesAndUsListingsShareOneClockWithUncachedBitcoinFirstAfterClose() {
        val user = UserData(
            watchlists = listOf(Watchlist("a", "First", listOf("AAPL", "IBM"))),
            holdings = mapOf("BTC-USD" to Holding(0.1, 100.0)),
        )
        val quotes = listOf(
            Quote("^GSPC", exchange = "S&P"),
            Quote("^IXIC", exchange = "NASDAQ"),
            Quote("^DJI", exchange = "Dow Jones"),
            Quote("AAPL", exchange = "NMS"),
            Quote("IBM", exchange = "NYSE"),
        )
        val now = Instant.parse("2026-06-09T21:00:00Z").toEpochMilli()
        val markets = followedMarkets(user, MarketData(quotes.associateBy { it.symbol }), now)
        assertEquals(listOf("CCC", "US"), markets.map { it.exchange })
        assertEquals(MarketPhase.ALWAYS, markets.first().session.phase)
        assertEquals(listOf(true, false), markets.map { it.open })
    }

    @Test
    fun sharedZoneMergesOnlyMatchingRegularHours() {
        val open = Instant.parse("2026-06-09T07:00:00Z").toEpochMilli()
        val close = Instant.parse("2026-06-09T15:30:00Z").toEpochMilli()
        val quotes = listOf(
            Quote("^GDAXI", exchange = "DAX"),
            Quote("ABC", exchange = "Other", exchangeZone = "Europe/Berlin", regular = Session(open, close)),
            Quote("XYZ", exchange = "Frankfurt"),
        )
        val user = UserData(settings = Settings(indices = quotes.map { it.symbol }))
        val markets = followedMarkets(user, MarketData(quotes.associateBy { it.symbol }), open)
        assertEquals(listOf("XETRA", "FRA"), markets.map { it.exchange })
    }

    @Test
    fun afterHoursCountsDownToNextRegularOpen() {
        val user = UserData(settings = Settings(indices = listOf("^IXIC")))
        val market = MarketData(mapOf("^IXIC" to Quote("^IXIC", exchange = "NASDAQ")))
        val now = Instant.parse("2026-06-09T21:00:00Z").toEpochMilli()
        val entry = followedMarkets(user, market, now).single()
        assertFalse(entry.open)
        assertEquals(Instant.parse("2026-06-10T13:30:00Z"), entry.session.until)
    }
}
