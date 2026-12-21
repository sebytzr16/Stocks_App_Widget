package io.github.sebytzr16.stockwidget.work

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.Operation
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import io.github.sebytzr16.stockwidget.core.RefreshSchedule
import io.github.sebytzr16.stockwidget.repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Background refresh for widgets and alerts. The periodic run skips the network while all
 * tracked markets are closed ("Only while markets are open"); crypto keeps it going.
 */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = applicationContext.repository
        val now = inputData.getBoolean(KEY_NOW, false)
        val chain = inputData.getBoolean(KEY_CHAIN, false)
        val failed = try {
            RefreshRun.execute(
                refreshReminderFundamentals = { repo.refreshReminderFundamentals() },
                checkDateReminders = { repo.checkDateReminders() },
                shouldRefresh = { now || repo.shouldRefreshInBackground(System.currentTimeMillis()) },
                refresh = {
                    val result = repo.refresh(force = now, light = true)
                    result.ok == 0 && result.failed > 0
                },
            )
        } catch (e: CancellationException) {
            if (chain) handOverSuccessor()
            throw e
        } catch (e: Exception) {
            if (!chain) throw e
            Log.w("RefreshWorker", "Background refresh failed", e)
            true
        }
        if (failed == null) {
            // The run used its whole budget; schedule the next chain link instead of risking a kill.
            Log.w("RefreshWorker", "Background refresh timed out")
            if (chain) return handOverSuccessor()
            // Periodic and manual runs have no successor; report the timeout so WorkManager retries.
            return when (RefreshSchedule.completion(true, runAttemptCount, chain, repo.settings.refreshMinutes)) {
                RefreshSchedule.Completion.RETRY -> Result.retry()
                else -> Result.success()
            }
        }
        return when (RefreshSchedule.completion(failed, runAttemptCount, chain, repo.settings.refreshMinutes)) {
            RefreshSchedule.Completion.RETRY -> Result.retry()
            RefreshSchedule.Completion.CONTINUE_CHAIN -> handOverSuccessor()
            RefreshSchedule.Completion.DONE -> Result.success()
        }
    }

    /**
     * Enqueues the next chain link unless one is already active or the user switched away from
     * the chain meanwhile. Runs uncancellable so a stopped worker does not strand the Live /
     * five-minute chain.
     */
    private suspend fun handOverSuccessor(): Result {
        val handedOver = finishHandover {
            val context = applicationContext
            val settings = context.repository.settings
            val work by lazy { WorkManager.getInstance(context) }
            handOverChain(
                chain = true,
                selfId = id,
                usesChain = RefreshSchedule.usesChain(settings.refreshMinutes),
                work = object : RefreshChainWork {
                    override suspend fun activeChainIds(): Set<UUID>? =
                        work.getWorkInfosByTagFlow(CHAIN).first()
                            .filter { it.state in ACTIVE_STATES }
                            .map { it.id }
                            .toSet()

                    override suspend fun enqueueSuccessor() {
                        enqueueChainSuccessor(context)?.await()
                    }
                },
                onError = { message, e -> Log.w("RefreshWorker", message, e) },
            )
        }
        return if (handedOver) Result.success() else Result.retry()
    }

    companion object {
        private const val PERIODIC = "refresh_periodic"
        private const val LEGACY_CHAIN = "refresh_chain"
        private const val CHAIN = "refresh_chain_v2"
        private const val STALE = "refresh_stale_widget"
        private const val NOW = "refresh_now"
        private const val KEY_NOW = "now"
        private const val KEY_CHAIN = "chain"

        private val ACTIVE_STATES = setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)

        /**
         * (Re)schedules the background refresh. 15 minutes and up use a periodic job; Live and
         * 5 minutes use a self-rescheduling one-off chain because WorkManager's minimum periodic
         * interval is 15 minutes. The other schedule is cancelled so only one stays active.
         */
        @Synchronized
        fun schedule(
            context: Context,
            minutes: Int,
            wifiOnly: Boolean = context.repository.settings.wifiOnlyRefresh,
            replaceChain: Boolean = false,
        ) {
            val work = WorkManager.getInstance(context)
            // Previously enqueued chain requests did not identify themselves in their input.
            work.cancelUniqueWork(LEGACY_CHAIN)
            if (replaceChain) work.cancelUniqueWork(STALE)
            if (RefreshSchedule.usesChain(minutes)) {
                work.cancelUniqueWork(PERIODIC)
                // Keep a chain that is already pending: app start and widget updates call this on
                // every process start, and REPLACE would push the next run back each time. A
                // changed network constraint replaces it so the new setting takes effect.
                val policy = if (replaceChain) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
                work.enqueueUniqueWork(CHAIN, policy, chainRequest(wifiOnly))
            } else {
                work.cancelUniqueWork(CHAIN)
                val request = PeriodicWorkRequestBuilder<RefreshWorker>(
                    RefreshSchedule.periodicMinutes(minutes).toLong(),
                    TimeUnit.MINUTES,
                )
                    .setConstraints(constraintsFor(wifiOnly))
                    .build()
                work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
            }
        }

        @Synchronized
        private fun enqueueChainSuccessor(context: Context): Operation? {
            val settings = context.repository.settings
            if (!RefreshSchedule.usesChain(settings.refreshMinutes)) return null
            // REPLACE inserts the successor as an independent root. APPEND would make it a
            // dependent of this request and cancel it when this request is stopped or cancelled.
            return WorkManager.getInstance(context).enqueueUniqueWork(
                CHAIN,
                ExistingWorkPolicy.REPLACE,
                chainRequest(settings.wifiOnlyRefresh),
            )
        }

        private fun chainRequest(wifiOnly: Boolean) = OneTimeWorkRequestBuilder<RefreshWorker>()
            .setInitialDelay(RefreshSchedule.CHAIN_MINUTES, TimeUnit.MINUTES)
            .setConstraints(constraintsFor(wifiOnly))
            .setInputData(workDataOf(KEY_CHAIN to true))
            .addTag(CHAIN)
            .build()

        private fun constraintsFor(wifiOnly: Boolean): Constraints =
            Constraints.Builder().setRequiredNetworkType(refreshNetworkType(wifiOnly)).build()

        // A manual tap must not get stuck behind an automatic request waiting for Wi-Fi.
        @Synchronized
        internal fun refreshNow(context: Context, trigger: WidgetRefresh) {
            val network = trigger.network(context.repository.settings.wifiOnlyRefresh)
            val request = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .setInputData(workDataOf(KEY_NOW to true))
                .build()
            val name = if (trigger == WidgetRefresh.MANUAL) NOW else STALE
            WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, request)
        }
    }
}

