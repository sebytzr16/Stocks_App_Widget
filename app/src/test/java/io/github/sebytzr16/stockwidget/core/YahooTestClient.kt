package io.github.sebytzr16.stockwidget.core

/**
 * Builds a [YahooClient] with the transport injected last, so tests can pass it as a trailing
 * suspend lambda even when production timeout/body-guard parameters follow it in the constructor.
 */
internal fun testYahooClient(
    now: () -> Long = System::currentTimeMillis,
    sleep: suspend (Long) -> Unit = {},
    jitter: (Long) -> Long = { 0L },
    transport: suspend (String) -> YahooClient.Response,
): YahooClient = YahooClient(YahooClient.USER_AGENT, now, sleep, jitter, transport)
