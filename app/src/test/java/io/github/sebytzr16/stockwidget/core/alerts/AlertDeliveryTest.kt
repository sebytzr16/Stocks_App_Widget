package io.github.sebytzr16.stockwidget.core.alerts

import io.github.sebytzr16.stockwidget.core.AlertHistoryEntry
import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class AlertDeliveryTest {

    private fun at(hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, 20, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private val quiet = Settings(
        quietHoursEnabled = true,
        quietStartMinutes = 22 * 60,
        quietEndMinutes = 7 * 60,
    )

    @Test
    fun quietHoursHandleWindowsThatCrossMidnight() {
        assertTrue(AlertDelivery.isQuietAt(quiet, at(23), ZoneOffset.UTC))
        assertTrue(AlertDelivery.isQuietAt(quiet, at(0), ZoneOffset.UTC))
        assertTrue(AlertDelivery.isQuietAt(quiet, at(6, 59), ZoneOffset.UTC))
        assertFalse(AlertDelivery.isQuietAt(quiet, at(7), ZoneOffset.UTC))
        assertFalse(AlertDelivery.isQuietAt(quiet, at(12), ZoneOffset.UTC))
        assertFalse(AlertDelivery.isQuietAt(quiet, at(21, 59), ZoneOffset.UTC))
    }

    @Test
    fun aDaytimeWindowStaysInsideItsBoundsAndDisabledQuietHoursNeverApply() {
        val daytime = Settings(quietHoursEnabled = true, quietStartMinutes = 9 * 60, quietEndMinutes = 17 * 60)
        assertTrue(AlertDelivery.isQuietAt(daytime, at(9), ZoneOffset.UTC))
        assertFalse(AlertDelivery.isQuietAt(daytime, at(8, 59), ZoneOffset.UTC))
        assertFalse(AlertDelivery.isQuietAt(daytime, at(17), ZoneOffset.UTC))
        assertFalse(AlertDelivery.isQuietAt(daytime.copy(quietHoursEnabled = false), at(12), ZoneOffset.UTC))
        assertFalse(AlertDelivery.isQuietAt(quiet.copy(quietStartMinutes = 60, quietEndMinutes = 60), at(0, 30), ZoneOffset.UTC))
    }

    @Test
    fun snoozeAndQuietHoursSuppressNotifications() {
        val alert = PriceAlert(1, "AAPL", AlertKind.ABOVE, 100.0, snoozedUntil = at(12) + 60_000L)
        assertFalse(AlertDelivery.shouldNotify(alert, Settings(), at(12), ZoneOffset.UTC))
        assertTrue(AlertDelivery.shouldNotify(alert, Settings(), at(12) + 60_000L, ZoneOffset.UTC))
        assertFalse(AlertDelivery.shouldNotify(alert.copy(snoozedUntil = 0L), quiet, at(23), ZoneOffset.UTC))
        assertFalse(AlertDelivery.shouldNotify(alert.copy(snoozedUntil = 0L), Settings(alertsEnabled = false), at(12), ZoneOffset.UTC))
    }

    @Test
    fun historyKeepsNewestEntriesUpToTheLimit() {
        val entries = (1L..60L).map { AlertHistoryEntry(it, "AAPL", AlertKind.ABOVE, 100.0, firedAt = it) }
        val appended = AlertDelivery.appendHistory(emptyList(), entries.take(1), limit = 50)
        assertEquals(entries.take(1), appended)

        val many = AlertDelivery.appendHistory(entries.dropLast(1).asReversed(), listOf(entries.last()), limit = 50)
        assertEquals(50, many.size)
        assertEquals(60L, many.first().alertId)
        assertEquals(11L, many.last().alertId)
    }

    @Test
    fun entryForCopiesTheHitDetails() {
        val alert = PriceAlert(7, "MSFT", AlertKind.VOLUME_SPIKE, 2.5)
        val hit = AlertHit(alert, Quote("MSFT"), percent = 4.0, level = 10.0, portfolioValue = 12.0, volumeRatio = 3.0)
        val entry = AlertDelivery.entryFor(hit, firedAt = 1234L)
        assertEquals(AlertHistoryEntry(7, "MSFT", AlertKind.VOLUME_SPIKE, 2.5, 1234L, 4.0, 10.0, 12.0, 3.0), entry)
    }
}
