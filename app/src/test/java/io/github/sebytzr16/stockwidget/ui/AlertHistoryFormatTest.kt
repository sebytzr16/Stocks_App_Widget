package io.github.sebytzr16.stockwidget.ui

import io.github.sebytzr16.stockwidget.core.AlertHistoryEntry
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.PORTFOLIO_SYMBOL
import io.github.sebytzr16.stockwidget.ui.detail.alertHistoryCurrency
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertHistoryFormatTest {

    @Test
    fun portfolioHistoryKeepsItsFiringCurrencyWhenHomeCurrencyChanges() {
        val entry = AlertHistoryEntry(
            1L, PORTFOLIO_SYMBOL, AlertKind.PORTFOLIO_ABOVE, 10_000.0, 12_000.0, 1000L,
            currency = "EUR",
        )
        assertEquals("EUR", alertHistoryCurrency(entry, homeCurrency = "USD"))

        // Older rows without a recorded currency still use the current home currency.
        assertEquals("USD", alertHistoryCurrency(entry.copy(currency = ""), homeCurrency = "USD"))
    }
}
