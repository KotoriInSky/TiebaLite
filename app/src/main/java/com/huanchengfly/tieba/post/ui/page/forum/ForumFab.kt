package com.huanchengfly.tieba.post.ui.page.forum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.FloatingActionButton
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

object ForumFabFunctions {
    const val POST = "post"
    const val REFRESH = "refresh"
    const val BACK_TO_TOP = "back_to_top"

    const val KEY = "forumFabFunctions"

    /** Single choice of older versions; only "hide" still matters. */
    const val LEGACY_KEY = "forumFabFunction"
    private const val LEGACY_HIDE = "hide"

    val All = setOf(POST, REFRESH, BACK_TO_TOP)

    fun resolve(saved: Set<String>?, legacy: String?): Set<String> = when {
        saved != null -> saved intersect All
        legacy == LEGACY_HIDE -> emptySet()
        else -> All
    }
}

/** The floating buttons of the forum page, from top to bottom: back to top, refresh, new thread. */
@Composable
fun ForumFabs(
    onPost: () -> Unit,
    onRefresh: () -> Unit,
    onBackToTop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dataStore = LocalContext.current.dataStore
    val functions by remember(dataStore) {
        dataStore.data
            .map {
                ForumFabFunctions.resolve(
                    saved = it[stringSetPreferencesKey(ForumFabFunctions.KEY)],
                    legacy = it[stringPreferencesKey(ForumFabFunctions.LEGACY_KEY)]
                )
            }
            .distinctUntilChanged()
    }.collectAsState(initial = emptySet())

    val coroutineScope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }

    Column(
        modifier = modifier.navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FabItem(
            visible = ForumFabFunctions.BACK_TO_TOP in functions,
            icon = Icons.Rounded.VerticalAlignTop,
            contentDescription = stringResource(id = R.string.btn_back_to_top),
            onClick = onBackToTop,
            appearDelay = 120
        )
        FabItem(
            visible = ForumFabFunctions.REFRESH in functions,
            icon = Icons.Rounded.Refresh,
            contentDescription = stringResource(id = R.string.btn_refresh),
            onClick = {
                onRefresh()
                coroutineScope.launch {
                    rotation.snapTo(0f)
                    rotation.animateTo(360f, tween(600, easing = FastOutSlowInEasing))
                }
            },
            appearDelay = 60,
            iconModifier = Modifier.graphicsLayer { rotationZ = rotation.value }
        )
        FabItem(
            visible = ForumFabFunctions.POST in functions,
            icon = Icons.Rounded.Add,
            contentDescription = stringResource(id = R.string.btn_post),
            onClick = onPost,
            appearDelay = 0,
            large = true
        )
    }
}

@Composable
private fun FabItem(
    visible: Boolean,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    appearDelay: Int,
    iconModifier: Modifier = Modifier,
    large: Boolean = false,
) {
    // Starts hidden so that the buttons also animate in when the page opens
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { shown = visible }

    AnimatedVisibility(
        visible = shown,
        enter = expandVertically(tween(200, appearDelay), clip = false) +
                fadeIn(tween(200, appearDelay)) +
                scaleIn(tween(200, appearDelay), initialScale = 0.6f),
        exit = shrinkVertically(tween(150), clip = false) +
                fadeOut(tween(150)) +
                scaleOut(tween(150), targetScale = 0.6f)
    ) {
        FloatingActionButton(
            onClick = onClick,
            backgroundColor = ExtendedTheme.colors.windowBackground,
            contentColor = ExtendedTheme.colors.primary,
            modifier = Modifier
                .padding(top = 12.dp)
                .size(if (large) 56.dp else 44.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = iconModifier.size(if (large) 24.dp else 20.dp)
            )
        }
    }
}
