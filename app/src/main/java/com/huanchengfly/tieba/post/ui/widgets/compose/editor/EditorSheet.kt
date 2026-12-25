package com.huanchengfly.tieba.post.ui.widgets.compose.editor

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.ProvideContentColor
import com.huanchengfly.tieba.post.ui.widgets.compose.dialogs.getActivityWindow
import com.huanchengfly.tieba.post.ui.widgets.compose.dialogs.getDialogWindow
import com.huanchengfly.tieba.post.utils.ThemeUtil
import com.ramcosta.composedestinations.spec.DestinationStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Window for [HalfHeightEditorSheet] and [FittedEditorSheet]; the page below stays visible. */
object EditorSheetStyle : DestinationStyle.Dialog {
    override val properties: DialogProperties
        get() = DialogProperties(
            // Both are handled by the sheet, which slides out first
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
}

enum class EditorSheetValue { Hidden, Open, Full }

@Stable
class EditorSheetState internal constructor(private val scope: CoroutineScope) {
    internal val draggable = AnchoredDraggableState(EditorSheetValue.Hidden)

    /** 0 when the sheet is out of sight, 1 from the open position upwards. */
    internal val visibleFraction: Float
        get() {
            val offset = draggable.offset
            if (offset.isNaN()) return 0f
            val anchors = draggable.anchors
            val hidden = anchors.positionOf(EditorSheetValue.Hidden)
            val open = anchors.positionOf(restingValue)
            // Without a hidden position the sheet cannot leave
            if (hidden.isNaN() || open.isNaN() || hidden <= open) return 1f
            return ((hidden - offset) / (hidden - open)).coerceIn(0f, 1f)
        }

    /** How far a [FittedEditorSheet] is pulled up: 0 at its own height, 1 at full height. */
    internal val raisedFraction: Float
        get() {
            val offset = draggable.offset
            val full = draggable.anchors.positionOf(EditorSheetValue.Full)
            if (offset.isNaN() || full.isNaN() || full >= 0f) return 0f
            return (offset / full).coerceIn(0f, 1f)
        }

    /** Low windows only have room for the full height. */
    internal val restingValue: EditorSheetValue
        get() = if (draggable.anchors.hasPositionFor(EditorSheetValue.Open)) {
            EditorSheetValue.Open
        } else {
            EditorSheetValue.Full
        }

    fun expand() = moveTo(EditorSheetValue.Full)

    fun toggleFull() = moveTo(
        if (draggable.targetValue == EditorSheetValue.Full) restingValue else EditorSheetValue.Full
    )

    /** Slides the sheet out. The sheet reports when it is gone. */
    fun close() = moveTo(EditorSheetValue.Hidden)

    private fun moveTo(value: EditorSheetValue) {
        if (draggable.anchors.hasPositionFor(value) && draggable.targetValue != value) {
            scope.launch { draggable.animateTo(value) }
        }
    }

    /** Whether the sheet is in one of its positions, and not somewhere in between. */
    internal val isAtRest: Boolean
        get() {
            val offset = draggable.offset
            val closest = draggable.anchors.closestAnchor(offset) ?: return true
            return abs(offset - draggable.anchors.positionOf(closest)) < 0.5f
        }

    /** @return how far the sheet could follow */
    internal fun dragBy(delta: Float): Float {
        val offset = draggable.offset
        val anchors = draggable.anchors
        if (offset.isNaN() || anchors.size == 0) return 0f
        val distance =
            (offset + delta).coerceIn(anchors.minPosition(), anchors.maxPosition()) - offset
        if (distance == 0f) return 0f
        // Stops a running animation, which would pull the sheet away from the finger
        scope.launch(start = CoroutineStart.UNDISPATCHED) { draggable.anchoredDrag { } }
        return draggable.dispatchRawDelta(distance)
    }

