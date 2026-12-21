package io.github.sebytzr16.stockwidget.ui.home

import io.github.sebytzr16.stockwidget.ui.components.ScreenGutter
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.lazy.itemsIndexed
import io.github.sebytzr16.stockwidget.ui.components.appearOnce
import io.github.sebytzr16.stockwidget.ui.components.pressScale
import io.github.sebytzr16.stockwidget.ui.components.rememberAppHaptics
import io.github.sebytzr16.stockwidget.ui.components.rememberReducedMotion
import io.github.sebytzr16.stockwidget.ui.theme.Motion
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sebytzr16.stockwidget.R
import io.github.sebytzr16.stockwidget.core.ChangeDisplay
import io.github.sebytzr16.stockwidget.core.Fmt
import io.github.sebytzr16.stockwidget.core.IndexTickerSpeed
import io.github.sebytzr16.stockwidget.core.Indices
import io.github.sebytzr16.stockwidget.core.Privacy
import io.github.sebytzr16.stockwidget.core.SearchResult
import io.github.sebytzr16.stockwidget.core.SortMode
import io.github.sebytzr16.stockwidget.ui.AppViewModel
import io.github.sebytzr16.stockwidget.ui.EditItem
import io.github.sebytzr16.stockwidget.ui.HomeUi
import io.github.sebytzr16.stockwidget.ui.IndexChip
import io.github.sebytzr16.stockwidget.ui.PortfolioUi
import io.github.sebytzr16.stockwidget.ui.StockRow
import io.github.sebytzr16.stockwidget.ui.components.AnimatedNumber
import io.github.sebytzr16.stockwidget.ui.components.AppIcon
import io.github.sebytzr16.stockwidget.ui.components.AutoTicker
import io.github.sebytzr16.stockwidget.ui.components.Sparkline
import io.github.sebytzr16.stockwidget.ui.components.TickerHeight
import io.github.sebytzr16.stockwidget.ui.components.TrendPercentPill
import io.github.sebytzr16.stockwidget.ui.HomeMarket
import kotlinx.coroutines.delay
import io.github.sebytzr16.stockwidget.ui.components.priceFlashBackground
import io.github.sebytzr16.stockwidget.ui.components.rememberPriceFlash
import io.github.sebytzr16.stockwidget.ui.components.trendColor
import io.github.sebytzr16.stockwidget.ui.settings.MoversCategoriesDialog
import io.github.sebytzr16.stockwidget.ui.theme.LocalPalette
import io.github.sebytzr16.stockwidget.ui.theme.blackCardBorder

/** One-tap picks for an empty list and an empty search. */
val SUGGESTIONS = listOf(
    SearchResult("^GSPC", "S&P 500", "Index", "INDEX"),
    SearchResult("AAPL", "Apple Inc.", "NASDAQ", "EQUITY"),
    SearchResult("MSFT", "Microsoft Corporation", "NASDAQ", "EQUITY"),
    SearchResult("NVDA", "NVIDIA Corporation", "NASDAQ", "EQUITY"),
    SearchResult("BTC-USD", "Bitcoin", "Crypto", "CRYPTOCURRENCY"),
)

internal val HomeGutter = ScreenGutter

