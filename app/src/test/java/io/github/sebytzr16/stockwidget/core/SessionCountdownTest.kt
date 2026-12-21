package io.github.sebytzr16.stockwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.util.Locale

class SessionCountdownTest {

    private val us = ExchangeCalendars.us

    private fun at(iso: String) = Instant.parse(iso)

    private fun ms(iso: String) = at(iso).toEpochMilli()

    @Test
    fun openMidSession() {
        val s = sessionStatus(at("2026-10-26T15:00:00Z"), us) // Monday 11:00 New York
        assertEquals(MarketPhase.OPEN, s.phase)
        assertEquals(at("2026-10-26T20:00:00Z"), s.until)
        assertEquals(90f / 390f, s.progress!!, 0.001f)
    }

    @Test
    fun beforeOpenSameDay() {
        val s = sessionStatus(at("2026-10-26T07:00:00Z"), us) // Monday 03:00 New York
        assertEquals(MarketPhase.CLOSED, s.phase)
        assertEquals(at("2026-10-26T13:30:00Z"), s.until)
        assertNull(s.progress)
    }

    @Test
    fun fridayAfterCloseOpensMonday() {
        val s = sessionStatus(at("2026-10-24T01:00:00Z"), us) // Friday 21:00 New York
        assertEquals(MarketPhase.CLOSED, s.phase)
        assertEquals(at("2026-10-26T13:30:00Z"), s.until)
        assertNull(s.progress)
    }

    @Test
    fun holidayIsSkipped() {
        val s = sessionStatus(at("2026-04-03T15:00:00Z"), us) // Good Friday, 11:00 New York
        assertEquals(MarketPhase.CLOSED, s.phase)
        assertEquals(at("2026-04-06T13:30:00Z"), s.until) // Monday open
    }

    @Test
    fun dstChangeDay() {
        // DST starts Sunday 2026-03-08: Friday trades on EST, the next open is on EDT.
        val friday = sessionStatus(at("2026-03-06T14:35:00Z"), us) // 09:35 EST
        assertEquals(MarketPhase.OPEN, friday.phase)
        assertEquals(at("2026-03-06T21:00:00Z"), friday.until) // 16:00 EST
        val sunday = sessionStatus(at("2026-03-08T12:00:00Z"), us) // 08:00 EDT
        assertEquals(MarketPhase.CLOSED, sunday.phase)
        assertEquals(at("2026-03-09T13:30:00Z"), sunday.until) // Monday 09:30 EDT
    }

    @Test
    fun preAndAfterHoursCountdown() {
        val pre = sessionStatus(at("2026-10-26T12:00:00Z"), us) // 08:00 New York
        assertEquals(MarketPhase.PRE, pre.phase)
        assertEquals(at("2026-10-26T13:30:00Z"), pre.until)
        assertNull(pre.progress)
        val post = sessionStatus(at("2026-10-26T21:00:00Z"), us) // 17:00 New York
        assertEquals(MarketPhase.POST, post.phase)
        assertEquals(at("2026-10-27T00:00:00Z"), post.until)
        assertNull(post.progress)
    }

    @Test
    fun earlyCloseEndsTheSessionEarly() {
        val open = sessionStatus(at("2026-11-27T17:00:00Z"), us) // 12:00 EST, day after Thanksgiving
        assertEquals(MarketPhase.OPEN, open.phase)
        assertEquals(at("2026-11-27T18:00:00Z"), open.until) // 13:00 EST close
        val post = sessionStatus(at("2026-11-27T21:00:00Z"), us) // 16:00 EST
        assertEquals(MarketPhase.POST, post.phase)
        assertEquals(at("2026-11-27T22:00:00Z"), post.until) // after-hours end at 17:00
    }

    @Test
    fun progressRunsFromZeroToUnderOne() {
        val open = sessionStatus(at("2026-10-26T13:30:00Z"), us)
        assertEquals(0f, open.progress!!, 0.0001f)
        val late = sessionStatus(at("2026-10-26T19:59:00Z"), us) // 15:59 New York
        assertTrue(late.progress!! > 0.99f)
        assertTrue(late.progress!! < 1f)
    }

