package io.github.sebytzr16.stockwidget.core

import org.json.JSONException

/**
 * Guards org.json parsing against payloads nested deeply enough to overflow the thread stack.
 * A cheap pre-scan rejects them before the recursive parser runs, and a StackOverflowError that
 * still escapes is reported as the JSONException every caller already handles.
 */
internal object JsonDepth {

    /** Deeper documents are not produced by this app or the services it reads. */
    const val MAX_DEPTH = 64

    fun check(json: String) {
        var depth = 0
        var inString = false
        var escaped = false
        for (c in json) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{', '[' -> {
                    depth++
                    if (depth > MAX_DEPTH) throw JSONException("JSON nesting is too deep")
                }
                '}', ']' -> if (depth > 0) depth--
            }
        }
    }

    fun <T> guard(json: String, block: () -> T): T {
        check(json)
        return try {
            block()
        } catch (_: StackOverflowError) {
            throw JSONException("JSON nesting is too deep")
        }
    }
}
