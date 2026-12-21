package io.github.sebytzr16.stockwidget.ui.recurring

import io.github.sebytzr16.stockwidget.core.Fmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class PlanEditorTest {

    @Test
    fun planAmountsAcceptTheLocalesDecimalSeparator() {
        assertEquals(BigDecimal("1.25"), "1,25".recurringDecimal(Locale.GERMANY))
        assertEquals(BigDecimal("1250.50"), "1.250,50".recurringDecimal(Locale.GERMANY))
        assertEquals(BigDecimal("1.25"), "1.25".recurringDecimal(Locale.US))
        assertEquals(BigDecimal("0.0001"), ".0001".recurringDecimal(Locale.US))
        assertNull("1e400".recurringDecimal(Locale.US))
        assertNull("-1".recurringDecimal(Locale.US))
        assertNull("abc".recurringDecimal(Locale.US))
    }

    @Test
    fun prefillRoundTripsThroughTheLocaleParser() {
        val value = BigDecimal("1234.5")
        for (locale in listOf(Locale.GERMANY, Locale.US)) {
            val text = Fmt.plainDecimal(value, locale)
            assertEquals(value, text.recurringDecimal(locale))
        }
        assertEquals("1234,5", Fmt.plainDecimal(value, Locale.GERMANY))
    }

    @Test
    fun legacyDotDecimalIsNotRereadAsGermanGrouping() {
        assertEquals(BigDecimal("1.234"), "1.234".recurringDecimal(Locale.GERMANY))
        assertEquals(BigDecimal("1234.50"), "1.234,50".recurringDecimal(Locale.GERMANY))
    }

    @Test
    fun planPrefillPreservesTheStoredScale() {
        val value = BigDecimal("100.00")
        for (locale in listOf(Locale.GERMANY, Locale.US)) {
            val text = planDecimalText(value, locale)
            assertEquals(value, text.recurringDecimal(locale))
        }
        assertEquals("100,00", planDecimalText(value, Locale.GERMANY))
        assertEquals("100.00", planDecimalText(value, Locale.US))
    }
}
