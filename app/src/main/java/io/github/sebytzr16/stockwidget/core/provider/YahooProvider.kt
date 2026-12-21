package io.github.sebytzr16.stockwidget.core.provider

import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.recurring.RecurringHistoryProvider

import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.NewsItem
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.Series
import io.github.sebytzr16.stockwidget.core.YahooClient
import io.github.sebytzr16.stockwidget.core.YahooParser
import io.github.sebytzr16.stockwidget.core.chart.CandleInterval
import io.github.sebytzr16.stockwidget.core.chart.ChartMath
import io.github.sebytzr16.stockwidget.core.news.NewsDedupe
import io.github.sebytzr16.stockwidget.core.news.taggedWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DateTimeException
import java.time.ZoneId
import java.time.ZoneOffset

class YahooProvider(
    internal val client: YahooClient = YahooClient(),
    private val now: () -> Long = System::currentTimeMillis,
) : MarketDataProvider, RecurringHistoryProvider, NameAwareBatchQuoteProvider {

    override suspend fun quotes(
        symbols: List<String>,
        previous: Map<String, Quote>,
    ): Map<String, ProviderResult<Quote>> = quotesWithNames(symbols, previous, emptyMap())

    override suspend fun quote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> = providerRequest {
        val chart = client.chart(symbol, "1d", "5m", prePost = true)
        chart.failure()?.let { return@providerRequest it }
        val quote = withContext(Dispatchers.Default) {
            YahooParser.toQuote(chart, symbol, name, now(), previous)
                ?.copy(dayChart = YahooParser.toRangeSeries(chart, intraday = true))
        } ?: return@providerRequest ProviderResult.Failure(ProviderError.Unavailable)
        // The previous session supplies chart points before the open on a fresh install.
        if (quote.intraday.size >= 2 || quote.type == "MUTUALFUND" || quote.isCurrency || symbol.endsWith("=X")) {
            return@providerRequest ProviderResult.Success(quote)
        }
        when (val session = providerRequest {
            val last = client.chart(symbol, "5d", "5m", prePost = false)
            ProviderResult.Success(YahooParser.lastSession(last))
        }) {
            is ProviderResult.Success -> ProviderResult.Success(
                if (session.value.size >= 2) quote.copy(intraday = Series.downsample(session.value, 120)) else quote
            )
            // Keep the primary quote and let the shared cooldown handle later requests.
            is ProviderResult.Failure -> ProviderResult.Success(quote)
        }
    }

    /**
     * Meta-only quote: one light chart request with no intraday bars or day chart, so a
     * background refresh, widget or FX lookup does not pay for chart data it never shows.
     */
    override suspend fun lightQuote(symbol: String, name: String?, previous: Quote?): ProviderResult<Quote> = providerRequest {
        val chart = client.chart(symbol, "1d", "1d", prePost = true)
        chart.failure()?.let { return@providerRequest it }
        val quote = withContext(Dispatchers.Default) {
            YahooParser.toQuote(chart, symbol, name, now(), previous)
        } ?: return@providerRequest ProviderResult.Failure(ProviderError.Unavailable)
        ProviderResult.Success(quote)
    }

    /**
     * Batched live quotes via spark, merged into the cached quote so name, day range and
     * extended-hours data stay intact. Any symbol missing from the spark answer (or all of them
     * when the spark request fails) falls back to the full single-symbol quote.
     */
    override suspend fun quotesWithNames(
        symbols: List<String>,
        previous: Map<String, Quote>,
        names: Map<String, String>,
    ): Map<String, ProviderResult<Quote>> {
        if (symbols.isEmpty()) return emptyMap()
        val spark = try {
            client.spark(symbols)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fall back to per-symbol charts below; their own providerRequest reports failures.
            emptyMap()
        }
        val out = LinkedHashMap<String, ProviderResult<Quote>>()
        for (symbol in symbols) {
            val sparkQuote = spark[symbol]
                ?: spark.entries.firstOrNull { it.key.equals(symbol, ignoreCase = true) }?.value
            out[symbol] = if (sparkQuote == null) {
                quote(symbol, previous[symbol]?.name, previous[symbol])
            } else {
                val base = previous[symbol]
                val merged = if (base == null) {
                    Quote(
                        symbol = symbol,
                        name = names[symbol]?.takeIf { it.isNotBlank() } ?: symbol,
                        price = sparkQuote.price,
                        previousClose = sparkQuote.previousClose,
                        currency = sparkQuote.currency.orEmpty(),
                        marketTime = sparkQuote.time,
                        fetchedAt = now(),
                    )
                } else {
                    base.copy(
                        price = sparkQuote.price,
                        previousClose = sparkQuote.sessionPreviousClose ?: base.previousClose ?: sparkQuote.previousClose,
                        currency = sparkQuote.currency ?: base.currency,
                        marketTime = if (sparkQuote.time > 0L) sparkQuote.time else base.marketTime,
                        fetchedAt = now(),
                    )
                }
                ProviderResult.Success(merged)
            }
        }
        return out
    }

    override suspend fun recurringIntraday(symbol: String, range: ChartRange) = providerRequest {
        val chart = client.chart(symbol, range.range, range.interval, prePost = false)
        chart.failure()?.let { return@providerRequest it }
        ProviderResult.Success(chart.bars.map { PricePoint(it.time, it.close) })
    }

    override suspend fun recurringDaily(symbol: String, from: Long, until: Long) = providerRequest {
        val chart = client.dailyHistory(symbol, from, until)
        chart.failure()?.let { return@providerRequest it }
        ProviderResult.Success(chart.bars.map { PricePoint(it.time, it.close) })
    }

    suspend fun dailySeries(symbol: String, from: Long = 0L) = providerRequest {
        val (sampledAt, chart) = client.portfolioDailyHistory(symbol, from)
        chart.failure()?.let { return@providerRequest it }
        val series = YahooParser.toRangeSeries(chart, maxPoints = Int.MAX_VALUE, minBars = 1)
            ?: return@providerRequest ProviderResult.Failure(ProviderError.Unavailable)
        val last = series.points.last().time
        val provisional = chart.regular?.let { last in it && sampledAt < it.end }
            ?: (Math.floorDiv(last, 86_400_000L) == Math.floorDiv(sampledAt, 86_400_000L))
        ProviderResult.Success(series.copy(
            splits = chart.events.splits,
            provisionalLastBarAt = sampledAt.takeIf { provisional },
        ))
    }

    override suspend fun history(symbol: String, range: ChartRange) = providerRequest {
        // Only a one-day chart carries pre- and post-market bars worth drawing.
        val intraday = range == ChartRange.D1
        val chart = client.chart(symbol, range.range, range.interval, prePost = intraday)
        chart.failure()?.let { return@providerRequest it }
        val series = withContext(Dispatchers.Default) { YahooParser.toRangeSeries(chart, intraday = intraday) }
            ?: return@providerRequest ProviderResult.Failure(ProviderError.Unavailable)
        ProviderResult.Success(series)
    }

    suspend fun candles(symbol: String, size: CandleInterval, range: String) = providerRequest {
        val chart = client.chart(symbol, range, size.interval, prePost = false)
        chart.failure()?.let { return@providerRequest it }
        val series = withContext(Dispatchers.Default) {
            val parsed = YahooParser.toRangeSeries(chart, minBars = 1) ?: return@withContext null
            if (size.group == 1) return@withContext parsed
            val offset = ZoneOffset.ofTotalSeconds(chart.gmtOffsetSec.coerceIn(-64_800, 64_800))
            val zone = try {
                chart.exchangeZone?.let { ZoneId.of(it) } ?: offset
            } catch (_: DateTimeException) {
                offset
            }
            val bars = ChartMath.groupHourlyBars(parsed.bars, size.group, zone)
            parsed.copy(bars = bars, points = bars.map { PricePoint(it.time, it.close) })
        } ?: return@providerRequest ProviderResult.Failure(ProviderError.Unavailable)
        ProviderResult.Success(series)
    }

    override suspend fun search(query: String) = providerRequest { ProviderResult.Success(client.search(query)) }

    /**
     * Search news first (it carries thumbnails and ticker tags), then Yahoo's RSS headlines.
     * Duplicate stories are merged, and every item is tagged with the symbol being viewed.
     * The personal feed passes [includeRss] false: one request per symbol instead of two.
     */
    override suspend fun news(symbol: String, includeRss: Boolean) = providerRequest {
        val items = ArrayList<NewsItem>()
        var failure: Exception? = null
        try {
            items += client.news(symbol)
        } catch (e: CancellationException) {
            throw e
        } catch (e: YahooClient.RateLimited) {
            throw e
        } catch (e: YahooClient.NotFound) {
            throw e
        } catch (e: Exception) {
            failure = e
        }
        if (includeRss) {
            try {
                items += client.newsRss(symbol)
            } catch (e: CancellationException) {
                throw e
            } catch (e: YahooClient.RateLimited) {
                // The search results are already in hand; the shared cooldown handles later calls.
                if (items.isEmpty()) throw e
            } catch (e: Exception) {
                if (failure == null) failure = e
            }
        }
        if (items.isEmpty()) failure?.let { throw it }
        withContext(Dispatchers.Default) {
            ProviderResult.Success(NewsDedupe.merge(items).map { it.taggedWith(symbol) })
        }
    }
}
