package io.github.sebytzr16.stockwidget.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

internal val LocalHapticsEnabled = staticCompositionLocalOf { true }

/**
 * The app's haptic vocabulary. Every call goes through View.performHapticFeedback without
 * FLAG_IGNORE_GLOBAL_SETTING, so the system's touch-feedback setting is respected.
 */
@Stable
class AppHaptics internal constructor(
    private val view: View,
    private val compose: HapticFeedback,
    private val enabled: State<Boolean>,
) {

    private fun perform(constant: Int) {
        if (enabled.value) view.performHapticFeedback(constant)
    }

    /** A light click for taps on buttons, chips and rows. */
    fun tap() = perform(
        if (Build.VERSION.SDK_INT >= 23) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.VIRTUAL_KEY,
    )

    /** A switch or checkbox changing state; API 34 has dedicated on and off effects. */
    fun toggle(on: Boolean = true) = perform(
        if (Build.VERSION.SDK_INT >= 34) {
            if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        },
    )

    /** A fine tick for stepping over discrete values while scrubbing or dragging. */
    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    /** A press-and-hold being recognised, e.g. the start of a chart scrub. */
    fun longPress() {
        if (enabled.value) compose.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /** An action succeeded. */
    fun confirm() = perform(
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK,
    )

    /** An action was refused; no effect before API 30. */
    fun reject() {
        if (Build.VERSION.SDK_INT >= 30) perform(HapticFeedbackConstants.REJECT)
    }
}

/** The shared [AppHaptics] for this composition. */
@Composable
fun rememberAppHaptics(): AppHaptics {
    val view = LocalView.current
    val compose = LocalHapticFeedback.current
    // Long-lived gesture handlers can retain the helper across preference changes.
    val enabled = rememberUpdatedState(LocalHapticsEnabled.current)
    return remember(view, compose) { AppHaptics(view, compose, enabled) }
}
