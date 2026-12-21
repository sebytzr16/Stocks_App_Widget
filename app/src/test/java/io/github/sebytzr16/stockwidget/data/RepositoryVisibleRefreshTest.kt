package io.github.sebytzr16.stockwidget.data

import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.FileStore
import io.github.sebytzr16.stockwidget.core.Holding
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.Settings
import io.github.sebytzr16.stockwidget.core.UserData
import io.github.sebytzr16.stockwidget.core.WatchItem
import io.github.sebytzr16.stockwidget.core.provider.BatchQuoteProvider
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
import java.util.Collections

class RepositoryVisibleRefreshTest {
    @get:Rule val temp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After fun stopScope() = scope.cancel()

    /** A watchlist of three stocks plus a EUR holding, so a full refresh would also fetch FX. */
    private fun seededStore(): FileStore = FileStore(temp.root).apply {
        saveUser(
            UserData(
                items = listOf(WatchItem("AAPL", "Apple"), WatchItem("MSFT", "Microsoft"), WatchItem("NVDA", "Nvidia")),
                holdings = mapOf("SAP" to Holding(shares = 1.0, avgCost = 100.0)),
                settings = Settings(homeCurrency = "USD"),
            ),
        )
    }

    @Test(timeout = 10_000)
    fun liveRefreshOnlyAsksForTheVisibleSymbolsAndSkipsFx() = runBlocking {
        val requested = Collections.synchronizedList(mutableListOf<String>())
        // The refresh runs in the caller. Suppress background cache writes so disk sync
        // cannot block this request-selection test on the unconfined dispatcher.
        val repo = Repository(seededStore(), RecordingProvider(requested), scope, SilentEffects, Dispatchers.Unconfined)
        scope.cancel()

        repo.refreshVisible(setOf("AAPL"))

        // Only the symbol on screen is fetched: no other watchlist stock and no EURUSD=X pair.
        assertEquals(listOf("AAPL"), requested.toList())
        assertEquals(5.0, repo.market.value.quotes.getValue("AAPL").price, 0.0)
        assertTrue("other symbols stay unfetched", "MSFT" !in repo.market.value.quotes)
    }

    @Test(timeout = 10_000)
    fun liveRefreshNeverMovesTheNormalRefreshGap() = runBlocking {
        val repo = Repository(seededStore(), RecordingProvider(Collections.synchronizedList(mutableListOf())), scope, SilentEffects, Dispatchers.Unconfined)
        val before = repo.market.value.lastAttempt

        repo.refreshVisible(setOf("AAPL"))

        // The full-refresh timestamp is untouched, so MIN_REFRESH_GAP stays on its own cadence.
        assertEquals(before, repo.market.value.lastAttempt)
    }

    @Test(timeout = 10_000)
    fun backgroundRefreshUsesLightQuotesForSymbolsAndFx() = runBlocking {
        val fullQuotes = Collections.synchronizedList(mutableListOf<String>())
        val lightQuotes = Collections.synchronizedList(mutableListOf<String>())
        val repo = Repository(seededStore(), SplitQuoteProvider(fullQuotes, lightQuotes), scope, SilentEffects, Dispatchers.Unconfined)

        repo.refresh(force = true, light = true)

        assertTrue("full quote path must not run", fullQuotes.isEmpty())
        assertTrue("AAPL" in lightQuotes)
        assertTrue("FX lookup must use lightQuote", "EURUSD=X" in lightQuotes)
    }

    private class SplitQuoteProvider(
        private val full: MutableList<String>,
        private val light: MutableList<String>,
    ) : MarketDataProvider {
        private val unavailable = ProviderResult.Failure(ProviderError.Unavailable)

        override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
            full += symbol
            return success(symbol, name)
        }

        override suspend fun lightQuote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
            light += symbol
            return success(symbol, name)
        }

        private fun success(symbol: String, name: String?): ProviderResult<Quote> =
            ProviderResult.Success(Quote(symbol, name ?: symbol, price = 5.0, currency = if (symbol == "SAP") "EUR" else "USD"))

        override suspend fun history(symbol: String, range: ChartRange) = unavailable
        override suspend fun search(query: String) = unavailable
        override suspend fun news(symbol: String, includeRss: Boolean) = unavailable
    }

    @Test(timeout = 10_000)
    fun liveRefreshMakesOneQuotesCallForTheVisibleSet() = runBlocking {
        val single = Collections.synchronizedList(mutableListOf<String>())
        val batches = mutableListOf<List<String>>()
        val provider = object : MarketDataProvider by RecordingProvider(single), BatchQuoteProvider {
            override suspend fun quotes(
                symbols: List<String>,
                previous: Map<String, Quote>,
            ): Map<String, ProviderResult<Quote>> {
                batches += symbols
                return symbols.associateWith { s -> ProviderResult.Success(Quote(s, price = 7.0)) }
            }
        }
        val repo = Repository(seededStore(), provider, scope, SilentEffects, Dispatchers.Unconfined)
        scope.cancel()

        repo.refreshVisible(setOf("AAPL", "MSFT"))

        assertEquals(1, batches.size)
        assertEquals(setOf("AAPL", "MSFT"), batches.single().toSet())
        assertTrue("single-symbol quotes must not run when batching succeeds", single.isEmpty())
        assertEquals(7.0, repo.market.value.quotes.getValue("AAPL").price, 0.0)
        assertEquals(7.0, repo.market.value.quotes.getValue("MSFT").price, 0.0)
    }

    private class RecordingProvider(private val requested: MutableList<String>) : MarketDataProvider {
        private val unavailable = ProviderResult.Failure(ProviderError.Unavailable)

        override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
            requested += symbol
            return ProviderResult.Success(Quote(symbol, name ?: symbol, price = 5.0))
        }

        override suspend fun history(symbol: String, range: ChartRange) = unavailable
        override suspend fun search(query: String) = unavailable
        override suspend fun news(symbol: String, includeRss: Boolean) = unavailable
    }

    private object SilentEffects : RepositoryEffects {
        override fun updateWidgets() = Unit
        override fun updateShortcuts(user: UserData) = Unit
        override fun scheduleRefresh(minutes: Int) = Unit
        override fun notifyAlert(hit: AlertHit) = Unit
    }
}
