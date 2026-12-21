package io.github.sebytzr16.stockwidget.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

/**
 * The one allowlist for remote links: only absolute http/https URLs with a host may be opened.
 * Everything else (javascript:, file:, intent:, data:, custom schemes, relative paths) is refused.
 */
object SafeLinks {

    fun isWebUrl(url: String): Boolean {
        val text = url.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() || it.isISOControl() }) return false
        return try {
            val uri = URI(text)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: URISyntaxException) {
            false
        }
    }

    /** Opens [url] in a browser only when it passes [isWebUrl]; false when refused or no app handled it. */
    fun open(context: Context, url: String): Boolean {
        val text = url.trim()
        if (!isWebUrl(text)) return false
        return runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(text).normalizeScheme()).addCategory(Intent.CATEGORY_BROWSABLE)) }.isSuccess
    }
}
