package io.github.sebytzr16.stockwidget.ui.news

import io.github.sebytzr16.stockwidget.ui.components.ScreenGutter
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.sebytzr16.stockwidget.ui.components.rememberAppHaptics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sebytzr16.stockwidget.R
import io.github.sebytzr16.stockwidget.core.NewsCategory
import io.github.sebytzr16.stockwidget.core.displaySymbol
import io.github.sebytzr16.stockwidget.core.news.NewsFeed
import io.github.sebytzr16.stockwidget.ui.AppViewModel
import io.github.sebytzr16.stockwidget.ui.Ui
import io.github.sebytzr16.stockwidget.ui.components.AppIcon
import io.github.sebytzr16.stockwidget.ui.components.SkeletonBlock
import io.github.sebytzr16.stockwidget.ui.home.IndicesStrip

/**
 * The personal feed: news for the stocks the user watches or holds, merged and deduplicated,
 * filtered by category and symbol. It loads once on open, then stays on the repository's
 * 30-minute cache until a pull to refresh or reopen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(vm: AppViewModel, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadFeed() }
    val feed by vm.feed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var categoryNames by rememberSaveable { mutableStateOf("") }
    var symbolNames by rememberSaveable { mutableStateOf("") }
    val categories = categoryNames.toCategories()
    val symbols = symbolNames.split(',').filter { it.isNotBlank() }.toSet()
    val shown = NewsFeed.filter(feed.items, categories, symbols)
    val background = MaterialTheme.colorScheme.background

    Scaffold(
        containerColor = background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.news_feed), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        AppIcon(R.drawable.ic_back, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = background, scrolledContainerColor = background),
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = feed.refreshing,
            onRefresh = { vm.loadFeed(force = true) },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            when {
                feed.items.isEmpty() && (feed.loading || feed.refreshing) -> Column(
                    Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    repeat(4) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SkeletonBlock(Modifier.fillMaxWidth().height(14.dp))
                                SkeletonBlock(Modifier.fillMaxWidth(0.8f).height(14.dp))
                                SkeletonBlock(Modifier.fillMaxWidth(0.35f).height(10.dp))
                            }
                            SkeletonBlock(Modifier.size(72.dp), RoundedCornerShape(10.dp))
                        }
                    }
                }
                feed.items.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    // A scrollable item keeps nested-scroll events flowing, so pull to refresh works here too.
                    item("message") {
                        Box(
                            Modifier.fillParentMaxSize().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppIcon(R.drawable.ic_news, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    stringResource(R.string.news_feed),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                )
                                Text(
                                    stringResource(
                                        if (feed.failedSymbols.isNotEmpty()) R.string.feed_failed else R.string.feed_empty
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                if (feed.failedSymbols.isNotEmpty()) {
                                    TextButton(onClick = { vm.loadFeed(force = true) }) {
                                        Text(stringResource(R.string.retry))
                                    }
                                }
                            }
                        }
                    }
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    item("categories") {
                        NewsCategoryChips(
                            selected = categories,
                            onToggle = { category -> categoryNames = categories.toggled(category).joinToString(",") { it.name } },
                            modifier = Modifier.padding(start = ScreenGutter, end = ScreenGutter, top = 0.dp, bottom = 2.dp),
                        )
                    }
                    if (feed.totalSymbols > feed.symbols.size) item("symbol-limit") {
                        Text(
                            stringResource(R.string.feed_symbol_limit, feed.symbols.size, feed.totalSymbols),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = ScreenGutter, vertical = 2.dp),
                        )
                    }
                    if (feed.symbols.isNotEmpty()) item("symbols") {
                        val haptics = rememberAppHaptics()
                        val market = vm.market.collectAsStateWithLifecycle()
                        val tickers = feed.symbols
                        val cards by remember(market, tickers) {
                            derivedStateOf {
                                val quotes = market.value.quotes
                                tickers.map { Ui.tickerChip(it, quotes[it], index = false) }
                            }
                        }
                        val home = vm.home.collectAsStateWithLifecycle()
                        val tickerSettings by remember(home) {
                            derivedStateOf { home.value.indexTickerEnabled to home.value.indexTickerSpeed }
                        }
                        val (autoScroll, speed) = tickerSettings
                        IndicesStrip(
                            chips = cards,
                            autoScroll = autoScroll,
                            speed = speed,
                            selectedSymbols = symbols,
                            onOpen = { symbol ->
                                haptics.tick()
                                symbolNames = if (symbol in symbols) symbolNames.withoutSymbol(symbol)
                                    else symbolNames.withSymbol(symbol)
                            },
                        )
                    }
                    if (feed.failedSymbols.isNotEmpty()) item("failed") {
                        Text(
                            stringResource(
                                R.string.feed_partial_failed,
                                feed.failedSymbols.joinToString(", ") { displaySymbol(it) },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = ScreenGutter, vertical = 8.dp),
                        )
                        TextButton(onClick = { vm.loadFeed(force = true) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                    if (shown.isEmpty()) item("no-match") {
                        Box(
                            Modifier.fillParentMaxWidth().padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppIcon(R.drawable.ic_news, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    stringResource(R.string.feed_filter_empty),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.padding(top = 12.dp),
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    stringResource(R.string.feed_filter_empty_help),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                    items(shown) { item ->
                        NewsStoryCard(
                            item = item,
                            onOpen = { if (!openLink(context, item.link)) vm.message(R.string.news_link_failed) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

private fun String.toCategories(): Set<NewsCategory> =
    split(',').mapNotNull { name -> enumValues<NewsCategory>().firstOrNull { it.name == name } }.toSet()

private fun Set<NewsCategory>.toggled(category: NewsCategory): Set<NewsCategory> =
    if (category in this) this - category else this + category

private fun String.withSymbol(symbol: String): String {
    val names = split(',').filter { it.isNotBlank() }
    return if (symbol in names) this else (names + symbol).joinToString(",")
}

private fun String.withoutSymbol(symbol: String): String =
    split(',').filter { it.isNotBlank() && it != symbol }.joinToString(",")

private fun openLink(context: Context, link: String): Boolean = io.github.sebytzr16.stockwidget.core.SafeLinks.open(context, link)
