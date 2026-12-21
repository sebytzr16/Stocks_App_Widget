package io.github.sebytzr16.stockwidget.core

enum class DataStatus { CURRENT, STALE, UNAVAILABLE }

/** Uses the regular-session quote time and the time the response reached the app. */
fun quoteDataStatus(quote: Quote?, now: Long, refreshMinutes: Int): DataStatus {
    if (quote == null || !quote.hasPrice) return DataStatus.UNAVAILABLE
    val phase = MarketHours.status(quote, now).phase
    val open = phase == MarketPhase.OPEN || phase == MarketPhase.ALWAYS
    // The latest close can legitimately predate the current date by a long weekend.
    val staleAfter = if (open) RefreshSchedule.freshnessMinutes(refreshMinutes) * 60_000L else 4 * 86_400_000L
    val fetchAge = now - quote.fetchedAt
    val marketAge = now - quote.marketTime
    if (quote.fetchedAt <= 0L || fetchAge > staleAfter ||
        (quote.marketTime > 0L && marketAge > staleAfter)
    ) return DataStatus.STALE
    return DataStatus.CURRENT
}

/**
 * True when [quote] may be presented as a live last trade: its market is open (or always open)
 * and both its trade and fetch stamps are present and within the configured freshness window.
 * A failed refresh, halted symbol or delayed feed leaves the stamps old, so this is false and
 * the header keeps the "Last trade ... may be delayed" caption instead.
 */
fun isLiveQuote(quote: Quote?, now: Long, refreshMinutes: Int): Boolean {
    if (quote == null || !quote.hasPrice) return false
    val phase = MarketHours.status(quote, now).phase
    if (phase != MarketPhase.OPEN && phase != MarketPhase.ALWAYS) return false
    if (quoteDataStatus(quote, now, refreshMinutes) != DataStatus.CURRENT) return false
    if (quote.marketTime <= 0L || quote.fetchedAt <= 0L) return false
    val maxAge = RefreshSchedule.freshnessMinutes(refreshMinutes) * 60_000L
    return now - quote.fetchedAt in 0..maxAge && now - quote.marketTime in 0..maxAge
}
