package io.github.sebytzr16.stockwidget.ui.components

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import io.github.sebytzr16.stockwidget.ui.theme.LocalPalette

/** Direction of a single price tick, used to colour the flash highlight. */
enum class PriceFlashDirection { UP, DOWN, NONE }

/** What a single price observation should do to the running flash. */
enum class PriceFlashAction {
    /** The tick does not change the flash; a running fade keeps going. */
    NONE,

    /** Start a fresh fade in the observation's direction. */
    START,

    /** Stop and clear the flash (first value, reset, null gap or reduced motion). */
    RESET,
}

/** Result of observing one price, including the next action for [rememberPriceFlash]. */
data class PriceFlashStep(val direction: PriceFlashDirection, val action: PriceFlashAction)

/**
 * Pure direction comparison for [rememberPriceFlash]. First values and unchanged or invalid
 * prices produce [PriceFlashDirection.NONE], so only a real tick flashes.
 */
object PriceFlashMath {

    fun direction(previous: Double?, current: Double?): PriceFlashDirection {
        if (previous == null || current == null) return PriceFlashDirection.NONE
        if (!previous.isFinite() || !current.isFinite()) return PriceFlashDirection.NONE
        return when {
            current > previous -> PriceFlashDirection.UP
            current < previous -> PriceFlashDirection.DOWN
            else -> PriceFlashDirection.NONE
        }
    }
}

/**
 * Pure state machine behind [rememberPriceFlash]: remembers the last accepted price for
 * [resetKey] and decides whether the next observation flashes. A null/invalid price clears the
 * baseline so the next real price is a fresh start, a new [resetKey] does the same, and reduced
 * motion still tracks prices without ever starting a fade.
 */
class PriceFlashTracker {
    private var hasKey = false
    private var key: Any? = null
    private var previous: Double? = null

    fun observe(price: Double?, resetKey: Any? = Unit, reducedMotion: Boolean = false): PriceFlashStep {
        val reset = !hasKey || key != resetKey
        if (reset) {
            hasKey = true
            key = resetKey
            previous = null
        }
        val next = price?.takeIf { it.isFinite() }
        if (next == null) {
            // A missing quote is not a tick: the next real price starts a fresh baseline.
            previous = null
            return PriceFlashStep(PriceFlashDirection.NONE, PriceFlashAction.RESET)
        }
        val dir = if (reducedMotion) PriceFlashDirection.NONE else PriceFlashMath.direction(previous, next)
        previous = next
        return when {
            reset || reducedMotion -> PriceFlashStep(PriceFlashDirection.NONE, PriceFlashAction.RESET)
            dir == PriceFlashDirection.NONE -> PriceFlashStep(PriceFlashDirection.NONE, PriceFlashAction.NONE)
            else -> PriceFlashStep(dir, PriceFlashAction.START)
        }
    }
}

private const val FLASH_DURATION_MS = 700
private const val FLASH_ALPHA = 0.25f

/** Whether the system's "remove animations" setting is on, provided once at the app root. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** The system's "remove animations" setting is on (ANIMATOR_DURATION_SCALE is zero). */
@Composable
fun rememberReducedMotion(): Boolean = LocalReducedMotion.current

/**
 * Observes the system's animator duration scale while composed, so one content observer serves
 * every price flash and ticker instead of each composable querying Settings.
 */
@Composable
fun rememberReducedMotionSetting(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read() = TickerMath.isReducedMotion(
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f),
    )
    var reduced by remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = read()
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        reduced = read()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

/**
 * State of a price tick highlight. The direction and alpha are read only from the draw phase
 * (see [priceFlashBackground]), so a fading flash never recomposes its row.
 */
class PriceFlash internal constructor(
    private val up: Color,
    private val down: Color,
    private val direction: () -> PriceFlashDirection,
    private val progress: () -> Float,
) {
    internal fun color(): Color {
        val dir = direction()
        if (dir == PriceFlashDirection.NONE) return Color.Transparent
        val value = progress()
        if (value <= 0f) return Color.Transparent
        val tint = if (dir == PriceFlashDirection.UP) up else down
        return tint.copy(alpha = FLASH_ALPHA * value)
    }
}

/**
 * Tracks the price ticks of [price], restarting when [resetKey] (e.g. the symbol) changes.
 * Apply the returned state with [priceFlashBackground]; the 700 ms fade runs entirely in the
 * draw phase, green while rising and red while falling, and the first price never flashes.
 */
@Composable
fun rememberPriceFlash(price: Double?, resetKey: Any? = Unit): PriceFlash {
    val palette = LocalPalette.current
    val reducedMotion = rememberReducedMotion()
    val flash = remember { Animatable(0f) }
    val tracker = remember { PriceFlashTracker() }
    val direction = remember { mutableStateOf(PriceFlashDirection.NONE) }
    LaunchedEffect(price, resetKey, reducedMotion) {
        val step = tracker.observe(price, resetKey, reducedMotion)
        when (step.action) {
            PriceFlashAction.NONE -> Unit
            PriceFlashAction.RESET -> {
                direction.value = PriceFlashDirection.NONE
                flash.snapTo(0f)
            }
            PriceFlashAction.START -> {
                direction.value = step.direction
                flash.snapTo(1f)
                flash.animateTo(0f, animationSpec = tween(durationMillis = FLASH_DURATION_MS, easing = LinearEasing))
            }
        }
    }
    return remember(palette, direction, flash) {
        PriceFlash(
            up = palette.up,
            down = palette.down,
            direction = { direction.value },
            progress = { flash.value },
        )
    }
}

/**
 * Draws the [flash] highlight behind the content with rounded corners. The animated values are
 * read inside [drawBehind], so only the draw phase invalidates on each animation frame.
 */
fun Modifier.priceFlashBackground(flash: PriceFlash, cornerRadius: Dp): Modifier = drawBehind {
    val color = flash.color()
    if (color.alpha <= 0f) return@drawBehind
    val radius = cornerRadius.toPx()
    drawRoundRect(color = color, cornerRadius = CornerRadius(radius, radius))
}
