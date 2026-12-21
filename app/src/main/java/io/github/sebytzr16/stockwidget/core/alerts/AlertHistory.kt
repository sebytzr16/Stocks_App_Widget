package io.github.sebytzr16.stockwidget.core.alerts

import io.github.sebytzr16.stockwidget.core.AlertHistoryEntry
import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.MAX_ALERT_HISTORY
import io.github.sebytzr16.stockwidget.core.PriceAlert

/**
 * Turns committed [hits] into history rows, newest first, dropping any entry already present
 * for the same alert and firing time so a foreground and a background pass cannot record the
 * same firing twice. Keeps at most [MAX_ALERT_HISTORY] entries.
 */
internal fun appendAlertHistory(
    current: List<AlertHistoryEntry>,
    hits: List<AlertHit>,
    updated: List<PriceAlert>,
    now: Long,
): List<AlertHistoryEntry> {
    if (hits.isEmpty()) return current
    val byId = updated.associateBy { it.id }
    val fresh = hits.map { hit ->
        val a = hit.alert
        val at = byId[a.id]?.lastFiredAt?.takeIf { it > 0L } ?: now
        // A portfolio total of zero is a real value (e.g. after selling everything); a zero
        // quote price for anything else is unavailable data and stays null.
        val price = if (a.kind.isPortfolio) {
            hit.portfolioValue?.takeIf { it.isFinite() && it >= 0.0 }
        } else {
            hit.quote.price.takeIf { it.isFinite() && it > 0.0 }
        }
        AlertDelivery.entryFor(hit, at).copy(
            // A ladder has no single stored value; the crossed level is its threshold. The
            // 52-week kinds have no stored value either, so use the new high/low at fire time.
            // Reminders keep their lead days in periodDays because legacy rows may have value 0.
            threshold = when (a.kind) {
                AlertKind.LADDER -> hit.level ?: a.value
                AlertKind.HIGH_52W -> hit.quote.yearHigh?.takeIf { it.isFinite() && it > 0.0 } ?: hit.quote.price
                AlertKind.LOW_52W -> hit.quote.yearLow?.takeIf { it.isFinite() && it > 0.0 } ?: hit.quote.price
                AlertKind.EARNINGS, AlertKind.DIVIDEND -> a.periodDays.toDouble()
                else -> a.value
            },
            price = price,
            currency = hit.quote.currency,
        )
    }
    return (fresh + current)
        .distinctBy { it.alertId to it.at }
        .sortedByDescending { it.at }
        .take(MAX_ALERT_HISTORY)
}

/** Combines two histories for a merge restore, newest first, capped at [MAX_ALERT_HISTORY]. */
internal fun mergeAlertHistory(
    local: List<AlertHistoryEntry>,
    incoming: List<AlertHistoryEntry>,
): List<AlertHistoryEntry> = (local + incoming)
    .distinctBy { it.alertId to it.at }
    .sortedByDescending { it.at }
    .take(MAX_ALERT_HISTORY)
