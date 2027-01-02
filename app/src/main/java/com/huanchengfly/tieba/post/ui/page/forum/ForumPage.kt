package com.huanchengfly.tieba.post.ui.page.forum

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Tab
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.rememberScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.protos.frsPage.ForumInfo
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.emitGlobalEvent
import com.huanchengfly.tieba.post.arch.emitGlobalEventSuspend
import com.huanchengfly.tieba.post.arch.onEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.getInt
import com.huanchengfly.tieba.post.models.ForumHistoryExtra
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.repository.ForumSectionRepository
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.chat.rememberHasChannels
import com.huanchengfly.tieba.post.ui.page.destinations.ForumChannelsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumDetailPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumRecyclePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumSearchPostPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.NewThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.forum.threadlist.ForumThreadListPage
import com.huanchengfly.tieba.post.ui.page.forum.threadlist.ForumThreadListUiEvent
import com.huanchengfly.tieba.post.ui.page.forum.threadlist.TopThreadPlaceholder
import com.huanchengfly.tieba.post.ui.utils.LightStatusBarIcons
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.AvatarPlaceholder
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.ClickMenu
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.FeedCardPlaceholder
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.MenuScope
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.PagerTabIndicator
import com.huanchengfly.tieba.post.ui.widgets.compose.ProvideShouldLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.PullToRefreshIndicator
import com.huanchengfly.tieba.post.ui.widgets.compose.PullToRefreshLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.ScrollableTabRow
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TabClickMenu
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.ToolbarHeight
import com.huanchengfly.tieba.post.ui.widgets.compose.picker.ListSinglePicker
import com.huanchengfly.tieba.post.ui.widgets.compose.placeholder.PlaceholderHighlight
import com.huanchengfly.tieba.post.ui.widgets.compose.placeholder.fade
import com.huanchengfly.tieba.post.ui.widgets.compose.placeholder.placeholder
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberMenuState
import com.huanchengfly.tieba.post.ui.widgets.compose.share.ForumShareCard
import com.huanchengfly.tieba.post.ui.widgets.compose.share.ShareSheet
import com.huanchengfly.tieba.post.ui.widgets.compose.share.toShareCard
import com.huanchengfly.tieba.post.ui.widgets.compose.slideToPage
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.HistoryUtil
import com.huanchengfly.tieba.post.utils.StringUtil.getShortNumString
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.compose.calcStatusBarColor
import com.huanchengfly.tieba.post.utils.requestPinShortcut
import com.ramcosta.composedestinations.annotation.DeepLink
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlin.math.absoluteValue
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json


private val LoadDistance = 70.dp

// Latest and good; the sections of the forum follow
private const val FIXED_TAB_COUNT = 2

fun getSortType(
    context: Context,
    forumName: String,
): Int {
    val defaultSortType = context.appPreferences.defaultSortType?.toIntOrNull() ?: 0
    return context.dataStore.getInt("${forumName}_sort_type", defaultSortType)
}

suspend fun setSortType(
    context: Context,
    forumName: String,
    sortType: Int,
) {
    context.dataStore.edit {
        it[intPreferencesKey("${forumName}_sort_type")] = sortType
    }
}

@Composable
private fun ForumHeaderPlaceholder(
    forumName: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Bottom)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarPlaceholder(size = Sizes.Large)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.title_forum, forumName),
                    style = MaterialTheme.typography.h6,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Most forums someone opens are followed, and show the level below the name
                if (LocalAccount.current != null) {
                    ForumLevelPlaceholder()
                }
            }
            if (LocalAccount.current != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100))
                        .placeholder(
                            visible = true,
                            highlight = PlaceholderHighlight.fade(),
                        )
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                ) {
                    Text(text = stringResource(id = R.string.button_sign_in), fontSize = 13.sp)
                }
            }
        }
    }
}

/** As high as the level in [ForumHeader]. */
@Composable
private fun ForumLevelPlaceholder() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .placeholder(
                    visible = true,
                    shape = RoundedCornerShape(100),
                    highlight = PlaceholderHighlight.fade(),
                )
        )
        Text(
            text = stringResource(id = R.string.button_sign_in),
            style = MaterialTheme.typography.caption,
            fontSize = 10.sp,
            maxLines = 1,
            modifier = Modifier.placeholder(
                visible = true,
                highlight = PlaceholderHighlight.fade(),
            )
        )
    }
}