    /** Moves on to the position the sheet was let go for. */
    internal fun settle(velocity: Float, minFlingVelocity: Float) {
        val target = draggable.anchors
            .valueAfterFling(draggable.offset, velocity, minFlingVelocity) ?: return
        scope.launch {
            draggable.anchoredDrag(target) { anchors, value ->
                val start = draggable.offset
                val end = anchors.positionOf(value)
                animate(
                    initialValue = start,
                    targetValue = end,
                    initialVelocity = velocity,
                    animationSpec = AnchoredDraggableDefaults.SnapAnimationSpec
                ) { offset, speed ->
                    // A fast fling must not shoot past the end
                    dragTo(offset.coerceIn(min(start, end), max(start, end)), speed)
                }
            }
        }
    }
}

/** A fast fling goes to the next position in its direction, anything else to the closest one. */
internal fun DraggableAnchors<EditorSheetValue>.valueAfterFling(
    offset: Float,
    velocity: Float,
    minFlingVelocity: Float,
): EditorSheetValue? =
    if (abs(velocity) >= minFlingVelocity) {
        closestAnchor(offset, searchUpwards = velocity > 0f)
    } else {
        closestAnchor(offset)
    }

@Composable
fun rememberEditorSheetState(): EditorSheetState {
    val scope = rememberCoroutineScope()
    return remember(scope) { EditorSheetState(scope) }
}

/**
 * For a list inside of the sheet: dragging it up raises the sheet before it scrolls, and dragging
 * it down lowers the sheet once the list is at its top.
 */
@Composable
fun rememberSheetScrollConnection(state: EditorSheetState): NestedScrollConnection {
    val minFlingVelocity = with(LocalDensity.current) { MinFlingVelocity.toPx() }
    return remember(state, minFlingVelocity) { SheetScrollConnection(state, minFlingVelocity) }
}

private class SheetScrollConnection(
    private val state: EditorSheetState,
    private val minFlingVelocity: Float,
) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && available.y < 0f) {
            Offset(0f, state.dragBy(available.y))
        } else {
            Offset.Zero
        }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset =
        if (source == NestedScrollSource.UserInput && available.y > 0f) {
            Offset(0f, state.dragBy(available.y))
        } else {
            Offset.Zero
        }

    // Only when the sheet was dragged: a list that is flung to its top must not lower it
    override suspend fun onPreFling(available: Velocity): Velocity {
        if (state.isAtRest) return Velocity.Zero
        state.settle(available.y, minFlingVelocity)
        return available
    }
}

/**
 * A sheet that opens at half height and covers the whole window once pulled up. Its content
 * always gets exactly the visible height.
 *
 * @param canClose while false the sheet can neither be dragged nor tapped away
 * @param onBack back press, or a tap next to the sheet
 * @param onClosed called once the sheet is out of sight
 * @param onLowered called when the sheet leaves its full height; the keyboard is hidden already
 * @param content gets the modifier for the part the sheet can be dragged by
 */
