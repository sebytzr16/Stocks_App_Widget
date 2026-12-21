package io.github.sebytzr16.stockwidget.core

import java.time.Instant
import java.time.ZoneId

/**
 * Where an exchange is in its trading day, with the moment that changes and how far the regular
 * session has run. [progress] is null unless the regular session is trading, so the home screen
 * can hide its progress bar while closed.
 */
data class SessionStatus(
    val phase: MarketPhase,
    /** When [phase] ends: the close while trading, the next open while closed. */
    val until: Instant? = null,
    /** Fraction (0..1) of the regular session already traded; null outside the regular session. */
    val progress: Float? = null,
)

/**
 * [exchange]'s session at [now], from its calendar alone: weekends, exchange holidays, early
 * closes and DST all come from [ExchangeCalendar]. When [quote] is given, its own session for
 * today stays authoritative (Yahoo sometimes reports special hours), exactly as in
 * [MarketHours.status].
 */
fun sessionStatus(now: Instant, exchange: ExchangeCalendar, quote: Quote? = null): SessionStatus {
    if (quote != null) {
        val status = MarketHours.status(quote, now.toEpochMilli())
        val session = regularSessionFor(now, exchange, quote)
        val progress = if (status.phase == MarketPhase.OPEN && session != null && now.toEpochMilli() in session) {
            fraction(now.toEpochMilli(), session)
        } else null
        return SessionStatus(status.phase, status.until?.let { Instant.ofEpochMilli(it) }, progress)
    }
    val t = now.toEpochMilli()
    val date = now.atZone(exchange.zone).toLocalDate()
    val regular = exchange.regularSession(date)
    if (regular != null) {
        if (t in regular) return SessionStatus(MarketPhase.OPEN, Instant.ofEpochMilli(regular.end), fraction(t, regular))
        val pre = exchange.preSession(date)
        if (pre != null && t in pre) return SessionStatus(MarketPhase.PRE, Instant.ofEpochMilli(regular.start))
        val post = exchange.postSession(date)
        if (post != null && t in post) return SessionStatus(MarketPhase.POST, Instant.ofEpochMilli(post.end))
    }
    return SessionStatus(MarketPhase.CLOSED, Instant.ofEpochMilli(exchange.nextRegularOpen(t)))
}

/** Time left until a session event, bucketed for a countdown line ("<1m", "25m", "2h 14m", "2d 12h"). */
sealed interface Countdown {
    /** Less than a minute left. */
    data object UnderMinute : Countdown
    data class Minutes(val minutes: Long) : Countdown
    data class Hours(val hours: Long, val minutes: Long) : Countdown
    data class Days(val days: Long, val hours: Long) : Countdown
}

/** [until] minus [now] in whole minutes, rounded down; past events count as under a minute. */
fun countdownTo(now: Instant, until: Instant): Countdown {
    val minutes = ((until.toEpochMilli() - now.toEpochMilli()) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1L -> Countdown.UnderMinute
        minutes < 60L -> Countdown.Minutes(minutes)
        minutes < 24 * 60L -> Countdown.Hours(minutes / 60, minutes % 60)
        else -> Countdown.Days(minutes / (24 * 60), (minutes % (24 * 60)) / 60)
    }
}

/** The regular session whose progress the bar shows: the quote's own today, else the calendar's. */
private fun regularSessionFor(now: Instant, exchange: ExchangeCalendar, quote: Quote): Session? {
    val own = quote.regular
    if (own != null && sameDay(own.start, now, exchange.zone)) return own
    return exchange.regularSession(now.atZone(exchange.zone).toLocalDate())
}

private fun sameDay(t: Long, now: Instant, zone: ZoneId): Boolean =
    Instant.ofEpochMilli(t).atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate()

private fun fraction(now: Long, session: Session): Float? {
    val span = session.end - session.start
    if (span <= 0L) return null
    return ((now - session.start).toFloat() / span.toFloat()).coerceIn(0f, 1f)
}