@StringRes
fun sortLabel(mode: SortMode): Int = when (mode) {
    SortMode.CUSTOM -> R.string.sort_custom
    SortMode.NAME -> R.string.sort_name
    SortMode.CHANGE -> R.string.sort_change
    SortMode.PRICE -> R.string.sort_price
    SortMode.VALUE -> R.string.sort_value
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: AppViewModel,
    selected: String?,
    onOpen: (String) -> Unit,
    onSearch: () -> Unit,
    onFeed: () -> Unit,
    onSettings: () -> Unit,
    onPortfolio: () -> Unit,
    onHeatmap: () -> Unit,
    onConverter: () -> Unit,
    onScreen: () -> Unit = {},
) {
    val ui by vm.home.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    var choosingMovers by rememberSaveable { mutableStateOf(false) }
    if (choosingMovers) {
        val user by vm.user.collectAsStateWithLifecycle()
        MoversCategoriesDialog(
            current = user.settings.moversCategories,
            onSave = { categories ->
                vm.updateSettings { it.copy(moversCategories = categories) }
                choosingMovers = false
            },
            onDismiss = { choosingMovers = false },
        )
    }
    BackHandler(enabled = editing) { editing = false }
    // The Live refresh only touches quotes on screen, so the list tells the loop it is visible.
    DisposableEffect(vm) {
        vm.setHomeVisible(true)
        onDispose { vm.setHomeVisible(false) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (editing) EditHeader(onDone = { editing = false })
            else HomeHeader(
                ui,
                onFeed = onFeed,
                onSettings = onSettings,
                onPortfolio = onPortfolio,
                onHeatmap = onHeatmap,
            )
        },
        bottomBar = {
            if (!editing) {
                MoversStrip(
                    ui.movers, ui.moversEnabled, ui.indexTickerSpeed, onOpen,
                    modifier = Modifier.navigationBarsPadding(),
                    onChoose = { choosingMovers = true },
                )
            }
        },
    ) { padding ->
        if (editing) {
            EditList(ui.editRows, vm, Modifier.padding(padding))
        } else {
            PullToRefreshBox(
                isRefreshing = ui.refreshing,
                onRefresh = vm::refresh,
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 0.dp)) {
                    item(key = "search") { SearchButton(onSearch) }
                    if (ui.indices.isNotEmpty()) item(key = "indices") {
                        IndicesStrip(ui.indices, ui.indexTickerEnabled, ui.indexTickerSpeed, onOpen)
                    }
                    ui.portfolio?.let { p ->
                        item(key = "portfolio") {
                            PortfolioCard(
                                p = p,
                                privacyMask = ui.privacyMask,
                                onTogglePrivacy = { vm.updateSettings { s -> s.copy(privacyMask = !s.privacyMask) } },
                                onClick = onPortfolio,
                            )
                        }
                    } ?: ui.portfolioWarning?.let { warning ->
                            item(key = "portfolio-warning") {
                                Text(warning, Modifier.padding(horizontal = HomeGutter), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    item(key = "header") {
                        if (vm.user.collectAsStateWithLifecycle().value.watchlists.isEmpty()) {
                            ListHeader(ui.rows.size, ui.sort, canEdit = ui.rows.isNotEmpty(), onSort = { sorting = true }, onEdit = { editing = true }, onScreen = onScreen)
                        } else {
                            WatchlistSelector(vm, ui.rows.size, onConverter = onConverter) {
                                ListActions(ui.sort, canEdit = ui.rows.isNotEmpty(), onSort = { sorting = true }, onEdit = { editing = true }, onScreen = onScreen)
                            }
                        }
                    }
                    if (ui.rows.isEmpty()) item(key = "empty") { EmptyList(onAdd = vm::add) }
                    itemsIndexed(ui.rows, key = { _, row -> row.symbol }) { _, row ->
                        StockCard(
                            row = row,
                            selected = row.symbol == selected,
                            onClick = { onOpen(row.symbol) },
                            modifier = Modifier.animateItem(fadeInSpec = null).padding(horizontal = HomeGutter, vertical = 4.dp),
                        )
                    }
                    item(key = "footer") { Footer(ui) }
                }
            }
        }
    }
    if (sorting) {
        SortSheet(current = ui.sort, onPick = { vm.setSort(it); sorting = false }, onDismiss = { sorting = false })
    }
}

@Composable
private fun HomeHeader(
    ui: HomeUi,
    onFeed: () -> Unit,
    onSettings: () -> Unit,
    onPortfolio: () -> Unit,
    onHeatmap: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 8.dp, bottom = 4.dp)) {
        Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            // Reserve the four action targets for the title only. The countdown can use the full width.
            Text(
                stringResource(R.string.title_stocks), modifier = Modifier.padding(end = 48.dp * 4),
                style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (ui.markets.isNotEmpty()) MarketRotation(ui.markets)
        }
        Row(Modifier.align(Alignment.TopEnd).padding(top = 4.dp)) {
            IconButton(onClick = onPortfolio) {
                AppIcon(R.drawable.ic_wallet, stringResource(R.string.portfolio))
            }
            IconButton(onClick = onFeed) {
                AppIcon(R.drawable.ic_news, stringResource(R.string.news_feed))
            }
            IconButton(onClick = onHeatmap) {
                AppIcon(R.drawable.ic_heatmap, stringResource(R.string.heatmap_title))
            }
            IconButton(onClick = onSettings) { AppIcon(R.drawable.ic_settings, stringResource(R.string.settings)) }
        }
    }
}

