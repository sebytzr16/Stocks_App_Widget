package io.github.sebytzr16.stockwidget.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.sebytzr16.stockwidget.ui.theme.LocalPalette

/** Small line for list rows, spread across the full width with no baseline. */
@Composable
fun Sparkline(prices: List<Double>, up: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val color = if (up) palette.upLine else palette.downLine
    val baseColor = palette.text3
    Canvas(modifier) {
        drawPriceLine(
            prices = prices,
            positions = null,
            baseline = null,
            color = color,
            baseColor = baseColor,
            stroke = 1.75.dp,
            padX = 1.dp,
            padY = 3.dp,
            fillAlpha = 0.16f,
        )
    }
}

/** Maps series indices and prices to canvas coordinates; [positions] (0..1) override even spacing. */
class ChartLayout(
    private val left: Float,
    private val width: Float,
    private val top: Float,
    private val height: Float,
    private val count: Int,
    private val min: Double,
    private val max: Double,
    private val positions: List<Float>? = null,
) {
    fun x(i: Int): Float = if (positions != null) left + width * positions[i] else left + width * i / (count - 1).coerceAtLeast(1)
    fun y(v: Double): Float = (top + height * (1 - (v - min) / (max - min))).toFloat()
}

private fun DrawScope.drawPriceLine(
    prices: List<Double>,
    positions: List<Float>?,
    baseline: Double?,
    color: Color,
    baseColor: Color,
    stroke: Dp,
    padX: Dp,
    padY: Dp,
    fillAlpha: Float,
    dot: Boolean = true,
): ChartLayout? {
    if (prices.size < 2) {
        drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = stroke.toPx(), cap = StrokeCap.Round)
        return null
    }
    var min = prices.min()
    var max = prices.max()
    if (baseline != null && baseline > 0.0) {
        min = minOf(min, baseline)
        max = maxOf(max, baseline)
    }
    if (max - min < 1e-12) {
        max += 1.0
        min -= 1.0
    }
    val px = padX.toPx()
    val py = padY.toPx()
    val layout = ChartLayout(px, size.width - 2 * px, py, size.height - 2 * py, prices.size, min, max, positions?.takeIf { it.size == prices.size })

    if (baseline != null && baseline > 0.0) {
        val y = layout.y(baseline)
        drawLine(
            color = baseColor.copy(alpha = 0.6f),
            start = Offset(px, y),
            end = Offset(size.width - px, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
        )
    }
    val line = Path().apply {
        moveTo(layout.x(0), layout.y(prices[0]))
        for (i in 1 until prices.size) lineTo(layout.x(i), layout.y(prices[i]))
    }
    val area = Path().apply {
        addPath(line)
        lineTo(layout.x(prices.lastIndex), size.height)
        lineTo(layout.x(0), size.height)
        close()
    }
    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = fillAlpha), Color.Transparent)))
    drawPath(line, color, style = Stroke(width = stroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (dot) drawCircle(color, radius = stroke.toPx() * 1.4f, center = Offset(layout.x(prices.lastIndex), layout.y(prices.last())))
    return layout
}
