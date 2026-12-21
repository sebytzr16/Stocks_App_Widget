package io.github.sebytzr16.stockwidget.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.sebytzr16.stockwidget.R
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.Holding
import io.github.sebytzr16.stockwidget.core.MarketData
import io.github.sebytzr16.stockwidget.core.NewsItem
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.RangeSeries
import io.github.sebytzr16.stockwidget.core.RefreshSchedule
import io.github.sebytzr16.stockwidget.core.SearchResult
import io.github.sebytzr16.stockwidget.core.Settings
import io.github.sebytzr16.stockwidget.core.SortMode
import io.github.sebytzr16.stockwidget.core.StorageNoticeKind
import io.github.sebytzr16.stockwidget.core.UserData
import io.github.sebytzr16.stockwidget.core.activeWatchItems
import io.github.sebytzr16.stockwidget.core.chart.ChartMath
import io.github.sebytzr16.stockwidget.core.chart.CompareLine
import io.github.sebytzr16.stockwidget.core.displaySymbol
import io.github.sebytzr16.stockwidget.core.ledger.HoldingInput
import io.github.sebytzr16.stockwidget.core.ledger.Ledger
import io.github.sebytzr16.stockwidget.core.ledger.LedgerPosition
import io.github.sebytzr16.stockwidget.core.ledger.ledgerPositions
import io.github.sebytzr16.stockwidget.core.ledger.Transaction
import io.github.sebytzr16.stockwidget.core.ledger.TransactionDraft
import io.github.sebytzr16.stockwidget.core.ledger.TransactionType
import io.github.sebytzr16.stockwidget.core.ledger.resolvedLedgerTransactions
import io.github.sebytzr16.stockwidget.core.news.NewsFeed
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioAnalytics
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioHistory
import io.github.sebytzr16.stockwidget.core.provider.ProviderError
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioHistoryCache
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioHistoryInputs
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioHistoryKey
import io.github.sebytzr16.stockwidget.core.provider.ProviderResult
import io.github.sebytzr16.stockwidget.data.HoldingSaveResult
import io.github.sebytzr16.stockwidget.data.RemovedStock
import io.github.sebytzr16.stockwidget.data.Repository
import io.github.sebytzr16.stockwidget.data.TransactionSave
import io.github.sebytzr16.stockwidget.data.TransactionSaveResult
import io.github.sebytzr16.stockwidget.data.message
import io.github.sebytzr16.stockwidget.repository
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate

data class ChartRequest(val symbol: String, val range: ChartRange = ChartRange.D1)

/**
 * What makes the detail chart reload for [request]: a one-day chart follows its quote's live
 * series, while other ranges reload on a full refresh attempt rather than every live tick.
 */
internal fun chartRefreshKey(request: ChartRequest, market: MarketData): Any? =
    if (request.range == ChartRange.D1) market.quotes[request.symbol]?.dayChart
    else market.lastSuccess to market.lastAttempt

/** Ledger symbols with an open position, long or short; closed positions are left out. */
internal fun nonzeroLedgerPositionSymbols(positions: Map<String, LedgerPosition>): Set<String> =
    positions.filterValues { it.quantity.signum() != 0 }.keys

/** Legacy holding symbols with shares held, long or short; zero and invalid counts are left out. */
internal fun holdingPositionSymbols(holdings: Map<String, Holding>): Set<String> =
    holdings.filterValues { it.shares.isFinite() && it.shares != 0.0 }.keys

data class DetailLoad<K, out T>(val request: K, val value: T)

sealed interface ChartLoad {
    data object Loading : ChartLoad
    data class Ready(val series: RangeSeries) : ChartLoad
    data object Empty : ChartLoad
    data object Failed : ChartLoad
}

sealed interface NewsLoad {
    data object Loading : NewsLoad
    data class Ready(val items: List<NewsItem>) : NewsLoad
    data object Failed : NewsLoad
}

/** The personal news feed: merged stories for the user's watched and owned symbols. */
data class FeedUi(
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val symbols: List<String> = emptyList(),
    /** Watched/held symbols before the [NewsFeed.MAX_SYMBOLS] cap, for the "first N" hint. */
    val totalSymbols: Int = 0,
    /** Symbols whose request failed; empty means the last fetch had no failures. */
    val failedSymbols: List<String> = emptyList(),
    val items: List<NewsItem> = emptyList(),
)

