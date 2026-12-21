package io.github.sebytzr16.stockwidget.data

import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.FileStore
import io.github.sebytzr16.stockwidget.core.NewsItem
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.RangeSeries
import io.github.sebytzr16.stockwidget.core.RefreshSchedule
import io.github.sebytzr16.stockwidget.core.SearchResult
import io.github.sebytzr16.stockwidget.core.Settings
import io.github.sebytzr16.stockwidget.core.UserData
import io.github.sebytzr16.stockwidget.core.provider.MarketDataProvider
import io.github.sebytzr16.stockwidget.core.provider.ProviderError
import io.github.sebytzr16.stockwidget.core.provider.ProviderResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RepositoryRefreshScheduleTest {
    @get:Rule val temp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After fun stopScope() = scope.cancel()

    @Test(timeout = 10_000)
    fun togglingWifiOnlyReschedulesWithTheNewValueAndReplacesAPendingChain() = runBlocking {
        val store = FileStore(temp.root)
        store.saveUser(UserData(settings = Settings(refreshMinutes = RefreshSchedule.FIVE_MINUTES, wifiOnlyRefresh = false)))
        val effects = RecordingEffects()
        val repo = Repository(store, NoQuoteProvider, scope, effects, Dispatchers.Unconfined)

        repo.updateSettings { it.copy(wifiOnlyRefresh = true) }

        assertTrue(repo.settings.wifiOnlyRefresh)
        assertEquals(listOf(ScheduleCall(RefreshSchedule.FIVE_MINUTES, wifiOnly = true, replaceChain = true)), effects.calls)
    }

    private data class ScheduleCall(val minutes: Int, val wifiOnly: Boolean, val replaceChain: Boolean)

    private class RecordingEffects : RepositoryEffects {
        val calls = mutableListOf<ScheduleCall>()
        override fun updateWidgets() = Unit
        override fun updateShortcuts(user: UserData) = Unit
        override fun scheduleRefresh(minutes: Int) = Unit
        override fun rescheduleRefresh(minutes: Int, wifiOnly: Boolean, replaceChain: Boolean) {
            calls += ScheduleCall(minutes, wifiOnly, replaceChain)
        }
        override fun notifyAlert(hit: AlertHit) = Unit
    }

    private object NoQuoteProvider : MarketDataProvider {
        private val unavailable = ProviderResult.Failure(ProviderError.Unavailable)
        override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> = unavailable
        override suspend fun history(symbol: String, range: ChartRange): ProviderResult<RangeSeries> = unavailable
        override suspend fun search(query: String): ProviderResult<List<SearchResult>> = unavailable
        override suspend fun news(symbol: String, includeRss: Boolean): ProviderResult<List<NewsItem>> = unavailable
    }
}
