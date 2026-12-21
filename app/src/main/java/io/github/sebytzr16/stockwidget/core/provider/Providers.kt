package io.github.sebytzr16.stockwidget.core.provider

import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.NewsItem
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.RangeSeries
import io.github.sebytzr16.stockwidget.core.SearchResult

sealed interface ProviderResult<out T> {
    data class Success<T>(val value: T) : ProviderResult<T>
    data class Failure(val error: ProviderError) : ProviderResult<Nothing>
}

sealed interface ProviderError {
    data class RateLimited(val retryAfterMs: Long? = null) : ProviderError
    data object Network : ProviderError
    data object NotFound : ProviderError
    data object Parse : ProviderError
    data object Unavailable : ProviderError
}

interface QuoteProvider {
    suspend fun quote(symbol: String, name: String? = null, previous: Quote? = null): ProviderResult<Quote>

    /**
     * A cheaper quote for background refreshes, widgets and FX: same price fields, without the
     * intraday chart. Providers with only one quote endpoint fall back to [quote].
     */
    suspend fun lightQuote(symbol: String, name: String? = null, previous: Quote? = null): ProviderResult<Quote> =
        quote(symbol, name, previous)
}

/**
 * Optional batched quote capability, kept off [QuoteProvider] so providers that only implement
 * single-symbol quotes (including Kotlin `by` delegation wrappers) use the per-symbol path.
 */
interface BatchQuoteProvider {
    /** Quotes for several symbols at once; every requested symbol should get an entry. */
    suspend fun quotes(
        symbols: List<String>,
        previous: Map<String, Quote>,
    ): Map<String, ProviderResult<Quote>>

}

/** Optional name-aware extension that preserves the original batch provider contract. */
interface NameAwareBatchQuoteProvider : BatchQuoteProvider {
    suspend fun quotesWithNames(
        symbols: List<String>,
        previous: Map<String, Quote>,
        names: Map<String, String>,
    ): Map<String, ProviderResult<Quote>>
}

interface HistoryProvider {
    suspend fun history(symbol: String, range: ChartRange): ProviderResult<RangeSeries>
}

interface SearchProvider {
    suspend fun search(query: String): ProviderResult<List<SearchResult>>
}

interface NewsProvider {
    /**
     * Stories for one symbol. [includeRss] false fetches only the search-based source, which is
     * cheaper: the personal feed merges many symbols and must stay well inside rate limits.
     */
    suspend fun news(symbol: String, includeRss: Boolean = true): ProviderResult<List<NewsItem>>
}

interface MarketDataProvider : QuoteProvider, HistoryProvider, SearchProvider, NewsProvider

interface FundamentalsProvider<out T> {
    suspend fun fundamentals(symbol: String): ProviderResult<T>
}

interface MoversProvider<out T> {
    suspend fun movers(): ProviderResult<T>
}

interface EventsProvider<out T> {
    suspend fun events(symbol: String): ProviderResult<List<T>>
}
