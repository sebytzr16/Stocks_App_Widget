package io.github.sebytzr16.stockwidget.data

import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.FileStore
import io.github.sebytzr16.stockwidget.core.Holding
import io.github.sebytzr16.stockwidget.core.MarketData
import io.github.sebytzr16.stockwidget.core.NewsItem
import io.github.sebytzr16.stockwidget.core.PORTFOLIO_SYMBOL
import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.RangeSeries
import io.github.sebytzr16.stockwidget.core.SearchResult
import io.github.sebytzr16.stockwidget.core.Settings
import io.github.sebytzr16.stockwidget.core.UserData
import io.github.sebytzr16.stockwidget.core.WatchItem
import io.github.sebytzr16.stockwidget.core.YahooClient
import io.github.sebytzr16.stockwidget.core.testYahooClient
import io.github.sebytzr16.stockwidget.core.ledger.HoldingInput
import io.github.sebytzr16.stockwidget.core.provider.YahooProvider
import io.github.sebytzr16.stockwidget.core.provider.MarketDataProvider
import io.github.sebytzr16.stockwidget.core.provider.ProviderError
import io.github.sebytzr16.stockwidget.core.provider.ProviderResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Period-alert history caching: failures retry, and histories of deleted alerts are pruned. */
class RepositoryAlertsTest {

    @get:Rule val temp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After fun stopScope() = scope.cancel()

    @Test(timeout = 10_000)
    fun failedHistoryFetchIsRetriedOnTheNextRefresh() = runBlocking {
        val provider = RecordingProvider()
        val repo = repository(provider)
        repo.addAlert("AAPL", AlertKind.PCT_PERIOD, 5.0, periodDays = 5)

        repo.refresh(force = true)
        assertEquals(1, provider.historyCalls)
        assertTrue(repo.market.value.dailyCloses.isEmpty())

        // A failed history fetch must not silence the alert for the whole 6-hour cache window.
        provider.historySucceeds = true
        repo.refresh(force = true)
        assertEquals(2, provider.historyCalls)
        assertTrue(repo.market.value.dailyCloses.containsKey("AAPL"))
    }

    @Test(timeout = 10_000)
    fun dailyClosesArePrunedWhenThePeriodAlertIsDeleted() = runBlocking {
        val provider = RecordingProvider().apply { historySucceeds = true }
        val repo = repository(provider)
        repo.addAlert("AAPL", AlertKind.PCT_PERIOD, 5.0, periodDays = 5)
        repo.refresh(force = true)
        assertTrue(repo.market.value.dailyCloses.containsKey("AAPL"))

        repo.deleteAlert(repo.user.value.alerts.single().id)
        repo.refresh(force = true)
        assertTrue(repo.market.value.dailyCloses.isEmpty())
    }

    @Test(timeout = 10_000)
    fun oneDayChartUsesEachFreshQuoteResponseEvenAfterAnOlderRangeWasCached() = runBlocking {
        val fixture = javaClass.getResource("/chart/aapl-1d-prepost.json")!!.readText()
        val updated = JSONObject(fixture)
        updated.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
            .getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
            .getJSONArray("close").put(0, 999.0)
        var calls = 0
        val client = testYahooClient {
            calls++
            YahooClient.Response(200, if (calls == 1) fixture else updated.toString())
        }
        val repo = repository(YahooProvider(client))
        val before = repo.range("AAPL", ChartRange.D1)!!
        assertEquals(1, calls)

        repo.refresh(force = true, only = setOf("AAPL"))
        val after = repo.range("AAPL", ChartRange.D1)!!
        assertEquals(2, calls)
        assertTrue(before != after)
        assertEquals(repo.market.value.quotes.getValue("AAPL").dayChart, after)
    }

