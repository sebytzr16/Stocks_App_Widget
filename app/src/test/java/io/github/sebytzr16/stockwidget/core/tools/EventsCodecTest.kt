package io.github.sebytzr16.stockwidget.core.tools

import io.github.sebytzr16.stockwidget.core.Codec
import io.github.sebytzr16.stockwidget.core.Fmt
import io.github.sebytzr16.stockwidget.core.MarketData
import io.github.sebytzr16.stockwidget.core.dividends.DividendMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

class EventsCodecTest {

    private val snapshot = EventsSnapshot(
        symbol = "KO",
        currency = "USD",
        dividends = listOf(
            DividendEvent("KO", 1_732_890_600_000L, BigDecimal("0.485")),
            DividendEvent("KO", 1_741_959_000_000L, BigDecimal("0.51")),
        ),
        splits = listOf(SplitEvent("KO", 1_700_000_000_000L, BigDecimal("2"), BigDecimal("1"))),
        fetchedAt = 1_800_000_000_000L,
    )

    @Test
    fun eventsRoundTripThroughMarketJson() {
        val market = MarketData(events = mapOf("KO" to snapshot))
        val decoded = Codec.decodeMarket(Codec.encodeMarket(market))
        assertEquals(mapOf("KO" to snapshot), decoded.events)
    }

    @Test
    fun marketFilesWithoutEventsDecode() {
        val decoded = Codec.decodeMarket("""{"quotes":{},"fx":{}}""")
        assertTrue(decoded.events.isEmpty())
    }

    @Test
    fun brokenEventRowsAreSkippedNotFatal() {
        val json = """{"quotes":{},"fx":{},"events":{"KO":{"c":"USD","t":1,"d":[[1732890600000,"0.48"],["bad","1"]],"s":[["x","2","1"]]}}}"""
        val decoded = Codec.decodeMarket(json)
        val events = decoded.events.getValue("KO")
        assertEquals(1, events.dividends.size)
        assertTrue(events.splits.isEmpty())
    }

    @Test
    fun hugeEventAmountsAreNotMaterializedOrRendered() {
        val huge = BigDecimal("1E+1000000000")
        val tiny = BigDecimal("1E-1000000000")
        val dividend = DividendEvent("KO", 1_732_890_600_000L, BigDecimal("0.485"))
        val split = SplitEvent("KO", 1_700_000_000_000L, BigDecimal("2"), BigDecimal("1"))
        val snapshot = EventsSnapshot(
            symbol = "KO",
            currency = "USD",
            dividends = listOf(
                dividend,
                DividendEvent("KO", 1_741_959_000_000L, huge),
                DividendEvent("KO", 1_742_000_000_000L, tiny),
            ),
            splits = listOf(split, SplitEvent("KO", 1_700_000_000_001L, huge, BigDecimal.ONE)),
            fetchedAt = 1_800_000_000_000L,
        )
        val encoded = Codec.encodeMarket(MarketData(events = mapOf("KO" to snapshot)))
        assertFalse(encoded, "E+" in encoded)
        assertFalse(encoded, "E-" in encoded)
        assertFalse(encoded, "1000000000" in encoded)
        assertTrue(encoded.length < 1_000)
        assertTrue(encoded, "0.485" in encoded)
        val decoded = Codec.decodeMarket(encoded).events["KO"]
        assertNotNull(decoded)
        assertEquals(listOf(dividend), decoded!!.dividends)
        assertEquals(listOf(split), decoded.splits)
        val rendered = Fmt.plainDecimal(decoded.dividends.single().amountPerShare, Locale.US)
        assertEquals("0.485", rendered)
        assertEquals(
            0.485,
            DividendMetrics.trailingPerShare(decoded.dividends, LocalDate.of(2024, 12, 31))!!.toDouble(),
            0.0,
        )
    }

    @Test
    fun craftedHugeExponentEventRowsAreDroppedOnDecode() {
        val json = """{"quotes":{},"fx":{},"events":{"KO":{"c":"USD","t":1,"d":[[1732890600000,"1E+1000000000"],[1732890600000,"1E-1000000000"],[1732890600000,"0.48"]],"s":[[1700000000000,"1E+1000000000","1"]]}}}"""
        val events = Codec.decodeMarket(json).events.getValue("KO")
        assertEquals(1, events.dividends.size)
        assertEquals(BigDecimal("0.48"), events.dividends.single().amountPerShare)
        assertTrue(events.splits.isEmpty())
    }

    @Test
    fun oversizedRawEventTokensAreRejectedBeforeParsing() {
        val longToken = "9".repeat(200)
        val json = """{"quotes":{},"fx":{},"events":{"KO":{"c":"USD","t":1,"d":[[1732890600000,"$longToken"]],"s":[[1700000000000,"$longToken","1"]]}}}"""
        val events = Codec.decodeMarket(json).events["KO"]
        assertNotNull(events)
        assertTrue(events!!.dividends.isEmpty())
        assertTrue(events.splits.isEmpty())
    }
}
