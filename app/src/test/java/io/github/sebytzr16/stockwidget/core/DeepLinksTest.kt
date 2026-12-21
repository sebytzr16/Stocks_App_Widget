package io.github.sebytzr16.stockwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinksTest {

    @Test
    fun acceptsOrdinaryTickers() {
        listOf("AAPL", "BRK-B", "BRK.B", "^GSPC", "BTC-USD", "A=B", "a1").forEach {
            assertTrue(it, DeepLinks.isValidSymbol(it))
        }
    }

    @Test
    fun rejectsAnythingThatIsNotAPlainSymbol() {
        listOf("", "AAPL/US", "AAPL MSFT", "AAPL\n", "%5EGSPC", "A".repeat(21), "A".repeat(20) + "B").forEach {
            assertFalse(it, DeepLinks.isValidSymbol(it))
        }
    }

    @Test
    fun acceptsSymbolsAtTheLengthLimit() {
        assertTrue(DeepLinks.isValidSymbol("A".repeat(20)))
    }

    @Test
    fun onlyTheSymbolHostCounts() {
        assertTrue(DeepLinks.isSymbolLink("stockwidget", "symbol"))
        assertTrue(DeepLinks.isSymbolLink("STOCKWIDGET", "SYMBOL"))
        assertFalse(DeepLinks.isSymbolLink("https", "symbol"))
        assertFalse(DeepLinks.isSymbolLink("stockwidget", "search"))
        assertFalse(DeepLinks.isSymbolLink(null, null))
    }

    @Test
    fun theLinkTargetMatchesTheManifestFilter() {
        assertEquals("stockwidget", DeepLinks.SCHEME)
        assertEquals("symbol", DeepLinks.HOST)
    }

    @Test
    fun sharedTextExtractsAPlausibleTicker() {
        assertEquals("AAPL", DeepLinks.tickerFromSharedText("AAPL"))
        assertEquals("AAPL", DeepLinks.tickerFromSharedText("  aapl  "))
        assertEquals("AAPL", DeepLinks.tickerFromSharedText("AAPL is at \$227.48 (+1.2% today)"))
        assertEquals("MSFT", DeepLinks.tickerFromSharedText("Look at \$MSFT today"))
        assertEquals("NVDA", DeepLinks.tickerFromSharedText("https://finance.yahoo.com/quote/NVDA?p=NVDA"))
        assertEquals("BRK.B", DeepLinks.tickerFromSharedText("BRK.B"))
        assertEquals("^GSPC", DeepLinks.tickerFromSharedText("^GSPC"))
        assertEquals("F", DeepLinks.tickerFromSharedText("F is at \$12.00 (+0.5% today)"))
        assertEquals("TSLA", DeepLinks.tickerFromSharedText("TSLA: strong quarter"))
    }

    @Test
    fun sharedTextWithoutASymbolIsIgnored() {
        listOf(null, "", "   ", "hello world", "A great company", "javascript:alert(1)", "A".repeat(21),
            "Price is \$180.00", "https://example.com/NEWS", "\$" + "A".repeat(21)).forEach {
            assertEquals(it, null, DeepLinks.tickerFromSharedText(it))
        }
    }
}