data class SearchUi(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<SearchResult> = emptyList(),
    val failed: Boolean = false,
)

sealed interface UiMessage {
    data class Removed(val stock: RemovedStock) : UiMessage
    data class Text(@param:StringRes val res: Int, val arg: String? = null) : UiMessage
}

/** Emits the clock immediately and then every [intervalMs], in the caller's coroutine context. */
internal fun tickerFlow(now: () -> Long, intervalMs: Long = 30_000L): Flow<Long> = flow {
    while (true) {
        emit(now())
        delay(intervalMs)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel internal constructor(
    app: Application,
    private val repo: Repository,
    private val now: () -> Long = System::currentTimeMillis,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : AndroidViewModel(app) {

    constructor(app: Application) : this(app, app.repository)

    val user: StateFlow<UserData> = repo.user
    val market: StateFlow<MarketData> = repo.market
    val ledger: StateFlow<Ledger?> = repo.ledgerFlow

    // Ledger positions only change when the ledger does; the Live loop reads this cached set on
    // every tick instead of re-walking all transactions.
    private val ledgerPositionSymbols: StateFlow<Set<String>> = repo.ledgerFlow
        .map { ledger -> ledgerSymbols(ledger) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, ledgerSymbols(repo.ledgerFlow.value))

    private fun ledgerSymbols(ledger: Ledger?): Set<String> =
        if (ledger == null) emptySet()
        else nonzeroLedgerPositionSymbols(ledgerPositions(ledger.transactions))

    /** Read-only repository access for the portfolio-tool screens (history, events, ledger). */
    val data: Repository get() = repo

    private val portfolioHistoryCache = PortfolioHistoryCache()

    private val ticker = tickerFlow(now)

    val home: StateFlow<HomeUi> = combine(repo.user, repo.market, repo.refreshing, ticker) { u, m, refreshing, clock ->
        Ui.home(app, u, m, refreshing, clock)
    }.flowOn(computeDispatcher).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        Ui.home(app, repo.user.value, repo.market.value, false, now()),
    )

    // ---- Detail -------------------------------------------------------------------------

    private val _selection = MutableStateFlow<ChartRequest?>(null)
    val selection = _selection.asStateFlow()
    private val selected = selection.map { it?.symbol }.distinctUntilChanged()
    private var selectionRefresh: Pair<String, Job>? = null

    fun select(symbol: String) {
        // Movers and other untracked symbols have no cached quote yet; fetch this one directly.
        if (repo.market.value.quotes[symbol] == null &&
            selectionRefresh?.let { it.first == symbol && it.second.isActive } != true
        ) {
            selectionRefresh = symbol to viewModelScope.launch { repo.refresh(force = false, only = setOf(symbol)) }
        }
        if (_selection.value?.symbol != symbol) _selection.value = ChartRequest(symbol)
        detailSymbol = symbol
    }

    fun setRange(range: ChartRange) {
        _selection.value = _selection.value?.copy(range = range)
    }

    /** The home list is on screen; its quotes are part of the Live loop's visible set. */
    fun setHomeVisible(visible: Boolean) {
        homeVisible = visible
    }

    /** The portfolio screen is on screen; its holdings are part of the Live loop's visible set. */
    fun setPortfolioVisible(visible: Boolean) {
        portfolioVisible = visible
    }

    /** The detail screen was closed; stop live-refreshing its symbol unless home still shows it. */
    fun clearDetail(symbol: String) {
        if (detailSymbol == symbol) detailSymbol = null
    }

    /** The quotes on screen right now, read fresh each tick so list edits are picked up. */
    private fun visibleSymbols(): Set<String> {
        val user = repo.user.value
        val symbols = linkedSetOf<String>()
        if (homeVisible) {
            user.activeWatchItems().forEach { symbols += it.symbol }
            // The indices strip shows the user's chosen indices, watched or not.
            user.settings.indices.forEach { symbols += it }
        }
        if (homeVisible || portfolioVisible) {
            // The home portfolio card and the portfolio screen total both value every holding,
            // including short positions.
            symbols += holdingPositionSymbols(user.holdings)
            symbols += ledgerPositionSymbols.value
        }
        detailSymbol?.let { symbols += it }
        return symbols
    }

    val detail: StateFlow<DetailUi?> = combine(selected, repo.user, repo.market, ticker) { s, u, m, clock ->
        s?.let { Ui.detail(app, it, u, m, clock) }
    }.flowOn(computeDispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var chartKey: Pair<ChartRequest, Int>? = null
    private val chartRetry = MutableStateFlow(0)
    private val newsRetry = MutableStateFlow(0)

    /** Retries the chart load for the current symbol and range even when the selection is unchanged. */
    fun retryChart() {
        chartRetry.value++
    }

    /** Retries the detail news load for the current symbol. */
    fun retryNews() {
        newsRetry.value++
    }

    private data class ChartInput(
        val request: ChartRequest,
        val refreshKey: Any?,
        val retry: Int,
    )

    val chart: StateFlow<DetailLoad<ChartRequest, ChartLoad>?> =
        combine(selection.filterNotNull(), repo.market, chartRetry) { request, market, retry ->
            ChartInput(request, chartRefreshKey(request, market), retry)
        }.distinctUntilChanged().transformLatest { input ->
            val request = input.request
            val key = request to input.retry
            val fresh = input.retry != 0 && chartKey?.second != input.retry
            if (chartKey != key) {
                chartKey = key
                emit(DetailLoad(request, ChartLoad.Loading))
            }
            val (symbol, range) = request
            if (range == ChartRange.D1 && repo.market.value.quotes[symbol] == null) {
                selectionRefresh?.takeIf { it.first == symbol }?.second?.join()
            }
            val load = try {
                repo.range(symbol, range, fresh)?.let { ChartLoad.Ready(it) } ?: ChartLoad.Empty
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ChartLoad.Failed
            }
            emit(DetailLoad(request, load))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var lastNewsRetry = 0
    val news: StateFlow<DetailLoad<String, NewsLoad>?> =
        combine(selected.filterNotNull(), newsRetry) { symbol, retry -> symbol to retry }.transformLatest { (symbol, retry) ->
            val fresh = retry != lastNewsRetry
            lastNewsRetry = retry
            emit(DetailLoad(symbol, NewsLoad.Loading))
            val load = try {
                NewsLoad.Ready(repo.news(symbol, fresh = fresh))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A failed refresh must not blank the screen while yesterday's headlines are cached.
                repo.cachedNews(symbol).takeIf { it.isNotEmpty() }?.let { NewsLoad.Ready(it) } ?: NewsLoad.Failed
            }
            emit(DetailLoad(symbol, load))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _detailRefreshing = MutableStateFlow(false)
    val detailRefreshing: StateFlow<Boolean> = _detailRefreshing.asStateFlow()

    /** Pull-to-refresh on the detail screen: reload the quote, chart and news for [symbol]. */
    fun refreshDetail(symbol: String) {
        if (_detailRefreshing.value) return
        _detailRefreshing.value = true
        retryNews()
        viewModelScope.launch {
            try {
                repo.refresh(force = true, only = setOf(symbol))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The failure is reflected in the quote and chart states; the pull indicator just stops.
            } finally {
                if (selection.value?.symbol == symbol) retryChart()
                _detailRefreshing.value = false
            }
        }
    }

    // ---- Personal news feed -------------------------------------------------------------

    private val _feed = MutableStateFlow(FeedUi())
    val feed: StateFlow<FeedUi> = _feed.asStateFlow()
    private var feedJob: Job? = null

    /** The Live screen loop, running only while the app is in the foreground. */
    private var foreground = false
    private var liveJob: Job? = null

    /** What the Live loop may refresh: the active list and holdings while home or the portfolio is shown, plus the open detail. */
    private var homeVisible = false
    private var portfolioVisible = false
    private var detailSymbol: String? = null

    /**
     * Loads the feed once when its screen opens, or again on pull to refresh. A forced refresh
     * during an in-flight fetch cancels and restarts it, so repeated pulls are never dropped.
     */
    fun loadFeed(force: Boolean = false) {
        val running = feedJob?.isActive == true
        if (running && !force) return
        if (running) feedJob?.cancel()
        val allSymbols = NewsFeed.allSymbols(repo.user.value)
        val symbols = allSymbols.take(NewsFeed.MAX_SYMBOLS)
        if (symbols.isEmpty()) {
            _feed.value = FeedUi()
            return
        }
        val current = _feed.value
        val sameSymbols = current.symbols == symbols
        _feed.value = FeedUi(
            // A forced pull keeps the pull indicator running even from an empty screen.
            loading = (current.items.isEmpty() && !force) || !sameSymbols,
            refreshing = force || (!current.items.isEmpty() && sameSymbols),
            symbols = symbols,
            totalSymbols = allSymbols.size,
            items = if (sameSymbols) current.items else emptyList(),
        )
        feedJob = viewModelScope.launch {
            try {
                val result = repo.feedNews(symbols, force = force)
                _feed.value = FeedUi(
                    symbols = symbols,
                    totalSymbols = allSymbols.size,
                    items = result.items,
                    failedSymbols = result.failedSymbols,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _feed.value = _feed.value.copy(loading = false, refreshing = false, failedSymbols = symbols)
            }
        }
    }

    // ---- Chart comparison ---------------------------------------------------------------

    private val _compareSymbols = MutableStateFlow<List<String>>(emptyList())

    /** The symbols overlaid on the chart, in the order they were added; at most [MAX_COMPARE]. */
    val compareSymbols: StateFlow<List<String>> = _compareSymbols.asStateFlow()

    /** Adds or removes a symbol of the comparison overlay; false when the overlay is full. */
    fun toggleCompare(symbol: String): Boolean {
        val current = _compareSymbols.value
        if (symbol in current) {
            _compareSymbols.value = current - symbol
            return true
        }
        if (current.size >= MAX_COMPARE) return false
        _compareSymbols.value = current + symbol
        return true
    }

    fun clearCompare() {
        _compareSymbols.value = emptyList()
    }

    /**
     * The chart and its compared symbols as percent change from the first timestamp they all
     * share, the main symbol first. Each series comes through the repository's range cache and
     * only once the price chart has loaded, so comparing never delays the chart itself; a
     * symbol that cannot be fetched is left out rather than failing the overlay.
     */
    val compare: StateFlow<DetailLoad<ChartRequest, List<CompareLine>>?> =
        combine(chart.filterNotNull(), _compareSymbols) { load, symbols -> load to symbols }
            .transformLatest { (load, symbols) ->
                val request = load.request
                val base = (load.value as? ChartLoad.Ready)?.series?.points
                if (base == null || base.size < 2 || symbols.isEmpty()) {
                    emit(DetailLoad(request, emptyList()))
                    return@transformLatest
                }
                val others = arrayListOf<Pair<String, List<PricePoint>>>(request.symbol to base)
                for (other in symbols) {
                    if (other == request.symbol) continue
                    val series = try {
                        repo.range(other, request.range)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (series != null && series.points.size >= 2) others += other to series.points
                }
                emit(DetailLoad(request, ChartMath.normalizeComparison(base, others)))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Fundamentals are fetched only while the detail screen is subscribed: the flow starts when
     * the screen opens, reuses the day-long cache at once, and stops when it closes.
     */
    val fundamentals: StateFlow<DetailLoad<String, FundamentalsLoad>?> =
        selected.filterNotNull().transformLatest { symbol ->
            val cached = repo.cachedFundamentals(symbol)
            emit(DetailLoad(symbol, cached?.let { FundamentalsLoad.Ready(it) } ?: FundamentalsLoad.Loading))
            val load = try {
                when (val result = repo.fundamentals(symbol)) {
                    is ProviderResult.Success -> FundamentalsLoad.Ready(result.value)
                    is ProviderResult.Failure -> FundamentalsLoad.Unavailable
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                FundamentalsLoad.Unavailable
            }
            emit(DetailLoad(symbol, load))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---- Search -------------------------------------------------------------------------

    val query = MutableStateFlow("")
    private var lastResults: List<SearchResult> = emptyList()
    private val searchRetry = MutableStateFlow(0)

    /** Re-runs the current search even when the query text did not change. */
    fun retrySearch() {
        searchRetry.value++
    }

    private var lastSearchRetry = 0
    val search: StateFlow<SearchUi> = combine(query, searchRetry) { text, retry ->
        text.trim() to retry
    }.distinctUntilChanged().transformLatest { (q, retry) ->
        val immediate = retry != lastSearchRetry
        lastSearchRetry = retry
        if (q.isEmpty()) {
            lastResults = emptyList()
            emit(SearchUi())
            return@transformLatest
        }
        if (!immediate) delay(250)
        emit(SearchUi(q, loading = true, results = lastResults))
        emit(
            try {
                SearchUi(q, results = repo.search(q).also { lastResults = it })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SearchUi(q, failed = true)
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUi())

    // ---- Messages -----------------------------------------------------------------------

    private val _messages = Channel<UiMessage>(Channel.BUFFERED)
    val messages: Flow<UiMessage> = _messages.receiveAsFlow()

    init {
        viewModelScope.launch {
            repo.user.map { it.settings.refreshMinutes }.distinctUntilChanged().collect { minutes ->
                syncLiveRefresh(minutes)
            }
        }
        viewModelScope.launch {
            var shown = 0
            repo.storageNotices.collect { notices ->
                for (notice in notices.drop(shown)) {
                    val resource = when (notice.kind) {
                        StorageNoticeKind.USER_RECOVERED -> R.string.msg_user_recovered
                        StorageNoticeKind.USER_UNAVAILABLE -> R.string.msg_user_unavailable
                        StorageNoticeKind.USER_SAVE_FAILED -> R.string.msg_user_save_failed
                        StorageNoticeKind.LEDGER_RECOVERED_FROM_BACKUP -> R.string.msg_ledger_recovered_from_backup
                        StorageNoticeKind.LEDGER_RECOVERED -> R.string.msg_ledger_recovered
                        StorageNoticeKind.LEDGER_UNAVAILABLE -> R.string.msg_ledger_unavailable
                        StorageNoticeKind.LEDGER_FUTURE_VERSION -> R.string.msg_ledger_read_only
                        StorageNoticeKind.LEDGER_ROWS_PRESERVED -> R.string.msg_ledger_rows_preserved
                    }
                    _messages.send(UiMessage.Text(resource, notice.detail))
                }
                shown = notices.size
            }
        }
    }

    // ---- Actions ------------------------------------------------------------------------

    fun refresh() {
        viewModelScope.launch {
            try {
                val r = repo.refresh(force = true)
                r.failureMessage()?.let { _messages.send(UiMessage.Text(R.string.msg_refresh_failed, it)) }
                repo.refreshMovers(force = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                _messages.send(UiMessage.Text(R.string.msg_refresh_failed, ProviderError.Network.message()))
            } catch (_: Exception) {
                _messages.send(UiMessage.Text(R.string.msg_refresh_failed, ProviderError.Unavailable.message()))
            }
        }
    }

    fun onForeground() {
        foreground = true
        syncLiveRefresh(repo.settings.refreshMinutes)
        viewModelScope.launch { repo.runRecurringCheck() }
        viewModelScope.launch {
            repo.refresh(force = false)
            repo.refreshMovers()
        }
    }

    /** Leaves the Live loop for the background chain; called when the app is no longer visible. */
    fun onBackground() {
        foreground = false
        stopLiveRefresh()
    }

    /** Starts or stops the Live loop as the setting and foreground state change. */
    private fun syncLiveRefresh(minutes: Int) {
        if (foreground && RefreshSchedule.mode(minutes) == RefreshSchedule.Mode.LIVE) {
            startLiveRefresh()
        } else {
            stopLiveRefresh()
        }
    }

    /**
     * Refreshes only the quotes on screen every [RefreshSchedule.LIVE_INTERVAL_MS] while the app
     * is open: the active watchlist and the open detail. Full refreshes, FX and the movers stay
     * on the normal cadence, which the background five-minute chain drives once the app is gone.
     */
    private fun startLiveRefresh() {
        if (liveJob?.isActive == true) return
        liveJob = viewModelScope.launch {
            while (true) {
                delay(RefreshSchedule.LIVE_INTERVAL_MS)
                if (!repo.shouldRefreshInBackground(now())) continue
                val symbols = visibleSymbols()
                if (symbols.isNotEmpty()) repo.refreshVisible(symbols)
            }
        }
    }

    private fun stopLiveRefresh() {
        liveJob?.cancel()
        liveJob = null
    }

    fun isTracked(symbol: String): Boolean = repo.isTracked(symbol)

    fun add(result: SearchResult) {
        if (!repo.add(result.symbol, result.name)) return
        _messages.trySend(UiMessage.Text(R.string.msg_added, displaySymbol(result.symbol)))
    }

    fun remove(symbol: String) {
        repo.remove(symbol)?.let { _messages.trySend(UiMessage.Removed(it)) }
    }

    fun undo(removed: RemovedStock) = repo.restore(removed)

    fun togglePin(symbol: String) {
        repo.togglePin(symbol)
    }

    fun reorder(symbols: List<String>) {
        repo.reorder(symbols)
    }

    // ---- Named lists --------------------------------------------------------------------

    fun setActiveWatchlist(id: String) = repo.setActiveWatchlist(id)

    fun createWatchlist(name: String) {
        repo.createWatchlist(name)
    }

    fun renameWatchlist(id: String, name: String) = repo.renameWatchlist(id, name)

    fun deleteWatchlist(id: String) = repo.deleteWatchlist(id)

    fun setSort(mode: SortMode) = repo.updateSettings { it.copy(sort = mode) }

    fun setHolding(symbol: String, holding: HoldingInput?) {
        viewModelScope.launch(Dispatchers.IO) {
            val resource = when (repo.setHolding(symbol, holding)) {
                HoldingSaveResult.SAVED -> return@launch
                HoldingSaveResult.LEDGER_UNAVAILABLE -> R.string.msg_ledger_unavailable
                HoldingSaveResult.LEDGER_READ_ONLY -> R.string.msg_ledger_read_only
                HoldingSaveResult.CURRENCY_MISMATCH -> R.string.msg_holding_currency_mismatch
                HoldingSaveResult.INVALID_VALUES -> R.string.msg_holding_invalid
                HoldingSaveResult.WRITE_FAILED -> R.string.msg_holding_save_failed
            }
            _messages.send(UiMessage.Text(resource))
        }
    }

    // ---- Transactions -------------------------------------------------------------------

    fun saveTransaction(draft: TransactionDraft, existingId: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            val save = if (existingId == null) repo.addTransaction(draft) else repo.editTransaction(existingId, draft)
            reportSave(save)
        }
    }

    fun reverseTransaction(id: String) {
        viewModelScope.launch(Dispatchers.IO) { reportSave(repo.reverseTransaction(id)) }
    }

    fun deleteRecurringTransaction(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val save = repo.deleteRecurringTransaction(id)
            if (save.result == TransactionSaveResult.SAVED) {
                _messages.trySend(UiMessage.Text(R.string.msg_transaction_deleted_occurrence))
            } else {
                reportSave(save)
            }
        }
    }

    fun importTransactions(rows: List<Transaction>, reconcileEstimateIds: Set<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            val save = repo.importTransactions(rows, reconcileEstimateIds)
            if (save.result == TransactionSaveResult.SAVED) {
                _messages.trySend(UiMessage.Text(R.string.msg_import_done, rows.size.toString()))
                // Refetch quotes and day charts for the symbols the import just added.
                repo.refreshAfterImport()
            } else {
                reportSave(save)
            }
        }
    }

    private fun reportSave(save: TransactionSave) {
        val resource = when (save.result) {
            TransactionSaveResult.SAVED -> R.string.msg_transaction_saved
            TransactionSaveResult.LEDGER_UNAVAILABLE -> R.string.msg_ledger_unavailable
            TransactionSaveResult.LEDGER_READ_ONLY -> R.string.msg_ledger_read_only
            TransactionSaveResult.NOT_FOUND -> R.string.msg_transaction_not_found
            TransactionSaveResult.ALREADY_REVERSED -> R.string.msg_transaction_already_reversed
            TransactionSaveResult.INVALID_VALUES -> R.string.msg_transaction_invalid
            TransactionSaveResult.DUPLICATE -> R.string.msg_import_duplicates
            TransactionSaveResult.WRITE_FAILED -> R.string.msg_transaction_save_failed
        }
        _messages.trySend(UiMessage.Text(resource))
    }

    fun saveAlert(alert: PriceAlert, expected: PriceAlert? = null) {
        val created = repo.user.value.alerts.none { it.id == alert.id }
        val saved = repo.saveAlert(alert, expected)
        if (expected != null && saved.alerts.none { it.id == alert.id && it.value == alert.value && it.enabled }) return
        _messages.trySend(
            UiMessage.Text(
                if (created) R.string.msg_alert_created else R.string.msg_alert_updated,
                displaySymbol(alert.symbol),
            )
        )
    }

    fun setAlertEnabled(id: Long, enabled: Boolean) {
        repo.setAlertEnabled(id, enabled)
    }

    fun deleteAlert(id: Long) {
        repo.deleteAlert(id)
    }

    fun clearAlertHistory() {
        repo.clearAlertHistory()
    }

    /** Suppresses notifications for one alert until [until] (epoch millis); 0 clears the snooze. */
    fun snoozeAlert(id: Long, until: Long) {
        repo.snoozeAlert(id, until)
    }

    fun setNote(symbol: String, note: String) {
        repo.setNote(symbol, note)
    }

    /** Turns automatic dividend reinvestment on or off for a holding. */
    fun setDrip(symbol: String, enabled: Boolean) {
        repo.setDrip(symbol, enabled)
    }

    fun updateSettings(transform: (Settings) -> Settings) = repo.updateSettings(transform)

    // ---- Portfolio ----------------------------------------------------------------------

    fun ledger(): Ledger? = repo.ledgerSnapshot()

    /**
     * Rebuilds the dashboard history from cached historical inputs and the current live quotes
     * and FX rates, so today's endpoint and performance never freeze for the rest of the day.
     * Partial fetches leave the affected holdings unpriced. A failed batch is surfaced.
     */
    suspend fun portfolioHistory(range: ChartRange): PortfolioHistory? {
        val ledger = repo.ledgerSnapshot()?.takeUnless { it.isReadOnly } ?: return null
        val today = LocalDate.now(java.time.ZoneOffset.UTC)
        val home = repo.settings.homeCurrency
        val key = PortfolioHistoryKey(range, ledger, home, today)
        val cached = portfolioHistoryCache.get(key)
        val inputs = if (cached != null) {
            cached.value
        } else {
            buildPortfolioHistoryInputs(ledger, range, home, today).also { portfolioHistoryCache.put(key, it) }
        }
        if (inputs == null) return null
        val market = repo.market.value
        return kotlinx.coroutines.withContext(Dispatchers.Default) {
            inputs.rebuild(ledger.transactions, market.quotes, home, today, market.fx)
        }
    }

    private suspend fun buildPortfolioHistoryInputs(
        ledger: Ledger,
        range: ChartRange,
        home: String,
        today: LocalDate,
    ): PortfolioHistoryInputs? {
        val active = resolvedLedgerTransactions(ledger.transactions)
        val dated = active.map { PortfolioAnalytics.utcDate(it.tradeTime) to it }.filter { it.first <= today }
        val inception = dated.minOfOrNull { it.first } ?: return null
        val startsWithAdjustment = dated.any { (date, trade) ->
            date == inception && trade.type == TransactionType.POSITION_ADJUSTMENT
        }
        val firstValuation = if (inception == today || startsWithAdjustment) inception else inception.minusDays(1)
        val from = when (range) {
            ChartRange.M1 -> today.minusMonths(1)
            ChartRange.M3 -> today.minusMonths(3)
            ChartRange.YTD -> today.withDayOfYear(1)
            ChartRange.Y1 -> today.minusYears(1)
            else -> firstValuation
        }.coerceAtLeast(firstValuation)
        val opening = ledgerPositions(dated.filter { it.first <= from }.map { it.second })
        val symbols = opening.filterValues { it.quantity.signum() > 0 }.keys +
            dated.filter { it.first > from }.map { it.second.symbol }
        if (symbols.isEmpty()) return null
        // A split before the selected range can still affect the opening share count.
        val starts = dated.groupBy { it.second.symbol }.mapValues { (_, trades) -> trades.minOf { it.first } }
        val series = repo.portfolioDailySeries(symbols.associateWith { starts.getValue(it) }, today)
        val chartCurrency = series.mapValues { it.value.currency }
        val market = repo.market.value
        val currencies = chartCurrency.values + dated.mapNotNull { market.quotes[it.second.symbol]?.currency } +
            dated.map { it.second.currency }
        val fx = repo.portfolioHistoryFx(currencies, home, inception, today)
        return PortfolioHistoryInputs(
            from = from,
            requestedSymbols = symbols,
            requestedCurrencies = currencies.distinct(),
            closes = series.mapValues { it.value.points },
            fx = fx,
            chartCurrency = chartCurrency,
            chartSplits = series.mapValues { it.value.splits },
            provisionalLastBars = series.mapNotNull { (symbol, chart) ->
                chart.provisionalLastBarAt?.let { symbol to it }
            }.toMap(),
        )
    }

    fun message(@StringRes res: Int, arg: String? = null) {
        _messages.trySend(UiMessage.Text(res, arg))
    }

    companion object {
        /** Overlays a chart can carry besides the stock itself, so the legend stays readable. */
        const val MAX_COMPARE = 3
    }
}