    @Test(timeout = 10_000)
    fun editingAnAlertUpdatesTheSameIdAndRearmsIt() = runBlocking {
        val repo = repository(RecordingProvider())
        repo.addAlert("AAPL", AlertKind.ABOVE, 120.0)
        val created = repo.user.value.alerts.single()

        // Editing only the fire-once toggle keeps the id and does not create a second alert.
        // The switch is the live enabled state; a stale enabled=true snapshot must not revive it.
        repo.setAlertEnabled(created.id, false)
        repo.saveAlert(created.copy(fireOnce = true))
        val toggled = repo.user.value.alerts.single()
        assertEquals(created.id, toggled.id)
        assertFalse(toggled.enabled)
        assertTrue(toggled.fireOnce)
        assertTrue(toggled.armed)

        // Changing the trigger re-arms the same alert and clears its firing state.
        repo.saveAlert(toggled.copy(value = 130.0))
        val edited = repo.user.value.alerts.single()
        assertEquals(created.id, edited.id)
        assertEquals(130.0, edited.value, 0.0)
        assertTrue(edited.armed)
        assertEquals(0L, edited.lastFiredAt)
        assertEquals(1, repo.user.value.alerts.size)
    }

    @Test(timeout = 10_000)
    fun savingANewAlertCreatesOneAndFireOnceRoundTrips() = runBlocking {
        val repo = repository(RecordingProvider())
        repo.saveAlert(PriceAlert(-1L, "AAPL", AlertKind.ABOVE, 150.0, fireOnce = true))
        val created = repo.user.value.alerts.single()
        assertTrue(created.id > 0L)
        assertTrue(created.fireOnce)
        assertEquals(1, repo.user.value.alerts.size)
    }

    @Test(timeout = 10_000)
    fun chartDragRearmsTheSameAlertAndIgnoresStaleMoves() = runBlocking {
        val repo = repository(RecordingProvider())
        repo.saveAlert(PriceAlert(-1L, "AAPL", AlertKind.ABOVE, 150.0, armed = false, lastFiredAt = 123L))
        val picked = repo.user.value.alerts.single()
        repo.saveAlert(picked.copy(fireOnce = true))
        assertTrue(repo.saveAlert(picked.copy(value = 160.0), expected = picked))
        val moved = repo.user.value.alerts.single()
        assertEquals(picked.id, moved.id)
        assertEquals(160.0, moved.value, 0.0)
        assertTrue(moved.fireOnce)
        assertTrue(moved.armed)
        assertEquals(0L, moved.lastFiredAt)

        assertFalse(repo.saveAlert(picked.copy(value = 170.0), expected = picked))
        assertEquals(moved, repo.user.value.alerts.single())
        repo.deleteAlert(moved.id)
        assertFalse(repo.saveAlert(moved.copy(value = 180.0), expected = moved))
        assertTrue(repo.user.value.alerts.isEmpty())
    }

    @Test(timeout = 10_000)
    fun savingAnOpenEditorKeepsTheLiveEnabledState() = runBlocking {
        val repo = repository(RecordingProvider())
        repo.addAlert("AAPL", AlertKind.ABOVE, 100.0)
        // The sheet was opened on this enabled snapshot...
        val opened = repo.user.value.alerts.single()
        // ...then the alert fired (or was switched off) while the sheet stayed open.
        repo.setAlertEnabled(opened.id, false)
        assertFalse(repo.user.value.alerts.single().enabled)

        // Saving the stale snapshot must not re-enable it.
        repo.saveAlert(opened.copy(value = 110.0))
        val saved = repo.user.value.alerts.single()
        assertFalse(saved.enabled)
        assertEquals(110.0, saved.value, 0.0)
        assertEquals(1, repo.user.value.alerts.size)
    }

