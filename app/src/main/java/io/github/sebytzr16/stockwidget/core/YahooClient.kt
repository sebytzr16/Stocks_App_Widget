package io.github.sebytzr16.stockwidget.core

import io.github.sebytzr16.stockwidget.core.news.NewsRss
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.time.DateTimeException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

/** Keyless Yahoo Finance endpoints over HttpURLConnection. */
class YahooClient internal constructor(
    private val userAgent: String,
    private val now: () -> Long,
    private val sleep: suspend (Long) -> Unit,
    private val jitter: (Long) -> Long,
    private val transport: (suspend (String) -> Response)?,
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
    private val bodyDeadlineMs: Long = BODY_DEADLINE_MS,
    private val maxBodyBytes: Int = MAX_BODY_BYTES,
) {
    constructor(userAgent: String = USER_AGENT) : this(
        userAgent, System::currentTimeMillis, { delay(it) }, { Random.nextLong(it / 2 + 1) }, null,
    )

    internal data class Response(
        val code: Int,
        val body: String = "",
        val retryAfter: String? = null,
        /** Raw Set-Cookie headers, as sent by the cookie endpoint. */
        val setCookies: List<String> = emptyList(),
        val location: String? = null,
    )

    internal class RateLimited(val retryAfterMs: Long) : IOException("Yahoo Finance is temporarily rate limiting requests")
    internal class NotFound : IOException("Yahoo Finance could not find this data")

    // An individual caller can cancel its wait without interrupting other waiters.
    private val calls = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val inFlight = HashMap<String, Deferred<String>>()
    private val chartsInFlight = HashMap<String, Deferred<YahooParser.Chart>>()
    private val portfolioChartsInFlight = HashMap<String, Deferred<Pair<Long, YahooParser.Chart>>>()
    private val portfolioHistoryRequests = Semaphore(6)
    private var cooldownUntil = 0L

    /**
     * Transport for requests that carry a Cookie header; it also sees the header, so tests can
     * check the cookie/crumb flow. Null means the real HTTP path.
     */
    internal var cookieTransport: (suspend (String, String?) -> Response)? = null

    suspend fun chart(
        symbol: String,
        range: String,
        interval: String,
        prePost: Boolean,
        /** Yahoo's `events` filter, e.g. "div|split"; null leaves it out. */
        events: String? = null,
    ): YahooParser.Chart {
        val path = "v8/finance/chart/${enc(symbol)}?range=$range&interval=$interval&includePrePost=$prePost" +
            (events?.let { "&events=${enc(it)}" } ?: "")
        return sharedCall(chartsInFlight, path) { YahooParser.parseChart(perform(path).body) }
    }

    /**
     * Batched live quotes from Yahoo's spark endpoint. Symbols are URL-encoded individually and
     * split into requests of at most [SPARK_MAX_SYMBOLS], sharing the normal host/cooldown path.
     */
    suspend fun spark(symbols: List<String>): Map<String, YahooParser.SparkQuote> {
        val wanted = symbols.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (wanted.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, YahooParser.SparkQuote>()
        for (chunk in wanted.chunked(SPARK_MAX_SYMBOLS)) {
            val list = chunk.joinToString(",") { enc(it) }
            val body = get("v8/finance/spark?symbols=$list&range=1d&interval=5m")
            out += withContext(Dispatchers.Default) { YahooParser.parseSpark(body) }
        }
        return out
    }

    internal suspend fun dailyHistory(symbol: String, from: Long, until: Long): YahooParser.Chart {
        val body = get("v8/finance/chart/${enc(symbol)}?period1=${from / 1000}&period2=${until / 1000}&interval=1d&includePrePost=false")
        return withContext(Dispatchers.Default) { YahooParser.parseChart(body) }
    }

    /**
     * Daily bars for the portfolio ledger, starting at [from] (epoch millis). A non-zero [from]
     * bounds the download to the ledger's earliest transaction instead of the symbol's full
     * history; zero keeps Yahoo's full range. The retained bars are capped as a response guard.
     */
    internal suspend fun portfolioDailyHistory(symbol: String, from: Long = 0L): Pair<Long, YahooParser.Chart> {
        val requestedAt = now()
        val window = if (from > 0L) "period1=${from / 1000}&period2=${requestedAt / 1000}" else "range=max"
        val path = "v8/finance/chart/${enc(symbol)}?$window&interval=1d&includePrePost=false&events=split"
        return sharedCall(portfolioChartsInFlight, path) {
            portfolioHistoryRequests.withPermit {
                // Timestamp when the request actually starts, after any wait on the permit or cooldown.
                val sampledAt = now()
                val chart = YahooParser.parseChart(perform(path).body)
                sampledAt to chart.copy(bars = chart.bars.takeLast(MAX_HISTORY_POINTS))
            }
        }
    }

    suspend fun search(query: String): List<SearchResult> {
        val body = get("v1/finance/search?q=${enc(query)}&quotesCount=12&newsCount=0&listsCount=0")
        return withContext(Dispatchers.Default) { YahooParser.parseSearch(body) }
    }

    suspend fun news(symbol: String): List<NewsItem> {
        val body = get("v1/finance/search?q=${enc(symbol)}&quotesCount=0&newsCount=8&listsCount=0")
        return withContext(Dispatchers.Default) { YahooParser.parseNews(body) }
    }

    /** Yahoo's keyless RSS headline feed for one symbol; a broader second news source. */
    suspend fun newsRss(symbol: String): List<NewsItem> {
        val body = get("rss/2.0/headline?s=${enc(symbol)}&region=US&lang=en-US", RSS_HOSTS)
        return withContext(Dispatchers.Default) { NewsRss.parse(body) }
    }

    /** A predefined screener (gainers, losers, most active); keyless, no crumb. */
    suspend fun screener(id: String, region: String, count: Int = 25): String =
        get("v1/finance/screener/predefined/saved?scrIds=${enc(id)}&count=$count&region=${enc(region)}")

    /** Yahoo's provider-defined trending symbols for a region; keyless, no crumb. */
    suspend fun trending(region: String): String = get("v1/finance/trending/${enc(region)}")

    private suspend fun get(path: String, hosts: List<String> = HOSTS): String {
        return sharedCall(inFlight, hosts.first() + path) {
            // Feed hosts are addressed absolutely.
            perform(if (hosts == HOSTS) path else hosts.first() + path).body
        }
    }

    private suspend fun <T> sharedCall(
        pending: MutableMap<String, Deferred<T>>,
        key: String,
        fetch: suspend () -> T,
    ): T {
        val call = synchronized(lock) {
            pending[key] ?: calls.async(start = CoroutineStart.LAZY) { fetch() }.also { request ->
                pending[key] = request
                request.invokeOnCompletion {
                    synchronized(lock) { pending.remove(key, request) }
                }
            }
        }
        return call.await()
    }

    /**
     * A GET to an absolute URL with an optional Cookie header, for the cookie/crumb flow.
     * It shares the cooldown and backoff budget, and returns any HTTP status to the caller:
     * the cookie endpoint answers 404 on success, and 401/403 mean "fetch a fresh crumb".
     */
    internal suspend fun cookieGet(url: String, cookie: String? = null): Response {
        if (!isCredentialUrl(url)) throw IOException("Invalid Yahoo credential endpoint")
        return perform(url, cookie, returnStatus = true)
    }

    /** The gated v10 quoteSummary payload; the caller supplies a cached cookie and crumb. */
    internal suspend fun quoteSummary(symbol: String, modules: String, cookie: String, crumb: String): Response =
        perform("v10/finance/quoteSummary/${enc(symbol)}?modules=$modules&crumb=${enc(crumb)}", cookie, returnStatus = true)

    private suspend fun perform(path: String, cookie: String? = null, returnStatus: Boolean = false): Response {
        // Cookie endpoints live on other hosts; only the quote paths rotate between query1/query2.
        val absolute = path.startsWith("https://", ignoreCase = true)
        var host = 0
        var retryingLimit = false
        for (attempt in 0 until MAX_ATTEMPTS) {
            var remaining = cooldownRemaining()
            while (remaining > 0L) {
                if (remaining > MAX_INLINE_WAIT_MS) throw RateLimited(remaining)
                sleep(remaining)
                remaining = cooldownRemaining()
            }

            val url = if (absolute) path else HOSTS[host] + path
            val response = try {
                if (returnStatus) sendCredentialed(url, cookie) else send(url, cookie, credentialed = false)
            } catch (e: IOException) {
                if (retryingLimit || returnStatus || absolute || host == HOSTS.lastIndex || attempt == MAX_ATTEMPTS - 1) throw e
                host++
                continue
            }
            when (response.code) {
                in 200..299 -> return response
                404 -> if (returnStatus) return response else throw NotFound()
                429, 503 -> {
                    retryingLimit = true
                    val base = 500L shl attempt
                    val time = now()
                    // A hostile or broken Retry-After must not freeze every later fetch until restart.
                    val wait = maxOf(base + jitter(base), parseRetryAfter(response.retryAfter, time) ?: 0L)
                        .coerceAtMost(MAX_COOLDOWN_MS)
                    synchronized(lock) {
                        cooldownUntil = maxOf(cooldownUntil, time + wait.coerceAtMost(Long.MAX_VALUE - time))
                    }
                    if (attempt == MAX_ATTEMPTS - 1) {
                        if (returnStatus) return response
                        throw RateLimited(cooldownRemaining())
                    }
                }
                else -> {
                    if (returnStatus) return response
                    if (retryingLimit || host == HOSTS.lastIndex || attempt == MAX_ATTEMPTS - 1) {
                        throw IOException("HTTP ${response.code}")
                    }
                    host++
                }
            }
        }
        error("Request attempts exhausted")
    }

    private fun cooldownRemaining(): Long = synchronized(lock) { (cooldownUntil - now()).coerceAtLeast(0L) }

    private suspend fun sendCredentialed(initial: String, cookie: String?): Response {
        var url = initial
        val cookies = mutableListOf<String>()
        repeat(MAX_CREDENTIAL_REDIRECTS + 1) { hop ->
            if (!isCredentialUrl(url)) throw IOException("Invalid Yahoo credential endpoint")
            val response = send(url, cookie, credentialed = true)
            if (response.code !in REDIRECT_CODES) {
                return if (cookies.isEmpty()) response else response.copy(setCookies = cookies + response.setCookies)
            }
            if (hop == MAX_CREDENTIAL_REDIRECTS) throw IOException("Too many Yahoo credential redirects")
            val location = response.location ?: throw IOException("Missing Yahoo credential redirect")
            url = try {
                URI(url).resolve(location).toString()
            } catch (_: IllegalArgumentException) {
                throw IOException("Invalid Yahoo credential redirect")
            }
            cookies += response.setCookies
        }
        error("Redirect attempts exhausted")
    }

    private suspend fun send(url: String, cookie: String?, credentialed: Boolean): Response {
        if (cookie != null) cookieTransport?.let { return it(url, cookie) }
        return transport?.invoke(url) ?: cookieTransport?.invoke(url, cookie) ?: withContext(Dispatchers.IO) { fetch(url, cookie, credentialed) }
    }

    internal fun fetch(url: String, cookie: String?, credentialed: Boolean): Response {
        val conn = URI(url).toURL().openConnection() as HttpURLConnection
        if (credentialed) {
            conn.instanceFollowRedirects = false
            conn.useCaches = false
        }
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = minOf(readTimeoutMs.toLong(), bodyDeadlineMs.coerceAtLeast(1L))
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept", ACCEPT)
        if (credentialed && cookie != null) conn.setRequestProperty("Cookie", cookie)
        var stream: InputStream? = null
        var reusable = false
        try {
            val code = conn.responseCode
            val body = if (code in 200..299) {
                val input = conn.inputStream
                stream = input
                readBody(input)
            } else ""
            // The cookie endpoint answers with Set-Cookie on a 404; keep the raw values.
            val cookies = conn.headerFields.entries
                .filter { it.key?.equals("Set-Cookie", ignoreCase = true) == true }
                .flatMap { it.value.orEmpty() }
            reusable = code in 200..299
            return Response(code, body, conn.getHeaderField("Retry-After"), cookies, conn.getHeaderField("Location"))
        } finally {
            try {
                stream?.close()
            } catch (_: IOException) {
                // A failed stream close is followed by disconnect() for an unfinished response.
            }
            // A fully read 2xx stream is already back in the keep-alive pool; only a failed,
            // partial or non-2xx response is torn down here.
            if (!reusable) conn.disconnect()
        }
    }

    /**
     * Reads a body in bounded chunks: an oversized response is refused instead of buffered
     * whole, and a response that stops producing bytes for [bodyDeadlineMs] is aborted. A slow
     * but progressing transfer may run longer than [bodyDeadlineMs] while chunks keep arriving;
     * the socket read timeout also bounds each individual read.
     */
    private fun readBody(input: InputStream): String {
        var deadline = System.nanoTime() + bodyDeadlineMs * 1_000_000L
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(READ_CHUNK_BYTES)
        while (true) {
            if (System.nanoTime() - deadline > 0L) throw IOException("Yahoo response body timed out")
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() > maxBodyBytes - read) throw IOException("Yahoo response body is too large")
            out.write(buffer, 0, read)
            if (read > 0) deadline = System.nanoTime() + bodyDeadlineMs * 1_000_000L
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    companion object {
        private val HOSTS = listOf("https://query1.finance.yahoo.com/", "https://query2.finance.yahoo.com/")
        private val CREDENTIAL_HOSTS = setOf("fc.yahoo.com", "query1.finance.yahoo.com", "query2.finance.yahoo.com")

        internal fun isCredentialUrl(url: String): Boolean =
            runCatching { URI(url) }.getOrNull()?.let {
                it.scheme.equals("https", ignoreCase = true) && it.host?.lowercase() in CREDENTIAL_HOSTS &&
                    it.rawUserInfo == null && (it.port == -1 || it.port == 443)
            } == true

        private val RSS_HOSTS = listOf("https://feeds.finance.yahoo.com/")
        private const val MAX_ATTEMPTS = 3
        private const val MAX_CREDENTIAL_REDIRECTS = 2
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        // Long cooldowns outlive the call so a refresh or WorkManager job can finish promptly.
        private const val MAX_INLINE_WAIT_MS = 5_000L
        // A hostile or absurd Retry-After must not stop every fetch for longer than this;
        // legitimate backoff of up to an hour is honored so a long 429 is not re-triggered.
        private const val MAX_COOLDOWN_MS = 60 * 60_000L
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val BODY_DEADLINE_MS = 20_000L
        private const val MAX_BODY_BYTES = 8 * 1024 * 1024
        private const val READ_CHUNK_BYTES = 16 * 1024
        // ~80 years of daily bars; only a response guard, a bounded window stays far below it.
        internal const val MAX_HISTORY_POINTS = 20_000
        internal const val SPARK_MAX_SYMBOLS = 20
        // The crumb endpoint answers plain text and refuses an Accept header that excludes it
        // (406), so JSON is preferred rather than the only acceptable type.
        private const val ACCEPT = "application/json, */*"

        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0 Safari/537.36"

        internal fun parseRetryAfter(header: String?, now: Long): Long? {
            val value = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (value.all { it in '0'..'9' }) {
                // A numeric value too large for Long is still a valid backoff request: clamp it.
                val seconds = value.toLongOrNull() ?: return MAX_COOLDOWN_MS
                return seconds.coerceAtMost(MAX_COOLDOWN_MS / 1000L) * 1000L
            }
            return try {
                val until = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
                (until - now).coerceIn(0L, MAX_COOLDOWN_MS)
            } catch (_: DateTimeException) {
                null
            } catch (_: ArithmeticException) {
                MAX_COOLDOWN_MS
            }
        }

        private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
    }
}