    @Test
    fun countdownBucketsAndRoundsDown() {
        val now = at("2026-10-26T15:00:00Z")
        assertEquals(Countdown.UnderMinute, countdownTo(now, now.plusSeconds(40)))       // "<1m"
        assertEquals(Countdown.UnderMinute, countdownTo(now, now.plusMillis(59_999L)))   // still "<1m"
        assertEquals(Countdown.Minutes(1), countdownTo(now, now.plusSeconds(60)))
        assertEquals(Countdown.Minutes(25), countdownTo(now, now.plusSeconds(25 * 60L))) // "25m"
        assertEquals(Countdown.Hours(2, 14), countdownTo(now, now.plusSeconds(2 * 3600L + 14 * 60L))) // "2h 14m"
        assertEquals(Countdown.Hours(9, 3), countdownTo(now, now.plusSeconds(9 * 3600L + 3 * 60L)))   // "9h 03m"
        assertEquals(Countdown.Days(2, 12), countdownTo(now, now.plusSeconds(2 * 86400L + 12 * 3600L)))
        assertEquals(Countdown.UnderMinute, countdownTo(now, now.minusSeconds(5)))       // never negative
    }

    @Test
    fun aQuotesOwnSessionStaysAuthoritative() {
        // Yahoo reports a 10:00 New York open for today (30 minutes later than the calendar's 09:30).
        val lateOpen = Quote(
            symbol = "AAPL",
            exchange = "NASDAQ",
            gmtOffsetSec = -14400,
            regular = Session(ms("2026-10-26T14:00:00Z"), ms("2026-10-26T20:00:00Z")),
        )
        val closed = sessionStatus(at("2026-10-26T13:45:00Z"), us, lateOpen) // 09:45 New York
        assertEquals(MarketPhase.CLOSED, closed.phase)
        assertEquals(at("2026-10-26T14:00:00Z"), closed.until)
        assertNull(closed.progress)

        val open = sessionStatus(at("2026-10-26T15:00:00Z"), us, lateOpen) // 11:00 New York, 1h into 6h
        assertEquals(MarketPhase.OPEN, open.phase)
        assertEquals(at("2026-10-26T20:00:00Z"), open.until)
        assertEquals(1f / 6f, open.progress!!, 0.001f)
    }

    @Test
    fun staleQuoteFallsBackToCalendarForProgress() {
        // NASDAQ quote cached from Friday's session while Monday's session is trading.
        val stale = Quote(
            symbol = "AAPL",
            exchange = "NASDAQ",
            gmtOffsetSec = -14400,
            regular = Session(ms("2026-10-23T13:30:00Z"), ms("2026-10-23T20:00:00Z")),
        )
        val s = sessionStatus(at("2026-10-26T15:00:00Z"), us, stale) // Monday 11:00 New York
        assertEquals(MarketPhase.OPEN, s.phase)
        assertEquals(at("2026-10-26T20:00:00Z"), s.until)
        assertEquals(90f / 390f, s.progress!!, 0.001f)
    }

    @Test
    fun aQuotesPreAndPostSessionsDriveThePhase() {
        val quote = Quote(
            symbol = "AAPL",
            exchange = "NASDAQ",
            gmtOffsetSec = -14400,
            pre = Session(ms("2026-10-26T08:00:00Z"), ms("2026-10-26T13:30:00Z")),
            regular = Session(ms("2026-10-26T13:30:00Z"), ms("2026-10-26T20:00:00Z")),
            post = Session(ms("2026-10-26T20:00:00Z"), ms("2026-10-27T00:00:00Z")),
        )
        val pre = sessionStatus(at("2026-10-26T12:00:00Z"), us, quote) // 08:00 New York
        assertEquals(MarketPhase.PRE, pre.phase)
        assertEquals(at("2026-10-26T13:30:00Z"), pre.until)
        assertNull(pre.progress)
        val post = sessionStatus(at("2026-10-26T21:00:00Z"), us, quote) // 17:00 New York
        assertEquals(MarketPhase.POST, post.phase)
        assertEquals(at("2026-10-27T00:00:00Z"), post.until)
        assertNull(post.progress)
    }

