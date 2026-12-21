package io.github.sebytzr16.stockwidget.ui.detail

import io.github.sebytzr16.stockwidget.ui.components.ScreenGutter
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sebytzr16.stockwidget.R
import io.github.sebytzr16.stockwidget.core.AlertHistoryEntry
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.Fmt
import io.github.sebytzr16.stockwidget.core.PORTFOLIO_SYMBOL
import io.github.sebytzr16.stockwidget.core.Privacy
import io.github.sebytzr16.stockwidget.core.displaySymbol
import io.github.sebytzr16.stockwidget.ui.AppViewModel
import io.github.sebytzr16.stockwidget.ui.components.AppIcon
import io.github.sebytzr16.stockwidget.ui.components.appearOnce
import io.github.sebytzr16.stockwidget.ui.components.rememberAppHaptics
import io.github.sebytzr16.stockwidget.ui.components.RowDivider
import io.github.sebytzr16.stockwidget.ui.components.SectionCard

/** Fired alerts, newest first, capped at [io.github.sebytzr16.stockwidget.core.MAX_ALERT_HISTORY]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertHistoryScreen(vm: AppViewModel, onBack: () -> Unit) {
    val haptics = rememberAppHaptics()
    val user by vm.user.collectAsStateWithLifecycle()
    val history = user.alertHistory
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val background = MaterialTheme.colorScheme.background

    Scaffold(
        containerColor = background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.alert_history_title),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { haptics.tap(); onBack() }) {
                        AppIcon(R.drawable.ic_back, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                actions = {
                    if (history.isNotEmpty()) {
                        TextButton(onClick = { haptics.tap(); confirmClear = true }) { Text(stringResource(R.string.alert_history_clear)) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = background, scrolledContainerColor = background),
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenGutter).padding(bottom = 32.dp),
        ) {
            if (history.isEmpty()) {
                SectionCard(Modifier.appearOnce()) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(R.drawable.ic_bell, null, Modifier.size(24.dp))
                        Text(stringResource(R.string.alert_history_empty), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.alert_history_help), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { haptics.tap(); onBack() }) { Text(stringResource(R.string.back)) }
                    }
                }
            } else {
                SectionCard(Modifier.appearOnce()) {
                    history.forEachIndexed { index, entry ->
                        if (index > 0) RowDivider()
                        AlertHistoryRow(entry, user.settings.privacyMask, user.settings.homeCurrency)
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.alert_history_clear_title)) },
            text = { Text(stringResource(R.string.alert_history_clear_message, history.size)) },
            confirmButton = {
                TextButton(onClick = {
                    haptics.reject()
                    vm.clearAlertHistory()
                    confirmClear = false
                }) { Text(stringResource(R.string.alert_history_clear), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun AlertHistoryRow(entry: AlertHistoryEntry, mask: Boolean, homeCurrency: String) {
    val context = LocalContext.current
    val symbol = if (entry.symbol == PORTFOLIO_SYMBOL) stringResource(R.string.portfolio) else displaySymbol(entry.symbol)
    val firedAt = if (entry.at > 0L) {
        DateUtils.formatDateTime(
            context, entry.at,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME,
        )
    } else Fmt.UNAVAILABLE
    val price = entry.price
    val currency = alertHistoryCurrency(entry, homeCurrency)
    val priceText = when {
        entry.kind.isPortfolio && mask -> Privacy.MASK
        price == null -> Fmt.UNAVAILABLE
        entry.kind.isPortfolio -> Fmt.money(price, currency)
        else -> Fmt.number(price, Fmt.priceDecimals(price))
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.alert_history_entry, symbol, alertKindLabel(entry.kind)),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(R.string.alert_history_detail, historyThreshold(entry, mask, homeCurrency), priceText, firedAt),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The stored trigger value with its unit: prices as numbers, percentages with %, volume as ×. */
@Composable
private fun historyThreshold(entry: AlertHistoryEntry, mask: Boolean, homeCurrency: String): String {
    val value = entry.threshold
    if (!value.isFinite() || value <= 0.0) return Fmt.UNAVAILABLE
    val decimals = if (value % 1.0 == 0.0) 0 else 1
    val percent = stringResource(R.string.alert_unit_percent)
    val multiple = stringResource(R.string.alert_unit_multiple)
    return when (entry.kind) {
        AlertKind.MOVE, AlertKind.PCT_PERIOD, AlertKind.TRAILING_STOP, AlertKind.TRAILING_RISE,
        AlertKind.COST_GAIN, AlertKind.COST_LOSS, AlertKind.PORTFOLIO_MOVE -> Fmt.number(value, decimals) + percent
        AlertKind.VOLUME_SPIKE -> Fmt.number(value, 1) + multiple
        AlertKind.PORTFOLIO_ABOVE, AlertKind.PORTFOLIO_BELOW ->
            if (mask) Privacy.MASK else Fmt.money(value, alertHistoryCurrency(entry, homeCurrency))
        AlertKind.ABOVE, AlertKind.BELOW, AlertKind.HIGH_52W, AlertKind.LOW_52W, AlertKind.LADDER ->
            Fmt.number(value, Fmt.priceDecimals(value))
        AlertKind.MACD_BULLISH, AlertKind.MACD_BEARISH -> Fmt.UNAVAILABLE
        AlertKind.RSI_ABOVE, AlertKind.RSI_BELOW, AlertKind.SMA_ABOVE, AlertKind.SMA_BELOW,
        AlertKind.EARNINGS, AlertKind.DIVIDEND -> Fmt.number(value, 0)
    }
}

/** Portfolio history uses the currency recorded at firing time; legacy rows fall back to home. */
internal fun alertHistoryCurrency(entry: AlertHistoryEntry, homeCurrency: String): String =
    entry.currency.takeIf { it.isNotBlank() } ?: homeCurrency
