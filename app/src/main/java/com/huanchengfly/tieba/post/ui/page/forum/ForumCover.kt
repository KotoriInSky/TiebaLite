package com.huanchengfly.tieba.post.ui.page.forum

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.github.panpf.sketch.compose.AsyncImage
import com.github.panpf.sketch.request.DisplayRequest
import com.huanchengfly.tieba.post.api.models.ForumHeadBean
import com.huanchengfly.tieba.post.api.models.protos.ThemeElement
import com.huanchengfly.tieba.post.api.models.protos.frsPage.ForumInfo
import com.huanchengfly.tieba.post.repository.number
import com.huanchengfly.tieba.post.repository.text
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** The colors behind the name of a forum, for as long as it has no picture. */
@Immutable
data class ForumCover(
    val day: ForumCoverColors,
    val night: ForumCoverColors,
)

@Immutable
data class ForumCoverColors(
    val start: Color,
    val end: Color,
    /** Readable on white */
    val accent: Color,
    /** A faint white pattern on transparent ground */
    val pattern: String?,
)

/** The picture the forum has chosen. The others are the same for many forums, or ads. */
internal fun ForumHeadBean.ownPicture(): String? =
    ((activityhead as? JsonObject)?.get("head_imgs") as? JsonArray).orEmpty()
        .filterIsInstance<JsonObject>()
        .firstOrNull { it.number("type") == TYPE_OWN_PICTURE }
        ?.text("img_url")
        ?.takeIf { it.isNotBlank() }

private const val TYPE_OWN_PICTURE = 1L

internal fun ForumInfo.toForumCover(): ForumCover? {
    val theme = theme_color ?: return null
    val day = theme.day?.toCoverColors() ?: return null
    return ForumCover(
        day = day,
        night = theme.dark?.toCoverColors() ?: theme.night?.toCoverColors() ?: day
    )
}

private fun ThemeElement.toCoverColors(): ForumCoverColors? {
    val end = common_color.toColorOrNull() ?: return null
    return ForumCoverColors(
        start = light_color.toColorOrNull() ?: end,
        end = end,
        accent = font_color.toColorOrNull() ?: end,
        pattern = pattern_image.takeIf { it.isNotBlank() }
    )
}

private fun String.toColorOrNull(): Color? =
    removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)?.let { Color(0xFF000000 or it.toLong()) }

@Composable
internal fun ForumCoverBackground(
    cover: ForumCover,
    picture: String?,
    isNight: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = if (isNight) cover.night else cover.day
    Box(
        modifier = modifier.background(Brush.horizontalGradient(listOf(colors.start, colors.end)))
    ) {
        // The colors stay visible until the picture is there, or if it cannot be loaded
        CoverImage(url = picture ?: colors.pattern)
        if (picture != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.4f to Color.Black.copy(alpha = if (isNight) 0.3f else 0f),
                            1f to Color.Black.copy(alpha = 0.7f)
                        )
                    )
            )
        }
    }
}

/** Forums choose their pictures in this shape, give or take one percent. */
private const val COVER_ASPECT_RATIO = 16f / 9f

/** On wide screens the whole picture would leave no room for the threads. */
private val MaxCoverHeaderHeight = 208.dp

/** How high the header has to be, so that it and the bar show the whole picture together. */
internal fun coverHeaderHeight(width: Dp, topBarHeight: Dp): Dp =
    (width / COVER_ASPECT_RATIO - topBarHeight).coerceIn(0.dp, MaxCoverHeaderHeight)

/**
 * How far the bar above a cover has turned from glass (0) into a normal bar (1), when
 * [collapsed] of the header (0..1) is gone. The last half is enough for that.
 */
internal fun coverBarProgress(collapsed: Float): Float = ((collapsed - 0.5f) * 2f).coerceIn(0f, 1f)

