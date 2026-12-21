package io.github.sebytzr16.stockwidget.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal fun pricePosition(price: Double, low: Double?, high: Double?): Float? {
    if (low == null || high == null || !low.isFinite() || !high.isFinite() || high <= low || !price.isFinite()) return null
    return ((price - low) / (high - low)).toFloat().coerceIn(0f, 1f)
}

/** A dot denotes a price, a vertical tick denotes a comparison baseline. */
@Composable
internal fun InsightBar(
    fraction: Float,
    color: Color,
    description: String,
    modifier: Modifier,
    baseline: Float? = null,
) {
    val track = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.height(8.dp).semantics { contentDescription = description }) {
        val radius = minOf(size.height / 2, size.width / 2)
        val length = size.width - radius * 2
        fun at(x: Float) = Offset(radius + x.coerceIn(0f, 1f) * length, center.y)
        drawLine(track.copy(alpha = 0.28f), at(0f), at(1f), radius, StrokeCap.Round)
        if (fraction > 0f) drawLine(color, at(0f), at(fraction), radius, StrokeCap.Round)
        if (baseline == null) {
            drawCircle(color, radius, at(fraction))
        } else {
            val x = at(baseline).x
            drawLine(track, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
        }
    }
}
