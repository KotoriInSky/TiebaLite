package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.currentCoroutineContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * Moves the item to the start of the list: speeds up, and slows down until it is there. What
 * lies far in between is skipped at full speed. Touching the list stops it.
 *
 * Unlike [LazyListState.animateScrollToItem] the speed stays even when the items differ in height.
 */
suspend fun LazyListState.smoothScrollToItem(index: Int) = smoothScroll(
    index = index,
    viewport = layoutInfo.viewportSize.height,
    firstIndex = { firstVisibleItemIndex },
    visibleCount = { layoutInfo.visibleItemsInfo.size },
    distance = { distanceTo(index) },
    jump = { scrollToItem(it) }
)

/** @see LazyListState.smoothScrollToItem */
suspend fun LazyGridState.smoothScrollToItem(index: Int) = smoothScroll(
    index = index,
    viewport = layoutInfo.viewportSize.height,
    firstIndex = { firstVisibleItemIndex },
    visibleCount = { layoutInfo.visibleItemsInfo.size },
    distance = { distanceTo(index) },
    jump = { scrollToItem(it) }
)

/** Exact as soon as the item is visible, before that a guess from the heights of those that are. */
private fun LazyListState.distanceTo(index: Int): Float {
    val first = firstVisibleItemIndex
    val items = layoutInfo.visibleItemsInfo
    if (index > first) items.find { it.index == index }?.let { return it.offset.toFloat() }
    val height = if (items.isEmpty()) 0f else {
        items.sumOf { it.size }.toFloat() / items.size + layoutInfo.mainAxisItemSpacing
    }
    return (index - first) * height - firstVisibleItemScrollOffset
}

private fun LazyGridState.distanceTo(index: Int): Float {
    val first = firstVisibleItemIndex
    val items = layoutInfo.visibleItemsInfo
    if (index > first) items.find { it.index == index }?.let { return it.offset.y.toFloat() }
    val rows = items.groupBy { it.row }.values
    val height = if (rows.isEmpty()) 0f else {
        rows.sumOf { row -> row.maxOf { it.size.height } }.toFloat() / items.size +
                layoutInfo.mainAxisItemSpacing.toFloat() * rows.size / items.size
    }
    return (index - first) * height - firstVisibleItemScrollOffset
}

private suspend fun ScrollableState.smoothScroll(
    index: Int,
    viewport: Int,
    firstIndex: () -> Int,
    visibleCount: () -> Int,
    distance: () -> Float,
    jump: suspend (index: Int) -> Unit,
) {
    // Animations are turned off on this device
    val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
    if (viewport <= 0 || scale == 0f) return jump(index)

    var velocity = 0f
    if (abs(distance()) > viewport * FAR_VIEWPORTS) {
        velocity = glide(velocity, viewport, distance, maxDistance = viewport * RUN_UP_VIEWPORTS)
        val away = visibleCount().coerceAtLeast(1)
        // Only ever closer to the item
        jump(if (firstIndex() > index) min(firstIndex(), index + away) else max(firstIndex(), index - away))
    }
    glide(velocity, viewport, distance)
}

/** @return the velocity it had at the end */
private suspend fun ScrollableState.glide(
    startVelocity: Float,
    viewport: Int,
    distance: () -> Float,
    maxDistance: Float = Float.MAX_VALUE,
): Float {
    var velocity = startVelocity
    scroll {
        var time = withFrameNanos { it }
        var travelled = 0f
        while (travelled < maxDistance) {
            val now = withFrameNanos { it }
            // After a slow frame it goes on where it was instead of leaping
            val seconds = ((now - time) / 1e9f).coerceAtMost(MAX_FRAME_SECONDS)
            time = now
            val left = distance()
            if (abs(left) < 1f) break
            velocity = nextScrollVelocity(velocity, left, seconds, viewport * MAX_VIEWPORTS_PER_SECOND)
            val step = velocity * seconds
            val arrives = step.sign == left.sign && abs(step) >= abs(left)
            val moved = scrollBy(if (arrives) left else step)
            travelled += abs(moved)
            // The list ends here
            if (arrives || (moved == 0f && abs(step) >= 1f)) break
        }
    }
    return velocity
}

/**
 * The closer, the slower, and never a sudden change: also not when the [distance] turns out to be
 * different from what it seemed.
 */
internal fun nextScrollVelocity(
    velocity: Float,
    distance: Float,
    seconds: Float,
    maxVelocity: Float,
): Float {
    val speed = (abs(distance) * APPROACH_RATE).coerceIn(min(MIN_VELOCITY, maxVelocity), maxVelocity)
    // Four times the rate: the fastest that does not overshoot
    return velocity + (speed * distance.sign - velocity) * (1 - exp(-4 * APPROACH_RATE * seconds))
}

private const val FAR_VIEWPORTS = 4f
private const val RUN_UP_VIEWPORTS = 0.8f
private const val MAX_VIEWPORTS_PER_SECOND = 8f
private const val MAX_FRAME_SECONDS = 1 / 30f
private const val APPROACH_RATE = 9f

/** In pixels per second, or the last bit would take forever */
private const val MIN_VELOCITY = 150f