/** The same for its icons, which change while the bar is neither bright nor dark. */
internal fun coverIconProgress(barProgress: Float): Float = ((barProgress - 0.25f) * 4f).coerceIn(0f, 1f)

/** The name in the header is gone before the one in the bar appears. Both take a bar progress. */
internal fun headerNameAlpha(barProgress: Float): Float = (1f - barProgress * 2f).coerceIn(0f, 1f)

internal fun barNameAlpha(barProgress: Float): Float = (barProgress * 2f - 1f).coerceIn(0f, 1f)

/**
 * Lets the content of the header dissolve below the bar instead of being cut off there.
 *
 * @param collapsedHeight how much of the header is gone. Nothing changes while it is open.
 */
internal fun Modifier.dissolveUnderBar(collapsedHeight: () -> Float, alpha: () -> Float): Modifier =
    this
        .graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            this.alpha = alpha()
        }
        .drawWithContent {
            drawContent()
            val edge = min(collapsedHeight(), 32.dp.toPx())
            if (edge > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black,
                        endY = edge
                    ),
                    size = Size(size.width, min(edge, size.height)),
                    blendMode = BlendMode.DstIn
                )
            }
        }

/**
 * Closes the header from its upper end. Measured and placed at once, so that what is below never
 * has to follow a height that was only known afterwards.
 */
internal fun Modifier.collapseUpwards(collapsedHeight: () -> Float): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(
            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        )
        val height = (placeable.height - collapsedHeight()).roundToInt().coerceAtLeast(0)
        layout(placeable.width, height) { placeable.place(0, height - placeable.height) }
    }

/**
 * The cover from the upper edge of the screen to the end of the header, which it follows.
 * It belongs right below the bar, like the header.
 *
 * @param fullHeight of the bar and the open header, in pixels like the others
 * @param collapsedHeight how much of the header is gone
 * @param pullOffset how far the header has been pulled down
 * @param barProgress see [coverBarProgress]
 */
@Composable
internal fun ForumCoverBackdrop(
    cover: ForumCover,
    picture: String?,
    isNight: Boolean,
    topBarHeight: Dp,
    fullHeight: () -> Int,
    collapsedHeight: () -> Int,
    pullOffset: () -> Int,
    barProgress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val barColor = ExtendedTheme.colors.topBar
    Box(
        modifier = modifier
            .layout { measurable, constraints ->
                val height = (fullHeight() - collapsedHeight() + pullOffset()).coerceAtLeast(0)
                val placeable =
                    measurable.measure(Constraints.fixed(constraints.maxWidth, height))
                // Takes no space itself, and begins behind the bar that is above the content
                layout(placeable.width, 0) { placeable.place(0, -topBarHeight.roundToPx()) }
            }
            .clipToBounds()
            .drawWithContent {
                drawContent()
                // The rest below the bar changes with it, otherwise there would be an edge
                drawRect(
                    color = barColor,
                    topLeft = Offset(0f, topBarHeight.roundToPx().toFloat()),
                    alpha = barProgress()
                )
            }
    ) {
        ForumCoverBackground(
            cover = cover,
            picture = picture,
            isNight = isNight,
            modifier = Modifier
                // Moves with the header, instead of being cropped anew all the time
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(
                        Constraints.fixed(constraints.maxWidth, fullHeight())
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(0, constraints.maxHeight - placeable.height)
                    }
                }
                .graphicsLayer {
                    // Fills the space above a header that is pulled down
                    val scale = 1f + pullOffset().coerceAtLeast(0) / size.height.coerceAtLeast(1f)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
        )
        // For the icons of the bar and the status bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(topBarHeight + 24.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = if (picture != null) 0.5f else 0.2f),
                        1f to Color.Transparent
                    )
                )
        )
    }
}

@Composable
private fun CoverImage(url: String?) {
    if (url == null) return
    AsyncImage(
        request = DisplayRequest(LocalContext.current, url) { crossfade() },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
    )
}