@Composable
private fun MarketRotation(markets: List<HomeMarket>) {
    val reduced = rememberReducedMotion()
    val rotate = !reduced && markets.size > 1
    // Countdown ticks update the text in place without restarting the four-second clock.
    var index by remember(markets.size, rotate) { mutableStateOf(0) }
    if (rotate) {
        LaunchedEffect(markets.size) {
            while (true) {
                delay(4_000L)
                index = (index + 1) % markets.size
            }
        }
    }
    val style = MaterialTheme.typography.labelSmall
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    val slot = Modifier.fillMaxWidth().height(lineHeight + 2.dp).clipToBounds()
    if (rotate) {
        AnimatedContent(
            targetState = markets[index],
            contentKey = { it.key },
            modifier = slot,
            transitionSpec = {
                val enter = fadeIn(Motion.tween(Motion.Medium, Motion.EmphasizedDecelerate)) +
                    slideInVertically(Motion.tween(Motion.Medium, Motion.EmphasizedDecelerate)) { it / 2 }
                val exit = fadeOut(Motion.tween(Motion.Short, Motion.Standard)) +
                    slideOutVertically(Motion.tween(Motion.Short, Motion.Standard)) { -it / 2 }
                (enter togetherWith exit) using null
            },
            label = "marketRotation",
        ) { market -> MarketLine(market) }
    } else {
        Box(slot) { MarketLine(markets.first()) }
    }
}

@Composable
private fun MarketLine(market: HomeMarket) {
    val dot = trendColor(market.open)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(4.dp))
            Text(
                market.text, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EditHeader(onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.title_edit), style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.edit_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = onDone) { Text(stringResource(R.string.done)) }
    }
}

@Composable
private fun SearchButton(onClick: () -> Unit) {
    val hint = LocalPalette.current.text3
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = HomeGutter, vertical = 8.dp),
    ) {
        Row(Modifier.height(50.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(R.drawable.ic_search, null, Modifier.size(20.dp), tint = hint)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge, color = hint)
        }
    }
}

@Composable
internal fun IndicesStrip(
    chips: List<IndexChip>,
    autoScroll: Boolean,
    speed: IndexTickerSpeed,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedSymbols: Set<String>? = null,
) {
    AutoTicker(
        items = chips,
        key = { it.symbol },
        speedDpPerSec = speed.dpPerSecond,
        enabled = autoScroll,
        onItemClick = { onOpen(it.symbol) },
        modifier = modifier.fillMaxWidth(),
        height = if (selectedSymbols == null) TickerHeight + 8.dp else 40.dp,
        contentPadding = PaddingValues(horizontal = HomeGutter, vertical = if (selectedSymbols == null) 4.dp else 0.dp),
        itemWidthFraction = if (selectedSymbols == null) 0.46f else null,
    ) { chip -> IndexCard(chip, selectedSymbols?.contains(chip.symbol)) }
}

