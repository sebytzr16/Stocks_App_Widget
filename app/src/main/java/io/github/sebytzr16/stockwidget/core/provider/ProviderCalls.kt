package io.github.sebytzr16.stockwidget.core.provider

import io.github.sebytzr16.stockwidget.core.YahooClient
import io.github.sebytzr16.stockwidget.core.YahooParser
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import java.io.IOException

/**
 * Runs one provider call and maps the shared failure set onto [ProviderResult.Failure]. Anything
 * unexpected becomes [ProviderError.Unavailable] so a malformed response cannot crash a caller;
 * cancellation is always rethrown.
 */
internal suspend fun <T> providerRequest(block: suspend () -> ProviderResult<T>): ProviderResult<T> = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: YahooClient.RateLimited) {
    ProviderResult.Failure(ProviderError.RateLimited(e.retryAfterMs))
} catch (_: YahooClient.NotFound) {
    ProviderResult.Failure(ProviderError.NotFound)
} catch (_: JSONException) {
    ProviderResult.Failure(ProviderError.Parse)
} catch (_: IOException) {
    ProviderResult.Failure(ProviderError.Network)
} catch (_: Exception) {
    ProviderResult.Failure(ProviderError.Unavailable)
}

/** Yahoo chart error block mapped onto the shared error set; null means the chart is usable. */
internal fun YahooParser.Chart.failure(): ProviderResult.Failure? = when {
    errorCode.equals("Not Found", ignoreCase = true) -> ProviderResult.Failure(ProviderError.NotFound)
    error != null -> ProviderResult.Failure(ProviderError.Unavailable)
    else -> null
}
