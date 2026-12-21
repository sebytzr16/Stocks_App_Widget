package io.github.sebytzr16.stockwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshScheduleTest {

    @Test
    fun olderIntervalsKeepTheirPeriodicSchedule() {
        listOf(
            RefreshSchedule.FIFTEEN_MINUTES,
            RefreshSchedule.THIRTY_MINUTES,
            RefreshSchedule.SIXTY_MINUTES,
        ).forEach { minutes ->
            assertEquals(RefreshSchedule.Mode.PERIODIC, RefreshSchedule.mode(minutes))
            assertEquals(minutes, RefreshSchedule.periodicMinutes(minutes))
            assertFalse(RefreshSchedule.usesChain(minutes))
        }
    }

    @Test
    fun fiveMinutesUsesTheReschedulingChain() {
        assertEquals(RefreshSchedule.Mode.CHAIN, RefreshSchedule.mode(RefreshSchedule.FIVE_MINUTES))
        assertTrue(RefreshSchedule.usesChain(RefreshSchedule.FIVE_MINUTES))
        assertEquals(15, RefreshSchedule.periodicMinutes(RefreshSchedule.FIVE_MINUTES))
    }

    @Test
    fun liveRefreshesInTheForegroundAndKeepsTheChain() {
        assertEquals(RefreshSchedule.Mode.LIVE, RefreshSchedule.mode(RefreshSchedule.LIVE))
        assertTrue(RefreshSchedule.usesChain(RefreshSchedule.LIVE))
        assertEquals(15_000L, RefreshSchedule.LIVE_INTERVAL_MS)
    }

    @Test
    fun freshnessFollowsTheIntervalForOlderChoices() {
        assertEquals(15, RefreshSchedule.freshnessMinutes(RefreshSchedule.FIFTEEN_MINUTES))
        assertEquals(60, RefreshSchedule.freshnessMinutes(RefreshSchedule.SIXTY_MINUTES))
    }

    @Test
    fun chainAndLiveGetAGraceWindowSoQuotesDoNotFlapToStale() {
        val grace = RefreshSchedule.CHAIN_MINUTES.toInt() + RefreshSchedule.CHAIN_GRACE_MINUTES
        // The five-minute chain's period alone would make a quote stale right before the next run.
        assertTrue(grace > RefreshSchedule.CHAIN_MINUTES)
        assertEquals(grace, RefreshSchedule.freshnessMinutes(RefreshSchedule.FIVE_MINUTES))
        assertEquals(grace, RefreshSchedule.freshnessMinutes(RefreshSchedule.LIVE))
    }

    @Test
    fun decodeKeepsEveryValueOlderBuildsCouldWrite() {
        assertEquals(RefreshSchedule.LIVE, RefreshSchedule.decode(0))
        assertEquals(RefreshSchedule.FIVE_MINUTES, RefreshSchedule.decode(5))
        assertEquals(RefreshSchedule.FIFTEEN_MINUTES, RefreshSchedule.decode(15))
        assertEquals(RefreshSchedule.THIRTY_MINUTES, RefreshSchedule.decode(30))
        assertEquals(RefreshSchedule.SIXTY_MINUTES, RefreshSchedule.decode(60))
    }

    @Test
    fun decodeSnapsUnknownValuesToTheNearestChoice() {
        assertEquals(RefreshSchedule.LIVE, RefreshSchedule.decode(-5))
        assertEquals(RefreshSchedule.FIVE_MINUTES, RefreshSchedule.decode(9))
        assertEquals(RefreshSchedule.FIFTEEN_MINUTES, RefreshSchedule.decode(20))
        assertEquals(RefreshSchedule.THIRTY_MINUTES, RefreshSchedule.decode(44))
        assertEquals(RefreshSchedule.SIXTY_MINUTES, RefreshSchedule.decode(240))
    }

    @Test
    fun choicesAreTheFiveOfferedInSettings() {
        assertEquals(
            listOf(
                RefreshSchedule.LIVE,
                RefreshSchedule.FIVE_MINUTES,
                RefreshSchedule.FIFTEEN_MINUTES,
                RefreshSchedule.THIRTY_MINUTES,
                RefreshSchedule.SIXTY_MINUTES,
            ),
            RefreshSchedule.CHOICES,
        )
    }

    @Test
    fun failedRunsRetryTwiceBeforeContinuingOrFinishing() {
        assertEquals(RefreshSchedule.Completion.RETRY, RefreshSchedule.completion(true, 0, true, RefreshSchedule.FIVE_MINUTES))
        assertEquals(RefreshSchedule.Completion.RETRY, RefreshSchedule.completion(true, 1, true, RefreshSchedule.FIVE_MINUTES))
        // A failed periodic run is retried by WorkManager too, then finishes normally.
        assertEquals(RefreshSchedule.Completion.RETRY, RefreshSchedule.completion(true, 0, false, RefreshSchedule.THIRTY_MINUTES))
        assertEquals(RefreshSchedule.Completion.DONE, RefreshSchedule.completion(true, 2, false, RefreshSchedule.THIRTY_MINUTES))
        assertEquals(
            RefreshSchedule.Completion.CONTINUE_CHAIN,
            RefreshSchedule.completion(true, 2, true, RefreshSchedule.FIVE_MINUTES),
        )
        assertEquals(RefreshSchedule.Completion.DONE, RefreshSchedule.completion(true, 2, false, RefreshSchedule.FIVE_MINUTES))
        // A chain run that is no longer the configured schedule does not keep itself alive.
        assertEquals(RefreshSchedule.Completion.DONE, RefreshSchedule.completion(true, 2, true, RefreshSchedule.THIRTY_MINUTES))
    }

    @Test
    fun successfulChainRunsContinueAndOtherRunsFinish() {
        assertEquals(
            RefreshSchedule.Completion.CONTINUE_CHAIN,
            RefreshSchedule.completion(false, 0, true, RefreshSchedule.FIVE_MINUTES),
        )
        assertEquals(
            RefreshSchedule.Completion.CONTINUE_CHAIN,
            RefreshSchedule.completion(false, 0, true, RefreshSchedule.LIVE),
        )
        assertEquals(
            RefreshSchedule.Completion.DONE,
            RefreshSchedule.completion(false, 0, false, RefreshSchedule.THIRTY_MINUTES),
        )
        assertEquals(
            RefreshSchedule.Completion.DONE,
            RefreshSchedule.completion(false, 0, true, RefreshSchedule.THIRTY_MINUTES),
        )
    }

    @Test
    fun successorIsEnqueuedForChainRunsUnlessOneIsAlreadyActive() {
        assertTrue(RefreshSchedule.schedulesSuccessor(chain = true))
        assertFalse(RefreshSchedule.schedulesSuccessor(chain = false))

        assertTrue(RefreshSchedule.successorNeeded(existingSuccessor = false, chain = true))
        // A process that stopped after enqueueing must not schedule a duplicate on the rerun.
        assertFalse(RefreshSchedule.successorNeeded(existingSuccessor = true, chain = true))
        assertFalse(RefreshSchedule.successorNeeded(existingSuccessor = false, chain = false))
    }

    @Test
    fun timeBudgetStaysBelowWorkManagersTenMinuteLimit() {
        assertTrue(RefreshSchedule.RUN_BUDGET_MS > 0)
        assertTrue(RefreshSchedule.RUN_BUDGET_MS < 10 * 60_000L)
    }
}