@Composable
private fun ForumHeader(
    forumInfoImmutableHolder: ImmutableHolder<ForumInfo>,
    onOpenForumInfo: () -> Unit,
    onBtnClick: () -> Unit,
    modifier: Modifier = Modifier,
    cover: ForumCover? = null,
) {
    val (forum) = forumInfoImmutableHolder
    val isNight = ExtendedTheme.colors.isNightMode
    // The cover is not in here, because it goes on behind the bar
    Box(contentAlignment = Alignment.BottomCenter) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Bottom)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Avatar(
                    data = forum.avatar,
                    size = Sizes.Large,
                    contentDescription = null
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenForumInfo
                        )
                    ) {
                        Text(
                            text = stringResource(id = R.string.title_forum, forum.name),
                            style = MaterialTheme.typography.h6,
                            color = if (cover != null) Color.White else ExtendedTheme.colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
//                    Icon(
//                        imageVector = Icons.Rounded.KeyboardArrowRight,
//                        contentDescription = null,
//                        modifier = Modifier.size(16.dp)
//                    )
                    }
                    AnimatedVisibility(visible = forum.is_like == 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val levelColor =
                                if (cover != null) Color.White else ExtendedTheme.colors.primary
                            LinearProgressIndicator(
                                progress = max(
                                    0F,
                                    min(
                                        1F,
                                        forum.cur_score * 1.0F / (max(1.0F, forum.levelup_score * 1.0F))
                                    )
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(100))
                                    .height(8.dp),
                                color = levelColor,
                                backgroundColor = levelColor.copy(alpha = 0.25f)
                            )
                            val levelTextColor =
                                if (cover != null) Color.White.copy(alpha = 0.85f)
                                else ExtendedTheme.colors.textSecondary
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        id = R.string.tip_forum_header_liked,
                                        forum.user_level.toString(),
                                        forum.level_name
                                    ),
                                    style = MaterialTheme.typography.caption,
                                    color = levelTextColor,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                // The title comes first. Half a number would be a wrong one, so
                                // without enough room there is only the bar above.
                                var isScoreCut by remember { mutableStateOf(false) }
                                Text(
                                    text = levelScoreText(forum.cur_score, forum.levelup_score),
                                    style = MaterialTheme.typography.caption,
                                    color = levelTextColor,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.End,
                                    onTextLayout = { isScoreCut = it.hasVisualOverflow },
                                    modifier = Modifier
                                        .weight(1f)
                                        .graphicsLayer { alpha = if (isScoreCut) 0f else 1f }
                                )
                            }
                        }
                    }
                }
                val btnEnabled =
                    (forum.is_like != 1) || (forum.sign_in_info?.user_info?.is_sign_in != 1)
                if (LocalAccount.current != null) {
                    Button(
                        onClick = onBtnClick,
                        elevation = null,
                        shape = RoundedCornerShape(100),
                        colors = when {
                            cover == null -> ButtonDefaults.buttonColors(
                                backgroundColor = ExtendedTheme.colors.primary,
                                contentColor = ExtendedTheme.colors.onAccent
                            )

                            else -> ButtonDefaults.buttonColors(
                                backgroundColor = if (isNight) Color.White.copy(alpha = 0.25f) else Color.White,
                                contentColor = if (isNight) Color.White else cover.day.accent,
                                disabledBackgroundColor = Color.White.copy(alpha = 0.2f),
                                disabledContentColor = Color.White.copy(alpha = 0.85f)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                        enabled = btnEnabled
                    ) {
                        val text = when {
                            forum.is_like != 1 -> stringResource(id = R.string.button_follow)
                            forum.sign_in_info?.user_info?.is_sign_in == 1 -> stringResource(
                                id = R.string.button_signed_in,
                                forum.sign_in_info.user_info.cont_sign_num
                            )

                            else -> stringResource(id = R.string.button_sign_in)
                        }
                        Text(text = text, fontSize = 13.sp)
                    }
                }
            }
//        Row(
//            modifier = Modifier
//                .clip(RoundedCornerShape(8.dp))
//                .background(color = ExtendedTheme.colors.chip)
//                .padding(vertical = 20.dp),
//            verticalAlignment = Alignment.CenterVertically,
//        ) {
//            StatCardItem(
//                statNum = forum.member_num,
//                statText = stringResource(id = R.string.text_stat_follow)
//            )
//            HorizontalDivider(color = Color(if (ExtendedTheme.colors.isNightMode) 0xFF808080 else 0xFFDEDEDE))
//            StatCardItem(
//                statNum = forum.thread_num,
//                statText = stringResource(id = R.string.text_stat_threads)
//            )
//            HorizontalDivider(color = Color(if (ExtendedTheme.colors.isNightMode) 0xFF808080 else 0xFFDEDEDE))
//            StatCardItem(
//                statNum = forum.post_num,
//                statText = stringResource(id = R.string.title_stat_posts_num)
//            )
//        }
        }
    }
}

