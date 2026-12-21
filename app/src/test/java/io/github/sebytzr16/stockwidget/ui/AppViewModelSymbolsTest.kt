package io.github.sebytzr16.stockwidget.ui

import io.github.sebytzr16.stockwidget.core.Holding
import io.github.sebytzr16.stockwidget.core.ledger.LedgerPosition
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class AppViewModelSymbolsTest {

    @Test
    fun ledgerSymbolsIncludeShortPositionsAndSkipClosedOnes() {
        val positions = mapOf(
            "LONG" to LedgerPosition(quantity = BigDecimal("2")),
            "SHORT" to LedgerPosition(quantity = BigDecimal("-1.5")),
            "CLOSED" to LedgerPosition(quantity = BigDecimal.ZERO),
        )
        assertEquals(setOf("LONG", "SHORT"), nonzeroLedgerPositionSymbols(positions))
    }

    @Test
    fun legacyHoldingSymbolsIncludeShortPositionsAndSkipClosedOnes() {
        val holdings = mapOf(
            "LONG" to Holding(shares = 2.0, avgCost = 10.0),
            "SHORT" to Holding(shares = -1.0, avgCost = 10.0),
            "CLOSED" to Holding(shares = 0.0, avgCost = 10.0),
            "INVALID" to Holding(shares = Double.NaN, avgCost = 10.0),
        )
        assertEquals(setOf("LONG", "SHORT"), holdingPositionSymbols(holdings))
    }
}
