package io.github.sebytzr16.stockwidget.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * The app's shared motion tokens, so every animation uses the same durations, curves and springs.
 *
 * Pass `reduced = rememberReducedMotion()` to the spec builders: when the system's "remove
 * animations" setting is on (ANIMATOR_DURATION_SCALE == 0) they return an instant [snap].
 * Everything here is Compose-animation based, so it is frame-rate independent (60/90/120 Hz).
 *
 * Keep motion subtle: distances <= 16dp, scale <= 3%, 200-450ms for most changes.
 */
object Motion {
    // Durations (ms).
    const val Short = 200
    const val Medium = 450
    const val Long = 800
    const val ExtraLong = 1200

    // Material 3 easings.
    val Standard: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Press feedback scale (3% smaller). */
    const val PressedScale = 0.97f

    /** A tween on these tokens; instant when [reduced]. */
    fun <T> tween(
        durationMillis: Int = Medium,
        easing: Easing = Emphasized,
        delayMillis: Int = 0,
        reduced: Boolean = false,
    ): FiniteAnimationSpec<T> =
        if (reduced) snap() else tween(durationMillis, delayMillis, easing)

    /** Playful settle with a visible overshoot: toggles, selection pop. */
    fun <T> bouncy(reduced: Boolean = false): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = 0.6f, stiffness = 380f)

    /** Calm settle with almost no overshoot: indicators that slide between options. */
    fun <T> gentle(reduced: Boolean = false): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = 0.8f, stiffness = 300f)

    /** Fast and tight: press-in feedback. */
    fun <T> snappy(reduced: Boolean = false): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = 0.9f, stiffness = 1400f)
}