/** The points in the forum and those needed for the next level, which can be missing. */
internal fun levelScoreText(score: Int, nextLevelScore: Int): String =
    if (nextLevelScore > 0) "$score/$nextLevelScore" else "$score"

/** The bar of the page with the status bar above it. */
@Composable
private fun forumTopBarHeight(): Dp =
    ToolbarHeight + WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

/**
 * Leaves room for the whole picture. The same without a picture, because the picture arrives late
 * and would push everything down.
 */
@Composable
private fun forumHeaderMinHeight(): Dp =
    coverHeaderHeight(LocalConfiguration.current.screenWidthDp.dp, forumTopBarHeight())

private suspend fun sendToDesktop(
    context: Context,
    forum: ForumInfo,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {}
) {
    requestPinShortcut(
        context,
        "forum_${forum.id}",
        forum.avatar,
        context.getString(R.string.title_forum, forum.name),
        Intent(Intent.ACTION_VIEW).setData(Uri.parse("tblite://forum/${forum.name}")),
        onSuccess = onSuccess,
        onFailure = onFailure
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterialApi::class)
@Destination(
    deepLinks = [
        DeepLink(uriPattern = "tblite://forum/{forumName}")
    ]
)
@Composable
fun ForumPage(
    forumName: String,
    viewModel: ForumViewModel = pageViewModel(),
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    LazyLoad(loaded = viewModel.initialized) {
        viewModel.send(ForumUiIntent.Load(forumName, getSortType(context, forumName)))
        viewModel.initialized = true
    }

    val scaffoldState = rememberScaffoldState()
    val snackbarHostState = scaffoldState.snackbarHostState
    viewModel.onEvent<ForumUiEvent.SignIn.Success> {
        snackbarHostState.showSnackbar(
            message = context.getString(
                R.string.toast_sign_success,
                "${it.signBonusPoint}",
                "${it.userSignRank}"
            )
        )
    }
    viewModel.onEvent<ForumUiEvent.SignIn.Failure> {
        snackbarHostState.showSnackbar(
            message = context.getString(
                R.string.toast_sign_failed,
                it.errorMsg
            )
        )
    }
    viewModel.onEvent<ForumUiEvent.Like.Success> {
        snackbarHostState.showSnackbar(
            message = context.getString(
                R.string.toast_like_success,
                it.memberSum,
            )
        )
    }
    viewModel.onEvent<ForumUiEvent.Like.Failure> {
        snackbarHostState.showSnackbar(
            message = context.getString(
                R.string.toast_like_failed,
                it.errorMsg
            )
        )
    }
    viewModel.onEvent<ForumUiEvent.Unlike.Success> {
        snackbarHostState.showSnackbar(
            message = context.getString(
                R.string.toast_unlike_success
            )
        )
    }
    viewModel.onEvent<ForumUiEvent.Unlike.Failure> {
        snackbarHostState.showSnackbar(
            message = context.getString(
                R.string.toast_unlike_failed,
                it.errorMsg
            )
        )
    }

    val isLoading by viewModel.uiState.collectPartialAsState(
        prop1 = ForumUiState::isLoading,
        initial = false
    )
    val isError by viewModel.uiState.collectPartialAsState(
        prop1 = ForumUiState::isError,
        initial = false
    )
    val error by viewModel.uiState.collectPartialAsState(
        prop1 = ForumUiState::error,
        initial = null
    )
    val picture by viewModel.uiState.collectPartialAsState(
        prop1 = ForumUiState::picture,
        initial = null
    )
    val cover by viewModel.uiState.collectPartialAsState(
        prop1 = ForumUiState::cover,
        initial = null
    )
    val forumInfo by viewModel.uiState.collectPartialAsState(
        prop1 = ForumUiState::forum,
        initial = null
    )
    val tbs by viewModel.uiState.collectPartialAsState(prop1 = ForumUiState::tbs, initial = null)

    val sections by viewModel.uiState.collectPartialAsState(
        prop1 = ForumUiState::sections,
        initial = null
    )

    val account = LocalAccount.current
    val pagerState = rememberPagerState { FIXED_TAB_COUNT + sections.orEmpty().size }

    val currentPage by remember {
        derivedStateOf {
            pagerState.currentPage
        }
    }

    val coroutineScope = rememberCoroutineScope()

    val density = LocalDensity.current

    var heightOffset by rememberSaveable { mutableFloatStateOf(0f) }
    val headerMinHeight = forumHeaderMinHeight()
    var headerHeight by rememberSaveable {
        mutableFloatStateOf(
            with(density) {
                max(headerMinHeight.toPx(), (Sizes.Large + 16.dp * 2).toPx())
            }
        )
    }

    val headerProgress by remember {
        derivedStateOf { coverBarProgress(heightOffset.absoluteValue / headerHeight) }
    }
    // Without a cover it always is a normal bar
    val barProgress by remember {
        derivedStateOf { if (cover == null) 1f else headerProgress }
    }

    // The list only moves itself, but at the top the header belongs to it
    fun expandHeader() = coroutineScope.launch {
        var expected = heightOffset
        animate(heightOffset, 0f, animationSpec = tween(450)) { offset, _ ->
            // Scrolled by hand meanwhile
            if (heightOffset != expected) this@launch.cancel()
            else {
                heightOffset = offset
                expected = offset
            }
        }
    }
    onGlobalEvent<ForumThreadListUiEvent.BackToTop> { expandHeader() }
    onGlobalEvent<GlobalEvent.ScrollToTop> { expandHeader() }

    val unlikeDialogState = rememberDialogState()
    val shareState = rememberDialogState()
    ShareSheet(shareState) {
        forumInfo?.get { toShareCard() } ?: ForumShareCard(forumName)
    }

    val hasChannels = rememberHasChannels(forumInfo?.get { id }, forumName)
    // All of them at once, unless the channels keep everything waiting
    var showToolbarActions by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(forumInfo != null, hasChannels != null) {
        if (forumInfo == null) return@LaunchedEffect
        if (hasChannels == null) delay(300)
        showToolbarActions = true
    }

    // Saved, so that coming back to the page does not repeat the animation
    var showSectionTabs by rememberSaveable { mutableStateOf(false) }
    val sectionTabsProgress by animateFloatAsState(
        targetValue = if (showSectionTabs) 1f else 0f,
        animationSpec = tween(durationMillis = 250),
        label = "SectionTabsProgress"
    )
    LaunchedEffect(sections) {
        if (!sections.isNullOrEmpty()) showSectionTabs = true
    }

    LaunchedEffect(forumInfo, sections, currentPage) {
        val forum = forumInfo ?: return@LaunchedEffect
        val forumSections = sections ?: return@LaunchedEffect
        ForumSectionRepository.onSectionOpened(
            forumId = forum.get { id },
            sections = forumSections,
            openSection = forumSections.getOrNull(currentPage - FIXED_TAB_COUNT)
        )
    }

    // Coming back to it is not another visit: the last one opened stays the first of the recent ones
    var visitedForum by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(forumInfo) {
        if (forumInfo != null && visitedForum != forumInfo!!.get { id }) {
            val (forum) = forumInfo as ImmutableHolder<ForumInfo>
            visitedForum = forum.id
            HistoryUtil.saveHistory(
                History(
                    title = context.getString(R.string.title_forum, forum.name),
                    timestamp = System.currentTimeMillis(),
                    avatar = forum.avatar,
                    type = HistoryUtil.TYPE_FORUM,
                    data = forum.name,
                    extras = Json.encodeToString(ForumHistoryExtra(forum.id))
                ),
                true
            )
        }
    }

    if (account != null && forumInfo != null) {
        ConfirmDialog(
            dialogState = unlikeDialogState,
            onConfirm = {
                viewModel.send(
                    ForumUiIntent.Unlike(forumInfo!!.get { id }, forumName, tbs ?: account.tbs)
                )
            },
            title = {
                Text(
                    text = stringResource(
                        id = R.string.title_dialog_unfollow_forum,
                        forumName
                    )
                )
            }
        )
    }

    ProvideNavigator(navigator = navigator) {
        StateScreen(
            modifier = Modifier.fillMaxSize(),
            isEmpty = forumInfo == null,
            isError = isError,
            isLoading = isLoading,
            onReload = {
                viewModel.send(
                    ForumUiIntent.Load(
                        forumName,
                        getSortType(context, forumName)
                    )
                )
            },
            loadingScreen = {
                LoadingPlaceholder(forumName)
            },
            errorScreen = {
                ErrorScreen(error = error)
            }
        ) {
            LightStatusBarIcons(enabled = coverIconProgress(barProgress) < 0.5f)

            MyScaffold(
                scaffoldState = scaffoldState,
                backgroundColor = Color.Transparent,
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    ForumToolbar(
                        forumName = forumName,
                        titleAlpha = { barNameAlpha(headerProgress) },
                        barProgress = { barProgress },
                        showActions = showToolbarActions,
                        onShare = { shareState.show() },
                        onOpenChannels = forumInfo?.takeIf { hasChannels == true }?.let {
                            {
                                navigator.navigate(
                                    ForumChannelsPageDestination(
                                        forumId = it.get { id },
                                        forumName = it.get { name }
                                    )
                                )
                            }
                        },
                        menuContent = {
                            if (account != null && forumInfo != null) {
                                DropdownMenuItem(
                                    onClick = {
                                        val (forum) = forumInfo!!
                                        dismiss()
                                        navigator.navigate(
                                            ForumRecyclePageDestination(
                                                forumId = forum.id,
                                                forumName = forum.name,
                                                tbs = tbs ?: account.tbs,
                                            )
                                        )
                                    }
                                ) {
                                    Text(text = stringResource(id = R.string.title_forum_recycle))
                                }
                            }
                            DropdownMenuItem(
                                onClick = {
                                    if (forumInfo != null) {
                                        val (forum) = forumInfo!!
                                        coroutineScope.launch {
                                            sendToDesktop(
                                                context,
                                                forum,
                                                onSuccess = {
                                                    coroutineScope.launch {
                                                        snackbarHostState.showSnackbar(
                                                            message = context.getString(
                                                                R.string.toast_send_to_desktop_success
                                                            )
                                                        )
                                                    }
                                                },
                                                onFailure = {
                                                    coroutineScope.launch {
                                                        snackbarHostState.showSnackbar(
                                                            message = context.getString(
                                                                R.string.toast_send_to_desktop_failed,
                                                                it
                                                            )
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    dismiss()
                                }
                            ) {
                                Text(text = stringResource(id = R.string.title_send_to_desktop))
                            }
                            DropdownMenuItem(
                                onClick = {
                                    unlikeDialogState.show()
                                    dismiss()
                                }
                            ) {
                                Text(text = stringResource(id = R.string.title_unfollow))
                            }
                        },
                        forumId = forumInfo?.get { id }
                    )
                },
                floatingActionButton = {
                    ForumFabs(
                        onPost = {
                            val forum = forumInfo
                            if (account == null) {
                                context.toastShort(R.string.tip_login)
                            } else if (forum != null) {
                                navigator.navigate(
                                    NewThreadPageDestination(
                                        forumId = forum.get { id },
                                        forumName = forum.get { name },
                                        tbs = tbs ?: account.tbs
                                    )
                                )
                            }
                        },
                        onRefresh = {
                            coroutineScope.launch {
                                emitGlobalEventSuspend(
                                    ForumThreadListUiEvent.BackToTop(currentPage == 1)
                                )
                                emitGlobalEventSuspend(
                                    ForumThreadListUiEvent.Refresh(
                                        currentPage == 1,
                                        getSortType(context, forumName)
                                    )
                                )
                            }
                        },
                        onBackToTop = {
                            coroutineScope.emitGlobalEvent(
                                ForumThreadListUiEvent.BackToTop(currentPage == 1)
                            )
                        }
                    )
                }
            ) { contentPadding ->
                var isFakeLoading by remember { mutableStateOf(false) }

                LaunchedEffect(isFakeLoading) {
                    if (isFakeLoading) {
                        delay(1000)
                        isFakeLoading = false
                    }
                }

                // The content begins below the bar, and is not told how high that is
                val topBarHeight = forumTopBarHeight()
                val topBarHeightPx = with(density) { topBarHeight.roundToPx() }
                // Would be visible through a translucent bar
                val isTopBarTranslucent = ExtendedTheme.colors.topBar.alpha < 1f

                PullToRefreshLayout(
                    refreshing = isFakeLoading,
                    indicator = { isRefreshing, willLoad ->
                        PullToRefreshIndicator(
                            isRefreshing = isRefreshing,
                            willLoad = willLoad,
                            color = if (cover != null) Color.White else Color.Unspecified,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    },
                    background = { pullOffset ->
                        cover?.let {
                            ForumCoverBackdrop(
                                cover = it,
                                picture = picture,
                                isNight = ExtendedTheme.colors.isNightMode,
                                topBarHeight = topBarHeight,
                                fullHeight = { topBarHeightPx + headerHeight.roundToInt() },
                                collapsedHeight = { -heightOffset.roundToInt() },
                                pullOffset = pullOffset,
                                barProgress = { barProgress },
                                modifier = Modifier.graphicsLayer {
                                    if (isTopBarTranslucent) alpha = 1f - barProgress
                                }
                            )
                        }
                    },
                    onRefresh = {
                        coroutineScope.emitGlobalEvent(
                            ForumThreadListUiEvent.Refresh(
                                currentPage == 1,
                                getSortType(
                                    context,
                                    forumName
                                )
                            )
                        )
                        isFakeLoading = true
                    }
                ) {
                    val headerNestedScrollConnection = remember {
                        object : NestedScrollConnection {
                            override fun onPreScroll(
                                available: Offset,
                                source: NestedScrollSource,
                            ): Offset {
                                if (available.y < 0) {
                                    val prevHeightOffset = heightOffset
                                    heightOffset = max(heightOffset + available.y, -headerHeight)
                                    if (prevHeightOffset != heightOffset) {
                                        return available.copy(x = 0f)
                                    }
                                }

                                return Offset.Zero
                            }

                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource,
                            ): Offset {
                                if (available.y > 0f) {
                                    // Adjust the height offset in case the consumed delta Y is less than what was
                                    // recorded as available delta Y in the pre-scroll.
                                    val prevHeightOffset = heightOffset
                                    heightOffset = min(heightOffset + available.y, 0f)
                                    if (prevHeightOffset != heightOffset) {
                                        return available.copy(x = 0f)
                                    }
                                }

                                return Offset.Zero
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .padding(contentPadding)
                            .nestedScroll(headerNestedScrollConnection)
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .clipToBounds()
                                    .dissolveUnderBar(
                                        collapsedHeight = { -heightOffset },
                                        alpha = { headerNameAlpha(headerProgress) }
                                    )
                                    .collapseUpwards { -heightOffset }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .onSizeChanged {
                                            // Stays closed when it changes its height
                                            val isClosed = heightOffset <= -headerHeight
                                            headerHeight = it.height.toFloat()
                                            if (isClosed) heightOffset = -headerHeight
                                        }
                                ) {
                                    forumInfo?.let { holder ->
                                        ForumHeader(
                                            forumInfoImmutableHolder = holder,
                                            cover = cover,
                                            onOpenForumInfo = {
                                                navigator.navigate(
                                                    ForumDetailPageDestination(
                                                        forumId = holder.get { this.id })
                                                )
                                            },
                                            onBtnClick = {
                                                val (forum) = holder
                                                when {
                                                    forum.is_like != 1 -> viewModel.send(
                                                        ForumUiIntent.Like(
                                                            forum.id,
                                                            forum.name,
                                                            tbs ?: account!!.tbs
                                                        )
                                                    )

                                                    forum.sign_in_info?.user_info?.is_sign_in != 1 -> {
                                                        viewModel.send(
                                                            ForumUiIntent.SignIn(
                                                                forum.id,
                                                                forum.name,
                                                                tbs ?: account!!.tbs
                                                            )
                                                        )
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = headerMinHeight)
                                                .padding(16.dp)
                                        )
                                    }
                                }
                            }

                            val tabTextStyle = MaterialTheme.typography.button.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 0.sp
                            )

                            ScrollableTabRow(
                                // The saved page can be a section that is not there yet
                                selectedTabIndex = min(
                                    currentPage,
                                    FIXED_TAB_COUNT + sections.orEmpty().size - 1
                                ),
                                indicator = { tabPositions ->
                                    PagerTabIndicator(
                                        pagerState = pagerState,
                                        tabPositions = tabPositions
                                    )
                                },
                                divider = {},
                                backgroundColor = Color.Transparent,
                                contentColor = ExtendedTheme.colors.primary,
                                edgePadding = 0.dp,
                                modifier = Modifier
                                    .wrapContentWidth(align = Alignment.Start)
                                    .align(Alignment.Start)
                            ) {
                                var currentSortType by remember {
                                    mutableIntStateOf(
                                        getSortType(
                                            context,
                                            forumName
                                        )
                                    )
                                }
                                TabClickMenu(
                                    selected = currentPage == 0,
                                    onClick = {
                                        coroutineScope.launch {
                                            pagerState.slideToPage(0)
                                        }
                                    },
                                    text = {
                                        Text(
                                            text = stringResource(id = R.string.tab_forum_latest),
                                            style = tabTextStyle
                                        )
                                    },
                                    menuContent = {
                                        ListSinglePicker(
                                            itemTitles = persistentListOf(
                                                stringResource(id = R.string.title_sort_by_reply),
                                                stringResource(id = R.string.title_sort_by_send)
                                            ),
                                            itemValues = persistentListOf(0, 1),
                                            selectedPosition = currentSortType,
                                            onItemSelected = { _, _, value, changed ->
                                                if (changed) {
                                                    currentSortType = value
                                                    coroutineScope.launch {
                                                        setSortType(context, forumName, value)
                                                        emitGlobalEvent(
                                                            ForumThreadListUiEvent.Refresh(
                                                                currentPage == 1,
                                                                value
                                                            )
                                                        )
                                                    }
                                                }
                                                dismiss()
                                            }
                                        )
                                    },
                                    selectedContentColor = ExtendedTheme.colors.primary,
                                    unselectedContentColor = ExtendedTheme.colors.textSecondary
                                )
                                Tab(
                                    selected = currentPage == 1,
                                    onClick = {
                                        coroutineScope.launch {
                                            pagerState.slideToPage(1)
                                        }
                                    },
                                    selectedContentColor = ExtendedTheme.colors.primary,
                                    unselectedContentColor = ExtendedTheme.colors.textSecondary
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .padding(horizontal = 16.dp)
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.tab_forum_good),
                                            style = tabTextStyle
                                        )
                                    }
                                }
                                sections.orEmpty().forEachIndexed { index, section ->
                                    val page = FIXED_TAB_COUNT + index
                                    ForumSectionTab(
                                        section = section,
                                        forumName = forumName,
                                        selected = currentPage == page,
                                        onClick = {
                                            coroutineScope.launch {
                                                pagerState.slideToPage(page)
                                            }
                                        },
                                        onSortChanged = {
                                            coroutineScope.emitGlobalEvent(
                                                ForumThreadListUiEvent.Refresh(false, it)
                                            )
                                        },
                                        textStyle = tabTextStyle,
                                        modifier = Modifier.graphicsLayer {
                                            alpha = sectionTabsProgress
                                            translationX =
                                                (1f - sectionTabsProgress) * 24.dp.toPx()
                                        }
                                    )
                                }
                            }

                            // Without the sections the pager would drop a saved section page
                            val forumSections = sections
                            if (forumInfo != null && forumSections != null) {
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.fillMaxSize(),
                                    key = {
                                        val section =
                                            forumSections.getOrNull(it - FIXED_TAB_COUNT)
                                        if (section != null) "section_${section.id}" else it
                                    },
                                    verticalAlignment = Alignment.Top,
                                    userScrollEnabled = true,
                                ) { page ->
                                    val section = forumSections.getOrNull(page - FIXED_TAB_COUNT)
                                    // Sections that are only passed on the way to another tab
                                    // are not loaded
                                    val shouldLoad by remember(page, section) {
                                        derivedStateOf {
                                            section == null || pagerState.targetPage == page
                                        }
                                    }
                                    ProvideShouldLoad(shouldLoad = shouldLoad) {
                                        ForumThreadListPage(
                                            forumId = forumInfo!!.get { id },
                                            forumName = forumInfo!!.get { name },
                                            isGood = page == 1,
                                            section = section,
                                            isCurrentPage = { pagerState.currentPage == page },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingPlaceholder(
    forumName: String
) {
    MyScaffold(
        backgroundColor = Color.Transparent,
        modifier = Modifier
            .fillMaxSize(),
        topBar = {
            ForumToolbar(
                forumName = forumName,
                titleAlpha = { 0f }
            )
        }
    ) { contentPadding ->
        Column(modifier = Modifier.padding(contentPadding)) {
            ForumHeaderPlaceholder(
                forumName = forumName,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = forumHeaderMinHeight())
                    .padding(16.dp)
            )
            Row(modifier = Modifier.height(48.dp)) {
                persistentListOf(
                    stringResource(id = R.string.tab_forum_latest),
                    stringResource(id = R.string.tab_forum_good),
                ).fastForEach {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = it,
                            modifier = Modifier.placeholder(
                                visible = true,
                                highlight = PlaceholderHighlight.fade(),
                            ),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp,
                            style = MaterialTheme.typography.button,
                        )
                    }
                }
            }
            // Most forums begin with their rules and pinned threads
            repeat(2) {
                TopThreadPlaceholder()
            }
            repeat(4) {
                FeedCardPlaceholder()
            }
        }
    }
}

@Composable
private fun BackNavigationIconPlaceholder() {
    IconButton(
        onClick = {},
        enabled = false,
        modifier = Modifier.alpha(0f)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = null
        )
    }
}

@Composable
private fun ForumToolbar(
    forumName: String,
    titleAlpha: () -> Float,
    showActions: Boolean = false,
    onShare: () -> Unit = {},
    onOpenChannels: (() -> Unit)? = null,
    menuContent: @Composable (MenuScope.() -> Unit)? = null,
    forumId: Long? = null,
    /** See [coverBarProgress] */
    barProgress: () -> Float = { 1f },
) {
    val navigator = LocalNavigator.current
    val progress = barProgress()
    val barColor = ExtendedTheme.colors.topBar
    val statusBarColor = barColor.calcStatusBarColor()
    val iconColor =
        lerp(Color.White, ExtendedTheme.colors.onTopBar, coverIconProgress(progress))
    Toolbar(
        backgroundColor = barColor.copy(alpha = barColor.alpha * progress),
        statusBarColor = statusBarColor.copy(alpha = statusBarColor.alpha * progress),
        contentColor = iconColor,
        title = {
            val isTitleVisible by remember(titleAlpha) { derivedStateOf { titleAlpha() > 0f } }
            if (isTitleVisible) Text(
                text = stringResource(
                    id = R.string.title_forum,
                    forumName
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha()
                    // Comes from below, where the name in the header went
                    translationY = (1f - alpha) * 12.dp.toPx()
                }
            )
        },
        navigationIcon = {
            BackNavigationIcon(color = iconColor, onBackPressed = { navigator.navigateUp() })
        },
        actions = {
            // The first one, so that the others stay where they are if it comes later
            ToolbarAction(visible = showActions && onOpenChannels != null) {
                IconButton(onClick = { onOpenChannels?.invoke() }) {
                    Icon(
                        imageVector = Icons.Rounded.Tag,
                        contentDescription = stringResource(id = R.string.title_forum_chat_channels)
                    )
                }
            }
            ToolbarAction(visible = showActions && forumId != null) {
                IconButton(
                    onClick = {
                        forumId?.let {
                            navigator.navigate(ForumSearchPostPageDestination(forumName, it))
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(id = R.string.btn_search_in_forum)
                    )
                }
            }
            ToolbarAction(visible = showActions) {
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(id = R.string.title_share)
                    )
                }
            }
            ToolbarAction(visible = showActions && menuContent != null) {
                ClickMenu(
                    menuContent = menuContent ?: {},
                    menuState = rememberMenuState(),
                    triggerShape = CircleShape
                ) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(id = R.string.btn_more)
                        )
                    }
                }
            }
        }
    )
}

/** Every action of the toolbar comes and goes like this, and like the floating buttons. */
@Composable
private fun ToolbarAction(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.6f),
        exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.6f)
    ) { content() }
}

@Composable
private fun RowScope.StatCardItem(
    statNum: Int,
    statText: String
) {
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = statNum.getShortNumString(),
            fontSize = 20.sp,
            fontFamily = FontFamily(
                Typeface.createFromAsset(
                    LocalContext.current.assets,
                    "bebas.ttf"
                )
            ),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = statText,
            fontSize = 12.sp,
            color = ExtendedTheme.colors.textSecondary
        )
    }
}