@Composable
private fun IndexCard(c: IndexChip, filterSelected: Boolean?) {
    val palette = LocalPalette.current
    var showHolidayHint by remember { mutableStateOf(false) }
    // Tinted like the stock cards: green when the index is up today, red when down, neutral
    // while the quote is still missing.
    Surface(
        border = if (filterSelected == true) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else blackCardBorder(),
        shape = RoundedCornerShape(16.dp),
        color = when {
            !c.hasPrice -> MaterialTheme.colorScheme.surfaceContainer
            c.up -> palette.upTint
            else -> palette.downTint
        },
        // AutoTicker keeps the full 48dp clickable height around a content-sized 32dp chip.
        modifier = if (filterSelected == null) Modifier.fillMaxSize() else {
            Modifier.padding(vertical = 8.dp).height(32.dp).semantics { selected = filterSelected }
        },
    ) {
        if (filterSelected != null) {
            Row(
                Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    c.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                )
                AnimatedNumber(
                    c.change, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium,
                    color = if (c.hasPrice) trendColor(c.up) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            IndexCardContent(c, Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 5.dp)) {
                showHolidayHint = true
            }
        }
    }
    if (c.holidayHint && showHolidayHint) {
        AlertDialog(
            onDismissRequest = { showHolidayHint = false },
            title = { Text(stringResource(R.string.holiday_calendar_missing)) },
            text = { Text(stringResource(R.string.holiday_calendar_explanation)) },
            confirmButton = {
                TextButton(onClick = { showHolidayHint = false }) { Text(stringResource(R.string.done)) }
            },
        )
    }
}

@Composable
private fun IndexCardContent(c: IndexChip, modifier: Modifier, onHolidayHint: () -> Unit) {
    val flash = rememberPriceFlash(c.priceValue, c.symbol)
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.name, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (c.holidayHint) {
                AppIcon(
                    R.drawable.ic_info,
                    stringResource(R.string.holiday_calendar_missing),
                    Modifier.padding(start = 4.dp).size(16.dp).clickable(role = Role.Button) {
                        onHolidayHint()
                    },
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            AnimatedNumber(
                c.value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.priceFlashBackground(flash, 6.dp),
            )
            Spacer(Modifier.width(4.dp))
            AnimatedNumber(
                c.change,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = if (c.hasPrice) trendColor(c.up) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (c.spark.size >= 2) {
                Spacer(Modifier.width(6.dp))
                Sparkline(c.spark, c.up, Modifier.weight(1f).height(18.dp))
            }
        }
    }
}

@Composable
private fun PortfolioCard(p: PortfolioUi, privacyMask: Boolean, onTogglePrivacy: () -> Unit, onClick: () -> Unit) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val text3 = LocalPalette.current.text3
    val totalFlash = rememberPriceFlash(p.totalValue.takeUnless { privacyMask }, p.currency to privacyMask)
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberAppHaptics()
    Surface(
        onClick = { haptics.tap(); onClick() },
        interactionSource = interaction,
        border = blackCardBorder(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = HomeGutter, vertical = 8.dp)
            .appearOnce(0).pressScale(interaction),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.portfolio), style = MaterialTheme.typography.labelMedium, color = secondary)
                Spacer(Modifier.width(8.dp))
                Text(p.currency, style = MaterialTheme.typography.labelSmall, color = text3)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.portfolio_holdings) + " " + Privacy.masked(privacyMask, p.holdings.toString()),
                    style = MaterialTheme.typography.labelSmall,
                    color = text3,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { haptics.toggle(!privacyMask); onTogglePrivacy() }, modifier = Modifier.size(48.dp, 32.dp).minimumInteractiveComponentSize()) {
                    AppIcon(
                        if (privacyMask) R.drawable.ic_eye_off else R.drawable.ic_eye,
                        stringResource(if (privacyMask) R.string.privacy_show else R.string.privacy_hide),
                        Modifier.size(18.dp),
                    )
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(end = 8.dp)) {
                val type = MaterialTheme.typography
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                val today = stringResource(R.string.today)
                val totalReturn = stringResource(R.string.total_return)
                val gap = 8.dp
                fun width(text: String, style: TextStyle) =
                    measurer.measure(text, style, softWrap = false).size.width
                // Include the trend stripe and all three gaps. Measure the displayed
                // strings, including the privacy mask, with the same tabular styles.
                fun figureWidth(label: String, amount: String, percent: String, style: TextStyle) =
                    width(label, style) + width(amount, style.copy(fontWeight = FontWeight.SemiBold)) +
                        width(percent, style) + with(density) { 4.dp.roundToPx() * 4 }
                fun figures(style: TextStyle) = maxOf(
                    figureWidth(today, p.day, p.dayPercent, style),
                    figureWidth(totalReturn, p.gain, p.gainPercent, style),
                )
                val limitPx = with(density) { (maxWidth * 0.70f - gap).roundToPx() }
                val figureStyle = if (figures(type.labelSmall) <= limitPx) type.labelSmall
                    else type.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp)
                val hero = type.headlineLarge
                val natural = width(p.total, hero)
                // Leave room for rounding to whole pixels in the rolling digit slots.
                val reserve = p.total.count { it.isDigit() }
                val desired = with(density) { maxOf(natural + reserve, figures(figureStyle)).toDp() }
                val chartWidth = (maxWidth - desired - gap).coerceIn(maxWidth * 0.30f, maxWidth * 0.55f)
                val textWidth = maxWidth - chartWidth - gap
                val available = with(density) { textWidth.roundToPx() } - reserve
                val valueStyle = if (natural <= available) hero else {
                    // Retain a readable floor. Extra-large accessibility text can wrap.
                    val scaled = hero.fontSize.value * available / natural.coerceAtLeast(1)
                    hero.copy(fontSize = scaled.coerceAtLeast(type.titleSmall.fontSize.value).sp)
                }
                // One stable composition for every width. The chart follows the full
                // height of the numbers even if a localized return line wraps.
                Box(Modifier.fillMaxWidth(), contentAlignment = AbsoluteAlignment.CenterLeft) {
                    Column(
                        Modifier.width(textWidth).heightIn(min = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AnimatedNumber(
                            p.total, style = valueStyle, color = MaterialTheme.colorScheme.onSurface,
                            countUp = { fraction -> Fmt.money(p.totalValue?.times(fraction.toDouble()), p.currency) },
                            maxLines = Int.MAX_VALUE,
                            modifier = Modifier.priceFlashBackground(totalFlash, 8.dp),
                        )
                        PortfolioFigure(today, p.day, p.dayPercent, p.dayUp, figureStyle)
                        PortfolioFigure(totalReturn, p.gain, p.gainPercent, p.gainUp, figureStyle)
                    }
                    Box(Modifier.matchParentSize(), contentAlignment = AbsoluteAlignment.CenterRight) {
                        HomeChart(p.series, p.dayUp, Modifier.width(chartWidth).fillMaxHeight())
                    }
                }
            }
            if (p.partial) {
                Text(stringResource(R.string.portfolio_partial), style = MaterialTheme.typography.labelSmall, color = text3, modifier = Modifier.padding(top = 4.dp))
            }
            p.warning?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = secondary, modifier = Modifier.padding(top = 2.dp)) }
        }
    }
}