    @Test
    fun aQuotesEarlyCloseEndsSessionAndProgressEarly() {
        // Day after Thanksgiving: Yahoo reports the 13:00 New York close in the quote itself.
        val quote = Quote(
            symbol = "AAPL",
            exchange = "NASDAQ",
            gmtOffsetSec = -18000,
            regular = Session(ms("2026-11-27T14:30:00Z"), ms("2026-11-27T18:00:00Z")),
            post = Session(ms("2026-11-27T18:00:00Z"), ms("2026-11-27T22:00:00Z")),
        )
        val open = sessionStatus(at("2026-11-27T16:30:00Z"), us, quote) // 11:30 EST, 2h into 3.5h
        assertEquals(MarketPhase.OPEN, open.phase)
        assertEquals(at("2026-11-27T18:00:00Z"), open.until)
        assertEquals(2f / 3.5f, open.progress!!, 0.001f)
        val post = sessionStatus(at("2026-11-27T21:00:00Z"), us, quote) // 16:00 EST, after early close
        assertEquals(MarketPhase.POST, post.phase)
        assertEquals(at("2026-11-27T22:00:00Z"), post.until)
        assertNull(post.progress)
    }

    @Test
    fun aQuoteWithoutItsOwnSessionUsesTheCalendar() {
        val quote = Quote(symbol = "AAPL", exchange = "NASDAQ")
        val s = sessionStatus(at("2026-10-26T15:00:00Z"), us, quote) // Monday 11:00 New York
        assertEquals(MarketPhase.OPEN, s.phase)
        assertEquals(at("2026-10-26T20:00:00Z"), s.until)
        assertEquals(90f / 390f, s.progress!!, 0.001f)
    }

    @Test
    fun londonHandlesDstChange() {
        val london = ExchangeCalendars.london
        val fridayOpen = sessionStatus(at("2026-03-27T08:00:00Z"), london) // 08:00 GMT
        assertEquals(MarketPhase.OPEN, fridayOpen.phase)
        assertEquals(at("2026-03-27T16:30:00Z"), fridayOpen.until) // 16:30 GMT
        val fridayClose = sessionStatus(at("2026-03-27T16:30:00Z"), london) // 16:30 GMT, Friday close
        assertEquals(MarketPhase.CLOSED, fridayClose.phase)
        assertEquals(at("2026-03-30T07:00:00Z"), fridayClose.until) // Monday 08:00 BST
        val mondayOpen = sessionStatus(at("2026-03-30T15:29:00Z"), london) // 16:29 BST
        assertEquals(MarketPhase.OPEN, mondayOpen.phase)
        assertEquals(at("2026-03-30T15:30:00Z"), mondayOpen.until) // 16:30 BST
        val mondayClose = sessionStatus(at("2026-03-30T15:30:00Z"), london) // 16:30 BST, Monday close
        assertEquals(MarketPhase.CLOSED, mondayClose.phase)
        assertEquals(at("2026-03-31T07:00:00Z"), mondayClose.until)
    }

    @Test
    fun countdownBoundaries() {
        val now = at("2026-10-26T15:00:00Z")
        assertEquals(Countdown.Hours(23, 59), countdownTo(now, now.plusSeconds(23 * 3600L + 59 * 60L)))
        assertEquals(Countdown.Days(1, 0), countdownTo(now, now.plusSeconds(24 * 3600L)))
        assertEquals(Countdown.Hours(1, 0), countdownTo(now, now.plusSeconds(3600L)))
        assertEquals(Countdown.Days(3, 0), countdownTo(now, now.plusSeconds(3 * 86400L)))
    }

    @Test
    fun countdownFormatsSingleUnitsWithZeroPadding() {
        assertEquals("1h 00m", String.format(Locale.US, stringPattern("countdown_hm"), 1L, 0L))
        assertEquals("1d 0h", String.format(Locale.US, stringPattern("countdown_dh"), 1L, 0L))
    }

    private fun stringPattern(name: String): String {
        val file = listOf("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml")
            .map(::File).first { it.isFile }
        val match = Regex("""<string name="$name">([^<]*)</string>""").find(file.readText())
        assertNotNull(match)
        return match!!.groupValues[1]
    }
}
