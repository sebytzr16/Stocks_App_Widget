package io.github.sebytzr16.stockwidget.ui.detail

import io.github.sebytzr16.stockwidget.ui.components.ScreenGutter
import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import io.github.sebytzr16.stockwidget.ui.theme.Motion
import io.github.sebytzr16.stockwidget.ui.components.appearOnce
import io.github.sebytzr16.stockwidget.ui.components.rememberAppHaptics
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sebytzr16.stockwidget.R
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.Currencies
import io.github.sebytzr16.stockwidget.core.DataStatus
import io.github.sebytzr16.stockwidget.core.Fmt
import io.github.sebytzr16.stockwidget.core.Indices
import io.github.sebytzr16.stockwidget.core.MarketPhase
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.RangeSeries
import io.github.sebytzr16.stockwidget.core.RefreshSchedule
import io.github.sebytzr16.stockwidget.core.SafeLinks
import io.github.sebytzr16.stockwidget.core.SearchResult
import io.github.sebytzr16.stockwidget.core.chart.ChartMath
import io.github.sebytzr16.stockwidget.core.chart.ChartStyle
import io.github.sebytzr16.stockwidget.core.chart.CompareLine
import io.github.sebytzr16.stockwidget.core.chart.chartBars
import io.github.sebytzr16.stockwidget.core.chart.chartPrices
import io.github.sebytzr16.stockwidget.core.displaySymbol
import io.github.sebytzr16.stockwidget.core.dividends.DividendMetrics
import io.github.sebytzr16.stockwidget.core.isLiveQuote
import io.github.sebytzr16.stockwidget.ui.AlertUi
import io.github.sebytzr16.stockwidget.ui.AppViewModel
import io.github.sebytzr16.stockwidget.ui.ChartLoad
import io.github.sebytzr16.stockwidget.ui.ChartRequest
import io.github.sebytzr16.stockwidget.ui.DetailUi
import io.github.sebytzr16.stockwidget.ui.FundamentalsLoad
import io.github.sebytzr16.stockwidget.ui.NewsLoad
import io.github.sebytzr16.stockwidget.ui.components.AnimatedNumber
import io.github.sebytzr16.stockwidget.ui.components.AppIcon
import io.github.sebytzr16.stockwidget.ui.components.CardTitle
import io.github.sebytzr16.stockwidget.ui.components.LabeledValue
import io.github.sebytzr16.stockwidget.ui.components.RowDivider
import io.github.sebytzr16.stockwidget.ui.components.SectionCard
import io.github.sebytzr16.stockwidget.ui.components.pressScale
import io.github.sebytzr16.stockwidget.ui.components.SkeletonBlock
import io.github.sebytzr16.stockwidget.ui.components.StateCrossfade
import io.github.sebytzr16.stockwidget.ui.components.chart.ChartAlertActions
import io.github.sebytzr16.stockwidget.ui.components.chart.ChartSettings
import io.github.sebytzr16.stockwidget.ui.components.chart.ChartSettingsSaver
import io.github.sebytzr16.stockwidget.ui.components.chart.ComparePickerSheet
import io.github.sebytzr16.stockwidget.ui.components.chart.FullscreenChart
import io.github.sebytzr16.stockwidget.ui.components.chart.StockChart
import io.github.sebytzr16.stockwidget.ui.components.chart.chartCandidate
import io.github.sebytzr16.stockwidget.ui.components.marketDotColor
import io.github.sebytzr16.stockwidget.ui.components.priceFlashBackground
import io.github.sebytzr16.stockwidget.ui.components.rememberNotificationPermissionRequest
import io.github.sebytzr16.stockwidget.ui.components.rememberPriceFlash
import io.github.sebytzr16.stockwidget.ui.components.rememberReducedMotion
import io.github.sebytzr16.stockwidget.ui.components.trendColor
import io.github.sebytzr16.stockwidget.ui.detail.cards.DividendGrowthCard
import io.github.sebytzr16.stockwidget.ui.detail.cards.FundamentalsSection
import io.github.sebytzr16.stockwidget.ui.detail.cards.KeyStatisticsCard
import io.github.sebytzr16.stockwidget.ui.news.NewsSectionContent
import io.github.sebytzr16.stockwidget.ui.news.WhyMovingCard
import io.github.sebytzr16.stockwidget.ui.theme.LocalPalette
import io.github.sebytzr16.stockwidget.ui.transactions.TransactionEditor
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    vm: AppViewModel,
    symbol: String,
    showBack: Boolean,
    onBack: () -> Unit,
    onTransactions: (String) -> Unit = {},
    onAlertHistory: () -> Unit = {},
) {
    LaunchedEffect(symbol) { vm.select(symbol) }
    // One stock is on screen at a time; closing it drops it from the Live loop's visible set.
    DisposableEffect(symbol) { onDispose { vm.clearDetail(symbol) } }
    val detail by vm.detail.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val request = selection?.takeIf { it.symbol == symbol } ?: ChartRequest(symbol)
    val range = request.range
    val chartLoad by vm.chart.collectAsStateWithLifecycle()
    val newsLoad by vm.news.collectAsStateWithLifecycle()
    val fundamentalsLoad by vm.fundamentals.collectAsStateWithLifecycle()
    val compareLoad by vm.compare.collectAsStateWithLifecycle()
    val detailRefreshing by vm.detailRefreshing.collectAsStateWithLifecycle()
    val response = chartLoad?.takeIf { it.request == request }?.value ?: ChartLoad.Loading
    val requestedChart = if (response is ChartLoad.Ready &&
        response.series.points.isEmpty() && response.series.bars.isEmpty()
    ) ChartLoad.Empty else response
    val news = newsLoad?.takeIf { it.request == symbol }?.value ?: NewsLoad.Loading
    val fundamentals = fundamentalsLoad?.takeIf { it.request == symbol }?.value ?: FundamentalsLoad.Loading
    val requestedCompare = compareLoad?.takeIf { it.request == request }?.value.orEmpty()
    // Keep the last committed plot, labels and comparison together. Never pair the old
    // series with the newly selected range, or reuse it after navigating to another stock.
    var lastPlot by remember(symbol) { mutableStateOf<DetailPlot?>(null) }
    if (requestedChart is ChartLoad.Ready) {
        SideEffect { lastPlot = DetailPlot(range, requestedChart, requestedCompare) }
    }
    val pending = if (requestedChart == ChartLoad.Loading) lastPlot else null
    val chart = pending?.chart ?: requestedChart
    val plottedRange = pending?.range ?: range
    val compare = pending?.comparison ?: requestedCompare
    val user by vm.user.collectAsStateWithLifecycle()
    val ledger by vm.ledger.collectAsStateWithLifecycle()
    val compareSymbols by vm.compareSymbols.collectAsStateWithLifecycle()
    // The cash-dividend history for the growth card; cached for a day by the repository.
    val dividendHistory by produceState<List<io.github.sebytzr16.stockwidget.core.tools.DividendEvent>>(
        emptyList(), symbol,
    ) {
        value = try {
            vm.data.events(symbol)?.dividends.orEmpty()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    var sheet by rememberSaveable(symbol) { mutableStateOf<String?>(null) }
    // Remember the id, not the alert object: a rotation restores the sheet, so the alert it edits
    // is resolved from the current list instead of being lost and creating a duplicate on save.
    var editingAlertId by rememberSaveable(symbol) { mutableStateOf<Long?>(null) }
    var chartAlertId by rememberSaveable(symbol) { mutableStateOf<Long?>(null) }
    var deletingAlert by remember { mutableStateOf<AlertUi?>(null) }
    var fullscreen by rememberSaveable(symbol) { mutableStateOf(false) }
    var chartSettings by rememberSaveable(symbol, stateSaver = ChartSettingsSaver) { mutableStateOf(ChartSettings()) }
    var scrub by remember(symbol, plottedRange) { mutableStateOf<PricePoint?>(null) }
    val d = detail?.takeIf { it.symbol == symbol }
    val adjustedPrices = user.settings.chartStyle.adjustedPrices && compare.size < 2
    val chartSeries = (chart as? ChartLoad.Ready)?.series
    val reconciledScrub = remember(scrub, chartSeries, adjustedPrices) {
        reconcileScrub(scrub, chartSeries, adjustedPrices)
    }
    val currentScrub by rememberUpdatedState(scrub)
    LaunchedEffect(chartSeries) {
        val next = reconcileScrub(currentScrub, chartSeries, adjustedPrices)
        if (currentScrub != next) scrub = next
    }
    // Freshness is time-based, so tick it while the screen is open instead of reading the wall
    // clock in composition; a failed refresh lets the Live badge fall back to the last trade.
    val now by produceState(0L, symbol) {
        while (true) {
            value = System.currentTimeMillis()
            delay(10_000L)
        }
    }
    val alertHaptics = rememberAppHaptics()
    val editingAlert = editingAlertId?.let { id -> d?.alerts?.firstOrNull { it.id == id }?.alert }
    val background = MaterialTheme.colorScheme.background
    val context = LocalContext.current
    val requestNotifications = rememberNotificationPermissionRequest { granted ->
        if (!granted) vm.message(R.string.msg_notifications_denied)
    }
    fun saveAlert(alert: PriceAlert, creating: Boolean, expected: PriceAlert? = null): Boolean {
        val saved = vm.saveAlert(alert, expected)
        if (saved) {
            alertHaptics.confirm()
            if (creating) requestNotifications()
        } else {
            alertHaptics.reject()
        }
        return saved
    }

    Scaffold(
        containerColor = background,
        topBar = {
            TopAppBar(
                title = { Text(d?.display ?: displaySymbol(symbol), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            AppIcon(R.drawable.ic_back, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                },
                actions = {
                    if (d?.quote != null) {
                        IconButton(onClick = { alertHaptics.tap(); editingAlertId = null; sheet = "alert" }) {
                            AppIcon(R.drawable.ic_bell, stringResource(R.string.price_alerts))
                        }
                        IconButton(onClick = { sheet = "share" }) { AppIcon(R.drawable.ic_share, stringResource(R.string.share)) }
                    }
                    if (d != null) {
                        if (d.inList) {
                            IconButton(onClick = { vm.togglePin(symbol) }) {
                                AppIcon(
                                    if (d.pinned) R.drawable.ic_pin_filled else R.drawable.ic_pin,
                                    stringResource(if (d.pinned) R.string.unpin else R.string.pin, d.display),
                                    tint = if (d.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            IconButton(onClick = { vm.add(SearchResult(symbol, d.quote?.name ?: d.display, "", "")) }) {
                                AppIcon(R.drawable.ic_add, stringResource(R.string.add_symbol, d.display))
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = background, scrolledContainerColor = background),
            )
        },
    ) { padding ->
        if (d == null) {
            Column(
                Modifier.padding(padding).fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SkeletonBlock(Modifier.fillMaxWidth(0.45f).height(28.dp))
                SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(44.dp))
                SkeletonBlock(Modifier.fillMaxWidth().height(240.dp), RoundedCornerShape(20.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(6) { SkeletonBlock(Modifier.weight(1f).height(28.dp), RoundedCornerShape(14.dp)) }
                }
                SkeletonBlock(Modifier.fillMaxWidth().height(120.dp), RoundedCornerShape(20.dp))
            }
            return@Scaffold
        }
        PullToRefreshBox(
            isRefreshing = detailRefreshing,
            onRefresh = { vm.refreshDetail(symbol) },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                // Live only while the market trades, Live refresh is on and the quote's own timestamps
                // are fresh: a delayed feed, halted symbol or failed refresh keeps the last-trade caption.
                val live = RefreshSchedule.mode(user.settings.refreshMinutes) == RefreshSchedule.Mode.LIVE &&
                    isLiveQuote(d.quote, now, user.settings.refreshMinutes)
                Header(d, chart, plottedRange, reconciledScrub, adjustedPrices, live)
                ChartSection(
                    d = d,
                    chart = chart,
                    range = plottedRange,
                    refreshing = pending != null,
                    settings = chartSettings,
                    style = user.settings.chartStyle,
                    onStyle = { style -> vm.updateSettings { it.copy(chartStyle = style) } },
                    onSettings = { chartSettings = it },
                    compare = compare,
                    onScrub = { scrub = it },
                    onCompare = { sheet = "compare" },
                    onClearCompare = { vm.clearCompare() },
                    onFullscreen = { fullscreen = true },
                    onRetry = vm::retryChart,
                )
                RangePicker(range, vm::setRange)
                Column(Modifier.padding(horizontal = ScreenGutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // One key-statistics card, then the type-specific fundamentals cards.
                    (news as? NewsLoad.Ready)?.let { ready ->
                        WhyMovingCard(
                            quote = d.quote,
                            news = ready.items,
                            now = System.currentTimeMillis(),
                            onOpen = { openLink(context, it) },
                        )
                    }
                    Box(Modifier.appearOnce(1)) { PerformanceStrip(vm, d, adjustedPrices, onSelectRange = vm::setRange) }
                    Box(Modifier.appearOnce(2)) { KeyStatisticsCard(d, fundamentals) }
                    FundamentalsSection(d, fundamentals)
                    val dividendGrowth = remember(dividendHistory, symbol) {
                        DividendMetrics.growth(dividendHistory, LocalDate.now())
                    }
                    if (dividendGrowth != null) DividendGrowthCard(dividendGrowth)
                    val yieldOnCost = remember(dividendHistory, d.holding, d.quote) {
                        val quoteCurrency = d.quote?.currency.orEmpty()
                        val annual = DividendMetrics.trailingPerShareMajor(dividendHistory, quoteCurrency, LocalDate.now())
                        // Both figures must be in the major unit: the dividend is converted, so the
                        // average cost is too (older snapshots may store it in the quote's minor unit).
                        val cost = d.holding?.let { holding ->
                            val major = Currencies.unit(quoteCurrency).major
                            val raw = holding.averageCostExact ?: holding.avgCost.toBigDecimal()
                            if (holding.costCurrency.isNotBlank() && holding.costCurrency == major) raw
                            else holding.costInQuoteUnits(quoteCurrency).multiply(java.math.BigDecimal.valueOf(Currencies.unit(quoteCurrency).factor))
                        }
                        DividendMetrics.yieldOnCostPercent(annual, cost)?.let { Fmt.percentValue(it.toDouble()) }
                    }
                    if (d.canHold && d.quote != null) PositionCard(
                        d,
                        onEdit = { sheet = "hold" },
                        onAddTransaction = { sheet = "tx" },
                        onHistory = { onTransactions(symbol) },
                        yieldOnCost = yieldOnCost,
                    )
                    else d.positionWarning?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AlertsCard(
                        d,
                        alertsOn = user.settings.alertsEnabled,
                        onAdd = { editingAlertId = null; sheet = "alert" },
                        onEdit = { editingAlertId = it.id; sheet = "alert" },
                        onToggle = vm::setAlertEnabled,
                        onDelete = { deletingAlert = it },
                        onHistory = onAlertHistory,
                        onRefresh = { vm.refreshDetail(symbol) },
                    )
                    NotesCard(d.note, onSave = { vm.setNote(symbol, it) })
                }
                NewsSection(news, onRetry = vm::retryNews)
                Text(
                    stringResource(R.string.disclaimer_short),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPalette.current.text3,
                    modifier = Modifier.padding(start = ScreenGutter, end = ScreenGutter, top = 16.dp),
                )
            }
        }
    }

    val q = d?.quote
    // A cost-basis alert needs a held position with a known positive average cost.
    val hasCostBasis = d?.holding?.let { holding ->
        q != null && holding.shares.isFinite() && holding.shares > 0.0 &&
            holding.costInQuoteUnits(q.currency).toDouble().let { it.isFinite() && it > 0.0 }
    } == true
    when (sheet) {
        "hold" -> if (d != null && q != null) {
            HoldingSheet(d, q, onSave = { vm.setHolding(symbol, it); sheet = null }, onDismiss = { sheet = null })
        }
        "alert" -> if (q != null && (editingAlertId == null || editingAlert != null)) {
            AlertSheet(
                q,
                initial = editingAlert,
                onSave = {
                    if (saveAlert(it, creating = editingAlert == null)) {
                        editingAlertId = null
                        sheet = null
                    }
                },
                onDelete = editingAlert?.let { alert -> { alertHaptics.reject(); vm.deleteAlert(alert.id); editingAlertId = null; sheet = null } },
                onSnooze = editingAlert?.let { alert -> { until: Long -> alertHaptics.tick(); vm.snoozeAlert(alert.id, until) } },
                onDismiss = { editingAlertId = null; sheet = null },
                hasCostBasis = hasCostBasis,
            )
        }
        "share" -> if (q != null) {
            ShareSheet(q, onCopied = { if (Build.VERSION.SDK_INT < 33) vm.message(R.string.msg_copied) }, onDismiss = { sheet = null })
        }
        "tx" -> if (q != null) {
            TransactionEditor(
                history = ledger?.transactions.orEmpty().filter { it.symbol == symbol },
                initial = null,
                defaultSymbol = symbol,
                defaultCurrency = q.currency,
                readOnly = ledger == null || ledger?.isReadOnly == true,
                onSave = { draft ->
                    vm.saveTransaction(draft, null)
                    sheet = null
                },
                onDismiss = { sheet = null },
            )
        }
        "compare" -> ComparePickerSheet(
            base = symbol,
            watchlist = user.items.map { chartCandidate(it.symbol, it.name) },
            indices = Indices.POPULAR.map { chartCandidate(it.symbol, it.short) },
            selected = compareSymbols,
            max = AppViewModel.MAX_COMPARE,
            onToggle = { vm.toggleCompare(it) },
            onClear = { vm.clearCompare() },
            onDismiss = { sheet = null },
        )
    }
    deletingAlert?.let { alert ->
        AlertDialog(
            onDismissRequest = { deletingAlert = null },
            title = { Text(stringResource(R.string.delete_alert)) },
            text = { Text(stringResource(R.string.delete_alert_message, alert.title)) },
            confirmButton = {
                TextButton(onClick = {
                    alertHaptics.reject()
                    vm.deleteAlert(alert.id)
                    deletingAlert = null
                }) { Text(stringResource(R.string.delete_alert), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletingAlert = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    // Kept open across range changes: the dialog shows the load itself instead of closing.
    if (fullscreen && d != null) {
        val alerts = remember(d.alerts) { d.alerts.map { it.alert } }
        FullscreenChart(
            display = d.display,
            chart = chart,
            symbol = symbol,
            quote = q,
            range = plottedRange,
            settings = chartSettings,
            onSettings = { chartSettings = it },
            compare = compare,
            onScrub = { scrub = it },
            // Stacks one window at a time, so the picker never fights the full-screen view.
            onCompare = { fullscreen = false; sheet = "compare" },
            onClearCompare = { vm.clearCompare() },
            onDismiss = { fullscreen = false; chartAlertId = null; scrub = null },
            style = user.settings.chartStyle,
            onStyle = { style -> vm.updateSettings { it.copy(chartStyle = style) } },
            loadCandles = if (vm.data.supportsCandleHistory) ({ size, period -> vm.data.candles(symbol, size, period) }) else null,
            onRetry = vm::retryChart,
            alerts = alerts,
            alertActions = ChartAlertActions(
                onCreate = { price, kind -> saveAlert(PriceAlert(NEW_ALERT_ID, symbol, kind, price), creating = true) },
                onEdit = { alertHaptics.tap(); chartAlertId = it.id },
                onMove = { alert, price ->
                    saveAlert(alert.copy(value = price), creating = false, expected = alert)
                },
                onDelete = {
                    alertHaptics.reject()
                    vm.deleteAlert(it.id)
                    if (chartAlertId == it.id) chartAlertId = null
                },
            ),
            rangeChips = { RangePicker(range, vm::setRange) },
            alertEditor = {
                alerts.firstOrNull { it.id == chartAlertId }?.let { alert ->
                    AlertSheet(
                        q ?: Quote(symbol),
                        initial = alert,
                        onSave = { if (saveAlert(it, creating = false)) chartAlertId = null },
                        onDelete = { alertHaptics.reject(); vm.deleteAlert(alert.id); chartAlertId = null },
                        onSnooze = { until: Long -> alertHaptics.tick(); vm.snoozeAlert(alert.id, until) },
                        onDismiss = { chartAlertId = null },
                        hasCostBasis = hasCostBasis,
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(d: DetailUi, chart: ChartLoad, range: ChartRange, point: PricePoint?, adjustedPrices: Boolean, live: Boolean) {
    val context = LocalContext.current
    val q = d.quote
    val series = (chart as? ChartLoad.Ready)?.series
    val prices = remember(series, adjustedPrices) { series?.chartPrices(adjustedPrices) }
    Column(Modifier.padding(horizontal = ScreenGutter)) {
        Text(d.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(d.source, style = MaterialTheme.typography.labelSmall, color = LocalPalette.current.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (q == null) {
            Text(Fmt.UNAVAILABLE, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 6.dp))
            Text(stringResource(R.string.no_data), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        // Until a range has loaded, the header keeps showing today's move.
        val price = when {
            point != null -> point.price
            prices != null -> prices.livePrice(q.price)
            else -> q.price
        }?.takeIf { it.isFinite() }
        val reference = (if (prices == null) q.previousClose else prices.reference)?.takeIf { it > 0.0 }
        val delta = if (price != null && reference != null) price - reference else null
        val pct = if (delta != null && reference != null) delta / reference * 100.0 else null
        val secondary = MaterialTheme.colorScheme.onSurfaceVariant
        val color = if (delta == null) secondary else trendColor(delta >= 0.0)
        val lastTime = series?.points?.lastOrNull()?.time
        val suffix = when {
            point != null -> pointLabel(context, point.time, range, axis = false)
            series == null -> stringResource(R.string.range_today)
            // Before the open the 1D chart is the last session: name its day.
            range == ChartRange.D1 && lastTime != null && !DateUtils.isToday(lastTime) -> DateUtils.formatDateTime(
                context, lastTime,
                DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or
                    DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR,
            )
            else -> stringResource(rangeCaption(range))
        }
        val stamp = q.marketTime.takeIf { it > 0L } ?: q.fetchedAt.takeIf { it > 0L }
        // While scrubbing a historical point the header shows that point's price, not a live one.
        val showLive = live && point == null && stamp != null
        // Re-baseline on symbol, range, price mode, chart-load and scrub changes, so only a real
        // live tick flashes.
        val flashKey = listOf(d.symbol, range, adjustedPrices, chart is ChartLoad.Ready, point != null)
        val flash = rememberPriceFlash(if (point == null) price else null, flashKey)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            AnimatedNumber(
                Fmt.price(price, q.currency, q.priceHint),
                countUp = { fraction -> Fmt.price(price?.times(fraction.toDouble()), q.currency, q.priceHint) },
                animate = point == null,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.priceFlashBackground(flash, 8.dp),
            )
            if (showLive && stamp != null) {
                Spacer(Modifier.width(10.dp))
                LiveIndicator(stamp)
            }
        }
        val arrow = if (delta == null) null else stringResource(if (delta >= 0.0) R.string.trend_up else R.string.trend_down)
        FlowRow {
            val change = if (delta == null || arrow == null) Fmt.UNAVAILABLE else {
                val amount = Fmt.signedPrice(delta, q.currency, Fmt.priceDecimals(q.price, q.priceHint))
                "$arrow " + Fmt.amountAndPercent(amount, pct)
            }
            // Reset rolling digits when the displayed period changes so the new
            // caption never appears beside the previous period's amount or percent.
            key(flashKey, suffix) {
                AnimatedNumber(
                    change,
                    style = MaterialTheme.typography.bodyLarge,
                    color = color,
                    fontWeight = FontWeight.Medium,
                    animate = point == null,
                    maxLines = 2,
                )
                Text("  $suffix", style = MaterialTheme.typography.bodyLarge, color = secondary)
            }
        }
        // The latest extended quote belongs to the stock, independent of the selected range.
        if (point == null) {
            d.ext?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = secondary, modifier = Modifier.padding(top = 2.dp)) }
        }
        if (d.dataStatus == DataStatus.STALE) {
            Text(stringResource(R.string.quote_stale), style = MaterialTheme.typography.labelSmall, color = secondary)
        }
        d.status?.let { StatusChip(it, d.statusPhase) }
        if (d.holidayHint) {
            Text(
                stringResource(R.string.holiday_calendar_missing),
                style = MaterialTheme.typography.labelSmall,
                color = secondary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        // The quote's own timestamp, so a delayed price is never mistaken for a live one. While
        // scrubbing, the move line already names the selected point's time.
        if (!showLive && stamp != null && point == null) {
            Text(
                stringResource(
                    R.string.detail_data_time,
                    DateUtils.formatDateTime(
                        context,
                        stamp,
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME,
                    ),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = secondary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** A small pulsing green dot with the last-trade time, shown while the market is open on Live refresh. */
@Composable
private fun LiveIndicator(stamp: Long) {
    val context = LocalContext.current
    val dot = LocalPalette.current.up
    val reducedMotion = rememberReducedMotion()
    val pulse = if (reducedMotion) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "liveDot")
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "liveDotPulse",
        )
    }
    // Resolve the hour cycle and locale at call time so the 12/24-hour setting and locale changes show.
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val hour24 = DateFormat.is24HourFormat(context)
    val time = remember(stamp, locale, hour24) {
        val pattern = if (hour24) "HH:mm:ss" else "h:mm:ss a"
        Instant.ofEpochMilli(stamp).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern(pattern, locale))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(7.dp)
                // The pulse is read in the layer lambda, so the animation never recomposes this row.
                .graphicsLayer { alpha = pulse?.value ?: 1f }
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.detail_live, time),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatusChip(text: String, phase: MarketPhase?) {
    val dot = marketDotColor(phase)
    Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.padding(top = 10.dp)) {
        Row(Modifier.height(26.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private data class DetailPlot(
    val range: ChartRange,
    val chart: ChartLoad.Ready,
    val comparison: List<CompareLine>,
)

@Composable
private fun ChartSection(
    d: DetailUi,
    chart: ChartLoad,
    range: ChartRange,
    refreshing: Boolean,
    settings: ChartSettings,
    style: ChartStyle,
    onStyle: (ChartStyle) -> Unit,
    onSettings: (ChartSettings) -> Unit,
    compare: List<CompareLine>,
    onScrub: (PricePoint?) -> Unit,
    onCompare: () -> Unit,
    onClearCompare: () -> Unit,
    onFullscreen: () -> Unit,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    val q = d.quote
    val text3 = LocalPalette.current.text3
    val alerts = remember(d.alerts) { d.alerts.map { it.alert } }
    // The controls take a row of their own, so the plot is a little taller than it used to be.
    // Only explicit changes to the indicator settings can resize the chart.
    val panelCount = listOf(style.rsi, style.macd).count { it }
    val opacity = animateFloatAsState(
        if (refreshing) 0.62f else 1f,
        Motion.tween(Motion.Short, reduced = rememberReducedMotion()), label = "chartLoading",
    )
    Box(Modifier.fillMaxWidth().padding(top = 2.dp).height(262.dp + 72.dp * panelCount), contentAlignment = Alignment.Center) {
        when (chart) {
            is ChartLoad.Ready -> StockChart(
                series = chart.series,
                symbol = d.symbol,
                quote = q,
                range = range,
                settings = settings,
                onSettings = onSettings,
                compare = compare,
                onScrub = onScrub,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value },
                onCompare = onCompare,
                onClearCompare = onClearCompare,
                onFullscreen = onFullscreen,
                style = style,
                onStyle = onStyle,
                alerts = alerts,
            )
            ChartLoad.Loading -> SkeletonBlock(Modifier.fillMaxSize().padding(12.dp), RoundedCornerShape(16.dp))
            ChartLoad.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.chart_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
            ChartLoad.Empty -> Text(stringResource(R.string.chart_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
    val series = (chart as? ChartLoad.Ready)?.series
    val labels = if (series != null && series.points.size >= 2) {
        val points = series.points
        // A one-day chart spans its whole session, extended hours included only when it draws them.
        // The inline chart ends its window on the last bar, so the labels follow the same window.
        val window = remember(series, range, q?.regular, q?.pre, q?.post, settings.extended) {
            if (range == ChartRange.D1) {
                val bars = series.chartBars().let { if (settings.extended) it else ChartMath.regularOnly(it) }
                ChartMath.dayWindow(bars, q?.regular, q?.pre, q?.post, endAtLastBar = true)
            } else {
                null
            }
        }
        val times = if (window != null) listOf(window.start, (window.start + window.end) / 2, window.end)
        else listOf(points.first().time, points[points.size / 2].time, points.last().time)
        times.map { pointLabel(context, it, range, axis = true) }
    } else emptyList()
    // Reserve one line even on the first load, on error and with fewer than two points.
    val labelStyle = MaterialTheme.typography.labelSmall
    val lineHeight = with(LocalDensity.current) { labelStyle.lineHeight.toDp() }
    StateCrossfade(labels, Modifier.fillMaxWidth().padding(horizontal = ScreenGutter, vertical = 4.dp).height(lineHeight)) { ticks ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ticks.forEach { label ->
                Text(label, style = labelStyle, color = text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun RangePicker(selected: ChartRange, onPick: (ChartRange) -> Unit) {
    val base = MaterialTheme.typography.labelMedium
    // Reserve room for the widest labels at large system font scales too.
    val style = with(LocalDensity.current) {
        base.copy(
            fontSize = if (base.fontSize.toDp() > 17.dp) 17.dp.toSp() else base.fontSize,
            lineHeight = if (base.lineHeight.toDp() > 26.dp) 26.dp.toSp() else base.lineHeight,
        )
    }
    val reduced = rememberReducedMotion()
    val haptics = rememberAppHaptics()
    val indicator = MaterialTheme.colorScheme.primaryContainer
    // Each chip reports its place in the row; the pill behind them springs between the places.
    val places = remember { mutableStateMapOf<ChartRange, Pair<Float, Float>>() }
    val target = places[selected]
    val x by animateFloatAsState(target?.first ?: 0f, Motion.gentle(reduced), label = "rangeX")
    val w by animateFloatAsState(target?.second ?: 0f, Motion.gentle(reduced), label = "rangeW")
    Row(
        Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = ScreenGutter, vertical = 6.dp).selectableGroup()
            .drawBehind {
                if (target != null && w > 0f) {
                    drawRoundRect(indicator, Offset(x, 0f), Size(w, size.height), CornerRadius(size.height / 2f))
                }
            },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ChartRange.entries.forEach { r ->
            val on = r == selected
            Box(
                Modifier.weight(if (r.label.length > 2) 1.4f else 1f).height(36.dp).clip(RoundedCornerShape(18.dp))
                    .onGloballyPositioned { places[r] = it.positionInParent().x to it.size.width.toFloat() }
                    .selectable(selected = on, onClick = { if (!on) haptics.tick(); onPick(r) }, role = Role.Tab),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    r.label,
                    style = style,
                    softWrap = false,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PositionCard(
    d: DetailUi,
    onEdit: () -> Unit,
    onAddTransaction: () -> Unit,
    onHistory: () -> Unit,
    yieldOnCost: String? = null,
) {
    val p = d.position
    SectionCard {
        CardTitle(stringResource(R.string.your_position)) {
            if (p != null) TextButton(onClick = onEdit) { Text(stringResource(R.string.edit)) }
        }
        d.positionWarning?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (p == null) {
            Text(
                stringResource(R.string.position_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
            )
            FilledTonalButton(onClick = onEdit) {
                AppIcon(R.drawable.ic_add, null, Modifier.size(18.dp), tint = LocalContentColor.current)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_position))
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onAddTransaction) { Text(stringResource(R.string.add_transaction)) }
                TextButton(onClick = onHistory) { Text(stringResource(R.string.transaction_history)) }
            }
        } else {
            Row(Modifier.padding(top = 4.dp)) {
                LabeledValue(stringResource(R.string.holding), p.holding, Modifier.weight(1f))
                LabeledValue(stringResource(R.string.avg_cost), p.avgCost, Modifier.weight(1f))
            }
            Row(Modifier.padding(top = 12.dp)) {
                LabeledValue(stringResource(R.string.market_value), p.value, Modifier.weight(1f))
                LabeledValue(stringResource(R.string.today), p.day, Modifier.weight(1f), valueColor = trendColor(p.dayUp))
            }
            LabeledValue(stringResource(R.string.total_return), p.total, Modifier.padding(top = 12.dp), valueColor = trendColor(p.totalUp))
            if (yieldOnCost != null) {
                LabeledValue(stringResource(R.string.yield_on_cost), yieldOnCost, Modifier.padding(top = 12.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onAddTransaction) { Text(stringResource(R.string.add_transaction)) }
                TextButton(onClick = onHistory) { Text(stringResource(R.string.transaction_history)) }
            }
        }
    }
}

/** Price alerts with their re-arm state, plus the background-refresh note. */
@Composable
private fun AlertsCard(
    d: DetailUi,
    alertsOn: Boolean,
    onAdd: () -> Unit,
    onEdit: (PriceAlert) -> Unit,
    onToggle: (Long, Boolean) -> Unit,
    onDelete: (AlertUi) -> Unit,
    onHistory: () -> Unit,
    onRefresh: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val current = d.quote?.takeIf { it.hasPrice }?.price
    SectionCard(Modifier.appearOnce(3)) {
        CardTitle(stringResource(R.string.price_alerts)) {
            TextButton(onClick = { haptics.tap(); onHistory() }) { Text(stringResource(R.string.alert_history)) }
            if (d.quote != null && d.alerts.isNotEmpty()) {
                TextButton(onClick = { haptics.tap(); onAdd() }) {
                    AppIcon(R.drawable.ic_add, null, Modifier.size(18.dp), tint = LocalContentColor.current)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add))
                }
            }
        }
        if (!alertsOn) {
            Text(stringResource(R.string.alerts_off_hint), style = MaterialTheme.typography.bodySmall,
                color = neutral, modifier = Modifier.padding(bottom = 4.dp))
        }
        if (d.alerts.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(R.drawable.ic_bell, null, Modifier.size(24.dp))
                Text(stringResource(R.string.alerts_empty, d.display), style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center)
                val canCreate = d.quote != null
                Text(
                    if (canCreate) stringResource(R.string.price_alerts_hint)
                    else stringResource(R.string.alert_now_unavailable, d.display),
                    style = MaterialTheme.typography.bodySmall, color = neutral, textAlign = TextAlign.Center,
                )
                TextButton(onClick = {
                    haptics.tap()
                    if (canCreate) onAdd() else onRefresh()
                }) {
                    Text(stringResource(if (canCreate) R.string.create_alert else R.string.refresh))
                }
            }
        }
        for (a in d.alerts) key(a.id) {
            val source = remember { MutableInteractionSource() }
            RowDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).pressScale(source)
                    .clickable(source, LocalIndication.current, enabled = d.quote != null) {
                        haptics.tap()
                        onEdit(a.alert)
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                    Text(a.title, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                    Text(a.subtitle, style = MaterialTheme.typography.labelSmall, color = neutral)
                    // Only fixed price crossings store a quote-unit target in value.
                    val target = a.alert.value
                    if ((a.alert.kind == AlertKind.ABOVE || a.alert.kind == AlertKind.BELOW) &&
                        current != null && !a.waiting && target.isFinite() && target > 0.0
                    ) {
                        val reached = if (a.alert.kind == AlertKind.ABOVE) current >= target else current <= target
                        if (reached) {
                            Text(stringResource(R.string.alert_target_reached), style = MaterialTheme.typography.labelSmall,
                                color = neutral)
                        } else {
                            StockAlertDistance(current, target)
                        }
                    }
                }
                IconButton(onClick = { haptics.tap(); onDelete(a) }) {
                    AppIcon(R.drawable.ic_trash, stringResource(R.string.chart_alert_delete_action, a.title),
                        Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                }
                Switch(
                    checked = a.enabled,
                    onCheckedChange = { haptics.toggle(it); onToggle(a.id, it) },
                    modifier = Modifier.semantics { contentDescription = a.title },
                )
            }
        }
        if (d.alerts.isNotEmpty()) {
            Text(stringResource(R.string.alert_background_note), style = MaterialTheme.typography.labelSmall,
                color = neutral, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun StockAlertDistance(current: Double, target: Double) {
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val away = kotlin.math.abs(target - current) / current * 100.0
    if (!away.isFinite()) return
    val proximity = animateFloatAsState(
        (minOf(current, target) / maxOf(current, target)).toFloat(),
        Motion.gentle(rememberReducedMotion()), label = "stockAlertProximity",
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.weight(1f).height(4.dp).clip(CircleShape)) {
            drawRect(neutral.copy(alpha = 0.18f))
            drawRect(neutral, size = Size(size.width * proximity.value.coerceIn(0f, 1f), size.height))
        }
        Text(
            stringResource(R.string.portfolio_alert_distance, Fmt.percent(away, signed = false)),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = neutral,
        )
    }
}

@Composable
private fun NotesCard(note: String, onSave: (String) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable(note) { mutableStateOf(note) }
    SectionCard(animateSize = true) {
        CardTitle(stringResource(R.string.notes)) {
            TextButton(onClick = {
                if (editing) onSave(text)
                editing = !editing
            }) {
                Text(stringResource(if (editing) R.string.done else if (note.isBlank()) R.string.add else R.string.edit))
            }
        }
        if (editing) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.note_hint)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp),
            )
        } else {
            Text(
                note.ifBlank { stringResource(R.string.note_hint) },
                style = MaterialTheme.typography.bodyLarge,
                color = if (note.isBlank()) LocalPalette.current.text3 else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun NewsSection(news: NewsLoad, onRetry: () -> Unit) {
    val context = LocalContext.current
    NewsSectionContent(news, onOpen = { openLink(context, it) }, onRetry = onRetry)
}

private fun openLink(context: Context, link: String) {
    SafeLinks.open(context, link)
}

private fun rangeCaption(range: ChartRange): Int = when (range) {
    ChartRange.D1 -> R.string.range_today
    ChartRange.W1 -> R.string.range_week
    ChartRange.M1 -> R.string.range_month
    ChartRange.M3 -> R.string.range_3_months
    ChartRange.M6 -> R.string.range_6_months
    ChartRange.YTD -> R.string.range_ytd
    ChartRange.Y1 -> R.string.range_year
    ChartRange.Y5 -> R.string.range_5_years
    ChartRange.MAX -> R.string.range_max
}

/** The header's scrubbed point, kept only while it still names a bar in the loaded series. */
internal fun reconcileScrub(point: PricePoint?, series: RangeSeries?, adjustedPrices: Boolean): PricePoint? {
    if (point == null || series == null) return null
    val prices = series.chartPrices(adjustedPrices)
    return prices.bars.firstOrNull { it.closeTime == point.time }?.closingPoint
        ?: series.points.firstOrNull { it.time == point.time }
}

/** Time or date of a chart point, detailed for the header and short for the axis. */
private fun pointLabel(context: Context, time: Long, range: ChartRange, axis: Boolean): String {
    if (axis && (range == ChartRange.Y5 || range == ChartRange.MAX)) {
        return Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.YEAR).toString()
    }
    val flags = when (range) {
        ChartRange.D1 -> DateUtils.FORMAT_SHOW_TIME
        ChartRange.W1 -> if (axis) DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY
        else DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or DateUtils.FORMAT_SHOW_TIME
        ChartRange.M1, ChartRange.M3, ChartRange.M6, ChartRange.YTD ->
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR
        ChartRange.Y1 -> if (axis) DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_SHOW_YEAR
        else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_YEAR
        ChartRange.Y5, ChartRange.MAX -> DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_YEAR
    }
    return DateUtils.formatDateTime(context, time, flags)
}
