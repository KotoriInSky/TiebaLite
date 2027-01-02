package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme

/** Everything that slides over the screen starts gently, is fast at once, and comes to rest slowly. */
val SlideEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

const val SLIDE_MILLIS = 350

/** Shared visual & motion tokens for all bottom sheets and modal overlays. */
object SheetDefaults {
    val CornerRadius: Dp = 24.dp
    val TopShape = RoundedCornerShape(topStart = CornerRadius, topEnd = CornerRadius)
    const val ScrimAlpha: Float = 0.36f
    val ScrimColor: Color = Color.Black.copy(alpha = ScrimAlpha)
    const val EnterDurationMillis: Int = 260
    const val ExitDurationMillis: Int = 200
    val HandleWidth: Dp = 36.dp
    val HandleHeight: Dp = 4.dp
    const val HandleAlpha: Float = 0.35f
}

@Composable
fun SheetDragHandle(
    modifier: Modifier = Modifier,
    topPadding: Dp = 10.dp,
    bottomPadding: Dp = 6.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = bottomPadding),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = SheetDefaults.HandleWidth, height = SheetDefaults.HandleHeight)
                .clip(CircleShape)
                .background(ExtendedTheme.colors.textSecondary.copy(alpha = SheetDefaults.HandleAlpha))
        )
    }
}

/** Slides to the page of a tab that was tapped. */
suspend fun PagerState.slideToPage(page: Int) = animateScrollToPage(
    page = page,
    animationSpec = tween(SLIDE_MILLIS, easing = SlideEasing)
)
