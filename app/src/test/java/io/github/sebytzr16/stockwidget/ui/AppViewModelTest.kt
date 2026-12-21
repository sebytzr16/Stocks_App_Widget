package io.github.sebytzr16.stockwidget.ui

import android.app.Application
import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.FileStore
import io.github.sebytzr16.stockwidget.core.MarketData
import io.github.sebytzr16.stockwidget.core.NewsItem
import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.RangeSeries
import io.github.sebytzr16.stockwidget.core.RefreshSchedule
import io.github.sebytzr16.stockwidget.core.SearchResult
import io.github.sebytzr16.stockwidget.core.Settings
import io.github.sebytzr16.stockwidget.core.UserData
import io.github.sebytzr16.stockwidget.core.WatchItem
import io.github.sebytzr16.stockwidget.core.provider.MarketDataProvider
import io.github.sebytzr16.stockwidget.core.provider.ProviderError
import io.github.sebytzr16.stockwidget.core.provider.ProviderResult
import io.github.sebytzr16.stockwidget.data.Repository
import io.github.sebytzr16.stockwidget.data.RepositoryEffects
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Collections

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var repoScope: CoroutineScope

    @Before
    fun setUp() {
        repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        repoScope.cancel()
    }

    private fun withMain(block: suspend TestScope.() -> Unit) {
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                block()
            } finally {
                Dispatchers.resetMain()
            }
        }
    }

    private fun repository(
        provider: MarketDataProvider,
        user: UserData = UserData(),
        market: MarketData = MarketData(),
    ): Repository {
        val store = FileStore(temp.newFolder())
        store.saveUser(user)
        if (market != MarketData()) store.saveMarket(market)
        return Repository(store, provider, repoScope, SilentEffects, Dispatchers.Unconfined)
    }

    private fun viewModel(repo: Repository, testScheduler: kotlinx.coroutines.test.TestCoroutineScheduler) =
        AppViewModel(
            RuntimeEnvironment.getApplication(),
            repo,
            { testScheduler.currentTime },
            StandardTestDispatcher(testScheduler),
        )

    @Test
    fun tickerFlowEmitsOnVirtualTime() = runTest {
        val emitted = mutableListOf<Long>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            tickerFlow({ testScheduler.currentTime }, 30_000L).collect { emitted += it }
        }
        assertEquals(listOf(0L), emitted)

        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(listOf(0L, 30_000L), emitted)

        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(listOf(0L, 30_000L, 60_000L, 90_000L), emitted)
        job.cancel()
    }

    @Test
    fun liveLoopRefreshesVisibleSymbolsEveryIntervalWhileForegrounded() = withMain {
        val provider = FakeProvider()
        val repo = repository(
            provider,
            user = UserData(
                items = listOf(WatchItem("AAPL", "Apple")),
                settings = Settings(refreshMinutes = RefreshSchedule.LIVE, onlyWhenOpen = false, homeCurrency = "USD"),
            ),
        )
        val vm = viewModel(repo, testScheduler)
        vm.setHomeVisible(true)
        vm.onForeground()
        runCurrent()
        provider.quoteCalls.clear()

        advanceTimeBy(RefreshSchedule.LIVE_INTERVAL_MS - 1)

        runCurrent()
        assertTrue(provider.quoteCalls.isEmpty())

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("AAPL") + Settings().indices, provider.quoteCalls.toList())

        vm.onBackground()
        provider.quoteCalls.clear()
        advanceTimeBy(RefreshSchedule.LIVE_INTERVAL_MS * 2)
        runCurrent()
        assertTrue(provider.quoteCalls.isEmpty())
    }

    @Test
    fun searchKeepsOnlyTheLatestQueryAndRetryReRunsTheSameQuery() = withMain {
        val provider = FakeProvider()
        val repo = repository(provider)
        val vm = viewModel(repo, testScheduler)
        val collector = backgroundScope.launch { vm.search.collect {} }
        runCurrent()

        val apple = CompletableDeferred<ProviderResult<List<SearchResult>>>()
        val micro = CompletableDeferred<ProviderResult<List<SearchResult>>>()
        provider.onSearch = { query ->
            when (query) {
                "apple" -> apple.await()
                "micro" -> micro.await()
                else -> ProviderResult.Failure(ProviderError.Unavailable)
            }
        }
        vm.query.value = "apple"
        advanceTimeBy(251)
        runCurrent()
        vm.query.value = "micro"
        advanceTimeBy(251)
        runCurrent()

        micro.complete(ProviderResult.Success(listOf(SearchResult("MSFT", "Microsoft", "", ""))))
        runCurrent()
        assertEquals(listOf("MSFT"), vm.search.value.results.map { it.symbol })

        apple.complete(ProviderResult.Success(listOf(SearchResult("AAPL", "Apple", "", ""))))
        runCurrent()
        assertEquals("superseded results must not replace the latest", listOf("MSFT"), vm.search.value.results.map { it.symbol })

        var attempts = 0
        val searchQueries = mutableListOf<String>()
        provider.onSearch = { query ->
            attempts++
            searchQueries += query
            if (attempts == 1 || query != "nvda") {
                ProviderResult.Failure(ProviderError.Unavailable)
            } else {
                ProviderResult.Success(listOf(SearchResult("NVDA", "Nvidia", "", "")))
            }
        }
        vm.query.value = "nvda"
        advanceTimeBy(251)
        runCurrent()
        assertTrue(vm.search.value.failed)

        vm.retrySearch()
        runCurrent()
        assertFalse(vm.search.value.failed)
        assertEquals(listOf("NVDA"), vm.search.value.results.map { it.symbol })
        assertEquals(2, attempts)
        assertEquals(listOf("nvda", "nvda"), searchQueries)
        collector.cancel()
    }

    @Test
    fun refreshDetailReloadsCachedHeadlines() = withMain {
        val provider = FakeProvider()
        val vm = viewModel(repository(provider), testScheduler)
        val collector = backgroundScope.launch { vm.news.collect {} }
        vm.select("AAPL")
        runCurrent()
        assertEquals(1, provider.newsCalls)
        vm.refreshDetail("AAPL")
        runCurrent()
        assertEquals(2, provider.newsCalls)
        assertEquals("Headline 2", (vm.news.value?.value as NewsLoad.Ready).items.single().title)
        collector.cancel()
    }

    @Test
    fun chartKeepsTheLatestSymbolAndRetryReloadsTheSameRequest() = withMain {
        val provider = FakeProvider()
        val now = System.currentTimeMillis()
        val market = MarketData(
            quotes = listOf("AAPL", "MSFT", "NVDA").associateWith {
                Quote(it, price = 100.0, fetchedAt = now, marketTime = now)
            },
        )
        val repo = repository(provider, market = market)
        val vm = viewModel(repo, testScheduler)
        val collector = backgroundScope.launch { vm.chart.collect {} }
        runCurrent()

        val apple = CompletableDeferred<ProviderResult<RangeSeries>>()
        val micro = CompletableDeferred<ProviderResult<RangeSeries>>()
        provider.onHistory = { symbol, _ ->
            when (symbol) {
                "AAPL" -> apple.await()
                "MSFT" -> micro.await()
                else -> ProviderResult.Failure(ProviderError.Unavailable)
            }
        }
        vm.select("AAPL")
        vm.setRange(ChartRange.M1)
        runCurrent()
        vm.select("MSFT")
        vm.setRange(ChartRange.M1)
        runCurrent()

        val microSeries = RangeSeries(listOf(PricePoint(1, 200.0), PricePoint(2, 201.0)), 199.0)
        micro.complete(ProviderResult.Success(microSeries))
        runCurrent()
        assertEquals(ChartRequest("MSFT", ChartRange.M1), vm.chart.value?.request)
        assertEquals(ChartLoad.Ready(microSeries), vm.chart.value?.value)

        apple.complete(ProviderResult.Success(RangeSeries(listOf(PricePoint(1, 100.0), PricePoint(2, 101.0)), 99.0)))
        runCurrent()
        assertEquals("superseded chart must not replace the latest", ChartRequest("MSFT", ChartRange.M1), vm.chart.value?.request)
        assertEquals("superseded chart must not replace the loaded series", ChartLoad.Ready(microSeries), vm.chart.value?.value)

        val retrySeries = RangeSeries(listOf(PricePoint(1, 300.0), PricePoint(2, 301.0)), 299.0)
        val refreshSeries = RangeSeries(listOf(PricePoint(1, 400.0), PricePoint(2, 401.0)), 399.0)
        val historyRequests = mutableListOf<ChartRequest>()
        provider.onHistory = { symbol, range ->
            val request = ChartRequest(symbol, range)
            historyRequests += request
            if (request != ChartRequest("NVDA", ChartRange.M1)) {
                ProviderResult.Failure(ProviderError.Unavailable)
            } else {
                when (historyRequests.size) {
                    1 -> ProviderResult.Failure(ProviderError.RateLimited())
                    2 -> ProviderResult.Success(retrySeries)
                    else -> ProviderResult.Success(refreshSeries)
                }
            }
        }
        vm.select("NVDA")
        vm.setRange(ChartRange.M1)
        runCurrent()
        assertTrue(vm.chart.value?.value is ChartLoad.Failed)
        assertEquals(listOf(ChartRequest("NVDA", ChartRange.M1)), historyRequests)

        vm.retryChart()
        runCurrent()
        assertEquals(listOf(ChartRequest("NVDA", ChartRange.M1), ChartRequest("NVDA", ChartRange.M1)), historyRequests)
        assertEquals(ChartRequest("NVDA", ChartRange.M1), vm.chart.value?.request)
        assertEquals(ChartLoad.Ready(retrySeries), vm.chart.value?.value)
        vm.refreshDetail("NVDA")
        runCurrent()
        assertFalse(vm.detailRefreshing.value)
        assertEquals("refresh must bypass the cached series", 3, historyRequests.size)
        assertEquals(listOf(ChartRequest("NVDA", ChartRange.M1), ChartRequest("NVDA", ChartRange.M1), ChartRequest("NVDA", ChartRange.M1)), historyRequests)
        assertEquals(ChartRequest("NVDA", ChartRange.M1), vm.chart.value?.request)
        assertEquals("refresh must load the fresh series", ChartLoad.Ready(refreshSeries), vm.chart.value?.value)
        collector.cancel()
    }

    private class FakeProvider : MarketDataProvider {
        val quoteCalls: MutableList<String> = Collections.synchronizedList(mutableListOf())
        var onHistory: suspend (String, ChartRange) -> ProviderResult<RangeSeries> = { _, _ ->
            ProviderResult.Failure(ProviderError.Unavailable)
        }
        var onSearch: suspend (String) -> ProviderResult<List<SearchResult>> = {
            ProviderResult.Failure(ProviderError.Unavailable)
        }

        override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
            quoteCalls += symbol
            val now = System.currentTimeMillis()
            return ProviderResult.Success(
                Quote(symbol, name ?: symbol, price = 100.0, previousClose = 99.0, fetchedAt = now, marketTime = now),
            )
        }

        override suspend fun history(symbol: String, range: ChartRange): ProviderResult<RangeSeries> =
            onHistory(symbol, range)

        override suspend fun search(query: String): ProviderResult<List<SearchResult>> = onSearch(query)

        var newsCalls = 0
        override suspend fun news(symbol: String, includeRss: Boolean): ProviderResult<List<NewsItem>> {
            newsCalls++
            return ProviderResult.Success(listOf(NewsItem("Headline $newsCalls", "AP", "https://example.org/", 1L)))
        }
    }

    private object SilentEffects : RepositoryEffects {
        override fun updateWidgets() = Unit
        override fun updateShortcuts(user: UserData) = Unit
        override fun scheduleRefresh(minutes: Int) = Unit
        override fun notifyAlert(hit: AlertHit) = Unit
    }
}
