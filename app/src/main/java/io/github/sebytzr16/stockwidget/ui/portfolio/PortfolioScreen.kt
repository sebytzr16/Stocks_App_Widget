package io.github.sebytzr16.stockwidget.ui.portfolio

import io.github.sebytzr16.stockwidget.ui.components.ScreenGutter
import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sebytzr16.stockwidget.R
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.Fmt
import io.github.sebytzr16.stockwidget.core.PORTFOLIO_SYMBOL
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.Privacy
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.displaySymbol
import io.github.sebytzr16.stockwidget.core.ledger.HoldingInput
import io.github.sebytzr16.stockwidget.core.ledger.Transaction
import io.github.sebytzr16.stockwidget.core.ledger.TransactionSource
import io.github.sebytzr16.stockwidget.core.ledger.TransactionStatus
import io.github.sebytzr16.stockwidget.core.ledger.TransactionType
import io.github.sebytzr16.stockwidget.core.portfolio.AllocationDimension
import io.github.sebytzr16.stockwidget.core.portfolio.AllocationResult
import io.github.sebytzr16.stockwidget.core.portfolio.AllocationSlice
import io.github.sebytzr16.stockwidget.core.portfolio.HoldingAnalytics
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioAnalytics
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioAnalyticsSummary
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioComparison
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioHistory
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioPerformance
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioReturnIssue
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioReturns
import io.github.sebytzr16.stockwidget.core.portfolio.PortfolioShareCard
import io.github.sebytzr16.stockwidget.core.recurring.recurringReviews
import io.github.sebytzr16.stockwidget.ui.AppViewModel
import io.github.sebytzr16.stockwidget.ui.Routes
import io.github.sebytzr16.stockwidget.ui.components.AnimatedNumber
import io.github.sebytzr16.stockwidget.ui.components.AppAnimatedVisibility
import io.github.sebytzr16.stockwidget.ui.components.AppIcon
import io.github.sebytzr16.stockwidget.ui.components.CardTitle
import io.github.sebytzr16.stockwidget.ui.components.RowDivider
import io.github.sebytzr16.stockwidget.ui.components.SectionCard
import io.github.sebytzr16.stockwidget.ui.components.SkeletonBlock
import io.github.sebytzr16.stockwidget.ui.components.StateCrossfade
import io.github.sebytzr16.stockwidget.ui.components.appearOnce
import io.github.sebytzr16.stockwidget.ui.components.pressScale
import io.github.sebytzr16.stockwidget.ui.components.priceFlashBackground
import io.github.sebytzr16.stockwidget.ui.components.rememberAppHaptics
import io.github.sebytzr16.stockwidget.ui.components.rememberNotificationPermissionRequest
import io.github.sebytzr16.stockwidget.ui.components.rememberPriceFlash
import io.github.sebytzr16.stockwidget.ui.components.rememberReducedMotion
import io.github.sebytzr16.stockwidget.ui.components.trendColor
import io.github.sebytzr16.stockwidget.ui.detail.AlertSheet
import io.github.sebytzr16.stockwidget.ui.theme.LocalPalette
import io.github.sebytzr16.stockwidget.ui.theme.Motion
import io.github.sebytzr16.stockwidget.ui.theme.cardBorder
import io.github.sebytzr16.stockwidget.ui.theme.categories
import io.github.sebytzr16.stockwidget.ui.tools.InfoTerm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.min

private sealed interface HistoryLoad {
    data object Loading : HistoryLoad
    data object Empty : HistoryLoad
    data object Failed : HistoryLoad
    data class Ready(val history: PortfolioHistory) : HistoryLoad
}

