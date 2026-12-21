package io.github.sebytzr16.stockwidget.core.alerts

import io.github.sebytzr16.stockwidget.core.AlertHistoryEntry
import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.MAX_ALERT_HISTORY
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.Settings
import java.time.Instant
import java.time.ZoneId

/** Decides whether an alert should notify now and keeps its persisted history bounded. */
object AlertDelivery {

    /** The most history rows kept in user.json. */
    const val HISTORY_LIMIT = MAX_ALERT_HISTORY

    private const val MINUTES_PER_DAY = 24 * 60

    /** True when [now] falls inside the user's quiet-hours window, including a window across midnight. */
    fun isQuietAt(settings: Settings, now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (!settings.quietHoursEnabled) return false
        val start = settings.quietStartMinutes.mod(MINUTES_PER_DAY)
        val end = settings.quietEndMinutes.mod(MINUTES_PER_DAY)
        if (start == end) return false
        val time = Instant.ofEpochMilli(now).atZone(zone).toLocalTime()
        val minute = time.hour * 60 + time.minute
        return if (start < end) minute in start until end else minute >= start || minute < end
    }

    /** True while the user's snooze on this alert has not expired yet. */
    fun isSnoozed(alert: PriceAlert, now: Long): Boolean = alert.snoozedUntil > now

    /** False when alerts are off, the alert is snoozed, or quiet hours are active. */
    fun shouldNotify(
        alert: PriceAlert,
        settings: Settings,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean = settings.alertsEnabled &&
        !isSnoozed(alert, now) &&
        !isQuietAt(settings, now, zone)

    /** The persisted history row for [hit]. */
    fun entryFor(hit: AlertHit, firedAt: Long): AlertHistoryEntry = AlertHistoryEntry(
        alertId = hit.alert.id,
        symbol = hit.alert.symbol,
        kind = hit.alert.kind,
        value = hit.alert.value,
        firedAt = firedAt,
        percent = hit.percent,
        level = hit.level,
        portfolioValue = hit.portfolioValue,
        volumeRatio = hit.volumeRatio,
    )

    /** Prepends [additions] to [current] and keeps only the newest [limit] rows. */
    fun appendHistory(
        current: List<AlertHistoryEntry>,
        additions: List<AlertHistoryEntry>,
        limit: Int = HISTORY_LIMIT,
    ): List<AlertHistoryEntry> {
        if (limit <= 0) return emptyList()
        return (additions.asReversed() + current).take(limit)
    }
}
