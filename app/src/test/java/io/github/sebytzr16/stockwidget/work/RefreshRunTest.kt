package io.github.sebytzr16.stockwidget.work

import androidx.work.NetworkType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshRunTest {

    @Test
    fun dateRemindersAlwaysRunEvenWhenTheMarketRefreshIsSkipped() = runBlocking {
        val events = mutableListOf<String>()
        val result = RefreshRun.execute(
            refreshReminderFundamentals = { events += "fundamentals" },
            checkDateReminders = { events += "dates" },
            shouldRefresh = {
                events += "check"
                false
            },
            refresh = {
                events += "refresh"
                false
            },
        )
        assertFalse(result!!)
        assertEquals(listOf("dates", "fundamentals", "dates", "check"), events)
    }

    @Test
    fun newlyFetchedDueDateTriggersReminderWhenMarketIsClosed() = runBlocking {
        var due = false
        var notifications = 0
        RefreshRun.execute(
            refreshReminderFundamentals = { due = true },
            checkDateReminders = { if (due) notifications++ },
            shouldRefresh = { false },
            refresh = { error("Market is closed") },
        )
        assertEquals(1, notifications)
    }

    @Test
    fun refreshRunsWhenAllowedAndReportsFailure() = runBlocking {
        val events = mutableListOf<String>()
        val failed = RefreshRun.execute(
            refreshReminderFundamentals = { events += "fundamentals" },
            checkDateReminders = { events += "dates" },
            shouldRefresh = { true },
            refresh = {
                events += "refresh"
                true
            },
        )
        assertTrue(failed!!)
        assertEquals(listOf("dates", "fundamentals", "dates", "refresh"), events)
    }

    @Test
    fun dateRemindersRunWhenFundamentalsHang() = runBlocking {
        var datesRan = false
        val result = RefreshRun.execute(
            budgetMs = 20L,
            refreshReminderFundamentals = { delay(5_000) },
            checkDateReminders = { datesRan = true },
            shouldRefresh = { true },
            refresh = { false },
        )
        assertTrue(datesRan)
        assertNull(result)
    }

    @Test
    fun dateRemindersRunWhenFundamentalsThrow() = runBlocking {
        var datesRan = false
        try {
            RefreshRun.execute(
                refreshReminderFundamentals = { throw IllegalStateException("offline") },
                checkDateReminders = { datesRan = true },
                shouldRefresh = { true },
                refresh = { false },
            )
            throw AssertionError("Expected refresh failure")
        } catch (_: IllegalStateException) {
            assertTrue(datesRan)
        }
    }

    @Test
    fun timeoutEndsTheRunSoTheChainCanHandOver() = runBlocking {
        val result = RefreshRun.execute(
            budgetMs = 20L,
            refreshReminderFundamentals = {},
            checkDateReminders = {},
            shouldRefresh = { true },
            refresh = {
                delay(5_000)
                false
            },
        )
        assertNull(result)
    }

    @Test
    fun externalCancellationCancelsTheRunningRefreshAndPropagates() = runBlocking {
        var finished = false
        val job = launch {
            try {
                RefreshRun.execute(
                    budgetMs = 60_000L,
                    refreshReminderFundamentals = {},
                    checkDateReminders = {},
                    shouldRefresh = { true },
                    refresh = {
                        delay(60_000)
                        false
                    },
                )
            } finally {
                finished = true
            }
        }
        yield()
        job.cancel()
        job.join()
        assertTrue(job.isCancelled)
        assertTrue(finished)
    }

    @Test
    fun wifiOnlyRefreshRequiresAnUnmeteredConnection() {
        assertEquals(NetworkType.UNMETERED, refreshNetworkType(wifiOnly = true))
        assertEquals(NetworkType.CONNECTED, refreshNetworkType(wifiOnly = false))
    }

    @Test
    fun staleWidgetHonorsUnmeteredOnlyWhileManualTapCanUseAnyNetwork() {
        assertEquals(NetworkType.UNMETERED, WidgetRefresh.STALE.network(wifiOnly = true))
        assertEquals(NetworkType.CONNECTED, WidgetRefresh.STALE.network(wifiOnly = false))
        assertEquals(NetworkType.CONNECTED, WidgetRefresh.MANUAL.network(wifiOnly = true))
    }

    @Test
    fun cancellationFromAnActiveRefreshPropagates() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                RefreshRun.execute(
                    refreshReminderFundamentals = {},
                    checkDateReminders = {},
                    shouldRefresh = { true },
                    refresh = { throw CancellationException("cancelled upstream") },
                )
            }
        }
    }
}