/** What the per-holding bottom sheet shows: the action list or the edit form. */
private sealed interface HoldingSheetState {
    data class Actions(val holding: HoldingAnalytics) : HoldingSheetState
    data class Edit(val holding: HoldingAnalytics) : HoldingSheetState
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PortfolioScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onTransactions: () -> Unit = {},
    onPlans: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
    onBackup: () -> Unit = {},
) {
    val haptics = rememberAppHaptics()
    val user by vm.user.collectAsStateWithLifecycle()
    val market by vm.market.collectAsStateWithLifecycle()
    val currentLedger by vm.ledger.collectAsStateWithLifecycle()
    val inboxCount = remember(currentLedger) {
        currentLedger?.recurringReviews(promptOnly = false)?.size ?: 0
    }
    val mask = user.settings.privacyMask
    val home = user.settings.homeCurrency
    // The Live refresh only touches quotes on screen, so the portfolio tells the loop it is visible.
    DisposableEffect(vm) {
        vm.setPortfolioVisible(true)
        onDispose { vm.setPortfolioVisible(false) }
    }
    // A missing or read-only ledger must not look like an empty portfolio: Home still shows the
    // legacy holdings, so say the dashboard cannot be computed instead of printing zeroes.
    val ledgerUnavailable = currentLedger?.isReadOnly != false
    val transactions = currentLedger?.transactions.orEmpty()
    val summary = remember(transactions, market.quotes, market.fx, home, market.fundamentals) {
        PortfolioAnalytics.summary(transactions, market.quotes, market.fx, home, market.fundamentals)
    }
    var dimension by remember { mutableStateOf(AllocationDimension.ASSET) }
    val hasCountry = summary.holdings.any { it.country.isNotBlank() }
    LaunchedEffect(hasCountry) {
        // Do not keep a selection that is no longer offered; otherwise it silently
        // reappears when country data returns.
        if (!hasCountry && dimension == AllocationDimension.COUNTRY) dimension = AllocationDimension.ASSET
    }
    val activeDimension = if (!hasCountry && dimension == AllocationDimension.COUNTRY) {
        AllocationDimension.ASSET
    } else dimension
    val allocation = remember(summary.holdings, activeDimension) {
        PortfolioAnalytics.allocation(summary.holdings, activeDimension)
    }
    var range by rememberSaveable { mutableStateOf(ChartRange.M3) }
    val historyDay = java.time.LocalDate.now(java.time.ZoneOffset.UTC)
    // Reset when the chart's identifying inputs change, but keep the last Ready result during
    // live quote/FX refreshes within the same day.
    var history by remember(range, currentLedger, home, historyDay) {
        mutableStateOf<HistoryLoad>(HistoryLoad.Loading)
    }
    var historyGeneration by remember { mutableStateOf(0) }
    LaunchedEffect(range, currentLedger, home, historyDay, market.lastSuccess, market.fx, market.quotes) {
        history = try {
            vm.portfolioHistory(range)?.let { HistoryLoad.Ready(it) } ?: HistoryLoad.Empty
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            HistoryLoad.Failed
        }
        historyGeneration++
    }
    val background = MaterialTheme.colorScheme.background
    var holdingSheet by remember { mutableStateOf<HoldingSheetState?>(null) }
    var deleteTarget by remember { mutableStateOf<HoldingAnalytics?>(null) }
    var rebalanceOpen by rememberSaveable { mutableStateOf(false) }
    val readyHistory = (history as? HistoryLoad.Ready)?.history
    val benchmark = user.portfolioBenchmark
    var comparison by remember(benchmark, historyGeneration) { mutableStateOf<PortfolioComparison?>(null) }
    var comparisonFinished by remember(benchmark, historyGeneration) { mutableStateOf(false) }
    LaunchedEffect(benchmark, historyGeneration) {
        if (readyHistory == null) return@LaunchedEffect
        val points = readyHistory.points
        val daily = readyHistory.dailyPoints.ifEmpty { points }
        comparison = try {
            if (points.size < 2 || daily.size < 2) null else {
                val closes = vm.data.portfolioDailySeries(benchmark ?: "^GSPC", daily.first().date, daily.last().date)
                withContext(Dispatchers.Default) {
                    PortfolioComparison.normalize(daily, closes?.points.orEmpty(), points.map { it.date })
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        comparisonFinished = true
    }
    // A portfolio alert sheet: `adding` for a new one, `editing` for an existing alert.
    var alertAdding by remember { mutableStateOf(false) }
    var alertEditing by remember { mutableStateOf<PriceAlert?>(null) }
    val portfolioAlerts = remember(user.alerts) { user.alerts.filter { it.kind.isPortfolio } }
    // A synthetic quote carrying the current total, so the sheet can show it and validate.
    val portfolioValue = summary.marketValue?.toDouble()
    val portfolioQuote = Quote(
        symbol = PORTFOLIO_SYMBOL,
        price = portfolioValue ?: 0.0,
        currency = home,
        marketTime = System.currentTimeMillis(),
        fetchedAt = System.currentTimeMillis(),
    )
    val requestNotifications = rememberNotificationPermissionRequest { granted ->
        if (!granted) vm.message(R.string.msg_notifications_denied)
    }

    Scaffold(
        containerColor = background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.portfolio), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { haptics.tap(); onBack() }) {
                        AppIcon(R.drawable.ic_back, stringResource(R.string.portfolio_back), tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                actions = {
                    IconButton(onClick = { haptics.toggle(!mask); vm.updateSettings { it.copy(privacyMask = !it.privacyMask) } }) {
                        AppIcon(
                            if (mask) R.drawable.ic_eye_off else R.drawable.ic_eye,
                            stringResource(if (mask) R.string.privacy_show else R.string.privacy_hide),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = background, scrolledContainerColor = background),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "summary") { SummaryCard(summary, mask, ledgerUnavailable) }
            if (!ledgerUnavailable) {
                item(key = "returns") {
                    ReturnCards(history, range, { range = it }, mask)
                }
            }
            item(key = "alerts") {
                PortfolioAlertsCard(
                    alerts = portfolioAlerts,
                    current = portfolioValue.takeIf { !mask && !ledgerUnavailable && summary.complete },
                    mask = mask,
                    home = home,
                    enabled = user.settings.alertsEnabled,
                    canAdd = !ledgerUnavailable,
                    onAdd = { alertAdding = true },
                    onEdit = { alertEditing = it },
                    onToggle = { id, on -> vm.setAlertEnabled(id, on) },
                    onDelete = { vm.deleteAlert(it.id) },
                    onHistory = { onNavigate(Routes.ALERT_HISTORY) },
                )
            }
            item(key = "actions") {
                PortfolioActions(
                    inboxCount = inboxCount,
                    onTransactions = onTransactions,
                    onPlans = onPlans,
                    onNavigate = onNavigate,
                    onBackup = onBackup,
                    onShareSnapshot = rememberPortfolioShare(summary, mask) { vm.message(R.string.share_snapshot_empty) },
                )
            }
            item(key = "performance") {
                PerformanceCard(
                    load = history,
                    mask = mask,
                    home = home,
                    unavailable = ledgerUnavailable,
                    benchmark = benchmark,
                    onBenchmark = vm.data::setPortfolioBenchmark,
                    comparison = comparison,
                    comparisonFinished = comparisonFinished,
                )
            }
            item(key = "allocation") {
                AllocationCard(
                    allocation = allocation,
                    holdings = summary.holdings,
                    dimension = activeDimension,
                    hasCountry = hasCountry,
                    onDimension = { dimension = it },
                    mask = mask,
                    home = home,
                    unavailable = ledgerUnavailable,
                )
            }
            if (!ledgerUnavailable && summary.holdings.isNotEmpty()) {
                if (!mask && summary.holdings.any { it.dayChange != null }) {
                    item(key = "contributions") { HoldingContributions(summary, home) }
                }
                item(key = "rebalance") {
                    RebalanceCard(summary, user.portfolioTargets, mask, rebalanceOpen,
                        { rebalanceOpen = !rebalanceOpen }, vm.data::setPortfolioTarget)
                }
            }
            item(key = "holdings-title") {
                CardTitle(stringResource(R.string.portfolio_holdings)) {
                    Text(
                        summary.holdings.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (summary.holdings.isEmpty()) {
                item(key = "holdings-empty") {
                    Text(
                        stringResource(if (ledgerUnavailable) R.string.portfolio_ledger_unavailable else R.string.portfolio_holdings_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(summary.holdings, key = { it.symbol }) { holding ->
                    HoldingRow(
                        holding,
                        mask,
                        home,
                        modifier = Modifier.animateItem().appearOnce(),
                        onClick = { onOpen(holding.symbol) },
                        onActions = { holdingSheet = HoldingSheetState.Actions(holding) },
                    )
                }
            }
            item(key = "activity-title") { CardTitle(stringResource(R.string.portfolio_activity)) }
            val recent = transactions.sortedByDescending { it.tradeTime }.take(10)
            if (recent.isEmpty()) {
                item(key = "activity-empty") {
                    Text(
                        stringResource(if (ledgerUnavailable) R.string.portfolio_ledger_unavailable else R.string.portfolio_activity_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(recent, key = { "trade:${it.id}" }) { trade ->
                    ActivityRow(trade, mask, Modifier.animateItem().appearOnce())
                }
            }
        }
    }

    val sheet = holdingSheet
    if (sheet != null) {
        ModalBottomSheet(
            onDismissRequest = { holdingSheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LocalPalette.current.sheet,
        ) {
            when (sheet) {
                is HoldingSheetState.Actions -> HoldingActionsSheet(
                    holding = sheet.holding,
                    dripEnabled = sheet.holding.symbol in user.dripSymbols,
                    onDrip = { haptics.toggle(it); vm.setDrip(sheet.holding.symbol, it) },
                    onEdit = { holdingSheet = HoldingSheetState.Edit(sheet.holding) },
                    onDelete = {
                        deleteTarget = sheet.holding
                        holdingSheet = null
                    },
                    onTransactions = {
                        holdingSheet = null
                        onTransactions()
                    },
                )
                is HoldingSheetState.Edit -> PortfolioHoldingSheet(
                    holding = sheet.holding,
                    onSave = { input ->
                        vm.setHolding(sheet.holding.symbol, input)
                        haptics.confirm()
                        holdingSheet = null
                    },
                    onDismiss = { holdingSheet = null },
                )
            }
        }
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_position)) },
            text = { Text(stringResource(R.string.delete_position_message, displaySymbol(target.symbol))) },
            confirmButton = {
                TextButton(onClick = {
                    haptics.reject()
                    vm.setHolding(target.symbol, null)
                    deleteTarget = null
                }) { Text(stringResource(R.string.delete_position), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (alertAdding || alertEditing != null) {
        val editing = alertEditing?.let { original -> portfolioAlerts.firstOrNull { it.id == original.id } ?: original }
        AlertSheet(
            q = portfolioQuote,
            initial = editing,
            // Portfolio alerts run after each refresh; they need no chart line.
            kinds = listOf(AlertKind.PORTFOLIO_ABOVE, AlertKind.PORTFOLIO_BELOW, AlertKind.PORTFOLIO_MOVE),
            privacyMask = mask,
            onSave = {
                val creating = editing == null
                if (vm.saveAlert(it)) {
                    haptics.confirm()
                    if (creating) requestNotifications()
                    alertAdding = false
                    alertEditing = null
                } else {
                    haptics.reject()
                }
            },
            onDismiss = { alertAdding = false; alertEditing = null },
            onDelete = editing?.let { alert -> { haptics.reject(); vm.deleteAlert(alert.id); alertEditing = null } },
            onSnooze = editing?.let { alert -> { until: Long -> haptics.tick(); vm.snoozeAlert(alert.id, until) } },
        )
    }
}

/** The portfolio hub: one compact overflow menu keeps every ledger and analytics entry point. */
@Composable
private fun PortfolioActions(
    inboxCount: Int,
    onTransactions: () -> Unit,
    onPlans: () -> Unit,
    onNavigate: (String) -> Unit,
    onBackup: () -> Unit,
    onShareSnapshot: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val source = remember { MutableInteractionSource() }
    var expanded by remember { mutableStateOf(false) }
    Surface(
        border = cardBorder(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().appearOnce(3).pressScale(source),
    ) {
        // The whole row opens the menu, and the "Open" button makes that obvious.
        Row(
            Modifier.fillMaxWidth()
                .clickable(source, LocalIndication.current) { haptics.tap(); expanded = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.group_portfolio_tools),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // Purchases waiting for review stay visible without opening the menu.
                if (inboxCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.recurring_review_count, inboxCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                OutlinedButton(
                    onClick = { haptics.tap(); expanded = true },
                    modifier = Modifier.heightIn(min = 40.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(R.string.portfolio_tools_open), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    AppIcon(R.drawable.ic_arrow_down, null, Modifier.size(20.dp))
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    fun pick(action: () -> Unit) {
                        expanded = false
                        haptics.tap()
                        action()
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.transactions)) },
                        onClick = { pick(onTransactions) },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (inboxCount > 0) {
                                    stringResource(R.string.recurring_plans_count, inboxCount)
                                } else {
                                    stringResource(R.string.recurring_plans)
                                },
                            )
                        },
                        onClick = { pick(onPlans) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tools_scenario)) },
                        onClick = { pick { onNavigate(Routes.SCENARIO) } },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tools_backtest)) },
                        onClick = { pick { onNavigate(Routes.BACKTEST) } },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tools_calendar)) },
                        onClick = { pick { onNavigate(Routes.CALENDAR) } },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tools_compare)) },
                        onClick = { pick { onNavigate(Routes.COMPARE) } },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tools_diversification)) },
                        onClick = { pick { onNavigate(Routes.DIVERSIFICATION) } },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.backup_title)) },
                        onClick = { pick(onBackup) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_snapshot)) },
                        onClick = { pick(onShareSnapshot) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(summary: PortfolioAnalyticsSummary, mask: Boolean, unavailable: Boolean) {
    val valueFlash = rememberPriceFlash(
        price = if (unavailable || mask) null else summary.marketValue?.toDouble(),
        resetKey = summary.currency to mask,
    )
    val snapshot = remember(summary, mask, unavailable) {
        if (unavailable) null else PortfolioShareCard.model(summary, mask)
    }
    Column(Modifier.fillMaxWidth().appearOnce(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The hero card keeps the market value, today's move and the total return.
        SectionCard {
            if (unavailable) {
                CardTitle(stringResource(R.string.portfolio_value))
                Text(
                    stringResource(R.string.portfolio_ledger_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.portfolio_value),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AnimatedNumber(
                            Privacy.money(summary.marketValue?.toDouble(), summary.currency, enabled = mask),
                            countUp = { fraction -> Fmt.money(summary.marketValue?.toDouble()?.times(fraction.toDouble()), summary.currency) },
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.priceFlashBackground(valueFlash, 8.dp),
                        )
                    }
                    Text(summary.currency, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HeroChange(R.string.portfolio_day_change, snapshot?.dayChange, snapshot?.dayChangePercent, summary.currency, mask)
                HeroChange(R.string.total_return, snapshot?.totalReturn, snapshot?.totalReturnPercent, summary.currency, mask)
                if (!summary.complete) {
                    if (summary.missingPrices.isNotEmpty()) {
                        Text(stringResource(R.string.portfolio_partial_prices), style = MaterialTheme.typography.labelSmall, color = LocalPalette.current.text3)
                    }
                    if (summary.missingFx.isNotEmpty() || !summary.contributionsComplete) {
                        Text(stringResource(R.string.portfolio_partial_fx), style = MaterialTheme.typography.labelSmall, color = LocalPalette.current.text3)
                    }
                }
                if (summary.containsEstimates) {
                    Text(stringResource(R.string.portfolio_partial_estimates), style = MaterialTheme.typography.labelSmall, color = LocalPalette.current.text3)
                }
                if (summary.hasInconsistencies) {
                    Text(stringResource(R.string.portfolio_partial_inconsistent), style = MaterialTheme.typography.labelSmall, color = LocalPalette.current.text3)
                }
                if (!summary.dailyChangeComplete) {
                    Text(stringResource(R.string.portfolio_partial_day_change), style = MaterialTheme.typography.labelSmall, color = LocalPalette.current.text3)
                }
            }
        }
        if (!unavailable) {
            val upColor = trendColor(true)
            val downColor = trendColor(false)
            fun gainColor(value: BigDecimal?): Color? = value?.takeUnless { mask || it.signum() == 0 }
                ?.let { if (it.signum() > 0) upColor else downColor }
            val labelCost = stringResource(R.string.portfolio_invested)
            val labelNet = stringResource(R.string.portfolio_net_contributions)
            val labelRealized = stringResource(R.string.portfolio_realized)
            val labelUnrealized = stringResource(R.string.portfolio_unrealized)
            val labelDividends = stringResource(R.string.portfolio_dividends)
            val labelFees = stringResource(R.string.portfolio_fees)
            val stats = buildList {
                add(SummaryStat(labelCost, Privacy.money(summary.invested?.toDouble(), summary.currency, enabled = mask), termId = "cost_basis"))
                add(SummaryStat(labelNet, Privacy.money(summary.netContributions?.toDouble(), summary.currency, enabled = mask), termId = "net_contributions"))
                add(SummaryStat(labelRealized, Privacy.money(summary.realizedGain?.toDouble(), summary.currency, signed = true, enabled = mask), gainColor(summary.realizedGain), "realized_gain"))
                add(SummaryStat(labelUnrealized, Privacy.money(summary.unrealizedGain?.toDouble(), summary.currency, signed = true, enabled = mask), gainColor(summary.unrealizedGain), "unrealized_gain"))
                add(SummaryStat(labelDividends, Privacy.money(summary.dividends?.toDouble(), summary.currency, enabled = mask)))
                add(SummaryStat(labelFees, Privacy.money(summary.fees?.toDouble(), summary.currency, enabled = mask)))
            }
            // Each figure gets its own card, two equal columns per row with equal heights.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.chunked(2).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { stat -> SummaryStatCard(stat, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun changeColor(amount: BigDecimal?): Color =
    if (amount == null || amount.signum() == 0) MaterialTheme.colorScheme.onSurfaceVariant
    else trendColor(amount.signum() > 0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroChange(label: Int, amount: BigDecimal?, percent: BigDecimal?, currency: String, mask: Boolean) {
    val ink = changeColor(amount.takeUnless { mask })
    FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AnimatedNumber(
            Privacy.money(amount?.toDouble(), currency, signed = true, enabled = mask),
            style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = Int.MAX_VALUE,
        )
        if (!mask && percent != null) {
            AnimatedNumber(Fmt.percent(percent.toDouble()), style = MaterialTheme.typography.bodyMedium, color = ink)
        }
    }
}

private data class SummaryStat(
    val label: String,
    val value: String,
    val color: Color? = null,
    val termId: String? = null,
)

@Composable
private fun SummaryStatCard(stat: SummaryStat, modifier: Modifier = Modifier) {
    StatTile(stat.label, stat.termId, modifier) {
        AnimatedNumber(
            stat.value,
            style = MaterialTheme.typography.titleMedium,
            color = stat.color ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One compact tile: a fixed 24dp label row (label plus an optional info icon), a 2dp gap, then
 * the value. Every tile uses it, so labels and values line up across the grid.
 */
@Composable
private fun StatTile(label: String, termId: String?, modifier: Modifier = Modifier, value: @Composable ColumnScope.() -> Unit) {
    Surface(
        border = cardBorder(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(24.dp).padding(end = if (termId != null) 24.dp else 0.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(2.dp))
                value()
            }
            // Centre the target on the label, using the tile padding for the extra hit area.
            if (termId != null) InfoTerm(termId, Modifier.align(Alignment.TopEnd).size(48.dp))
        }
    }
}

/** Portfolio-wide value and daily-move alerts, each with its own switch and delete action. */
@Composable
private fun PortfolioAlertsCard(
    alerts: List<PriceAlert>,
    current: Double?,
    mask: Boolean,
    home: String,
    enabled: Boolean,
    canAdd: Boolean,
    onAdd: () -> Unit,
    onEdit: (PriceAlert) -> Unit,
    onToggle: (Long, Boolean) -> Unit,
    onDelete: (PriceAlert) -> Unit,
    onHistory: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    var deleting by remember { mutableStateOf<PriceAlert?>(null) }
    SectionCard(Modifier.appearOnce(2), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        CardTitle(stringResource(R.string.portfolio_alerts)) {
            TextButton(onClick = { haptics.tap(); onHistory() }) { Text(stringResource(R.string.alert_history)) }
            if (canAdd && alerts.isNotEmpty()) {
                TextButton(onClick = { haptics.tap(); onAdd() }) {
                    AppIcon(R.drawable.ic_add, null, Modifier.size(18.dp), tint = LocalContentColor.current)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add))
                }
            }
        }
        if (!enabled) {
            Text(
                stringResource(R.string.alerts_off_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        AppAnimatedVisibility(alerts.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(R.drawable.ic_bell, null)
                Text(stringResource(R.string.portfolio_alerts_empty), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.portfolio_alert_help), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (canAdd) TextButton(onClick = { haptics.tap(); onAdd() }) { Text(stringResource(R.string.add)) }
            }
        }
        for (a in alerts) key(a.id) {
            val source = remember { MutableInteractionSource() }
            val portfolioLabel = portfolioAlertTitle(a, home, mask)
            RowDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).pressScale(source)
                    .clickable(source, LocalIndication.current) { haptics.tap(); onEdit(a) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                    Text(portfolioLabel, style = MaterialTheme.typography.bodyMedium)
                    Text(portfolioAlertStatus(a), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (a.kind != AlertKind.PORTFOLIO_MOVE && current != null && current > 0 && a.value > 0) {
                        val reached = if (a.kind == AlertKind.PORTFOLIO_ABOVE) current >= a.value else current <= a.value
                        if (reached) {
                            Text(stringResource(R.string.alert_target_reached), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            AlertDistance(current, a.value)
                        }
                    }
                }
                IconButton(onClick = { haptics.tap(); deleting = a }) {
                    AppIcon(R.drawable.ic_trash, stringResource(R.string.chart_alert_delete_action, portfolioLabel), Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.error)
                }
                Switch(
                    checked = a.enabled,
                    onCheckedChange = { haptics.toggle(it); onToggle(a.id, it) },
                    modifier = Modifier.semantics { contentDescription = portfolioLabel },
                )
            }
        }
    }
    deleting?.let { alert ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_alert)) },
            text = { Text(stringResource(R.string.delete_alert_message, portfolioAlertTitle(alert, home, mask))) },
            confirmButton = {
                TextButton(onClick = { haptics.reject(); onDelete(alert); deleting = null }) {
                    Text(stringResource(R.string.delete_alert), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun AlertDistance(current: Double, target: Double) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val distance = kotlin.math.abs(target - current) / current
    val proximity = animateFloatAsState(
        (min(current, target) / maxOf(current, target)).toFloat(),
        Motion.gentle(rememberReducedMotion()), label = "alertProximity",
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.weight(1f).height(4.dp)) {
            drawRect(ink.copy(alpha = 0.18f))
            drawRect(ink, size = size.copy(width = size.width * proximity.value.coerceIn(0f, 1f)))
        }
        Text(stringResource(R.string.portfolio_alert_distance, Fmt.percent(distance * 100, signed = false)),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = ink)
    }
}

/** The list label for a portfolio alert, using the home currency for value thresholds. */
@Composable
private fun portfolioAlertTitle(a: PriceAlert, home: String, mask: Boolean): String = when (a.kind) {
    AlertKind.PORTFOLIO_ABOVE -> stringResource(R.string.alert_portfolio_above_label, Privacy.money(a.value, home, enabled = mask))
    AlertKind.PORTFOLIO_BELOW -> stringResource(R.string.alert_portfolio_below_label, Privacy.money(a.value, home, enabled = mask))
    else -> stringResource(R.string.alert_portfolio_move_label, Fmt.number(a.value, if (a.value % 1.0 == 0.0) 0 else 1))
}

/**
 * The live state of a portfolio alert: a fired crossing waits to re-arm, and a daily move that
 * already fired today is not "armed" again until the next session.
 */
@Composable
private fun portfolioAlertStatus(a: PriceAlert): String = when {
    !a.enabled -> stringResource(R.string.alert_off)
    a.kind == AlertKind.PORTFOLIO_MOVE ->
        if (a.lastFiredDay != null && a.lastFiredDay == java.time.LocalDate.now().toString()) {
            stringResource(R.string.portfolio_alert_fired_today)
        } else {
            stringResource(R.string.alert_armed_daily)
        }
    a.armed -> stringResource(R.string.alert_armed_crossing)
    else -> stringResource(R.string.alert_fired_rearm_short)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AllocationCard(
    holdings: List<HoldingAnalytics>,
    allocation: AllocationResult,
    dimension: AllocationDimension,
    hasCountry: Boolean,
    onDimension: (AllocationDimension) -> Unit,
    mask: Boolean,
    home: String,
    unavailable: Boolean,
) {
    val haptics = rememberAppHaptics()
    var selected by rememberSaveable(allocation.dimension) {
        mutableStateOf(allocation.slices.firstOrNull()?.key)
    }
    val active = selected?.takeIf { id -> allocation.slices.any { it.key == id } } ?: allocation.slices.firstOrNull()?.key
    fun select(id: String) {
        if (active != id) haptics.tick()
        selected = id
    }
    SectionCard(Modifier.appearOnce(5)) {
        CardTitle(stringResource(R.string.portfolio_allocation)) { InfoTerm("allocation") }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AllocationDimension.entries.filter { it != AllocationDimension.COUNTRY || hasCountry }.forEach { value ->
                FilterChip(
                    selected = value == dimension,
                    onClick = { if (dimension != value) haptics.tick(); onDimension(value) },
                    label = { Text(allocationDimensionLabel(value), style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (unavailable) {
            Text(
                stringResource(R.string.portfolio_ledger_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (allocation.total == null || allocation.slices.isEmpty()) {
            Text(
                stringResource(R.string.portfolio_allocation_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Donut(
                    allocation = allocation,
                    selected = active,
                    onSelect = ::select,
                    mask = mask,
                    home = home,
                    modifier = Modifier.size(132.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    val slice = allocation.slices.firstOrNull { it.key == active }
                    if (slice != null) {
                        StateCrossfade(sliceLabel(slice, allocation.dimension)) { label ->
                            Text(label, style = MaterialTheme.typography.titleSmall)
                        }
                        AnimatedNumber(
                            Privacy.percent(slice.percent.toDouble(), signed = false, enabled = mask),
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = Int.MAX_VALUE,
                        )
                        AnimatedNumber(
                            Privacy.money(slice.value.toDouble(), home, enabled = mask),
                            maxLines = Int.MAX_VALUE,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (slice.key == PortfolioAnalytics.OTHER_KEY && slice.symbols.isNotEmpty()) {
                            Text(
                                slice.symbols.joinToString(", ") { displaySymbol(it) },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!mask) AllocationBreakdown(holdings, dimension)
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                allocation.slices.forEach { slice ->
                    LegendRow(
                        home = home,
                        slice = slice,
                        dimension = allocation.dimension,
                        mask = mask,
                        selected = slice.key == active,
                        onClick = { select(slice.key) },
                    )
                }
            }
            if (allocation.missingSymbols.isNotEmpty()) {
                Text(
                    stringResource(R.string.portfolio_partial_prices),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPalette.current.text3,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun Donut(
    allocation: AllocationResult,
    selected: String?,
    onSelect: (String) -> Unit,
    mask: Boolean,
    home: String,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.portfolio_allocation)
    val total = allocation.total?.toDouble() ?: return
    val slices = allocation.slices
    val colors = LocalPalette.current.categories
    val reduced = rememberReducedMotion()
    val select by rememberUpdatedState(onSelect)
    val offsets = slices.map { slice ->
        key(slice.key) {
            animateFloatAsState(if (selected == slice.key) 1f else 0f, Motion.gentle(reduced), label = "sliceOffset")
        }
    }
    val sweeps = remember(slices) { slices.map { (it.percent.toDouble() * 3.6).toFloat() } }
    var revealed by rememberSaveable { mutableStateOf(false) }
    val degrees = remember { Animatable(if (revealed || reduced) 360f else 0f) }
    LaunchedEffect(revealed, reduced) {
        if (reduced) degrees.snapTo(360f)
        else if (revealed) degrees.animateTo(360f, Motion.tween(Motion.ExtraLong, Motion.EmphasizedDecelerate))
    }
    // Window bounds are clipped by the lazy viewport, including during prefetch.
    Box(
        modifier.onGloballyPositioned { coordinates ->
            if (!revealed && !coordinates.boundsInWindow().isEmpty) revealed = true
        },
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            Modifier.fillMaxSize().semantics { contentDescription = description }
                .pointerInput(allocation.dimension, slices) {
                    detectTapGestures { point ->
                        val radius = min(size.width, size.height) / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val dx = point.x - center.x
                        val dy = point.y - center.y
                        val distance = kotlin.math.sqrt(dx * dx + dy * dy)
                        if (distance < radius * 0.3f || distance > radius) return@detectTapGestures
                        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                        if (angle < 0f) angle += 360f
                        var start = 0f
                        for (i in slices.indices) {
                            val sweep = sweeps[i]
                            if (angle >= start && angle < start + sweep) {
                                select(slices[i].key)
                                return@detectTapGestures
                            }
                            start += sweep
                        }
                    }
                }
                .drawWithCache {
                    val radius = min(size.width, size.height) / 2f - 5.dp.toPx()
                    val stroke = Stroke(width = radius * 0.26f)
                    val outer = radius - stroke.width / 2
                    val diameter = androidx.compose.ui.geometry.Size(outer * 2, outer * 2)
                    val origin = Offset(size.width / 2 - outer, size.height / 2 - outer)
                    var start = -90f
                    val starts = sweeps.map { sweep -> start.also { start += sweep } }
                    val shifts = starts.mapIndexed { i, angle ->
                        if (slices.size == 1) return@mapIndexed Offset.Zero
                        val mid = Math.toRadians((angle + sweeps[i] / 2).toDouble())
                        Offset(kotlin.math.cos(mid).toFloat(), kotlin.math.sin(mid).toFloat()) * 4.dp.toPx()
                    }
                    onDrawBehind {
                        for (i in slices.indices) {
                            val pop = offsets[i].value
                            val color = colors[slices[i].colorIndex % colors.size]
                            drawArc(
                                color = color.copy(alpha = 0.45f + 0.55f * pop.coerceIn(0f, 1f)),
                                startAngle = starts[i],
                                sweepAngle = (degrees.value - (starts[i] + 90f)).coerceIn(0f, sweeps[i]),
                                useCenter = false,
                                topLeft = origin + shifts[i] * pop,
                                size = diameter,
                                style = stroke,
                            )
                        }
                    }
                },
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedNumber(
                Privacy.money(total, home, enabled = mask),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(76.dp),
            )
            Text(
                stringResource(R.string.portfolio_value),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LegendRow(
    home: String,
    slice: AllocationSlice,
    dimension: AllocationDimension,
    mask: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalPalette.current.categories
    val source = remember { MutableInteractionSource() }
    FlowRow(
        Modifier.pressScale(source)
            .selectable(selected, source, LocalIndication.current, onClick = onClick)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(colors[slice.colorIndex % colors.size]))
            Text(sliceLabel(slice, dimension), style = MaterialTheme.typography.bodySmall)
        }
        AnimatedNumber(
            Privacy.percent(slice.percent.toDouble(), signed = false, enabled = mask),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AnimatedNumber(
            Privacy.money(slice.value.toDouble(), home, enabled = mask),
            style = MaterialTheme.typography.bodySmall,
            maxLines = Int.MAX_VALUE,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReturnCards(
    load: HistoryLoad,
    range: ChartRange,
    onRange: (ChartRange) -> Unit,
    mask: Boolean,
) {
    val haptics = rememberAppHaptics()
    val performance = (load as? HistoryLoad.Ready)?.history?.performance ?: PortfolioPerformance()
    val status = when (load) {
        HistoryLoad.Loading -> R.string.portfolio_return_loading
        HistoryLoad.Failed -> R.string.portfolio_return_load_failed
        else -> null
    }
    Column(Modifier.appearOnce(1)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                ChartRange.M1 to R.string.portfolio_chip_1m,
                ChartRange.M3 to R.string.portfolio_chip_3m,
                ChartRange.YTD to R.string.portfolio_chip_ytd,
                ChartRange.Y1 to R.string.portfolio_chip_1y,
                ChartRange.MAX to R.string.portfolio_chip_all,
            ).forEach { (value, label) ->
                FilterChip(
                    selected = value == range,
                    onClick = { if (range != value) haptics.tick(); onRange(value) },
                    label = { Text(stringResource(label), style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReturnStat(
                R.string.portfolio_twr, "time_weighted_return", performance.twr?.toDouble(),
                status ?: returnIssueLabel(performance.twrIssue), mask, Modifier.weight(1f).fillMaxHeight(),
            )
            ReturnStat(
                R.string.portfolio_xirr, "money_weighted_return", performance.xirr?.takeIf(PortfolioReturns::isValidXirr),
                status ?: returnIssueLabel(performance.xirrIssue), mask, Modifier.weight(1f).fillMaxHeight(),
            )
        }
        val from = performance.from
        val to = performance.to
        if (performance.shortened && from != null && to != null && (performance.twr != null || performance.xirr?.takeIf(PortfolioReturns::isValidXirr) != null)) {
            val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            Text(
                stringResource(R.string.portfolio_return_partial_period, from.format(formatter), to.format(formatter)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun returnIssueLabel(issue: PortfolioReturnIssue?): Int = when (issue) {
    PortfolioReturnIssue.NOT_ENOUGH_HISTORY -> R.string.portfolio_return_insufficient_history
    PortfolioReturnIssue.MISSING_CASH_FLOWS -> R.string.portfolio_return_missing_flows
    PortfolioReturnIssue.OUT_OF_RANGE -> R.string.portfolio_return_out_of_range
    PortfolioReturnIssue.TOTAL_LOSS -> R.string.portfolio_return_total_loss
    PortfolioReturnIssue.NO_RETURN, null -> R.string.portfolio_return_no_solution
}

@Composable
private fun ReturnStat(label: Int, term: String, value: Double?, reason: Int, mask: Boolean, modifier: Modifier) {
    val percent = value?.times(100)?.takeIf(Double::isFinite)
    StatTile(stringResource(label), term, modifier) {
        if (percent == null && !mask) {
            Text(
                stringResource(reason),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            AnimatedNumber(
                if (mask) Privacy.MASK else Fmt.percent(percent),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun PerformanceCard(
    load: HistoryLoad,
    mask: Boolean,
    home: String,
    unavailable: Boolean,
    benchmark: String?,
    onBenchmark: (String?) -> Unit,
    comparison: PortfolioComparison?,
    comparisonFinished: Boolean,
) {
    SectionCard(Modifier.appearOnce(4)) {
        CardTitle(stringResource(R.string.portfolio_performance)) {
            if (!unavailable) BenchmarkPicker(benchmark, onBenchmark)
        }
        if (unavailable) {
            Text(
                stringResource(R.string.portfolio_ledger_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        } else when (load) {
            HistoryLoad.Loading -> SkeletonBlock(Modifier.fillMaxWidth().height(120.dp), RoundedCornerShape(16.dp))
            HistoryLoad.Empty -> Text(
                stringResource(R.string.portfolio_history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            HistoryLoad.Failed -> Text(
                stringResource(R.string.chart_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            is HistoryLoad.Ready -> {
                // Keep the existing value/contributions chart when no overlay is selected.
                // The S&P comparison uses its own percentage axis in that case.
                if (benchmark == null || comparison == null) HistoryChart(load.history, mask, home, null, null)
                if (comparison != null) {
                    val label = if (benchmark == null || benchmark == "^GSPC") {
                        stringResource(R.string.portfolio_benchmark_sp500)
                    } else benchmark
                    HistoryChart(load.history, mask, home, label, comparison, compact = benchmark == null)
                }
                if (benchmark != null && comparison == null) {
                    Text(
                        stringResource(if (comparisonFinished) R.string.portfolio_benchmark_unavailable else R.string.portfolio_benchmark_loading),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalPalette.current.text3,
                    )
                }
                if (load.history.partial) {
                    Text(
                        stringResource(R.string.portfolio_history_partial),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalPalette.current.text3,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryChart(
    history: PortfolioHistory,
    mask: Boolean,
    home: String,
    benchmark: String?,
    comparison: PortfolioComparison?,
    compact: Boolean = false,
) {
    if (history.points.isEmpty()) return
    val valueColor = LocalPalette.current.upLine
    val overlayColor = if (comparison == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.tertiary
    val values = comparison?.portfolio ?: history.points.map { it.marketValue?.toDouble()?.takeIf(Double::isFinite) }
    val overlay = comparison?.benchmark ?: aligned(history.points.map { it.contributions?.toDouble()?.takeIf(Double::isFinite) })
    val all = (values + overlay).filterNotNull()
    if (all.isEmpty()) return
    var min = all.minOrNull() ?: return
    var max = all.maxOrNull() ?: return
    if (max - min < 1e-9) {
        max += 1.0
        min -= 1.0
    }
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (comparison == null) {
            LegendDot(valueColor, stringResource(R.string.portfolio_value), mask, moneyOf(values.lastOrNull(), home))
            LegendDot(overlayColor, stringResource(R.string.portfolio_net_contributions), mask, moneyOf(overlay.lastOrNull(), home))
        } else {
            LegendDot(valueColor, stringResource(R.string.portfolio_value_change), mask, Fmt.percent(values.lastOrNull()))
            LegendDot(overlayColor, benchmark.orEmpty(), false, Fmt.percent(overlay.lastOrNull()))
        }
    }
    val chartLabel = if (comparison == null) stringResource(R.string.portfolio_value)
    else stringResource(R.string.portfolio_value_change) + " · " + benchmark.orEmpty()
    val sparse = values.count { it != null } < 5
    val gain = trendColor(true).copy(alpha = 0.15f)
    val loss = trendColor(false).copy(alpha = 0.15f)
    val reveal = rememberChartReveal()
    Spacer(
        Modifier.fillMaxWidth().height(if (compact) 84.dp else 160.dp).padding(top = 8.dp)
            .semantics { contentDescription = chartLabel }
            .drawWithCache {
                val inset = 4.dp.toPx()
                fun x(i: Int) = if (values.size == 1) size.width / 2 else
                    inset + (size.width - 2 * inset) * i / (values.size - 1)
                fun y(v: Double) = inset + (size.height - 2 * inset) * ((max - v) / (max - min)).toFloat()
                fun line(series: List<Double?>) = Path().apply {
                    series.forEachIndexed { i, v ->
                        if (v != null) {
                            if (i == 0 || series[i - 1] == null) moveTo(x(i), y(v))
                            else lineTo(x(i), y(v))
                        }
                    }
                }
                val main = line(values)
                val reference = line(overlay)
                val positive = Path()
                val negative = Path()
                // Split each crossing at the interpolated intersection so the two
                // colours meet exactly, including on a two-point chart.
                if (comparison == null) for (i in 1 until values.size) {
                    val a = values[i - 1] ?: continue
                    val b = values[i] ?: continue
                    val c = overlay[i - 1] ?: continue
                    val d = overlay[i] ?: continue
                    val left = x(i - 1)
                    val right = x(i)
                    val first = if (a >= c) positive else negative
                    first.moveTo(left, y(c))
                    first.lineTo(left, y(a))
                    if ((a >= c) != (b >= d)) {
                        val t = (a - c) / ((a - c) - (b - d))
                        val crossX = left + (right - left) * t.toFloat()
                        val crossY = y(a + (b - a) * t)
                        first.lineTo(crossX, crossY)
                        first.close()
                        val second = if (b >= d) positive else negative
                        second.moveTo(crossX, crossY)
                        second.lineTo(right, y(b))
                        second.lineTo(right, y(d))
                        second.close()
                    } else {
                        first.lineTo(right, y(b))
                        first.lineTo(right, y(d))
                        first.close()
                    }
                }
                val solid = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                val dashed = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
                val level = overlay.lastOrNull()?.takeIf { comparison == null }?.let { y(it) }
                onDrawBehind {
                    if (level != null) {
                        drawLine(overlayColor.copy(alpha = 0.25f), Offset(0f, level), Offset(size.width, level), 1.dp.toPx())
                    }
                    clipRect(right = size.width * reveal.value) {
                        drawPath(positive, gain)
                        drawPath(negative, loss)
                        drawPath(reference, overlayColor, style = dashed)
                        drawPath(main, valueColor, style = solid)
                        if (sparse) {
                            overlay.forEachIndexed { i, v ->
                                if (v != null) drawCircle(overlayColor, 3.dp.toPx(), Offset(x(i), y(v)))
                            }
                            values.forEachIndexed { i, v ->
                                if (v != null) drawCircle(valueColor, 3.dp.toPx(), Offset(x(i), y(v)))
                            }
                        }
                    }
                }
            },
    )
    if (sparse && !compact) {
        Text(stringResource(R.string.portfolio_building_history), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun rememberChartReveal(): Animatable<Float, AnimationVector1D> {
    val reduced = rememberReducedMotion()
    var played by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (played || reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        played = true
        if (reduced) progress.snapTo(1f)
        else progress.animateTo(1f, Motion.tween(Motion.Long, Motion.EmphasizedDecelerate))
    }
    return progress
}

@Composable
private fun LegendDot(color: Color, label: String, mask: Boolean, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        AnimatedNumber(Privacy.masked(mask, value), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, maxLines = Int.MAX_VALUE)
    }
}

private fun aligned(values: List<Double?>): List<Double?> {
    var last: Double? = null
    return values.map { value ->
        if (value != null) last = value
        last
    }
}

private fun moneyOf(value: Double?, home: String): String = Fmt.money(value, home)

@Composable
private fun HoldingRow(
    holding: HoldingAnalytics,
    mask: Boolean,
    home: String,
    onClick: () -> Unit,
    onActions: () -> Unit,
    modifier: Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val haptics = rememberAppHaptics()
    val valueFlash = rememberPriceFlash(
        price = if (mask) null else holding.marketValue?.toDouble(),
        resetKey = holding.symbol to mask,
    )
    Surface(
        border = cardBorder(),
        onClick = { haptics.tap(); onClick() },
        interactionSource = source,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().pressScale(source),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        displaySymbol(holding.symbol),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    AnimatedNumber(
                        Privacy.money(holding.marketValue?.toDouble(), home, enabled = mask),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        modifier = Modifier.priceFlashBackground(valueFlash, 6.dp),
                    )
                    Spacer(Modifier.width(28.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Privacy.quantity(holding.quantity.toDouble(), mask) + " · " +
                            Privacy.money(holding.averageCost?.toDouble(), holding.currency, enabled = mask),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val gain = holding.unrealized
                    val percent = returnPercent(gain, holding.costBasis)
                    val text = if (gain == null) Fmt.UNAVAILABLE else
                        Privacy.money(gain.toDouble(), home, signed = true, enabled = mask) +
                            " (" + Privacy.percent(percent?.toDouble(), enabled = mask) + ")"
                    AnimatedNumber(
                        text,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            gain == null || mask || gain.signum() == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                            gain.signum() >= 0 -> trendColor(true)
                            else -> trendColor(false)
                        },
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(28.dp))
                }
                Row(
                    Modifier.padding(top = 6.dp).heightIn(min = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val fraction = if (mask) 0f else
                        ((holding.allocationPercent?.toDouble() ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    Text(
                        Privacy.percent(holding.allocationPercent?.toDouble(), signed = false, enabled = mask),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) { InfoTerm("allocation") }
                    if (holding.containsEstimates) {
                        Text(stringResource(R.string.position_estimated), style = MaterialTheme.typography.labelSmall, color = LocalPalette.current.text3)
                        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) { InfoTerm("estimate") }
                    }
                    if (holding.hasInconsistency) {
                        Text(stringResource(R.string.position_needs_review), style = MaterialTheme.typography.labelSmall, color = LocalPalette.current.text3)
                    }
                }
            }
            IconButton(
                onClick = { haptics.tap(); onActions() },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp).size(40.dp),
            ) {
                AppIcon(R.drawable.ic_more_vert, stringResource(R.string.portfolio_position_actions), Modifier.size(24.dp))
            }
        }
    }
}

/** What can be done with one holding: edit its position, close it, or open its transactions. */
@Composable
private fun HoldingActionsSheet(
    holding: HoldingAnalytics,
    dripEnabled: Boolean,
    onDrip: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTransactions: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        Text(displaySymbol(holding.symbol), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.portfolio_position_actions),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
        )
        // Dividend reinvestment: a recorded dividend also buys the shares its cash would buy.
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.reinvest_dividends), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.reinvest_dividends_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.Switch(checked = dripEnabled, onCheckedChange = onDrip)
        }
        SheetAction(stringResource(R.string.edit_position), onClick = onEdit)
        SheetAction(stringResource(R.string.delete_position), color = MaterialTheme.colorScheme.error, onClick = onDelete)
        SheetAction(stringResource(R.string.transactions), onClick = onTransactions)
    }
}

@Composable
private fun SheetAction(label: String, color: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { haptics.tap(); onClick() },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/**
 * Shares and average cost for an existing holding, prefilled and validated like the detail
 * screen's HoldingSheet without needing a loaded quote.
 */
@Composable
private fun PortfolioHoldingSheet(
    holding: HoldingAnalytics,
    onSave: (HoldingInput) -> Unit,
    onDismiss: () -> Unit,
) {
    val localeTag = rememberSaveable(holding.symbol) { Locale.getDefault().toLanguageTag() }
    val locale = Locale.forLanguageTag(localeTag)
    val initialShares = rememberSaveable(holding.symbol) { Fmt.plainDecimal(holding.quantity, locale) }
    val initialCost = rememberSaveable(holding.symbol) {
        holding.averageCost?.let { Fmt.plainDecimal(it, locale) }.orEmpty()
    }
    var shares by rememberSaveable(holding.symbol) { mutableStateOf(initialShares) }
    var cost by rememberSaveable(holding.symbol) { mutableStateOf(initialCost) }
    val sharesValue = Fmt.parseDecimal(shares, locale)?.takeIf { it.signum() > 0 && it.toDouble().isFinite() }
    val costValue = Fmt.parseDecimal(cost, locale)?.takeIf { it.signum() >= 0 && it.toDouble().isFinite() }
    val isCrypto = holding.assetType == "CRYPTOCURRENCY"

    Column(Modifier.fillMaxWidth().imePadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        Text(stringResource(R.string.edit_position), style = MaterialTheme.typography.headlineSmall)
        Text(
            displaySymbol(holding.symbol),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 16.dp),
        )
        OutlinedTextField(
            value = shares,
            onValueChange = { shares = it },
            label = { Text(stringResource(R.string.field_shares)) },
            isError = shares.isNotBlank() && sharesValue == null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = cost,
            onValueChange = { cost = it },
            label = { Text(stringResource(if (isCrypto) R.string.field_avg_cost_coin else R.string.field_avg_cost)) },
            suffix = { Text(holding.currency) },
            isError = cost.isNotBlank() && costValue == null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            Button(
                onClick = {
                    val quantity = sharesValue
                    val averageCost = costValue
                    if (quantity != null && averageCost != null) {
                        val originalQuantity = Fmt.parseDecimal(initialShares, locale)
                        val originalCost = Fmt.parseDecimal(initialCost, locale)
                        if (originalQuantity?.compareTo(quantity) == 0 && originalCost?.compareTo(averageCost) == 0) {
                            onDismiss()
                        } else {
                            onSave(HoldingInput(quantity, averageCost, holding.currency))
                        }
                    }
                },
                enabled = sharesValue != null && costValue != null,
                modifier = Modifier.padding(start = 8.dp),
            ) { Text(stringResource(R.string.save)) }
        }
    }
}

private fun returnPercent(gain: BigDecimal?, cost: BigDecimal?): BigDecimal? {
    if (gain == null || cost == null || cost.signum() <= 0) return null
    return gain.multiply(BigDecimal.valueOf(100)).divide(cost, 4, RoundingMode.HALF_UP)
}

@Composable
private fun ActivityRow(trade: Transaction, mask: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val currency = trade.currency
    val quantity = trade.quantity?.let { Fmt.quantity(it.toDouble()) } ?: Fmt.UNAVAILABLE
    val price = trade.unitPrice?.let { Fmt.price(it.toDouble(), currency) } ?: Fmt.UNAVAILABLE
    val date = remember(trade.tradeTime) {
        DateUtils.formatDateTime(
            context, trade.tradeTime,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME,
        )
    }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                context.getString(transactionTypeLabel(trade.type)) + " · " + displaySymbol(trade.symbol),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                context.getString(
                    R.string.portfolio_tx_status,
                    context.getString(transactionStatusLabel(trade.status)),
                    context.getString(transactionSourceLabel(trade.source)),
                ) + " · " + date,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            context.getString(
                R.string.portfolio_tx_meta,
                Privacy.masked(mask, quantity),
                Privacy.masked(mask, price),
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun allocationDimensionLabel(dimension: AllocationDimension): String = stringResource(
    when (dimension) {
        AllocationDimension.ASSET -> R.string.portfolio_dimension_asset
        AllocationDimension.CURRENCY -> R.string.portfolio_dimension_currency
        AllocationDimension.ASSET_TYPE -> R.string.portfolio_dimension_type
        AllocationDimension.EXCHANGE -> R.string.portfolio_dimension_exchange
        AllocationDimension.SECTOR -> R.string.portfolio_dimension_sector
        AllocationDimension.COUNTRY -> R.string.portfolio_dimension_country
    }
)

@Composable
private fun sliceLabel(slice: AllocationSlice, dimension: AllocationDimension): String = when {
    slice.key == PortfolioAnalytics.OTHER_KEY -> stringResource(R.string.portfolio_other)
    slice.key == PortfolioAnalytics.UNKNOWN_KEY -> stringResource(R.string.portfolio_unknown)
    dimension == AllocationDimension.ASSET -> displaySymbol(slice.key)
    dimension == AllocationDimension.ASSET_TYPE -> stringResource(assetTypeLabel(slice.key))
    else -> slice.key
}

private fun assetTypeLabel(type: String): Int = when (type) {
    "EQUITY" -> R.string.type_stock
    "ETF" -> R.string.type_etf
    "INDEX" -> R.string.type_index
    "CRYPTOCURRENCY" -> R.string.type_crypto
    "CURRENCY" -> R.string.type_currency
    "FUTURE" -> R.string.type_future
    "MUTUALFUND" -> R.string.type_fund
    else -> R.string.portfolio_unknown
}

private fun transactionTypeLabel(type: TransactionType): Int = when (type) {
    TransactionType.BUY -> R.string.tx_buy
    TransactionType.SELL -> R.string.tx_sell
    TransactionType.DIVIDEND -> R.string.tx_dividend
    TransactionType.FEE -> R.string.tx_fee
    TransactionType.SPLIT -> R.string.tx_split
    TransactionType.OPENING_BALANCE -> R.string.tx_opening
    TransactionType.CORRECTION -> R.string.tx_correction
    TransactionType.POSITION_ADJUSTMENT -> R.string.tx_adjustment
}

private fun transactionStatusLabel(status: TransactionStatus): Int = when (status) {
    TransactionStatus.CONFIRMED -> R.string.tx_status_confirmed
    TransactionStatus.ESTIMATED -> R.string.tx_status_estimated
    TransactionStatus.PENDING -> R.string.tx_status_pending
    TransactionStatus.SKIPPED -> R.string.tx_status_skipped
}

private fun transactionSourceLabel(source: TransactionSource): Int = when (source) {
    TransactionSource.MANUAL -> R.string.tx_source_manual
    TransactionSource.ESTIMATED -> R.string.tx_source_estimated
    TransactionSource.IMPORTED -> R.string.tx_source_imported
    TransactionSource.MIGRATED -> R.string.tx_source_migrated
    TransactionSource.DRIP -> R.string.tx_source_drip
}

@Composable
private fun AllocationBreakdown(holdings: List<HoldingAnalytics>, selected: AllocationDimension) {
    val breakdown = remember(holdings, selected) {
        val hasSector = holdings.any { it.sector.isNotBlank() || it.sectorWeights.isNotEmpty() }
        val bySector = hasSector && selected != AllocationDimension.SECTOR
        PortfolioAnalytics.allocation(holdings, if (bySector) AllocationDimension.SECTOR else AllocationDimension.ASSET_TYPE)
    }
    val slices = breakdown.slices.filter { it.percent.toFloat() > 0f }
    if (slices.isEmpty()) return
    val colors = LocalPalette.current.categories
    val label = allocationDimensionLabel(breakdown.dimension)
    val detail = slices.map { sliceLabel(it, breakdown.dimension) + " " + Fmt.percent(it.percent.toDouble(), signed = false) }
    Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
    Row(
        Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)
            .semantics { contentDescription = detail.joinToString() },
    ) {
        slices.forEach { slice ->
            Box(Modifier.weight(slice.percent.toFloat()).fillMaxHeight().background(colors[slice.colorIndex % colors.size]))
        }
    }
    Text(detail.first(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun HoldingContributions(summary: PortfolioAnalyticsSummary, home: String) {
    val ranked = remember(summary.holdings) {
        summary.holdings.filter { it.dayChange != null }.sortedByDescending { it.dayChange }
    }
    val peak = remember(ranked) { ranked.maxOfOrNull { it.dayChange?.abs() ?: BigDecimal.ZERO } } ?: return
    val haptics = rememberAppHaptics()
    val reveal = rememberChartReveal()
    val reduced = rememberReducedMotion()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val baseline = MaterialTheme.colorScheme.onSurfaceVariant
    SectionCard(Modifier.appearOnce(6), animateSize = true) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.portfolio_day_change), style = MaterialTheme.typography.titleMedium)
            AnimatedNumber(
                Fmt.money(summary.dailyChange?.toDouble(), home, signed = true),
                style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.End),
                color = changeColor(summary.dailyChange), modifier = Modifier.weight(1f), maxLines = Int.MAX_VALUE,
            )
        }
        for ((index, holding) in ranked.withIndex()) {
            if (!expanded && index >= 6) break
            val amount = holding.dayChange ?: continue
            key(holding.symbol) {
                val symbol = displaySymbol(holding.symbol)
                val value = Fmt.money(amount.toDouble(), home, signed = true)
                val percent = Fmt.percent(returnPercent(amount, holding.marketValue?.subtract(amount))?.toDouble())
                val ink = changeColor(amount)
                val extent = animateFloatAsState(
                    if (peak.signum() == 0) 0f else amount.divide(peak, 6, RoundingMode.HALF_UP).toFloat(),
                    Motion.gentle(reduced), label = "dailyContribution",
                )
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                        .clearAndSetSemantics { contentDescription = "$symbol $value $percent" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(symbol, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(0.26f))
                    Canvas(Modifier.weight(0.36f).fillMaxHeight()) {
                        val end = center.x * (1f + extent.value.coerceIn(-1f, 1f) * reveal.value)
                        drawLine(ink, center, Offset(end, center.y), 8.dp.toPx())
                        drawLine(baseline, Offset(center.x, 0f), Offset(center.x, size.height), 1.dp.toPx())
                    }
                    Column(Modifier.weight(0.38f).padding(vertical = 4.dp), horizontalAlignment = Alignment.End) {
                        AnimatedNumber(value, style = MaterialTheme.typography.labelMedium.copy(textAlign = TextAlign.End),
                            color = ink, maxLines = Int.MAX_VALUE)
                        AnimatedNumber(percent, style = MaterialTheme.typography.labelSmall.copy(textAlign = TextAlign.End),
                            color = ink, maxLines = Int.MAX_VALUE)
                    }
                }
            }
        }
        if (ranked.size > 6) {
            TextButton(onClick = { haptics.toggle(!expanded); expanded = !expanded }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(if (expanded) R.string.portfolio_show_less else R.string.portfolio_show_all))
            }
        }
    }
}
