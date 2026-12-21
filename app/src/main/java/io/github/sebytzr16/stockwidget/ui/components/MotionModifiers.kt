package io.github.sebytzr16.stockwidget.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.sebytzr16.stockwidget.ui.theme.Motion
import kotlinx.coroutines.delay

/**
 * Scales the content to 97% while pressed (snappy spring in, bouncy spring back). Pass the same
 * [interactionSource] given to `clickable`/`Button`. Click handlers own haptics so a long press never triggers a tap.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = Motion.PressedScale,
): Modifier {
    val reduced = rememberReducedMotion()
    var pressed by remember { mutableStateOf(false) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> pressed = true
                is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
            }
        }
    }
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) pressedScale else 1f,
        animationSpec = if (pressed) Motion.snappy(reduced) else Motion.bouncy(reduced),
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Fades the content in while it rises 12dp, staggered 40ms per [index] (capped at 12). Plays once
 * per screen visit: the state is saved with the screen, so scrolling a lazy item back into view
 * or rotating does not replay it. Reduced motion shows the content at once.
 */
@Composable
fun Modifier.appearOnce(index: Int = 0): Modifier {
    val reduced = rememberReducedMotion()
    var played by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (played || reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!played && !reduced) {
            delay(index.coerceIn(0, 12) * 40L)
            progress.animateTo(1f, Motion.tween(Motion.Medium, Motion.EmphasizedDecelerate))
        }
        played = true
    }
    val risePx = with(LocalDensity.current) { 12.dp.toPx() }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * risePx
    }
}

/** [AnimatedVisibility] with the app's defaults: fade plus a vertical expand, instant when reduced. */
@Composable
fun AppAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val reduced = rememberReducedMotion()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduced) EnterTransition.None else
            fadeIn(Motion.tween(Motion.Short, Motion.Standard)) + expandVertically(Motion.tween(Motion.Medium)),
        exit = if (reduced) ExitTransition.None else
            fadeOut(Motion.tween(Motion.Short, Motion.Standard)) + shrinkVertically(Motion.tween(Motion.Medium)),
        content = content,
    )
}

/** A [Crossfade] for swapping states (loading, content, error) with the app's timing. */
@Composable
fun <T> StateCrossfade(
    targetState: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val reduced = rememberReducedMotion()
    Crossfade(
        targetState = targetState,
        modifier = modifier,
        animationSpec = Motion.tween(Motion.Short, Motion.Standard, reduced = reduced),
        label = "stateCrossfade",
        content = content,
    )
}