internal suspend fun finishHandover(block: suspend () -> Boolean): Boolean {
    val result = withContext(NonCancellable) { block() }
    currentCoroutineContext().ensureActive()
    return result
}

internal enum class WidgetRefresh {
    STALE, MANUAL;

    fun network(wifiOnly: Boolean) = refreshNetworkType(this == STALE && wifiOnly)
}

internal interface RefreshChainWork {
    /** Active (enqueued, running or blocked) ids of the chain's work, or null when the query failed. */
    suspend fun activeChainIds(): Set<UUID>?

    /** Enqueues the next chain link as independent work, not as a dependent of this request. */
    suspend fun enqueueSuccessor()
}

/** Retry once even for a stopped worker. Re-query first in case enqueue actually succeeded. */
internal suspend fun handOverChain(
    chain: Boolean,
    selfId: UUID,
    usesChain: Boolean,
    work: RefreshChainWork,
    onError: (String, Exception) -> Unit = { _, _ -> },
): Boolean {
    if (!RefreshSchedule.schedulesSuccessor(chain) || !usesChain) return true
    repeat(2) {
        try {
            val active = checkNotNull(work.activeChainIds()) { "Chain query failed" }
            if (RefreshSchedule.successorNeeded(active.any { it != selfId }, chain)) {
                work.enqueueSuccessor()
            }
            return true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            onError("Could not hand over the refresh chain", e)
        }
    }
    return false
}

internal fun refreshNetworkType(wifiOnly: Boolean): NetworkType =
    if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
