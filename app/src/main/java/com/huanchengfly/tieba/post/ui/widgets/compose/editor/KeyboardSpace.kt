package com.huanchengfly.tieba.post.ui.widgets.compose.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The room under an editor that the keyboard, or a panel shown in its place, takes up.
 *
 * It is reserved before the keyboard moves, so the editor goes straight to its final position
 * instead of following the keyboard, and stays there when keyboard and panel replace each other.
 * All sizes are in pixels and include the navigation bar.
 */
@Stable
class KeyboardSpace(
    keyboardHeight: Int,
    private val minPanelHeight: Int,
    waitForKeyboard: Boolean,
) {
    var keyboardHeight by mutableIntStateOf(keyboardHeight)
        private set

    /** Room kept free no matter where the keyboard is. */
    var reserved by mutableIntStateOf(if (waitForKeyboard) keyboardHeight else 0)
        private set

    /** The keyboard was asked for and is not completely visible yet. */
    var isWaiting by mutableStateOf(waitForKeyboard)
        private set

    /** Follows [reserved] without jumping. */
    internal val animatedReserved = Animatable(reserved.toFloat())

    /** Height of the keyboard or the navigation bar, whichever is higher. */
    internal var insetHeight: (Density) -> Int = { 0 }

    private var keyboardTarget by mutableIntStateOf(0)

    /** The keyboard or a panel is open or about to open. */
    val isInUse: Boolean
        get() = reserved > 0 || keyboardTarget > 0

    /** The height [KeyboardSpaceBox] has right now. */
    internal fun height(density: Density): Int =
        max(animatedReserved.value.roundToInt(), insetHeight(density))

    fun showPanel() {
        isWaiting = false
        reserved = max(keyboardHeight, minPanelHeight)
    }

    fun waitForKeyboard() {
        isWaiting = true
        reserved = keyboardHeight
    }

    fun release() {
        isWaiting = false
        reserved = 0
    }

    /**
     * @param current height of the keyboard right now
     * @param target height it is moving to, 0 while it hides
     */
    fun onKeyboardChange(current: Int, target: Int) {
        keyboardTarget = target
        if (target <= 0) return
        keyboardHeight = target
        if (isWaiting) {
            // From here on the visible keyboard itself holds the editor up
            if (current >= target) release() else reserved = target
        }
    }
}

@Composable
fun rememberKeyboardSpace(waitForKeyboard: Boolean): KeyboardSpace {
    val context = LocalContext.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val navigationBars = WindowInsets.navigationBars
    return remember {
        KeyboardSpace(
            keyboardHeight = context.appPreferences.imeHeight,
            minPanelHeight = with(density) { MinPanelHeight.roundToPx() },
            waitForKeyboard = waitForKeyboard
        ).apply {
            insetHeight = { max(ime.getBottom(it), navigationBars.getBottom(it)) }
        }
    }
}

/** Fills [space]; [content] is the panel shown in place of the keyboard. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardSpaceBox(
    space: KeyboardSpace,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val imeTarget = WindowInsets.imeAnimationTarget
    val reserved = space.animatedReserved

    LaunchedEffect(space, ime, imeTarget, density) {
        snapshotFlow { ime.getBottom(density) to imeTarget.getBottom(density) }
            .collect { (current, target) ->
                space.onKeyboardChange(current, target)
                if (target > 0 && context.appPreferences.imeHeight != target) {
                    context.appPreferences.imeHeight = target
                }
            }
    }
    LaunchedEffect(space, space.reserved) {
        val target = space.reserved.toFloat()
        // Next to a visible keyboard the room must be there at once, or the editor would dip
        if (ime.getBottom(density) > 0) reserved.snapTo(target) else reserved.animateTo(target)
    }
    LaunchedEffect(space, space.isWaiting) {
        if (space.isWaiting) {
            // With a hardware keyboard nothing may show up
            delay(KeyboardTimeoutMillis)
            if (imeTarget.getBottom(density) == 0) space.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val height = space.height(this)
                    .coerceIn(constraints.minHeight, constraints.maxHeight)
                val placeable = measurable.measure(
                    constraints.copy(minHeight = height, maxHeight = height)
                )
                layout(placeable.width, height) { placeable.place(0, 0) }
            },
        content = content
    )
}

private val MinPanelHeight = 240.dp
private const val KeyboardTimeoutMillis = 1000L