    @Test(timeout = 10_000)
    fun editingAReminderLeadTimeKeepsNotifiedEvents() = runBlocking {
        val repo = repository(RecordingProvider())
        repo.saveAlert(PriceAlert(-1L, "AAPL", AlertKind.EARNINGS, 0.0, periodDays = 3, remindedEventDays = setOf(20_000L)))
        val created = repo.user.value.alerts.single()
        assertEquals(setOf(20_000L), created.remindedEventDays)

        // Changing only the lead time must not forget the event already notified.
        repo.saveAlert(created.copy(periodDays = 5))
        val edited = repo.user.value.alerts.single()
        assertEquals(5, edited.periodDays)
        assertEquals(setOf(20_000L), edited.remindedEventDays)

        // Switching to a different reminder kind is a new trigger, so its history is cleared.
        repo.saveAlert(edited.copy(kind = AlertKind.DIVIDEND, periodDays = 2))
        assertTrue(repo.user.value.alerts.single().remindedEventDays.isEmpty())
    }

    @Test(timeout = 10_000)
    fun reEnablingALadderResetsItsPriceButKeepsAnActiveCooldown() = runBlocking {
        val repo = repository(RecordingProvider())
        val firedAt = System.currentTimeMillis()
        repo.saveAlert(
            PriceAlert(
                -1L, "AAPL", AlertKind.LADDER, 0.0,
                ladderFrom = 90.0, ladderTo = 110.0, ladderStep = 5.0,
                lastPrice = 102.0, lastSampleAt = firedAt, lastFiredAt = firedAt,
            ),
        )
        val id = repo.user.value.alerts.single().id

        repo.setAlertEnabled(id, false)
        repo.setAlertEnabled(id, true)
        val enabled = repo.user.value.alerts.single()
        // The next quote only records its price again instead of replaying a crossing.
        assertNull(enabled.lastPrice)
        assertEquals(0L, enabled.lastSampleAt)
        // A quiet window that is still running is not cleared.
        assertTrue(enabled.lastFiredAt > 0L)
    }

    @Test(timeout = 10_000)
    fun notificationIsNotDispatchedWhenTheDisabledStateCannotBePersisted() = runBlocking {
        val now = System.currentTimeMillis()
        val effects = RecordingEffects()
        FileStore(temp.root).saveMarket(
            MarketData(quotes = mapOf("AAPL" to Quote("AAPL", price = 100.0, fetchedAt = now, marketTime = now, earningsDate = now))),
        )
        var failUserRead = false
        val store = FileStore(temp.root) {
            if (it.name == "user.json" && failUserRead) throw java.io.IOException("File is locked")
            java.nio.file.Files.readAllBytes(it.toPath())
        }
        store.saveUser(UserData(alerts = listOf(PriceAlert(1L, "AAPL", AlertKind.EARNINGS, 0.0, periodDays = 1))))
        val repo = Repository(store, RecordingProvider(), scope, effects, Dispatchers.Unconfined, null)

        // The write now fails, so the in-memory alert must not announce itself.
        failUserRead = true
        repo.checkDateReminders()
        assertEquals(0, effects.notified.size)
    }

    @Test(timeout = 10_000)
    fun aPartialPortfolioValuationDoesNotFireAPortfolioAlert() = runBlocking {
        val now = System.currentTimeMillis()
        val effects = RecordingEffects()
        val store = FileStore(temp.root)
        store.saveUser(
            UserData(
                holdings = mapOf(
                    "AAPL" to Holding(shares = 1.0, avgCost = 50.0),
                    // MSFT has no quote in this test, so the total is only partially known.
                    "MSFT" to Holding(shares = 1.0, avgCost = 50.0),
                ),
                settings = Settings(homeCurrency = "USD"),
                alerts = listOf(
                    PriceAlert(
                        1L, PORTFOLIO_SYMBOL, AlertKind.PORTFOLIO_BELOW, 150.0,
                        // Already evaluated once, so only the value itself is under test.
                        lastSampleAt = now - 1_000L,
                    ),
                ),
            ),
        )
        store.saveMarket(MarketData())
        val provider = object : MarketDataProvider by RecordingProvider() {
            override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
                val at = System.currentTimeMillis()
                return ProviderResult.Success(
                    Quote(symbol, name ?: symbol, price = 100.0, previousClose = 100.0, fetchedAt = at, marketTime = at, currency = "USD"),
                )
            }
        }
        val repo = Repository(store, provider, scope, effects, Dispatchers.Unconfined, null)