@Composable
fun HalfHeightEditorSheet(
    state: EditorSheetState,
    canClose: Boolean,
    onBack: () -> Unit,
    onClosed: () -> Unit,
    onLowered: () -> Unit = {},
    content: @Composable ColumnScope.(dragModifier: Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val fullTop = WindowInsets.statusBars.getTop(density)
    val minDifference = with(density) { 48.dp.roundToPx() }
    var windowHeight by remember { mutableIntStateOf(0) }

    LaunchedEffect(windowHeight, fullTop, canClose) {
        if (windowHeight == 0) return@LaunchedEffect
        val openTop = (windowHeight * HalfHeightTop).roundToInt()
        state.draggable.updateAnchors(
            newAnchors = DraggableAnchors {
                if (canClose) EditorSheetValue.Hidden at windowHeight.toFloat()
                if (openTop - fullTop > minDifference) EditorSheetValue.Open at openTop.toFloat()
                EditorSheetValue.Full at fullTop.toFloat()
            },
            newTarget = state.draggable.targetValue
        )
    }

    EditorSheetWindow(
        state = state,
        onBack = onBack,
        onClosed = onClosed,
        onLowered = onLowered,
        modifier = Modifier.onSizeChanged { windowHeight = it.height }
    ) {
        EditorSheetSurface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = MaxSheetWidth)
                .layout { measurable, constraints ->
                    val anchors = state.draggable.anchors
                    val offset = state.draggable.offset
                        .let { if (it.isNaN()) constraints.maxHeight.toFloat() else it }
                    val resting = anchors.positionOf(state.restingValue)
                        .let { if (it.isNaN()) offset else it }
                    // Leaving, it slides out as it is instead of being squeezed
                    val height = (constraints.maxHeight - min(offset, resting).roundToInt())
                        .coerceIn(0, constraints.maxHeight)
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = height, maxHeight = height)
                    )
                    layout(placeable.width, constraints.maxHeight) {
                        placeable.place(0, offset.roundToInt())
                    }
                }
        ) {
            val dragModifier = Modifier.anchoredDraggable(state.draggable, Orientation.Vertical)
            SheetHandle(
                modifier = dragModifier.pointerInput(state) {
                    detectTapGestures { state.toggleFull() }
                }
            )
            content(dragModifier)
        }
    }
}

/**
 * A sheet that opens as high as its content and covers the whole window once pulled up.
 *
 * @param keyboardSpace the room for the keyboard inside of [content]
 * @param content gets the modifier for the part the sheet can be dragged by, and whether it has
 * to fill the height of the sheet instead of using its own
 */
@Composable
fun FittedEditorSheet(
    state: EditorSheetState,
    keyboardSpace: KeyboardSpace,
    onBack: () -> Unit,
    onClosed: () -> Unit,
    content: @Composable ColumnScope.(dragModifier: Modifier, fillHeight: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val fullTop = WindowInsets.statusBars.getTop(density)
    val minDifference = with(density) { 48.dp.roundToPx() }
    var windowHeight by remember { mutableIntStateOf(0) }
    // Height of the content by itself, with and without the room for the keyboard
    var fittedHeight by remember { mutableIntStateOf(0) }
    var editorHeight by remember { mutableIntStateOf(0) }
    val fillHeight by remember(state) { derivedStateOf { state.raisedFraction > 0f } }

    LaunchedEffect(windowHeight, fullTop, fittedHeight) {
        if (windowHeight == 0 || fittedHeight == 0) return@LaunchedEffect
        val anchors = state.draggable.anchors
        // Later changes come from a moving keyboard, only its final position matters
        if (anchors.size > 0) delay(100)
        // Never less: what is below the window may stay there
        val hidden = max(anchors.positionOf(EditorSheetValue.Hidden).orZero(), fittedHeight.toFloat())
        val distance = windowHeight - fullTop - fittedHeight
        state.draggable.updateAnchors(
            newAnchors = DraggableAnchors {
                EditorSheetValue.Hidden at hidden
                EditorSheetValue.Open at 0f
                if (distance > minDifference) EditorSheetValue.Full at -distance.toFloat()
            },
            newTarget = state.draggable.targetValue
        )
    }

    EditorSheetWindow(
        state = state,
        onBack = onBack,
        onClosed = onClosed,
        modifier = Modifier.onSizeChanged { windowHeight = it.height },
        keyboardNeedsFullHeight = false
    ) {
        EditorSheetSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = MaxSheetWidth)
                .layout { measurable, constraints ->
                    val maxHeight = (constraints.maxHeight - fullTop).coerceAtLeast(0)
                    val spaceHeight = keyboardSpace.height(this)
                    val raised = state.raisedFraction
                    val placeable = if (fillHeight || raised > 0f) {
                        val height = raisedSheetHeight(
                            fitted = editorHeight + spaceHeight,
                            full = maxHeight,
                            fraction = raised
                        )
                        measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                    } else {
                        measurable.measure(constraints.copy(minHeight = 0, maxHeight = maxHeight))
                            .also {
                                fittedHeight = it.height
                                editorHeight = (it.height - spaceHeight).coerceAtLeast(0)
                            }
                    }
                    layout(placeable.width, placeable.height) {
                        val offset = state.draggable.offset
                        placeable.place(
                            x = 0,
                            y = if (offset.isNaN()) placeable.height else max(0f, offset).roundToInt()
                        )
                    }
                }
        ) {
            val dragModifier = Modifier.anchoredDraggable(state.draggable, Orientation.Vertical)
            SheetHandle(
                modifier = dragModifier.pointerInput(state) {
                    detectTapGestures { state.toggleFull() }
                }
            )
            content(dragModifier, fillHeight)
        }
    }
}