/**
 * The portfolio's day line: gradient fill and end dot from [Sparkline], a faint dashed baseline at
 * the session's first value, and a left-to-right reveal (800ms) the first time it is shown.
 */
@Composable
private fun HomeChart(series: List<Double>, up: Boolean, modifier: Modifier) {
    val reduced = rememberReducedMotion()
    var played by rememberSaveable { mutableStateOf(false) }
    val reveal = remember { Animatable(if (played || reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!played && !reduced) reveal.animateTo(1f, tween(Motion.Long, easing = Motion.EmphasizedDecelerate))
        played = true
    }
    val base = LocalPalette.current.text3
    Box(
        modifier.drawWithContent {
            clipRect(right = size.width * reveal.value) { this@drawWithContent.drawContent() }
        },
    ) {
        // Inset so the end dot (radius 1.4 x stroke) is not clipped by the chart bounds.
        Sparkline(series, up, Modifier.fillMaxSize().padding(end = 4.dp))
        Canvas(Modifier.fillMaxSize().padding(end = 4.dp)) {
            val low = series.minOrNull() ?: return@Canvas
            val high = series.maxOrNull() ?: return@Canvas
            if (series.size < 2 || high - low < 1e-12) return@Canvas
            val pad = 3.dp.toPx()
            val y = pad + (size.height - 2 * pad) * (1f - ((series.first() - low) / (high - low)).toFloat())
            drawLine(
                base.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PortfolioFigure(label: String, amount: String, percent: String, up: Boolean, style: TextStyle) {
    val color = trendColor(up)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(4.dp, 12.dp).background(color, CircleShape))
            Text(label, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedNumber(amount, style, color = color, fontWeight = FontWeight.SemiBold, maxLines = Int.MAX_VALUE)
        AnimatedNumber(percent, style, color = color, maxLines = Int.MAX_VALUE)
    }
}

@Composable
private fun ListHeader(count: Int, sort: SortMode, canEdit: Boolean, onSort: () -> Unit, onEdit: () -> Unit, onScreen: () -> Unit = {}) {
    val title = stringResource(R.string.watchlist)
    val text3 = LocalPalette.current.text3
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                append(title)
                if (count > 0) withStyle(SpanStyle(color = text3, fontWeight = FontWeight.Normal)) { append("  $count") }
            },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ListActions(sort, canEdit, onSort, onEdit, onScreen)
    }
}

@Composable
private fun ListActions(sort: SortMode, canEdit: Boolean, onSort: () -> Unit, onEdit: () -> Unit, onScreen: () -> Unit = {}) {
    val sortText = stringResource(sortLabel(sort))
    val sortDescription = stringResource(R.string.sort_by, sortText)
    IconButton(onClick = onSort, modifier = Modifier.minimumInteractiveComponentSize().size(40.dp)) {
        AppIcon(R.drawable.ic_sort, sortDescription, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    IconButton(onClick = onScreen, modifier = Modifier.minimumInteractiveComponentSize().size(40.dp)) {
        AppIcon(R.drawable.ic_filter, stringResource(R.string.screen_open), Modifier.size(20.dp))
    }
    if (canEdit) TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(stringResource(R.string.edit), maxLines = 1) }
}

@Composable
fun StockCard(row: StockRow, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val priceFlash = rememberPriceFlash(row.priceValue, row.symbol)
    var showSource by remember(row.symbol) { mutableStateOf(false) }
    val sourceDetails = stringResource(R.string.data_source_details)
    val container = when {
        !row.hasPrice -> MaterialTheme.colorScheme.surfaceContainer
        row.up -> palette.upTint
        else -> palette.downTint
    }
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberAppHaptics()
    Surface(
        onClick = { haptics.tap(); onClick() },
        interactionSource = interaction,
        shape = RoundedCornerShape(20.dp),
        color = container,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else blackCardBorder(),
        modifier = modifier.fillMaxWidth().pressScale(interaction).semantics {
            customActions = listOf(CustomAccessibilityAction(sourceDetails) {
                showSource = true
                true
            })
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The price column reserves its width first, the sparkline takes what is left up to
            // 28%, and the text column keeps a usable share so a wide quote cannot starve it.
            // With only the percent or only the amount shown, the price column is narrower, so the
            // sparkline takes that space instead of leaving a gap.
            val sparkWidth = maxWidth * (if (row.changeDisplay == ChangeDisplay.BOTH) 0.30f else 0.33f)
            // On a narrow window (split screen) the cap can fall under the price column's minimum;
            // the minimum then wins, because an empty constraint range would pin the column anyway.
            val priceCap = (maxWidth * 0.34f).coerceAtLeast(96.dp)
            Row(
                Modifier.heightIn(min = 40.dp).padding(start = 16.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (row.pinned) {
                            AppIcon(R.drawable.ic_pin_filled, stringResource(R.string.pinned), Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(row.display, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (row.name.isNotBlank()) {
                        Text(row.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    row.holding?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    }
                    row.positionWarning?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(Modifier.width(sparkWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                    Sparkline(row.spark, row.up, Modifier.fillMaxWidth().height(44.dp))
                }
                // The price column is capped too, so a wide quote cannot squeeze the text column.
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(min = 96.dp, max = priceCap)) {
                    AnimatedNumber(
                        row.price,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.priceFlashBackground(priceFlash, 6.dp),
                    )
                    if (row.hasPrice) {
                        val sec = row.secondary
                        val pill = row.changePercent.isNotEmpty()
                        if (pill) DayChangePill(row.changeAmount, row.changePercent, row.up, row.changeDisplay)
                        // The day change is the pill; only another chosen column adds its own line.
                        if (pill && sec?.up != null) {
                            // Shown by the pill above.
                        } else if (sec?.range != null) {
                            RangeBar(position = sec.range, text = sec.text)
                        } else {
                            AnimatedNumber(
                                sec?.text ?: Fmt.UNAVAILABLE,
                                style = MaterialTheme.typography.labelMedium,
                                color = sec?.up?.let { trendColor(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (row.extLabel != null && row.extChange != null) {
                        Row(Modifier.padding(top = 2.dp)) {
                            Text(row.extLabel + " ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            AnimatedNumber(
                                row.extChange,
                                style = MaterialTheme.typography.labelSmall,
                                color = trendColor(row.extUp),
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
    if (showSource) {
        AlertDialog(
            onDismissRequest = { showSource = false },
            title = { Text(sourceDetails) },
            text = { Text(row.source) },
            confirmButton = {
                TextButton(onClick = { showSource = false }) { Text(stringResource(R.string.done)) }
            },
        )
    }
}

/** Today's move: the amount as plain text, then the percent in a pill tinted with the trend colour. */
@Composable
private fun DayChangePill(
    amount: String,
    percent: String,
    up: Boolean,
    display: ChangeDisplay,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (display == ChangeDisplay.BOTH && amount.isNotEmpty()) {
            AnimatedNumber(
                amount,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        // Shown alone, the amount takes the same tinted pill as the percent, so both options match.
        if (display == ChangeDisplay.AMOUNT && amount.isNotEmpty()) {
            TrendPercentPill(amount, up)
        } else if (display != ChangeDisplay.AMOUNT) {
            TrendPercentPill(percent, up, compact = display == ChangeDisplay.BOTH)
        }
    }
}

/**
 * The 52-week range as a small bar: a track from low to high with a dot at the price's position,
 * and the position as a percent underneath. [position] is 0..1.
 */
@Composable
private fun RangeBar(position: Float, text: String) {
    val track = LocalPalette.current.text3
    val marker = MaterialTheme.colorScheme.onSurfaceVariant
    Column(horizontalAlignment = Alignment.End) {
        Canvas(Modifier.width(72.dp).height(6.dp)) {
            val mid = size.height / 2f
            drawLine(track.copy(alpha = 0.5f), Offset(0f, mid), Offset(size.width, mid), 2.dp.toPx())
            val x = (position.coerceIn(0f, 1f) * size.width).coerceIn(3.dp.toPx(), size.width - 3.dp.toPx())
            drawCircle(marker, radius = 3.dp.toPx(), center = Offset(x, mid))
        }
        AnimatedNumber(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyList(onAdd: (SearchResult) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.empty_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
        )
        SuggestionChips(onAdd)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuggestionChips(onAdd: (SearchResult) -> Unit, exclude: (String) -> Boolean = { false }) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        SUGGESTIONS.filterNot { exclude(it.symbol) }.forEach { s ->
            AssistChip(
                onClick = { onAdd(s) },
                label = { Text(if (Indices.isCatalogIndex(s.symbol)) s.name else s.symbol.removeSuffix("-USD")) },
                leadingIcon = { AppIcon(R.drawable.ic_add, null, Modifier.size(16.dp), tint = LocalContentColor.current) },
            )
        }
    }
}

@Composable
private fun Footer(ui: HomeUi) {
    val updated = ui.updated
    val text = when {
        ui.lastError != null && updated != null -> ui.lastError + " · " + stringResource(R.string.updated, updated)
        ui.lastError != null -> ui.lastError
        updated == null -> stringResource(R.string.source)
        else -> stringResource(R.string.updated, updated) + " · " + stringResource(R.string.source)
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = LocalPalette.current.text3,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

/** Edit mode: drag the handle to reorder (within pinned / unpinned), pin, or remove. */
@Composable
private fun EditList(rows: List<EditItem>, vm: AppViewModel, modifier: Modifier) {
    val order = remember(rows) { rows.toMutableStateList() }
    // The drag handlers below outlive recompositions; they must see the list that's on screen.
    val latestOrder by rememberUpdatedState(order)
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val listState = rememberLazyListState()
    val moveUp = stringResource(R.string.move_up)
    val moveDown = stringResource(R.string.move_down)

    fun commit() = vm.reorder(latestOrder.map { it.symbol })

    fun moveBy(symbol: String, delta: Int): Boolean {
        val from = order.indexOfFirst { it.symbol == symbol }
        val to = from + delta
        if (from < 0 || to !in order.indices || order[from].pinned != order[to].pinned) return false
        order.add(to, order.removeAt(from))
        commit()
        return true
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = HomeGutter, end = HomeGutter, top = 4.dp, bottom = 24.dp),
    ) {
        items(order, key = { it.symbol }) { item ->
            val isDragging = item.symbol == dragging
            EditRow(
                item = item,
                dragging = isDragging,
                handle = Modifier.pointerInput(item.symbol) {
                    detectDragGestures(
                        onDragStart = {
                            dragging = item.symbol
                            offset = 0f
                        },
                        onDragEnd = {
                            dragging = null
                            offset = 0f
                            commit()
                        },
                        onDragCancel = {
                            dragging = null
                            offset = 0f
                            commit()
                        },
                    ) { change, amount ->
                        change.consume()
                        offset += amount.y
                        val visible = listState.layoutInfo.visibleItemsInfo
                        val current = visible.firstOrNull { it.key == item.symbol } ?: return@detectDragGestures
                        val center = current.offset + current.size / 2f + offset
                        val target = visible.firstOrNull {
                            it.key != item.symbol && center > it.offset && center < it.offset + it.size
                        } ?: return@detectDragGestures
                        val from = latestOrder.indexOfFirst { it.symbol == item.symbol }
                        val to = latestOrder.indexOfFirst { it.symbol == target.key }
                        if (from < 0 || to < 0 || latestOrder[from].pinned != latestOrder[to].pinned) return@detectDragGestures
                        latestOrder.add(to, latestOrder.removeAt(from))
                        offset += current.offset - target.offset
                    }
                },
                onPin = { vm.togglePin(item.symbol) },
                onRemove = { vm.remove(item.symbol) },
                modifier = Modifier
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragging) offset else 0f }
                    .then(if (isDragging) Modifier else Modifier.animateItem())
                    .padding(vertical = 4.dp)
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(moveUp) { moveBy(item.symbol, -1) },
                            CustomAccessibilityAction(moveDown) { moveBy(item.symbol, 1) },
                        )
                    },
            )
        }
        item(key = "note") {
            Text(
                stringResource(R.string.edit_footer),
                style = MaterialTheme.typography.bodySmall,
                color = LocalPalette.current.text3,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun EditRow(item: EditItem, dragging: Boolean, handle: Modifier, onPin: () -> Unit, onRemove: () -> Unit, modifier: Modifier) {
    val palette = LocalPalette.current
    val reorder = stringResource(R.string.reorder, item.display)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (dragging) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = if (dragging) 8.dp else 0.dp,
    ) {
        Row(Modifier.heightIn(min = 40.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                handle.size(52.dp, 68.dp).semantics { contentDescription = reorder },
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(R.drawable.ic_grip, null, tint = palette.text3)
            }
            Column(Modifier.weight(1f)) {
                Text(item.display, style = MaterialTheme.typography.titleSmall)
                Text(item.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onPin) {
                AppIcon(
                    if (item.pinned) R.drawable.ic_pin_filled else R.drawable.ic_pin,
                    stringResource(if (item.pinned) R.string.unpin else R.string.pin, item.display),
                    tint = if (item.pinned) MaterialTheme.colorScheme.primary else palette.text3,
                )
            }
            IconButton(onClick = onRemove) {
                AppIcon(R.drawable.ic_remove, stringResource(R.string.remove_stock, item.display), tint = palette.down)
            }
        }
    }
}