        // Only AAPL is refreshed; MSFT is still unpriced, so the total must stay unknown.
        repo.refresh(force = true, only = setOf("AAPL"))
        assertTrue(effects.notified.isEmpty())
        assertTrue(repo.user.value.alerts.single().armed)
    }

    @Test(timeout = 10_000)
    fun foregroundVisibleRefreshFiresAlertAndPersistsHistoryOnce() = runBlocking {
        val effects = RecordingEffects()
        val store = FileStore(temp.root)
        store.saveUser(
            UserData(
                items = listOf(WatchItem("AAPL", "Apple")),
                alerts = listOf(PriceAlert(1L, "AAPL", AlertKind.ABOVE, 90.0)),
            ),
        )
        store.saveMarket(MarketData())
        val repo = Repository(store, RecordingProvider(), scope, effects, Dispatchers.Unconfined, null)

        // The Live foreground refresh evaluates alerts, not only the background refresh.
        repo.refreshVisible(setOf("AAPL"))
        assertEquals(1, effects.notified.size)
        val fired = repo.user.value.alertHistory.single()
        assertEquals(1L, fired.alertId)
        assertEquals("AAPL", fired.symbol)
        assertEquals(AlertKind.ABOVE, fired.kind)
        assertEquals(90.0, fired.threshold, 0.0)
        assertEquals(100.0, fired.price!!, 0.0)
        assertTrue(fired.at > 0L)
        assertFalse(repo.user.value.alerts.single().armed)
        // The disarmed state and history row must be on disk, not only in memory.
        val persisted = store.loadUser()
        assertEquals(1, persisted.alertHistory.size)
        assertEquals(fired, persisted.alertHistory.single())
        assertFalse(persisted.alerts.single().armed)

        // A background pass for the same quote must not fire the same crossing again.
        repo.refresh(force = true, only = setOf("AAPL"))
        assertEquals(1, effects.notified.size)
        assertEquals(1, repo.user.value.alertHistory.size)

        // A fresh Repository loaded from disk must not fire it again either.
        val reloaded = Repository(store, RecordingProvider(), scope, effects, Dispatchers.Unconfined, null)
        reloaded.refresh(force = true, only = setOf("AAPL"))
        assertEquals(1, effects.notified.size)
        assertEquals(1, reloaded.user.value.alertHistory.size)
        assertFalse(reloaded.user.value.alerts.single().armed)

        repo.clearAlertHistory()
        assertTrue(repo.user.value.alertHistory.isEmpty())
        assertTrue(store.loadUser().alertHistory.isEmpty())
        assertEquals(1, repo.user.value.alerts.size)
        assertEquals(1, store.loadUser().alerts.size)
    }

    @Test(timeout = 10_000)
    fun costBasisAlertUsesTheHoldingsCostAndRecordsHistory() = runBlocking {
        val effects = RecordingEffects()
        val store = FileStore(temp.root)
        store.saveUser(
            UserData(
                items = listOf(WatchItem("AAPL", "Apple")),
                holdings = mapOf("AAPL" to Holding(shares = 2.0, avgCost = 50.0)),
                alerts = listOf(PriceAlert(5L, "AAPL", AlertKind.COST_GAIN, 20.0)),
            ),
        )
        store.saveMarket(MarketData())
        val repo = Repository(store, RecordingProvider(), scope, effects, Dispatchers.Unconfined, null)

        repo.refreshVisible(setOf("AAPL"))
        assertEquals(1, effects.notified.size)
        assertEquals(AlertKind.COST_GAIN, effects.notified.single().alert.kind)
        // Price 100 against the holding's unit cost 50 is +100%, not 0% from the total cost 100.
        assertEquals(100.0, effects.notified.single().percent!!, 1e-9)
        val fired = repo.user.value.alertHistory.single()
        assertEquals(5L, fired.alertId)
        assertEquals(AlertKind.COST_GAIN, fired.kind)
        assertEquals(20.0, fired.threshold, 0.0)
        assertEquals(100.0, fired.price!!, 0.0)
    }

    @Test(timeout = 10_000)
    fun costAlertDoesNotFireWhenHoldingIsSoldDuringNetworkRefresh() = runBlocking {
        val effects = RecordingEffects()
        val store = FileStore(temp.root)
        store.saveUser(
            UserData(
                items = listOf(WatchItem("AAPL", "Apple")),
                holdings = mapOf("AAPL" to Holding(shares = 1.0, avgCost = 50.0)),
                settings = Settings(homeCurrency = "USD"),
                alerts = listOf(
                    PriceAlert(5L, "AAPL", AlertKind.COST_GAIN, 20.0),
                    // Forces a history request after the user snapshot was captured.
                    PriceAlert(6L, "AAPL", AlertKind.PCT_PERIOD, 50.0, periodDays = 5),
                ),
            ),
        )
        store.saveMarket(MarketData())
        var repo: Repository? = null
        val provider = object : MarketDataProvider by RecordingProvider() {
            override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
                val at = System.currentTimeMillis()
                return ProviderResult.Success(
                    Quote(symbol, name ?: symbol, price = 100.0, previousClose = 100.0, fetchedAt = at, marketTime = at, currency = "USD"),
                )
            }

            override suspend fun history(symbol: String, range: ChartRange): ProviderResult<RangeSeries> {
                // The user sells while the refresh is in flight.
                repo?.setHolding(symbol, null)
                return ProviderResult.Failure(ProviderError.Unavailable)
            }
        }
        val created = Repository(store, provider, scope, effects, Dispatchers.Unconfined, null)
        repo = created

        created.refreshVisible(setOf("AAPL"))
        assertTrue(effects.notified.isEmpty())
        assertTrue(created.user.value.alerts.first { it.id == 5L }.armed)
        assertTrue(created.user.value.alertHistory.isEmpty())
    }

    @Test(timeout = 10_000)
    fun costAlertDoesNotFireWhenCostBasisChangesDuringNetworkRefresh() = runBlocking {
        val effects = RecordingEffects()
        val store = FileStore(temp.root)
        store.saveUser(
            UserData(
                items = listOf(WatchItem("AAPL", "Apple")),
                holdings = mapOf("AAPL" to Holding(shares = 1.0, avgCost = 50.0)),
                settings = Settings(homeCurrency = "USD"),
                alerts = listOf(
                    PriceAlert(5L, "AAPL", AlertKind.COST_GAIN, 20.0),
                    PriceAlert(6L, "AAPL", AlertKind.PCT_PERIOD, 50.0, periodDays = 5),
                ),
            ),
        )
        store.saveMarket(MarketData())
        var repo: Repository? = null
        val provider = object : MarketDataProvider by RecordingProvider() {
            override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
                val at = System.currentTimeMillis()
                return ProviderResult.Success(
                    Quote(symbol, name ?: symbol, price = 100.0, previousClose = 100.0, fetchedAt = at, marketTime = at, currency = "USD"),
                )
            }

            override suspend fun history(symbol: String, range: ChartRange): ProviderResult<RangeSeries> {
                // Raising the cost from 50 to 200 flips +100% into -50%.
                repo?.setHolding(symbol, HoldingInput(java.math.BigDecimal.ONE, java.math.BigDecimal(200), "USD"))
                return ProviderResult.Failure(ProviderError.Unavailable)
            }
        }
        val created = Repository(store, provider, scope, effects, Dispatchers.Unconfined, null)
        repo = created

        created.refreshVisible(setOf("AAPL"))
        assertTrue(effects.notified.isEmpty())
        assertTrue(created.user.value.alerts.first { it.id == 5L }.armed)
        assertTrue(created.user.value.alertHistory.isEmpty())
    }

    @Test(timeout = 10_000)
    fun costAlertConvertsLedgerCostCurrencyWithCachedFx() = runBlocking {
        val effects = RecordingEffects()
        val store = FileStore(temp.root)
        store.saveUser(
            UserData(
                items = listOf(WatchItem("AAPL", "Apple")),
                holdings = mapOf("AAPL" to Holding(shares = 1.0, avgCost = 50.0, costCurrency = "EUR")),
                settings = Settings(homeCurrency = "USD"),
                alerts = listOf(PriceAlert(7L, "AAPL", AlertKind.COST_GAIN, 20.0)),
            ),
        )
        store.saveMarket(MarketData(fx = mapOf("EURUSD" to 1.2), fxAt = mapOf("EURUSD" to System.currentTimeMillis())))
        var price = 60.0
        val provider = object : MarketDataProvider by RecordingProvider() {
            override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
                if (symbol != "AAPL") return ProviderResult.Failure(ProviderError.Unavailable)
                val at = System.currentTimeMillis()
                return ProviderResult.Success(
                    Quote(symbol, name ?: symbol, price = price, previousClose = price, fetchedAt = at, marketTime = at, currency = "USD"),
                )
            }
        }
        val repo = Repository(store, provider, scope, effects, Dispatchers.Unconfined, null)

        // 50 EUR is 60 USD, so 60 USD is 0% and must not fire; the old raw comparison saw +20%.
        repo.refreshVisible(setOf("AAPL"))
        assertTrue(effects.notified.isEmpty())
        assertTrue(repo.user.value.alerts.single().armed)

        // 72 USD is exactly +20% over the converted 60 USD cost.
        price = 72.0
        repo.refreshVisible(setOf("AAPL"))
        assertEquals(1, effects.notified.size)
        assertEquals(20.0, effects.notified.single().percent!!, 1e-9)
    }

    @Test(timeout = 10_000)
    fun costAlertWaitsForMissingRateThenRefreshesLedgerOnlyCurrency() = runBlocking {
        val effects = RecordingEffects()
        val store = FileStore(temp.root)
        store.saveUser(
            UserData(
                items = listOf(WatchItem("AAPL", "Apple")),
                holdings = mapOf("AAPL" to Holding(shares = 1.0, avgCost = 50.0, costCurrency = "EUR")),
                settings = Settings(homeCurrency = "USD"),
                alerts = listOf(PriceAlert(8L, "AAPL", AlertKind.COST_GAIN, 20.0)),
            ),
        )
        store.saveMarket(MarketData())
        var fxAvailable = false
        val provider = object : MarketDataProvider by RecordingProvider() {
            override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
                val at = System.currentTimeMillis()
                val price = when (symbol) {
                    "AAPL" -> 72.0
                    "EURUSD=X" -> if (fxAvailable) 1.2 else return ProviderResult.Failure(ProviderError.Unavailable)
                    else -> error("Unexpected request $symbol")
                }
                return ProviderResult.Success(
                    Quote(symbol, name ?: symbol, price = price, previousClose = price, fetchedAt = at, marketTime = at, currency = "USD"),
                )
            }
        }
        val repo = Repository(store, provider, scope, effects, Dispatchers.Unconfined, null)

        repo.refreshVisible(setOf("AAPL"))
        assertTrue(effects.notified.isEmpty())
        assertTrue(repo.user.value.alerts.single().armed)
        assertTrue(repo.user.value.alertHistory.isEmpty())

        fxAvailable = true
        // Live ticks only read cached FX. A regular refresh must request the ledger pair.
        repo.refresh(force = true, only = setOf("AAPL"))
        assertEquals(1.2, repo.market.value.fx.getValue("EURUSD"), 0.0)
        assertEquals(20.0, effects.notified.single().percent!!, 1e-9)
    }

    @Test(timeout = 10_000)
    fun costAlertRequiresFreshTimestampsOnBothLegsOfCrossRate() = runBlocking {
        val effects = RecordingEffects()
        val store = FileStore(temp.root)
        store.saveUser(
            UserData(
                items = listOf(WatchItem("AAPL", "Apple")),
                holdings = mapOf("AAPL" to Holding(shares = 1.0, avgCost = 50.0, costCurrency = "EUR")),
                settings = Settings(homeCurrency = "CAD"),
                alerts = listOf(PriceAlert(9L, "AAPL", AlertKind.COST_GAIN, 15.0)),
            ),
        )
        // The EUR leg is stale and the inverse USD leg has no timestamp.
        store.saveMarket(MarketData(fx = mapOf("EURCAD" to 1.5, "USDCAD" to 1.25), fxAt = mapOf("EURCAD" to 1L)))
        var available = emptySet<String>()
        val provider = object : MarketDataProvider by RecordingProvider() {
            override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
                if (symbol != "AAPL" && symbol !in available) return ProviderResult.Failure(ProviderError.Unavailable)
                val price = when (symbol) {
                    "AAPL" -> 72.0
                    "EURCAD=X" -> 1.5
                    "USDCAD=X" -> 1.25
                    else -> error("Unexpected request $symbol")
                }
                val now = System.currentTimeMillis()
                return ProviderResult.Success(
                    Quote(symbol, symbol, price = price, previousClose = price, fetchedAt = now, marketTime = now, currency = "USD"),
                )
            }
        }
        val repo = Repository(store, provider, scope, effects, Dispatchers.Unconfined, null)

        repo.refreshVisible(setOf("AAPL"))
        assertTrue(effects.notified.isEmpty())
        available = setOf("USDCAD=X")
        repo.refresh(force = true, only = setOf("AAPL"))
        assertTrue(repo.market.value.fxAt.getValue("USDCAD") > 1L)
        assertTrue(effects.notified.isEmpty())
        assertTrue(repo.user.value.alerts.single().armed)
        assertTrue(repo.user.value.alertHistory.isEmpty())

        available = setOf("EURCAD=X")
        repo.refresh(force = true, only = setOf("AAPL"))
        assertTrue(repo.market.value.fxAt.getValue("EURCAD") > 1L)
        assertEquals(20.0, effects.notified.single().percent!!, 1e-9)
    }

    @Test(timeout = 10_000)
    fun trailingAlertIgnoresStaleCachedPriceAndSeedsFromFirstFreshQuote() = runBlocking {
        val effects = RecordingEffects()
        val store = FileStore(temp.root)
        val stale = System.currentTimeMillis() - 10 * 86_400_000L
        store.saveUser(UserData(items = listOf(WatchItem("AAPL", "Apple")), settings = Settings(homeCurrency = "USD")))
        store.saveMarket(
            MarketData(
                quotes = mapOf(
                    "AAPL" to Quote("AAPL", price = 100.0, fetchedAt = stale, marketTime = stale, currency = "USD"),
                ),
            ),
        )
        var price = 80.0
        val provider = object : MarketDataProvider by RecordingProvider() {
            override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
                val at = System.currentTimeMillis()
                return ProviderResult.Success(
                    Quote(symbol, name ?: symbol, price = price, previousClose = price, fetchedAt = at, marketTime = at, currency = "USD"),
                )
            }
        }
        val repo = Repository(store, provider, scope, effects, Dispatchers.Unconfined, null)

        repo.addAlert("AAPL", AlertKind.TRAILING_STOP, 10.0)
        // The cached 100 is stale, so it must not seed the trailing peak.
        assertNull(repo.user.value.alerts.single().baseline)

        repo.refreshVisible(setOf("AAPL"))
        assertTrue(effects.notified.isEmpty())
        assertEquals(80.0, repo.user.value.alerts.single().baseline!!, 1e-9)

        price = 72.0
        repo.refreshVisible(setOf("AAPL"))
        assertEquals(1, effects.notified.size)
        assertEquals(-10.0, effects.notified.single().percent!!, 1e-9)
    }

    private fun repository(provider: MarketDataProvider) =
        Repository(FileStore(temp.root), provider, scope, SilentEffects, Dispatchers.Unconfined, null)

    @Test(timeout = 10_000)
    fun freshYahooQuoteWithoutBarsFallsThroughToHistory() = runBlocking {
        val fixture = javaClass.getResource("/chart/aapl-1d-prepost.json")!!.readText()
        val client = testYahooClient {
            YahooClient.Response(200, fixture)
        }
        FileStore(temp.root).saveMarket(MarketData(quotes = mapOf(
            "AAPL" to Quote("AAPL", price = 100.0, fetchedAt = System.currentTimeMillis()),
        )))
        val repo = repository(YahooProvider(client))
        assertTrue(repo.range("AAPL", ChartRange.D1)!!.points.size >= 2)
    }

    @Test(timeout = 10_000)
    fun chartFetchKeepsItsSeriesWhenConcurrentQuoteHasNoBars() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val series = RangeSeries(listOf(PricePoint(1, 100.0), PricePoint(2, 101.0)), 99.0)
        val provider = object : MarketDataProvider by RecordingProvider() {
            override suspend fun history(symbol: String, range: ChartRange): ProviderResult<RangeSeries> {
                started.complete(Unit)
                resume.await()
                return ProviderResult.Success(series)
            }
        }
        val repo = repository(provider)
        val pending = async { repo.range("AAPL", ChartRange.D1) }
        started.await()
        repo.refresh(force = true, only = setOf("AAPL"))
        resume.complete(Unit)
        assertEquals(series, pending.await())
    }

    private class RecordingProvider : MarketDataProvider {
        var historyCalls = 0
        var historySucceeds = false

        override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> {
            val now = System.currentTimeMillis()
            return ProviderResult.Success(
                Quote(symbol, name ?: symbol, price = 100.0, previousClose = 100.0, fetchedAt = now, marketTime = now),
            )
        }

        override suspend fun history(symbol: String, range: ChartRange): ProviderResult<RangeSeries> {
            historyCalls++
            if (!historySucceeds) return ProviderResult.Failure(ProviderError.Unavailable)
            val now = System.currentTimeMillis()
            val points = listOf(
                PricePoint(now - 10 * 86_400_000L, 95.0),
                PricePoint(now - 1 * 86_400_000L, 99.0),
            )
            return ProviderResult.Success(RangeSeries(points, 95.0))
        }

        override suspend fun search(query: String): ProviderResult<List<SearchResult>> =
            ProviderResult.Failure(ProviderError.Unavailable)

        override suspend fun news(symbol: String, includeRss: Boolean): ProviderResult<List<NewsItem>> =
            ProviderResult.Failure(ProviderError.Unavailable)
    }

    private object SilentEffects : RepositoryEffects {
        override fun updateWidgets() = Unit
        override fun updateShortcuts(user: UserData) = Unit
        override fun scheduleRefresh(minutes: Int) = Unit
        override fun notifyAlert(hit: AlertHit) = Unit
    }

    private class RecordingEffects : RepositoryEffects {
        val notified = mutableListOf<AlertHit>()
        override fun updateWidgets() = Unit
        override fun updateShortcuts(user: UserData) = Unit
        override fun scheduleRefresh(minutes: Int) = Unit
        override fun notifyAlert(hit: AlertHit) { notified += hit }
    }
}