/** Grows evenly from [fitted] to exactly [full] while the sheet is pulled up. */
internal fun raisedSheetHeight(fitted: Int, full: Int, fraction: Float): Int {
    val start = fitted.coerceAtMost(full)
    return start + ((full - start) * fraction.coerceIn(0f, 1f)).roundToInt()
}

private fun Float.orZero(): Float = if (isNaN()) 0f else this

@Composable
private fun EditorSheetWindow(
    state: EditorSheetState,
    onBack: () -> Unit,
    onClosed: () -> Unit,
    modifier: Modifier = Modifier,
    keyboardNeedsFullHeight: Boolean = true,
    onLowered: () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnClosed by rememberUpdatedState(onClosed)
    val currentOnLowered by rememberUpdatedState(onLowered)
    val view = LocalView.current
    val dialogWindow = getDialogWindow()
    val activityWindow = getActivityWindow()

    SideEffect {
        val window = dialogWindow ?: return@SideEffect
        // The scrim is drawn here, so that it follows the sheet
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setWindowAnimations(0)
        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = activityWindow?.let {
                WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars
            } ?: ThemeUtil.isStatusBarFontDark()
            isAppearanceLightNavigationBars = ThemeUtil.isNavigationBarFontDark()
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.draggable.anchors.size > 0 }.first { it }
        // On its own: dragging the sheet cancels the animation, but not the rest
        launch { state.draggable.animateTo(state.restingValue) }
        snapshotFlow { state.visibleFraction }
            .dropWhile { it <= 0f }
            .first { it <= 0f }
        currentOnClosed()
    }
    LaunchedEffect(state) {
        var previous = state.draggable.targetValue
        snapshotFlow { state.draggable.targetValue }.collect { value ->
            if (value < previous) {
                if (keyboardNeedsFullHeight || value == EditorSheetValue.Hidden) {
                    hideKeyboard(dialogWindow, view)
                }
                currentOnLowered()
            }
            previous = value
        }
    }

    BackHandler { currentOnBack() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = ScrimAlpha * state.visibleFraction) }
            .pointerInput(state) { detectTapGestures { currentOnBack() } },
        content = content
    )
}

private fun hideKeyboard(window: android.view.Window?, view: View) {
    window ?: return
    WindowCompat.getInsetsController(window, view).hide(WindowInsetsCompat.Type.ime())
}

@Composable
private fun EditorSheetSurface(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ProvideContentColor(color = ExtendedTheme.colors.text) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(ExtendedTheme.colors.windowBackground)
                // Taps must not reach the scrim
                .pointerInput(Unit) { detectTapGestures { } },
            content = content
        )
    }
}

@Composable
private fun SheetHandle(modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 4.dp)
                .background(
                    color = ExtendedTheme.colors.textSecondary.copy(alpha = 0.4f),
                    shape = CircleShape
                )
        )
    }
}

private val MaxSheetWidth = 640.dp

/** The same as for dragging the header. */
private val MinFlingVelocity = 125.dp
private const val HalfHeightTop = 0.45f
private const val ScrimAlpha = 0.32f
