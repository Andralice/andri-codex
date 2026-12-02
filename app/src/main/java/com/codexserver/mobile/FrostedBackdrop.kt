package com.codexserver.mobile

import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild

@Stable
internal class FrostedBackdropState(supported: Boolean) {
    val haze = HazeState()
    var enabled by mutableStateOf(supported)
        private set

    fun disable() { enabled = false }
}

@Composable
internal fun rememberFrostedBackdropState(allowContentCapture: Boolean = true): FrostedBackdropState {
    val view = LocalView.current
    return remember(view, allowContentCapture) {
        FrostedBackdropState(allowContentCapture && Build.VERSION.SDK_INT >= 31 && view.isHardwareAccelerated)
    }
}

/** Apply to the content only; FrostedBackdrop must be its sibling. */
internal fun Modifier.frostedSource(state: FrostedBackdropState): Modifier =
    if (state.enabled) haze(state.haze) else this

/** An empty decoration layer, so recovery cannot swallow errors from screen content. */
@Composable
internal fun FrostedBackdrop(state: FrostedBackdropState, color: Color, modifier: Modifier = Modifier) {
    val fallbackColor = color.copy(alpha = .90f)
    if (!state.enabled) {
        Box(modifier.background(fallbackColor))
        return
    }
    Box(modifier
        .drawWithContent {
            val canvas = drawContext.canvas.nativeCanvas
            val saved = canvas.save()
            var failed = false
            try {
                drawContent()
            } catch (error: RuntimeException) {
                // This layer contains only the optional effect, never title/buttons/messages.
                // Stop using both the capture and effect after a renderer rejects the effect.
                state.disable()
                failed = true
                Log.w("FrostedBackdrop", "Blur disabled: ${error.javaClass.simpleName}")
            } finally {
                canvas.restoreToCount(saved)
            }
            if (failed) drawRect(fallbackColor)
        }
        .hazeChild(state.haze, style = HazeStyle(
            backgroundColor = color,
            tints = listOf(HazeTint(color.copy(alpha = .48f))),
            blurRadius = 10.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(fallbackColor)
        )))
}
