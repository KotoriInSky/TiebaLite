package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.PagerState

/** Everything that slides over the screen starts gently, is fast at once, and comes to rest slowly. */
val SlideEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

const val SLIDE_MILLIS = 350

/** Slides to the page of a tab that was tapped. */
suspend fun PagerState.slideToPage(page: Int) = animateScrollToPage(
    page = page,
    animationSpec = tween(SLIDE_MILLIS, easing = SlideEasing)
)
