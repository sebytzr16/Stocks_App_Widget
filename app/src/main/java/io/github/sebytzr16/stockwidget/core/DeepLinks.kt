package io.github.sebytzr16.stockwidget.core

import java.util.Locale

/**
 * The public stockwidget://symbol/<ticker> link an external app or browser can open. Only a
 * plain ticker is accepted, so a crafted link cannot reach anything but an existing stock.
 */
object DeepLinks {
    const val SCHEME = "stockwidget"
    const val HOST = "symbol"
    const val MAX_SYMBOL_LENGTH = 20

    private val allowed = Regex("[A-Za-z0-9.\\-^=]+")
    private val shareText = Regex("^([A-Za-z0-9.\\-^=]{1,20})\\s+is\\s+at\\s+")
    private val cashtag = Regex("(?<![A-Za-z0-9])\\$([A-Za-z^][A-Za-z0-9.\\-^=]{0,19})(?![A-Za-z0-9.\\-^=])")
    private val quotePath = Regex("/(?:quote|symbol)/([A-Za-z0-9.\\-^=]{1,20})(?:[/?#]|$)", RegexOption.IGNORE_CASE)
    private val upperToken = Regex("^([A-Z][A-Z0-9.\\-^=]{1,19})(?:\\s|$|:)")

    /** Letters, digits, . - ^ = only, at most [MAX_SYMBOL_LENGTH] characters, never empty. */
    fun isValidSymbol(symbol: String): Boolean =
        symbol.length in 1..MAX_SYMBOL_LENGTH && allowed.matches(symbol)

    /** True when a parsed link's scheme and host identify a stock detail link. */
    fun isSymbolLink(scheme: String?, host: String?): Boolean =
        scheme.equals(SCHEME, ignoreCase = true) && host.equals(HOST, ignoreCase = true)

    /**
     * The ticker in text shared to the app: a bare symbol, a Yahoo quote URL, a $cashtag, the
     * app's own "AAPL is at ..." share line, or a leading uppercase ticker token. Null when no
     * plausible symbol is found.
     */
    fun tickerFromSharedText(text: String?): String? {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (!trimmed.any(Char::isWhitespace)) normalizeSymbol(trimmed)?.let { return it }
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            quotePath.find(trimmed)?.groupValues?.get(1)?.let { normalizeSymbol(it)?.let { symbol -> return symbol } }
        }
        cashtag.find(trimmed)?.groupValues?.get(1)?.let { normalizeSymbol(it)?.let { symbol -> return symbol } }
        shareText.find(trimmed)?.groupValues?.get(1)?.let { normalizeSymbol(it)?.let { symbol -> return symbol } }
        upperToken.find(trimmed)?.groupValues?.get(1)?.let { normalizeSymbol(it)?.let { symbol -> return symbol } }
        return null
    }

    private fun normalizeSymbol(raw: String): String? =
        raw.trim().uppercase(Locale.ROOT).takeIf(::isValidSymbol)
}
