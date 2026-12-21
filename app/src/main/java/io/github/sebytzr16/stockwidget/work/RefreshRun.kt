package io.github.sebytzr16.stockwidget.work

import io.github.sebytzr16.stockwidget.core.RefreshSchedule
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One background refresh bounded by [RefreshSchedule.RUN_BUDGET_MS]. Date reminders always run,
 * even when the markets are closed; a null result means the time budget ran out.
 */
internal object RefreshRun {
    suspend fun execute(
        budgetMs: Long = RefreshSchedule.RUN_BUDGET_MS,
        refreshReminderFundamentals: suspend () -> Unit,
        checkDateReminders: () -> Unit,
        shouldRefresh: () -> Boolean,
        refresh: suspend () -> Boolean,
    ): Boolean? = withTimeoutOrNull(budgetMs) {
        // Date-only reminders do not wait for an open market, a fresh price or fundamentals.
        checkDateReminders()
        refreshReminderFundamentals()
        checkDateReminders()
        if (!shouldRefresh()) false else refresh()
    }
}
