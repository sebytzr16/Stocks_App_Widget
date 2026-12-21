package io.github.sebytzr16.stockwidget.core.provider

import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.PricePoint
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.YahooClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class YahooProviderTest {
    private val clock = AtomicLong(Instant.parse("2015-10-21T07:28:00Z").toEpochMilli())
    private val waits = mutableListOf<Long>()
    private val ok = YahooClient.Response(200, """{"quotes":[]}""")

    private fun provider(
        sleep: suspend (Long) -> Unit = {
            waits += it
            clock.addAndGet(it)
        },
        transport: suspend (String) -> YahooClient.Response,
    ) = YahooProvider(
        YahooClient(YahooClient.USER_AGENT, clock::get, sleep, { it / 5 }, transport),
        clock::get,
    )

    @Test
    fun parsesRetryAfterSecondsAndHttpDate() {
        assertEquals(2_000L, YahooClient.parseRetryAfter("2", clock.get())!!)
        assertEquals(3_000L, YahooClient.parseRetryAfter("Wed, 21 Oct 2015 07:28:03 GMT", clock.get())!!)
        assertEquals(0L, YahooClient.parseRetryAfter("Wed, 21 Oct 2015 07:27:59 GMT", clock.get())!!)
        assertNull(YahooClient.parseRetryAfter("unknown", clock.get()))
        assertNull(YahooClient.parseRetryAfter("-1", clock.get()))
    }

    @Test(timeout = 5_000)
    fun conflictingRetryAfterWeekdayFallsBackToLocalBackoff() = runBlocking {
        val attempts = AtomicInteger()
        val provider = provider {
            if (attempts.incrementAndGet() == 1) {
                YahooClient.Response(429, retryAfter = "Tue, 21 Oct 2015 07:28:03 GMT")
            } else ok
        }
        assertTrue(provider.search("test") is ProviderResult.Success)
        assertEquals(listOf(600L), waits)
        assertEquals(2, attempts.get())
    }

    @Test(timeout = 5_000)
    fun retriesAtMostThreeTimesWithJitterAndKeepsTheSameHost() = runBlocking {
        val urls = mutableListOf<String>()
        val provider = provider { url ->
            urls += url
            YahooClient.Response(if (urls.size == 2) 503 else 429)
        }
        val failure = provider.search("test") as ProviderResult.Failure
        assertEquals(ProviderError.RateLimited(2_400L), failure.error)
        assertEquals(listOf(600L, 1_200L), waits)
        assertEquals(3, urls.size)
        assertTrue(urls.all { "query1.finance.yahoo.com" in it })
    }

    @Test(timeout = 5_000)
    fun hostFallbackAndRateLimitRetryShareTheSameAttemptBudget() = runBlocking {
        val urls = mutableListOf<String>()
        val provider = provider { url ->
            urls += url
            YahooClient.Response(if (urls.size == 1) 500 else 429)
        }
        assertTrue((provider.search("test") as ProviderResult.Failure).error is ProviderError.RateLimited)
        assertEquals(3, urls.size)
        assertTrue("query1.finance.yahoo.com" in urls[0])
        assertTrue("query2.finance.yahoo.com" in urls[1])
        assertEquals(urls[1], urls[2])
    }

    @Test(timeout = 5_000)
    fun longCooldownBlocksOtherRequestsUntilItExpires() = runBlocking {
        val calls = AtomicInteger()
        val provider = provider {
            if (calls.incrementAndGet() == 1) YahooClient.Response(429, retryAfter = "20") else ok
        }
        assertEquals(ProviderResult.Failure(ProviderError.RateLimited(20_000L)), provider.search("first"))
        clock.addAndGet(3_000L)
        assertEquals(ProviderResult.Failure(ProviderError.RateLimited(17_000L)), provider.news("second"))
        assertEquals(1, calls.get())
        assertTrue(waits.isEmpty())
        clock.addAndGet(17_000L)
        assertTrue(provider.search("third") is ProviderResult.Success)
        assertEquals(2, calls.get())
    }

    @Test(timeout = 5_000)
    fun shortCooldownPausesAllSixSymbolsAndThenLetsThemFetch() = runBlocking {
        val sleeping = Channel<Long>(Channel.UNLIMITED)
        val resume = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val provider = provider(sleep = {
            sleeping.send(it)
            resume.await()
        }) {
            if (calls.incrementAndGet() == 1) {
                YahooClient.Response(503, retryAfter = "2")
            } else {
                YahooClient.Response(200, """{"chart":{"result":[{"meta":{"regularMarketPrice":100,"instrumentType":"MUTUALFUND"}}]}}""")
            }
        }
        try {
            val first = async { provider.quote("first") }
            assertEquals(2_000L, sleeping.receive())
            val others = (1..5).map { n -> async { provider.quote("other$n") } }
            repeat(5) { assertEquals(2_000L, sleeping.receive()) }
            assertEquals(1, calls.get())
            clock.addAndGet(2_000L)
            resume.complete(Unit)
            assertTrue((others + first).awaitAll().all { it is ProviderResult.Success })
            assertEquals(7, calls.get())
        } finally {
            clock.addAndGet(2_000L)
            resume.complete(Unit)
        }
    }

    @Test(timeout = 5_000)
    fun concurrentIdenticalRequestsShareOneFetch() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val provider = provider {
            calls.incrementAndGet()
            started.complete(Unit)
            release.await()
            ok
        }

        val first = async(start = CoroutineStart.UNDISPATCHED) { provider.search("same") }
        started.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) { provider.search("same") }
        release.complete(Unit)
        assertEquals(first.await(), second.await())
        assertEquals(1, calls.get())
        provider.search("same")
        assertEquals(2, calls.get())
    }

    @Test
    fun credentialEndpointsMustUseAnExpectedHttpsYahooHost() {
        assertTrue(YahooClient.isCredentialUrl("https://fc.yahoo.com"))
        assertTrue(YahooClient.isCredentialUrl("https://query2.finance.yahoo.com/v1/test/getcrumb"))
        assertFalse(YahooClient.isCredentialUrl("http://fc.yahoo.com"))
        assertFalse(YahooClient.isCredentialUrl("https://fc.yahoo.com.invalid"))
        assertFalse(YahooClient.isCredentialUrl("https://fc.yahoo.com@query2.finance.yahoo.com"))
        assertFalse(YahooClient.isCredentialUrl("https://query1.finance.yahoo.com:8443"))
    }

    @Test(timeout = 5_000)
    fun lightQuoteParsesARealOneDayResponseAndKeepsTheCachedIntradaySeries() = runBlocking {
        val urls = mutableListOf<String>()
        val provider = provider { url ->
            urls += url
            YahooClient.Response(
                200,
                """{"chart":{"result":[{"meta":{"symbol":"AAPL","regularMarketPrice":100,"previousClose":99,"chartPreviousClose":99,"instrumentType":"EQUITY","currency":"USD","exchangeName":"NMS","regularMarketTime":1700000000,"gmtoffset":-18000,"currentTradingPeriod":{"regular":{"timezone":"EST","start":1699990000,"end":1700010000,"gmtoffset":-18000}}},"timestamp":[1700000000],"indicators":{"quote":[{"open":[99.5],"high":[100.5],"low":[99.0],"close":[100.0],"volume":[1000]}]}}]}}""",
            )
        }
        val previous = Quote(
            "AAPL",
            name = "Apple Inc.",
            price = 98.0,
            intraday = listOf(PricePoint(10, 98.0), PricePoint(20, 99.0)),
        )

        val result = provider.lightQuote("AAPL", "Apple Inc.", previous)

        val quote = (result as ProviderResult.Success).value
        assertEquals(100.0, quote.price, 0.0)
        assertEquals(99.0, quote.previousClose!!, 0.0)
        // The single daily bar must not replace the cached multi-point intraday series.
        assertEquals(previous.intraday, quote.intraday)
        assertNull(quote.dayChart)
        assertEquals(1, urls.size)
        assertTrue("range=1d" in urls.single())
        assertTrue("interval=1d" in urls.single())
    }

    @Test(timeout = 5_000)
    fun overlappingChartCallersShareTheParsedResponse() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val client = provider {
            calls.incrementAndGet()
            started.complete(Unit)
            release.await()
            YahooClient.Response(200, """{"chart":{"result":[{"meta":{"regularMarketPrice":100}}]}}""")
        }.client
        val first = async(start = CoroutineStart.UNDISPATCHED) { client.chart("AAPL", "1d", "5m", true) }
        started.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) { client.chart("AAPL", "1d", "5m", true) }
        release.complete(Unit)

        assertSame(first.await(), second.await())
        assertEquals(1, calls.get())
    }

    @Test
    fun hugeRetryAfterIsClampedToTheSharedCap() {
        assertEquals(3_600_000L, YahooClient.parseRetryAfter("999999999999999999", clock.get())!!)
        val farDate = DateTimeFormatter.RFC_1123_DATE_TIME.format(
            ZonedDateTime.ofInstant(Instant.parse("2030-01-01T00:00:00Z"), ZoneOffset.UTC),
        )
        assertEquals(3_600_000L, YahooClient.parseRetryAfter(farDate, clock.get())!!)
    }

    @Test(timeout = 5_000)
    fun hugeRetryAfterDoesNotFreezeLaterFetchesPastTheCap() = runBlocking {
        val calls = AtomicInteger()
        val provider = provider {
            if (calls.incrementAndGet() == 1) YahooClient.Response(429, retryAfter = "999999999999") else ok
        }
        assertEquals(ProviderResult.Failure(ProviderError.RateLimited(3_600_000L)), provider.search("first"))
        clock.addAndGet(3_600_000L)
        assertTrue(provider.search("second") is ProviderResult.Success)
        assertEquals(2, calls.get())
    }

    @Test(timeout = 5_000)
    fun unexpectedProviderFailureBecomesUnavailableInsteadOfEscaping() = runBlocking {
        val provider = provider { throw IllegalStateException("unexpected") }
        assertEquals(ProviderResult.Failure(ProviderError.Unavailable), provider.search("test"))
    }

    @Test(timeout = 5_000)
    fun cancellationIsRethrownInsteadOfBecomingAnUnavailableFailure() = runBlocking {
        val provider = provider { throw CancellationException("cancelled") }
        var caught: CancellationException? = null
        try {
            provider.search("test")
        } catch (e: CancellationException) {
            caught = e
        }
        assertEquals("cancelled", caught?.message)
    }

    @Test(timeout = 5_000)
    fun chartErrorBlocksMapToTheSharedFailures() = runBlocking {
        val notFound = provider {
            YahooClient.Response(200, """{"chart":{"result":null,"error":{"code":"Not Found","description":"No data"}}}""")
        }
        assertEquals(ProviderResult.Failure(ProviderError.NotFound), notFound.recurringIntraday("X", ChartRange.D1))
        val unavailable = provider {
            YahooClient.Response(200, """{"chart":{"result":null,"error":{"code":"Internal","description":"Oops"}}}""")
        }
        assertEquals(ProviderResult.Failure(ProviderError.Unavailable), unavailable.recurringIntraday("X", ChartRange.D1))
    }

    private fun barsChart(count: Int, startSec: Long): String {
        val times = (0 until count).joinToString(",") { (startSec + it * 86_400L).toString() }
        val closes = List(count) { "100.0" }.joinToString(",")
        return """{"chart":{"result":[{"meta":{"symbol":"AAPL","currency":"USD"},"timestamp":[$times],"indicators":{"quote":[{"close":[$closes]}]}}],"error":null}}"""
    }

    @Test(timeout = 15_000)
    fun portfolioHistoryUsesTheEarliestDateWindowAndCapsRetainedBars() = runBlocking {
        val urls = mutableListOf<String>()
        val bars = YahooClient.MAX_HISTORY_POINTS + 50
        val startSec = 1_000_000_000L
        val provider = provider { url ->
            urls += url
            YahooClient.Response(200, barsChart(bars, startSec))
        }
        val from = Instant.parse("2010-01-01T00:00:00Z").toEpochMilli()
        val result = provider.dailySeries("AAPL", from) as ProviderResult.Success
        val url = urls.single()
        assertTrue(url, url.contains("period1=${from / 1000}"))
        assertTrue(url, url.contains("period2=${clock.get() / 1000}"))
        assertFalse(url, url.contains("range=max"))
        assertEquals(YahooClient.MAX_HISTORY_POINTS, result.value.bars.size)
        assertEquals((startSec + (bars - 1) * 86_400L) * 1000L, result.value.bars.last().time)
    }

    @Test(timeout = 5_000)
    fun sparkChunksSymbolsIntoRequestsOfAtMostTwenty() = runBlocking {
        val urls = mutableListOf<String>()
        val provider = provider { url ->
            urls += url
            val symbols = url.substringAfter("symbols=").substringBefore('&').split(',')
            val results = symbols.joinToString(",") { s ->
                """{"symbol":"$s","response":[{"meta":{"symbol":"$s","regularMarketPrice":10.0}}]}"""
            }
            YahooClient.Response(200, """{"spark":{"result":[$results]}}""")
        }
        val symbols = (1..45).map { "S$it" }
        val quotes = provider.client.spark(symbols)
        assertEquals(3, urls.size)
        assertTrue(urls.all { "v8/finance/spark?" in it })
        assertEquals(
            listOf(20, 20, 5),
            urls.map { it.substringAfter("symbols=").substringBefore('&').split(',').size },
        )
        assertEquals(symbols.toSet(), quotes.keys)
    }

    @Test(timeout = 5_000)
    fun batchedQuotesMergeSparkPriceIntoPreviousNameAndDayRange() = runBlocking {
        val provider = provider { url ->
            assertTrue(url, "v8/finance/spark?" in url)
            YahooClient.Response(
                200,
                """{"spark":{"result":[
                    {"symbol":"AAPL","response":[{"meta":{"symbol":"AAPL","regularMarketPrice":105.0,
                        "chartPreviousClose":102.0,"regularMarketTime":1793000000,"currency":"USD"}}]}
                ]}}""",
            )
        }
        val previous = Quote(
            "AAPL", name = "Apple", price = 100.0, previousClose = 99.0, dayHigh = 110.0, dayLow = 90.0,
            currency = "EUR", marketTime = 1_790_000_000_000L, fetchedAt = 1L,
        )
        val result = provider.quotes(listOf("AAPL"), mapOf("AAPL" to previous)).getValue("AAPL")
        val quote = (result as ProviderResult.Success).value
        assertEquals(105.0, quote.price, 1e-9)
        assertEquals(99.0, quote.previousClose!!, 1e-9)
        assertEquals("Apple", quote.name)
        assertEquals(110.0, quote.dayHigh!!, 1e-9)
        assertEquals(90.0, quote.dayLow!!, 1e-9)
        assertEquals("USD", quote.currency)
        assertEquals(1_793_000_000_000L, quote.marketTime)
        assertEquals(clock.get(), quote.fetchedAt)
    }

    @Test(timeout = 5_000)
    fun batchedQuotesFallBackToChartWhenSparkFails() = runBlocking {
        val urls = mutableListOf<String>()
        val provider = provider { url ->
            urls += url
            if ("v8/finance/spark?" in url) throw IOException("spark unavailable")
            YahooClient.Response(
                200,
                """{"chart":{"result":[{"meta":{"symbol":"AAPL","regularMarketPrice":111.0,
                    "previousClose":110.0,"currency":"USD","instrumentType":"MUTUALFUND"}}],"error":null}}""",
            )
        }
        val result = provider.quotes(listOf("AAPL"), emptyMap()).getValue("AAPL")
        assertEquals(111.0, (result as ProviderResult.Success).value.price, 1e-9)
        assertTrue(urls.any { "v8/finance/spark?" in it })
        assertTrue(urls.any { "v8/finance/chart/AAPL" in it })
    }

    @Test(timeout = 5_000)
    fun batchedQuotesOnlyFallBackToChartsForSymbolsMissingFromSpark() = runBlocking {
        val urls = mutableListOf<String>()
        val provider = provider { url ->
            urls += url
            if ("v8/finance/spark?" in url) {
                YahooClient.Response(
                    200,
                    """{"spark":{"result":[
                        {"symbol":"AAPL","response":[{"meta":{"symbol":"AAPL","regularMarketPrice":105.0,"currency":"USD"}}]}
                    ]}}""",
                )
            } else {
                YahooClient.Response(
                    200,
                    """{"chart":{"result":[{"meta":{"symbol":"MSFT","regularMarketPrice":222.0,
                        "currency":"USD","instrumentType":"MUTUALFUND"}}],"error":null}}""",
                )
            }
        }
        val result = provider.quotes(listOf("AAPL", "MSFT"), emptyMap())
        assertEquals(105.0, (result.getValue("AAPL") as ProviderResult.Success).value.price, 1e-9)
        assertEquals(222.0, (result.getValue("MSFT") as ProviderResult.Success).value.price, 1e-9)
        assertEquals(1, urls.count { "v8/finance/spark?" in it })
        assertEquals(1, urls.count { "v8/finance/chart/MSFT" in it })
        assertTrue(urls.none { "v8/finance/chart/AAPL" in it })
    }

    @Test(timeout = 5_000)
    fun newSparkQuoteUsesRequestedWatchlistName() = runBlocking {
        val provider = provider { _ ->
            YahooClient.Response(200, """{"spark":{"result":[
                {"symbol":"AAPL","response":[{"meta":{"regularMarketPrice":105.0}}]}
            ]}}""")
        }
        val result = provider.quotesWithNames(listOf("AAPL"), emptyMap(), mapOf("AAPL" to "My Apple"))
        val quote = (result.getValue("AAPL") as ProviderResult.Success).value
        assertEquals("My Apple", quote.name)
    }

    @Test(timeout = 5_000)
    fun portfolioHistoryWithoutAnEarliestDateKeepsTheFullRange() = runBlocking {
        val urls = mutableListOf<String>()
        val provider = provider { url ->
            urls += url
            YahooClient.Response(
                200,
                """{"chart":{"result":[{"meta":{"symbol":"AAPL"},"timestamp":[1000000,1086400],"indicators":{"quote":[{"close":[1.0,2.0]}]}}]}}""",
            )
        }
        val result = provider.dailySeries("AAPL") as ProviderResult.Success
        val url = urls.single()
        assertTrue(url, "range=max" in url)
        assertFalse(url, "period1=" in url)
        assertFalse(url, "period2=" in url)
        assertEquals(listOf(1_000_000_000L, 1_086_400_000L), result.value.bars.map { it.time })
        assertEquals(listOf(1.0, 2.0), result.value.bars.map { it.close })
    }
}
