package com.huanchengfly.tieba.post.ui.page.subposts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.bawuType
import com.huanchengfly.tieba.post.api.models.protos.renders
import com.huanchengfly.tieba.post.api.models.protos.resolvedAuthorId
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.onEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.repository.DeletionRepository
import com.huanchengfly.tieba.post.repository.PostedItem
import com.huanchengfly.tieba.post.ui.common.PbContentRender
import com.huanchengfly.tieba.post.ui.common.PbContentText
import com.huanchengfly.tieba.post.ui.common.TextContentRender
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.threadBottomBar
import com.huanchengfly.tieba.post.ui.common.withThumbnails
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.CopyTextDialogPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.page.reply.ReplyArgs
import com.huanchengfly.tieba.post.ui.page.reply.ReplyDialog
import com.huanchengfly.tieba.post.ui.page.thread.PostAgreeBtn
import com.huanchengfly.tieba.post.ui.page.thread.PostCard
import com.huanchengfly.tieba.post.ui.page.thread.UserNameText
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockTip
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockableContent
import com.huanchengfly.tieba.post.ui.widgets.compose.CollapsibleItem
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DeletionOverlay
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.LongClickMenu
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.PostDescription
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.UserHeader
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.EditorSheetStyle
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.HalfHeightEditorSheet
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.rememberEditorSheetState
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberMenuState
import com.huanchengfly.tieba.post.ui.widgets.compose.share.ShareCard
import com.huanchengfly.tieba.post.ui.widgets.compose.share.ShareSheet
import com.huanchengfly.tieba.post.ui.widgets.compose.share.ThreadShareCard
import com.huanchengfly.tieba.post.ui.widgets.compose.share.toReplyShareCard
import com.huanchengfly.tieba.post.ui.widgets.compose.smoothScrollToItem
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.AppPreferencesUtils.Companion.SUB_POST_NESTED_STYLE_KEY
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.StringUtil
import com.huanchengfly.tieba.post.utils.StringUtil.getShortNumString
import com.huanchengfly.tieba.post.utils.TiebaUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val ThreadGuideStrokeWidth = 1.5.dp
private val NestedDepth1Indent = 60.dp
private val NestedDepth2Indent = 84.dp
private val NestedDepth3Indent = 104.dp
private val NestedRail1X = 34.dp // 16dp root padding + 36dp/2 root avatar center
private val NestedRail2X = 72.dp // 60dp depth-1 indent + 24dp/2 depth-1 avatar center
private val NestedRail3X = 94.dp // 84dp depth-2 indent + 20dp/2 depth-2 avatar center

@Destination
@Composable
fun SubPostsPage(
    navigator: DestinationsNavigator,
    threadId: Long,
    forumId: Long = 0L,
    postId: Long = 0L,
    subPostId: Long = 0L,
    loadFromSubPost: Boolean = false,
    viewModel: SubPostsViewModel = pageViewModel()
) {
    ProvideNavigator(navigator) {
        SubPostsContent(
            viewModel = viewModel,
            forumId = forumId,
            threadId = threadId,
            postId = postId,
            subPostId = subPostId,
            loadFromSubPost = loadFromSubPost,
            onNavigateUp = { navigator.navigateUp() }
        )
    }
}

@Destination(style = EditorSheetStyle::class)
@Composable
fun SubPostsSheetPage(
    navigator: DestinationsNavigator,
    threadId: Long,
    forumId: Long = 0L,
    postId: Long = 0L,
    subPostId: Long = 0L,
    loadFromSubPost: Boolean = false,
    viewModel: SubPostsViewModel = pageViewModel()
) {
    val sheetState = rememberEditorSheetState()
    val lazyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val post by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::post,
        initial = null
    )

    ProvideNavigator(navigator) {
        HalfHeightEditorSheet(
            state = sheetState,
            canClose = true,
            onBack = { sheetState.close() },
            onClosed = { navigator.navigateUp() }
        ) { dragModifier ->
            Column(modifier = Modifier.weight(1f)) {
                // Outside of the content, so that it is there while the replies load
                SubPostsSheetHeader(
                    title = subPostsTitle(post?.get { floor }),
                    // Only the top moves the sheet, everything below just scrolls
                    modifier = dragModifier,
                    onClose = { sheetState.close() },
                    onDoubleTap = {
                        coroutineScope.launch { lazyListState.smoothScrollToItem(0) }
                    }
                )
                SubPostsContent(
                    viewModel = viewModel,
                    forumId = forumId,
                    threadId = threadId,
                    postId = postId,
                    subPostId = subPostId,
                    loadFromSubPost = loadFromSubPost,
                    isSheet = true,
                    lazyListState = lazyListState,
                    onNavigateUp = { sheetState.close() }
                )
            }
        }
    }
}

@Composable
private fun subPostsTitle(floor: Int?): String =
    if (floor != null) {
        stringResource(id = R.string.title_sub_posts, floor)
    } else {
        stringResource(id = R.string.title_sub_posts_default)
    }

@Composable
private fun SubPostsSheetHeader(
    title: String,
    onClose: () -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { currentOnDoubleTap() }) }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(id = R.string.btn_close)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.subtitle1,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SubPostsContent(
    viewModel: SubPostsViewModel,
    forumId: Long,
    threadId: Long,
    postId: Long,
    subPostId: Long = 0L,
    loadFromSubPost: Boolean = false,
    isSheet: Boolean = false,
    lazyListState: LazyListState = rememberLazyListState(),
    onNavigateUp: () -> Unit = {},
) {
    val navigator = LocalNavigator.current
    val account = LocalAccount.current

    LazyLoad(key = viewModel, loaded = viewModel.initialized) {
        viewModel.send(
            SubPostsUiIntent.Load(
                forumId,
                threadId,
                postId,
                subPostId.takeIf { loadFromSubPost } ?: 0L
            )
        )
    }

    val isRefreshing by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::isRefreshing,
        initial = false
    )
    val isLoading by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::isLoading,
        initial = false
    )
    val anti by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::anti,
        initial = null
    )
    val forum by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::forum,
        initial = null
    )
    val thread by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::thread,
        initial = null
    )
    val post by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::post,
        initial = null
    )
    // Entering from a notification only gives the thread and sub-post ids, so prefer the forum
    // and post ids returned by pb/floor over the route arguments for every action
    val resolvedForumId = forum?.get { id }?.takeIf { it != 0L } ?: forumId
    val resolvedPostId = post?.get { id }?.takeIf { it != 0L } ?: postId
    val postContentRenders by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::postContentRenders,
        initial = persistentListOf()
    )
    val subPosts by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::subPosts,
        initial = persistentListOf()
    )
    val currentPage by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::currentPage,
        initial = 1
    )
    val totalCount by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::totalCount,
        initial = 0
    )
    val hasMore by viewModel.uiState.collectPartialAsState(
        prop1 = SubPostsUiState::hasMore,
        initial = true
    )

    val hiddenPostIds by DeletionRepository.posts.hiddenIds.collectAsState()
    val context = LocalContext.current
    val nestedPrefKey = remember { booleanPreferencesKey(SUB_POST_NESTED_STYLE_KEY) }
    val nestedPrefEnabled by remember(context) {
        context.dataStore.data
            .map { it[nestedPrefKey] ?: false }
            .distinctUntilChanged()
    }.collectAsState(initial = context.appPreferences.subPostNestedStyle)
    var nestedSessionToggle by remember(nestedPrefEnabled) { mutableStateOf(nestedPrefEnabled) }
    val nestedEnabled = nestedPrefEnabled && nestedSessionToggle
    val subPostClusters = remember(subPosts, nestedEnabled) {
        if (nestedEnabled) groupSubPostClusters(buildSubPostTree(subPosts)) else persistentListOf()
    }

    // Smart auto-collapse: only initialize collapse state once per newly seen cluster root so
    // loading additional pages or switching modes never re-collapses threads the user opened.
    val seenClusterRootIds = remember(resolvedPostId) { HashSet<Long>() }
    val autoCollapsedClusterIds = remember(resolvedPostId) { HashSet<Long>() }
    val currentAutoCollapsedIds = remember(subPostClusters, resolvedPostId) {
        val newlySeen = subPostClusters.filter { it.root.item.id !in seenClusterRootIds }
        if (newlySeen.isNotEmpty()) {
            val toCollapse = defaultCollapsedClusterIds(newlySeen)
            for (cluster in newlySeen) {
                seenClusterRootIds.add(cluster.root.item.id)
            }
            autoCollapsedClusterIds.addAll(toCollapse)
        }
        autoCollapsedClusterIds.toSet()
    }
    var userToggledClusterIds by remember(resolvedPostId) { mutableStateOf(emptySet<Long>()) }
    var userCollapsedClusterIds by remember(resolvedPostId) { mutableStateOf(emptySet<Long>()) }

    var highlightedSubPostId by remember(resolvedPostId) { mutableStateOf<Long?>(null) }
    var highlightTriggerCount by remember(resolvedPostId) { mutableIntStateOf(0) }
    LaunchedEffect(highlightedSubPostId, highlightTriggerCount) {
        if (highlightedSubPostId != null) {
            delay(1500)
            highlightedSubPostId = null
        }
    }

    val latestClusters = rememberUpdatedState(subPostClusters)
    val latestSubPosts = rememberUpdatedState(subPosts)
    val latestNestedEnabled = rememberUpdatedState(nestedEnabled)
    val latestPost = rememberUpdatedState(post)
    val latestAutoCollapsedIds = rememberUpdatedState(currentAutoCollapsedIds)

    // Subtle fade + lift transition when toggling between Nested <-> Flat views
    val density = LocalDensity.current
    val viewSwitchAlpha = remember { Animatable(1f) }
    val viewSwitchOffsetPx = remember { Animatable(0f) }
    var initializedMode by remember { mutableStateOf(false) }
    LaunchedEffect(nestedEnabled) {
        if (!initializedMode) {
            initializedMode = true
            return@LaunchedEffect
        }
        viewSwitchAlpha.snapTo(0.28f)
        viewSwitchOffsetPx.snapTo(with(density) { 8.dp.toPx() })
        launch {
            viewSwitchAlpha.animateTo(1f, animationSpec = tween(durationMillis = 220))
        }
        launch {
            viewSwitchOffsetPx.animateTo(
                0f,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
            )
        }
    }

    viewModel.onEvent<SubPostsUiEvent.ScrollToSubPosts> {
        delay(20)
        // It can also be the floor itself, which is at the top
        if (subPostId != 0L && latestPost.value?.get { id } == subPostId) return@onEvent
        var expandedTargetCluster = false
        val index = if (latestNestedEnabled.value) {
            val clusters = latestClusters.value
            val clusterIndex = clusters.indexOfFirst { cluster ->
                cluster.root.item.id == subPostId || cluster.replies.any { it.item.id == subPostId }
            }
            if (clusterIndex >= 0) {
                val rootId = clusters[clusterIndex].root.item.id
                val currentlyCollapsed = if (rootId in userToggledClusterIds) {
                    rootId in userCollapsedClusterIds
                } else {
                    rootId in latestAutoCollapsedIds.value
                }
                if (currentlyCollapsed) {
                    userToggledClusterIds = userToggledClusterIds + rootId
                    userCollapsedClusterIds = userCollapsedClusterIds - rootId
                    expandedTargetCluster = true
                    delay(20)
                }
            }
            clusterIndex
        } else {
            latestSubPosts.value.indexOfFirst { it.id == subPostId }
        }
        // At half height the floor would be out of sight, although nobody asked for a reply
        if (isSheet && index < 0) return@onEvent
        if (index >= 0 || !isSheet) lazyListState.scrollToItem(2 + index)
        if (subPostId != 0L && index >= 0) {
            if (expandedTargetCluster) delay(60)
            highlightedSubPostId = subPostId
            highlightTriggerCount++
        }
    }
    viewModel.onEvent<SubPostsUiEvent.ScrollToMyReply> { event ->
        delay(20)
        var expandedTargetCluster = false
        val index = if (latestNestedEnabled.value) {
            val clusters = latestClusters.value
            val clusterIndex = clusters.indexOfFirst { cluster ->
                cluster.root.item.id == event.replyId || cluster.replies.any { it.item.id == event.replyId }
            }
            if (clusterIndex >= 0) {
                val rootId = clusters[clusterIndex].root.item.id
                val currentlyCollapsed = if (rootId in userToggledClusterIds) {
                    rootId in userCollapsedClusterIds
                } else {
                    rootId in latestAutoCollapsedIds.value
                }
                if (currentlyCollapsed) {
                    userToggledClusterIds = userToggledClusterIds + rootId
                    userCollapsedClusterIds = userCollapsedClusterIds - rootId
                    expandedTargetCluster = true
                    delay(20)
                }
            }
            clusterIndex
        } else {
            latestSubPosts.value.indexOfFirst { it.id == event.replyId }
        }
        // The entry before it goes to the top, where the header covers it
        if (index >= 0) {
            lazyListState.smoothScrollToItem(1 + index)
            if (expandedTargetCluster) delay(40)
            highlightedSubPostId = event.replyId
            highlightTriggerCount++
        }
    }

    val confirmDeleteDialogState = rememberDialogState()
    var deleteSubPost by remember { mutableStateOf<ImmutableHolder<SubPostList>?>(null) }
    ConfirmDialog(
        dialogState = confirmDeleteDialogState,
        onConfirm = {
            if (deleteSubPost == null) {
                val isSelfPost = post?.get { resolvedAuthorId } == account?.uid?.toLongOrNull()
                DeletionRepository.deletePost(
                    forumId = resolvedForumId,
                    forumName = forum?.get { name }.orEmpty(),
                    threadId = threadId,
                    postId = resolvedPostId,
                    isMine = isSelfPost,
                    tbs = anti?.get { tbs }?.takeIf { it.isNotEmpty() } ?: account?.tbs,
                )
            } else {
                val isSelfSubPost =
                    deleteSubPost!!.get { resolvedAuthorId } == account?.uid?.toLongOrNull()
                DeletionRepository.deletePost(
                    forumId = resolvedForumId,
                    forumName = forum?.get { name }.orEmpty(),
                    threadId = threadId,
                    postId = deleteSubPost!!.get { id },
                    isMine = isSelfSubPost,
                    tbs = anti?.get { tbs }?.takeIf { it.isNotEmpty() } ?: account?.tbs,
                )
            }
        }
    ) {
        Text(
            text = stringResource(
                id = R.string.message_confirm_delete,
                if (deleteSubPost == null && post != null) stringResource(
                    id = R.string.tip_post_floor,
                    post!!.get { floor })
                else stringResource(id = R.string.this_reply)
            )
        )
    }

    val replyDialogState = rememberDialogState()
    var currentReplyArgs by remember { mutableStateOf<ReplyArgs?>(null) }
    if (currentReplyArgs != null) {
        ReplyDialog(args = currentReplyArgs!!, state = replyDialogState)
    }

    val shareState = rememberDialogState()
    var pendingShareCard by remember { mutableStateOf<ShareCard?>(null) }
    ShareSheet(shareState) {
        pendingShareCard ?: post?.get()?.toReplyShareCard(
            threadId = threadId,
            threadTitle = thread?.get { title }.orEmpty(),
            forumName = forum?.get { name }.orEmpty(),
            forumAvatar = forum?.get { avatar },
            contents = postContentRenders,
            threadAuthorId = thread?.get { author?.id },
        ) ?: ThreadShareCard(
            threadId = threadId,
            forumName = forum?.get { name }.orEmpty(),
            title = thread?.get { title }.orEmpty(),
        )
    }

    onGlobalEvent<GlobalEvent.ReplySuccess>(
        filter = { it.threadId == threadId && it.postId == resolvedPostId }
    ) { event ->
        event.newSubPostId?.let {
            viewModel.send(
                SubPostsUiIntent.LoadMyReply(resolvedForumId, threadId, resolvedPostId, it)
            )
        }
    }

    fun showReplyDialog(args: ReplyArgs) {
        currentReplyArgs = args
        replyDialogState.show()
    }

    fun handleAgreeSubPost(subPost: SubPostList) {
        val hasAgreed = subPost.agree?.hasAgree != 0
        viewModel.send(
            SubPostsUiIntent.Agree(
                resolvedForumId,
                threadId,
                resolvedPostId,
                subPostId = subPost.id,
                agree = !hasAgreed
            )
        )
    }

    fun handleReplySubPost(subPost: SubPostList) {
        showReplyDialog(
            ReplyArgs(
                forumId = resolvedForumId,
                forumName = forum?.get { name } ?: "",
                threadId = threadId,
                postId = resolvedPostId,
                subPostId = subPost.id,
                replyUserId = subPost.resolvedAuthorId,
                replyUserName = subPost.author?.nameShow.takeIf { name -> !name.isNullOrEmpty() }
                    ?: subPost.author?.name,
                replyUserPortrait = subPost.author?.portrait,
            )
        )
    }

    fun handleShareSubPost(subPost: SubPostList, contents: ImmutableList<PbContentRender>) {
        pendingShareCard = subPost.toReplyShareCard(
            threadId = threadId,
            floorPostId = resolvedPostId,
            floor = post?.get { floor } ?: 0,
            threadTitle = thread?.get { title }.orEmpty(),
            forumName = forum?.get { name }.orEmpty(),
            forumAvatar = forum?.get { avatar },
            contents = contents,
            threadAuthorId = thread?.get { author?.id },
        )
        shareState.show()
    }

    val itemMotionModifier = Modifier.graphicsLayer {
        alpha = viewSwitchAlpha.value
        translationY = viewSwitchOffsetPx.value
    }

    StateScreen(
        modifier = Modifier.fillMaxSize(),
        isEmpty = post == null && subPosts.isEmpty(),
        isError = false,
        isLoading = isRefreshing
    ) {
        MyScaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                // The sheet has its own header
                if (!isSheet) TitleCentredToolbar(
                    title = {
                        Text(
                            text = subPostsTitle(post?.get { floor }),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.h6
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateUp) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(id = R.string.btn_close)
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            navigator.navigate(
                                ThreadPageDestination(
                                    forumId = resolvedForumId,
                                    threadId = threadId,
                                    postId = postId
                                )
                            )
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInBrowser,
                                contentDescription = stringResource(id = R.string.btn_open_origin_thread)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (account != null && !LocalContext.current.appPreferences.hideReply) {
                    Column(
                        modifier = Modifier.background(ExtendedTheme.colors.threadBottomBar)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Avatar(
                                data = StringUtil.getAvatarUrl(account.portrait),
                                size = Sizes.Tiny,
                                contentDescription = account.name,
                            )
                            Row(
                                modifier = Modifier
                                    .padding(vertical = 8.dp)
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ExtendedTheme.colors.bottomBarSurface)
                                    .clickable {
                                        val fid = resolvedForumId
                                        val forumName = forum?.get { name }
                                        if (!forumName.isNullOrEmpty()) {
                                            showReplyDialog(
                                                ReplyArgs(
                                                    forumId = fid,
                                                    forumName = forumName,
                                                    threadId = threadId,
                                                    postId = resolvedPostId,
                                                )
                                            )
                                        }
                                    }
                                    .padding(8.dp),
                            ) {
                                Text(
                                    text = stringResource(id = R.string.tip_reply_thread),
                                    style = MaterialTheme.typography.caption,
                                    color = ExtendedTheme.colors.onBottomBarSurface,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .requiredHeightIn(min = if (LocalContext.current.appPreferences.liftUpBottomBar) 16.dp else 0.dp)
                        ) {
                            Spacer(
                                modifier = Modifier
                                    .windowInsetsBottomHeight(WindowInsets.navigationBars)
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            LoadMoreLayout(
                modifier = Modifier.padding(paddingValues),
                isLoading = isLoading,
                onLoadMore = {
                    viewModel.send(
                        SubPostsUiIntent.LoadMore(
                            resolvedForumId,
                            threadId,
                            resolvedPostId,
                            page = currentPage + 1,
                        )
                    )
                },
                loadEnd = !hasMore,
                lazyListState = lazyListState,
                isEmpty = post == null && subPosts.isEmpty(),
            ) {
                MyLazyColumn(state = lazyListState) {
                    item(key = "Post$postId", contentType = "MainPost") {
                        post?.let {
                            Column {
                                PostCard(
                                    postHolder = it,
                                    contentRenders = postContentRenders,
                                    threadId = threadId,
                                    canDelete = { it.resolvedAuthorId == account?.uid?.toLongOrNull() },
                                    showSubPosts = false,
                                    onUserClick = {
                                        navigator.navigate(UserProfilePageDestination(it.id))
                                    },
                                    onAgree = {
                                        val hasAgreed = it.get { agree?.hasAgree != 0 }
                                        viewModel.send(
                                            SubPostsUiIntent.Agree(
                                                resolvedForumId,
                                                threadId,
                                                resolvedPostId,
                                                agree = !hasAgreed
                                            )
                                        )
                                    },
                                    onReplyClick = {
                                        showReplyDialog(
                                            ReplyArgs(
                                                forumId = resolvedForumId,
                                                forumName = forum?.get { name } ?: "",
                                                threadId = threadId,
                                                postId = resolvedPostId,
                                                replyUserId = it.resolvedAuthorId,
                                                replyUserName = it.author?.nameShow.takeIf { name -> !name.isNullOrEmpty() }
                                                    ?: it.author?.name,
                                                replyUserPortrait = it.author?.portrait,
                                            )
                                        )
                                    },
                                    onMenuCopyClick = {
                                        navigator.navigate(
                                            CopyTextDialogPageDestination(it)
                                        )
                                    },
                                    onMenuShareClick = { targetPost ->
                                        pendingShareCard = targetPost.toReplyShareCard(
                                            threadId = threadId,
                                            threadTitle = thread?.get { title }.orEmpty(),
                                            forumName = forum?.get { name }.orEmpty(),
                                            forumAvatar = forum?.get { avatar },
                                            contents = postContentRenders,
                                            threadAuthorId = thread?.get { author?.id },
                                        )
                                        shareState.show()
                                    },
                                ) {
                                    deleteSubPost = null
                                    confirmDeleteDialogState.show()
                                }
                                VerticalDivider(thickness = 2.dp)
                            }
                        }
                    }
                    stickyHeader(key = "SubPostsHeader", contentType = "SubPostsHeader") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ExtendedTheme.colors.background)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    id = R.string.title_sub_posts_header,
                                    totalCount - subPosts.count { it.id in hiddenPostIds }
                                ),
                                style = MaterialTheme.typography.subtitle1,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (nestedPrefEnabled) {
                                SubPostsModeSegmentedControl(
                                    nestedEnabled = nestedEnabled,
                                    onModeChange = { nestedSessionToggle = it }
                                )
                            }
                        }
                    }
                    if (nestedEnabled) {
                        itemsIndexed(
                            items = subPostClusters,
                            key = { _, cluster -> "cluster_${cluster.root.item.id}" },
                            contentType = { _, _ -> "NestedSubPostCluster" }
                        ) { _, cluster ->
                            val rootItem = cluster.root.item
                            val isCollapsed = if (rootItem.id in userToggledClusterIds) {
                                rootItem.id in userCollapsedClusterIds
                            } else {
                                rootItem.id in currentAutoCollapsedIds
                            }
                            val visibleReplies = remember(cluster.replies, hiddenPostIds) {
                                cluster.replies.filter { it.item.id !in hiddenPostIds }
                            }
                            CollapsibleItem(
                                visible = rootItem.id !in hiddenPostIds,
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = tween(220),
                                        placementSpec = spring(
                                            dampingRatio = 0.86f,
                                            stiffness = 380f
                                        ),
                                        fadeOutSpec = tween(160),
                                    )
                                    .then(itemMotionModifier)
                            ) {
                                NestedSubPostClusterItem(
                                    cluster = cluster,
                                    visibleReplies = visibleReplies,
                                    isCollapsed = isCollapsed,
                                    highlightedSubPostId = highlightedSubPostId,
                                    highlightTrigger = highlightTriggerCount,
                                    onToggleCollapse = {
                                        userToggledClusterIds = userToggledClusterIds + rootItem.id
                                        userCollapsedClusterIds = if (isCollapsed) {
                                            userCollapsedClusterIds - rootItem.id
                                        } else {
                                            userCollapsedClusterIds + rootItem.id
                                        }
                                    },
                                    threadId = threadId,
                                    resolvedPostId = resolvedPostId,
                                    threadAuthorId = thread?.get { author?.id },
                                    canDelete = { it.resolvedAuthorId == account?.uid?.toLongOrNull() },
                                    onUserClick = {
                                        navigator.navigate(UserProfilePageDestination(it.id))
                                    },
                                    onAgree = ::handleAgreeSubPost,
                                    onReplyClick = ::handleReplySubPost,
                                    onMenuCopyClick = {
                                        navigator.navigate(CopyTextDialogPageDestination(it))
                                    },
                                    onMenuShareClick = ::handleShareSubPost,
                                    onMenuDeleteClick = {
                                        deleteSubPost = it.wrapImmutable()
                                        confirmDeleteDialogState.show()
                                    },
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = subPosts,
                            key = { _, subPost -> "flat_${subPost.id}" },
                            contentType = { _, _ -> "SubPostItem" }
                        ) { _, item ->
                            CollapsibleItem(
                                visible = item.id !in hiddenPostIds,
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = tween(220),
                                        placementSpec = spring(
                                            dampingRatio = 0.86f,
                                            stiffness = 380f
                                        ),
                                        fadeOutSpec = tween(160),
                                    )
                                    .then(itemMotionModifier)
                            ) {
                                SubPostItem(
                                    item = item,
                                    postedItem = remember(item.id, threadId, resolvedPostId) {
                                        PostedItem.SubPost(threadId, resolvedPostId, item.id)
                                    },
                                    isHighlighted = item.id == highlightedSubPostId,
                                    highlightTrigger = highlightTriggerCount,
                                    canDelete = { it.resolvedAuthorId == account?.uid?.toLongOrNull() },
                                    threadAuthorId = thread?.get { author?.id },
                                    onUserClick = {
                                        navigator.navigate(UserProfilePageDestination(it.id))
                                    },
                                    onAgree = ::handleAgreeSubPost,
                                    onReplyClick = ::handleReplySubPost,
                                    onMenuCopyClick = {
                                        navigator.navigate(CopyTextDialogPageDestination(it))
                                    },
                                    onMenuShareClick = { subPost ->
                                        handleShareSubPost(subPost, item.subPostContentRenders)
                                    },
                                    onMenuDeleteClick = {
                                        deleteSubPost = it.wrapImmutable()
                                        confirmDeleteDialogState.show()
                                    },
                                )
                            }
                        }
                    }
                }
                DeletionOverlay(
                    deletion = DeletionRepository.posts,
                    id = resolvedPostId,
                    onDeleted = onNavigateUp
                )
            }
        }
    }
}

/**
 * Borderless sliding segmented pill for switching between Nested Bubbles (`嵌套视图`) and Flat (`平铺`).
 */
@Composable
private fun SubPostsModeSegmentedControl(
    nestedEnabled: Boolean,
    onModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNight = ExtendedTheme.colors.isNightMode
    val trackColor = ExtendedTheme.colors.chip
    val thumbColor = if (isNight) {
        lerp(ExtendedTheme.colors.card, Color.White, 0.08f)
    } else {
        ExtendedTheme.colors.background
    }
    val nestedTextColor by animateColorAsState(
        targetValue = if (nestedEnabled) ExtendedTheme.colors.text else ExtendedTheme.colors.textSecondary,
        animationSpec = tween(200),
        label = "nestedSegTextColor"
    )
    val flatTextColor by animateColorAsState(
        targetValue = if (!nestedEnabled) ExtendedTheme.colors.text else ExtendedTheme.colors.textSecondary,
        animationSpec = tween(200),
        label = "flatSegTextColor"
    )

    BoxWithConstraints(
        modifier = modifier
            .width(136.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(100))
            .background(trackColor)
            .padding(2.5.dp)
    ) {
        val segmentWidth = maxWidth / 2
        val thumbOffset = animateDpAsState(
            targetValue = if (nestedEnabled) 0.dp else segmentWidth,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
            label = "subPostsSegThumbOffset"
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.value.roundToPx(), 0) }
                .width(segmentWidth)
                .fillMaxHeight()
                .then(
                    if (!isNight) {
                        Modifier.shadow(
                            elevation = 1.5.dp,
                            shape = RoundedCornerShape(100),
                            ambientColor = Color.Black.copy(alpha = 0.12f),
                            spotColor = Color.Black.copy(alpha = 0.12f),
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(RoundedCornerShape(100))
                .background(thumbColor)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (!nestedEnabled) onModeChange(true) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(id = R.string.tip_sub_post_nested_badge),
                    fontSize = 11.5.sp,
                    fontWeight = if (nestedEnabled) FontWeight.SemiBold else FontWeight.Medium,
                    color = nestedTextColor,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (nestedEnabled) onModeChange(false) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(id = R.string.tip_sub_post_flat_badge),
                    fontSize = 11.5.sp,
                    fontWeight = if (!nestedEnabled) FontWeight.SemiBold else FontWeight.Medium,
                    color = flatTextColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun rememberPressScaleState(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f,
): State<Float> {
    val isPressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 600f),
        label = "tactilePressScale",
    )
}

@Composable
private fun rememberHighlightFlashAlpha(
    isHighlighted: Boolean,
    triggerKey: Int,
): State<Float> {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(isHighlighted, triggerKey) {
        if (isHighlighted) {
            alpha.snapTo(0f)
            alpha.animateTo(
                targetValue = 0.14f,
                animationSpec = tween(durationMillis = 140),
            )
            delay(100)
            alpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1150),
            )
        } else if (alpha.value > 0f) {
            alpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 180),
            )
        }
    }
    return alpha.asState()
}

/**
 * Clean borderless thread-line nested sub-posts:
 * - Root comment sits cleanly directly on the sheet with a subtle vertical rail emerging
 *   below its avatar when expanded.
 * - Child replies flow directly on the page background (no chat bubbles) with stepped indentation,
 *   delicate vertical guide lines aligned under each parent avatar, right-aligned like buttons,
 *   stripped `回复 xxx :` prefixes, and smooth collapse/expand into a compact pill.
 */
@Composable
private fun NestedSubPostClusterItem(
    cluster: SubPostCluster,
    visibleReplies: List<SubPostTreeNode>,
    isCollapsed: Boolean,
    highlightedSubPostId: Long?,
    highlightTrigger: Int,
    onToggleCollapse: () -> Unit,
    threadId: Long,
    resolvedPostId: Long,
    threadAuthorId: Long?,
    canDelete: (SubPostList) -> Boolean,
    onUserClick: (User) -> Unit,
    onAgree: (SubPostList) -> Unit,
    onReplyClick: (SubPostList) -> Unit,
    onMenuCopyClick: (String) -> Unit,
    onMenuShareClick: (SubPostList, ImmutableList<PbContentRender>) -> Unit,
    onMenuDeleteClick: (SubPostList) -> Unit,
) {
    val rootItem = cluster.root.item
    val replyCount = visibleReplies.size
    val distinctReplierPortraits = remember(visibleReplies) {
        visibleReplies
            .mapNotNull { it.item.subPost.get().author }
            .distinctBy { it.id }
            .take(3)
            .map { StringUtil.getAvatarUrl(it.portrait) }
    }
    val rootThreadGuideAlpha by animateFloatAsState(
        targetValue = if (replyCount > 0 && !isCollapsed) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "rootThreadGuideAlpha",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (replyCount > 0) 6.dp else 0.dp)
    ) {
        // Root comment matches the floor post (层主) and flat mode pixel-for-pixel
        SubPostItem(
            item = rootItem,
            postedItem = remember(rootItem.id, threadId, resolvedPostId) {
                PostedItem.SubPost(threadId, resolvedPostId, rootItem.id)
            },
            threadAuthorId = threadAuthorId,
            avatarSize = Sizes.Small,
            topPadding = 12.dp,
            bottomPadding = if (replyCount > 0) 6.dp else 12.dp,
            contentSpacing = 8.dp,
            threadGuideAlpha = rootThreadGuideAlpha,
            isHighlighted = rootItem.id == highlightedSubPostId,
            highlightTrigger = highlightTrigger,
            canDelete = canDelete,
            onUserClick = onUserClick,
            onAgree = onAgree,
            onReplyClick = onReplyClick,
            onMenuCopyClick = onMenuCopyClick,
            onMenuShareClick = { subPost ->
                onMenuShareClick(subPost, rootItem.subPostContentRenders)
            },
            onMenuDeleteClick = onMenuDeleteClick,
        )

        if (replyCount > 0) {
            // Collapsed state: compact accent-tinted pill with overlapping avatars
            AnimatedVisibility(
                visible = isCollapsed,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 400f),
                    expandFrom = Alignment.Top,
                ) + fadeIn(tween(200)) + scaleIn(
                    initialScale = 0.94f,
                    transformOrigin = TransformOrigin(0f, 0f),
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                ),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 440f),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(tween(140)) + scaleOut(
                    targetScale = 0.94f,
                    transformOrigin = TransformOrigin(0f, 0f),
                    animationSpec = tween(140),
                ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = NestedDepth1Indent, end = 16.dp, top = 4.dp, bottom = 2.dp)
                ) {
                    CollapsedRepliesPill(
                        replyCount = replyCount,
                        avatarUrls = distinctReplierPortraits,
                        onClick = onToggleCollapse,
                    )
                }
            }

            // Expanded state: borderless flat replies with continuous vertical thread guide lines
            AnimatedVisibility(
                visible = !isCollapsed,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                    expandFrom = Alignment.Top,
                ) + fadeIn(tween(220)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.94f, stiffness = 440f),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(tween(150)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    visibleReplies.forEachIndexed { index, replyNode ->
                        val nextVisualDepth = visibleReplies
                            .getOrNull(index + 1)
                            ?.depth
                            ?.coerceIn(1, MAX_SUB_POST_VISUAL_DEPTH)
                        NestedReplyRow(
                            node = replyNode,
                            postedItem = remember(replyNode.item.id, threadId, resolvedPostId) {
                                PostedItem.SubPost(threadId, resolvedPostId, replyNode.item.id)
                            },
                            nextVisualDepth = nextVisualDepth,
                            isLastReply = index == visibleReplies.lastIndex,
                            threadAuthorId = threadAuthorId,
                            isHighlighted = replyNode.item.id == highlightedSubPostId,
                            highlightTrigger = highlightTrigger,
                            canDelete = canDelete,
                            onUserClick = onUserClick,
                            onAgree = onAgree,
                            onReplyClick = onReplyClick,
                            onMenuCopyClick = onMenuCopyClick,
                            onMenuShareClick = onMenuShareClick,
                            onMenuDeleteClick = onMenuDeleteClick,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = NestedDepth1Indent, end = 16.dp, top = 4.dp, bottom = 2.dp)
                    ) {
                        CollapseRepliesNeutralPill(
                            replyCount = replyCount,
                            onClick = onToggleCollapse,
                        )
                    }
                }
            }
        }
    }
}

private fun nestedReplyIndent(visualDepth: Int): Dp = when (visualDepth) {
    1 -> NestedDepth1Indent
    2 -> NestedDepth2Indent
    else -> NestedDepth3Indent
}

private fun nestedReplyAvatarSize(visualDepth: Int): Dp = when (visualDepth) {
    1 -> 24.dp
    else -> 20.dp
}

private fun nestedReplyFontSize(visualDepth: Int) = when (visualDepth) {
    1 -> 14.sp
    else -> 13.5.sp
}

@Composable
private fun nestedThreadGuideColor(): Color {
    val isNight = ExtendedTheme.colors.isNightMode
    return ExtendedTheme.colors.textSecondary.copy(alpha = if (isNight) 0.22f else 0.16f)
}

@Composable
private fun NestedReplyRow(
    node: SubPostTreeNode,
    postedItem: PostedItem,
    nextVisualDepth: Int?,
    isLastReply: Boolean,
    threadAuthorId: Long?,
    isHighlighted: Boolean = false,
    highlightTrigger: Int = 0,
    canDelete: (SubPostList) -> Boolean,
    onUserClick: (User) -> Unit,
    onAgree: (SubPostList) -> Unit,
    onReplyClick: (SubPostList) -> Unit,
    onMenuCopyClick: (String) -> Unit,
    onMenuShareClick: (SubPostList, ImmutableList<PbContentRender>) -> Unit,
    onMenuDeleteClick: (SubPostList) -> Unit,
) {
    val item = node.item
    val (subPostHolder, originalRenders, blocked) = item
    val subPost = subPostHolder.get()
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val coroutineScope = rememberCoroutineScope()
    val visualDepth = node.depth.coerceIn(1, MAX_SUB_POST_VISUAL_DEPTH)
    val startIndent = nestedReplyIndent(visualDepth)
    val childAvatarSize = nestedReplyAvatarSize(visualDepth)
    val childFontSize = nestedReplyFontSize(visualDepth)
    val rowTopPadding = 6.dp
    val rowBottomPadding = 8.dp

    val strippedContent = remember(subPost.id, subPost.content) {
        stripLeadingReplyPrefix(subPost.content)
    }
    val isEmoticonOnly = remember(strippedContent) {
        isEmoticonOnlyContent(strippedContent)
    }
    val displayRenders = remember(subPost.id, strippedContent, originalRenders) {
        if (strippedContent === subPost.content) {
            originalRenders
        } else {
            strippedContent.renders.withThumbnails(subPost.id)
        }
    }

    val author = subPost.author
    val displayName = remember(author) {
        author?.nameShow?.takeIf { it.isNotBlank() } ?: author?.name.orEmpty()
    }
    val isLz = author != null && threadAuthorId != null && author.id == threadAuthorId
    val bawuType = author?.bawuType
    val relativeTime = remember(subPost.time) {
        DateTimeUtils.getRelativeTimeString(App.INSTANCE, subPost.time.toLong())
    }
    val hasAgreed = subPost.agree?.hasAgree == 1
    val agreeNum = subPost.agree?.diffAgreeNum ?: 0L
    val guideColor = nestedThreadGuideColor()
    val accentColor = ExtendedTheme.colors.accent
    val pressTintColor = ExtendedTheme.colors.text
    val highlightAlpha = rememberHighlightFlashAlpha(isHighlighted, highlightTrigger)
    val rowInteractionSource = remember { MutableInteractionSource() }
    val isPressed by rowInteractionSource.collectIsPressedAsState()
    val pressOverlayAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.055f else 0f,
        animationSpec = tween(durationMillis = 100),
        label = "nestedRowPressAlpha",
    )
    val menuState = rememberMenuState()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val strokePx = ThreadGuideStrokeWidth.toPx()
                val bottomStopInset = 8.dp.toPx()
                val railEndIfStopped = (size.height - bottomStopInset).coerceAtLeast(12.dp.toPx())
                val avatarStemStartY = (rowTopPadding + childAvatarSize + 5.dp).toPx()

                // Rail 1 (root -> depth 1+): runs seamlessly from root avatar center
                val rail1X = NestedRail1X.toPx()
                val rail1EndY = if (isLastReply) railEndIfStopped else size.height
                drawLine(
                    color = guideColor,
                    start = Offset(rail1X, 0f),
                    end = Offset(rail1X, rail1EndY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )

                // Rail 2 (depth 1 -> depth 2+): originates below depth-1 avatar when it has children
                val rail2X = NestedRail2X.toPx()
                if (visualDepth == 1 && (nextVisualDepth ?: 0) >= 2) {
                    if (avatarStemStartY < size.height) {
                        drawLine(
                            color = guideColor,
                            start = Offset(rail2X, avatarStemStartY),
                            end = Offset(rail2X, size.height),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round,
                        )
                    }
                } else if (visualDepth >= 2) {
                    val rail2EndY = if ((nextVisualDepth ?: 0) >= 2) size.height else railEndIfStopped
                    drawLine(
                        color = guideColor,
                        start = Offset(rail2X, 0f),
                        end = Offset(rail2X, rail2EndY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                }

                // Rail 3 (depth 2 -> depth 3+): originates below depth-2 avatar when it has children
                val rail3X = NestedRail3X.toPx()
                if (visualDepth == 2 && (nextVisualDepth ?: 0) >= 3) {
                    if (avatarStemStartY < size.height) {
                        drawLine(
                            color = guideColor,
                            start = Offset(rail3X, avatarStemStartY),
                            end = Offset(rail3X, size.height),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round,
                        )
                    }
                } else if (visualDepth >= 3) {
                    val rail3EndY = if ((nextVisualDepth ?: 0) >= 3) size.height else railEndIfStopped
                    drawLine(
                        color = guideColor,
                        start = Offset(rail3X, 0f),
                        end = Offset(rail3X, rail3EndY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                }

                // Subtle rounded highlight / press tint confined to the reply body region (never over rails)
                val flashAlpha = highlightAlpha.value
                if (pressOverlayAlpha > 0f || flashAlpha > 0f) {
                    val highlightLeft = (startIndent - 6.dp).toPx().coerceAtLeast(0f)
                    val highlightRight = (size.width - 10.dp.toPx()).coerceAtLeast(highlightLeft)
                    val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    val rectTop = 2.dp.toPx()
                    val rectHeight = (size.height - 4.dp.toPx()).coerceAtLeast(0f)
                    if (pressOverlayAlpha > 0f) {
                        drawRoundRect(
                            color = pressTintColor.copy(alpha = pressOverlayAlpha),
                            topLeft = Offset(highlightLeft, rectTop),
                            size = Size(highlightRight - highlightLeft, rectHeight),
                            cornerRadius = corner,
                        )
                    }
                    if (flashAlpha > 0f) {
                        drawRoundRect(
                            color = accentColor.copy(alpha = flashAlpha),
                            topLeft = Offset(highlightLeft, rectTop),
                            size = Size(highlightRight - highlightLeft, rectHeight),
                            cornerRadius = corner,
                        )
                    }
                }
            }
            .padding(
                start = startIndent,
                end = 16.dp,
                top = rowTopPadding,
                bottom = rowBottomPadding,
            )
    ) {
        BlockableContent(
            blocked = blocked,
            blockedTip = {
                BlockTip(
                    text = {
                        Text(
                            text = stringResource(id = R.string.tip_blocked_sub_post),
                            style = MaterialTheme.typography.caption
                        )
                    }
                )
            }
        ) {
            LongClickMenu(
                menuState = menuState,
                interactionSource = rowInteractionSource,
                indication = null,
                menuContent = {
                    if (!context.appPreferences.hideReply) {
                        DropdownMenuItem(
                            onClick = {
                                onReplyClick(subPost)
                                menuState.expanded = false
                            }
                        ) {
                            Text(text = stringResource(id = R.string.btn_reply))
                        }
                    }
                    DropdownMenuItem(
                        onClick = {
                            onMenuCopyClick(
                                originalRenders.joinToString("\n") { it.toString() }
                            )
                            menuState.expanded = false
                        }
                    ) {
                        Text(text = stringResource(id = R.string.menu_copy))
                    }
                    DropdownMenuItem(
                        onClick = {
                            onMenuShareClick(subPost, originalRenders)
                            menuState.expanded = false
                        }
                    ) {
                        Text(text = stringResource(id = R.string.title_share))
                    }
                    DropdownMenuItem(
                        onClick = {
                            coroutineScope.launch {
                                TiebaUtil.reportPost(
                                    context,
                                    navigator,
                                    subPost.id.toString()
                                )
                            }
                            menuState.expanded = false
                        }
                    ) {
                        Text(text = stringResource(id = R.string.title_report))
                    }
                    if (canDelete(subPost)) {
                        DropdownMenuItem(
                            onClick = {
                                onMenuDeleteClick(subPost)
                                menuState.expanded = false
                            }
                        ) {
                            Text(text = stringResource(id = R.string.title_delete))
                        }
                    }
                },
                onClick = { onReplyClick(subPost) }
                    .takeUnless { context.appPreferences.hideReply }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    if (author != null) {
                        Avatar(
                            data = StringUtil.getAvatarUrl(author.portrait),
                            size = childAvatarSize,
                            contentDescription = displayName,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .clip(CircleShape)
                                .clickable { onUserClick(author) }
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        // Header row: Author + LZ/bawu + ▸ parent on left, aligned agree button on right
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (displayName.isNotEmpty()) {
                                    Text(
                                        text = displayName,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ExtendedTheme.colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable(enabled = author != null) {
                                                author?.let(onUserClick)
                                            }
                                    )
                                }
                                if (isLz) {
                                    Text(
                                        text = stringResource(id = R.string.tip_lz),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ExtendedTheme.colors.accent,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(100))
                                            .background(ExtendedTheme.colors.accent.copy(alpha = 0.12f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                } else if (!bawuType.isNullOrBlank()) {
                                    Text(
                                        text = bawuType,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ExtendedTheme.colors.accent,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(100))
                                            .background(ExtendedTheme.colors.accent.copy(alpha = 0.12f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                if (node.depth >= 2 && !node.parentAuthorName.isNullOrBlank()) {
                                    Text(
                                        text = "▸ ${node.parentAuthorName}",
                                        fontSize = 11.5.sp,
                                        color = ExtendedTheme.colors.textSecondary.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                            }

                            SubPostNestedAgreeBtn(
                                hasAgreed = hasAgreed,
                                agreeNum = agreeNum,
                                onClick = { onAgree(subPost) },
                            )
                        }

                        // Reply body directly on page background, flush-left with author name
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 3.dp)
                        ) {
                            displayRenders.fastForEach { render ->
                                if (render is TextContentRender) {
                                    PbContentText(
                                        text = render.text,
                                        fontSize = if (isEmoticonOnly) 24.sp else childFontSize,
                                        emoticonSize = if (isEmoticonOnly) 1.1f else 0.9f,
                                        style = MaterialTheme.typography.body1,
                                        lineSpacing = if (isEmoticonOnly) 0.sp else 1.sp
                                    )
                                } else {
                                    render.Render()
                                }
                            }
                        }

                        // Subtle footer timestamp (and shadowban indicator via PostDescription)
                        CompositionLocalProvider(
                            LocalTextStyle provides MaterialTheme.typography.caption.copy(
                                fontSize = 11.sp,
                                color = ExtendedTheme.colors.textSecondary.copy(alpha = 0.72f),
                            )
                        ) {
                            Box(modifier = Modifier.padding(top = 3.dp)) {
                                PostDescription(
                                    text = relativeTime,
                                    item = postedItem,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubPostNestedAgreeBtn(
    hasAgreed: Boolean,
    agreeNum: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animatedColor by animateColorAsState(
        targetValue = if (hasAgreed) ExtendedTheme.colors.accent else ExtendedTheme.colors.textSecondary.copy(alpha = 0.78f),
        animationSpec = tween(180),
        label = "nestedAgreeColor"
    )
    val heartScale = remember { Animatable(1f) }
    var previousAgreed by remember { mutableStateOf(hasAgreed) }
    LaunchedEffect(hasAgreed) {
        if (hasAgreed && !previousAgreed) {
            heartScale.snapTo(1f)
            heartScale.animateTo(
                1.34f,
                animationSpec = spring(dampingRatio = 0.45f, stiffness = 700f)
            )
            heartScale.animateTo(
                1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 500f)
            )
        }
        previousAgreed = hasAgreed
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (agreeNum > 0) {
            Text(
                text = agreeNum.getShortNumString(),
                color = animatedColor,
                style = MaterialTheme.typography.caption.copy(
                    fontSize = 11.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
        Icon(
            imageVector = if (hasAgreed) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = stringResource(id = R.string.title_agree),
            tint = animatedColor,
            modifier = Modifier
                .size(15.dp)
                .graphicsLayer {
                    scaleX = heartScale.value
                    scaleY = heartScale.value
                }
        )
    }
}

@Composable
private fun CollapsedRepliesPill(
    replyCount: Int,
    avatarUrls: List<String>,
    onClick: () -> Unit,
) {
    val isNight = ExtendedTheme.colors.isNightMode
    val pillBg = ExtendedTheme.colors.accent.copy(alpha = if (isNight) 0.16f else 0.10f)
    val ringColor = ExtendedTheme.colors.background
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScaleState(interactionSource)

    Row(
        modifier = Modifier
            .graphicsLayer {
                val scale = pressScale.value
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(100))
            .background(pillBg)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (avatarUrls.isNotEmpty()) {
            OverlappingMiniAvatars(
                avatarUrls = avatarUrls,
                ringColor = ringColor,
            )
        }
        Text(
            text = stringResource(id = R.string.tip_sub_post_collapsed_count, replyCount),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ExtendedTheme.colors.accent,
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(id = R.string.desc_sub_post_expand),
            tint = ExtendedTheme.colors.accent,
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
private fun OverlappingMiniAvatars(
    avatarUrls: List<String>,
    ringColor: Color,
) {
    val avatarSize = 16.dp
    val ringPadding = 1.5.dp
    val outerSize = avatarSize + ringPadding * 2
    val overlapStep = 12.dp
    val totalWidth = outerSize + overlapStep * (avatarUrls.size - 1).coerceAtLeast(0)

    Box(
        modifier = Modifier
            .width(totalWidth)
            .height(outerSize),
        contentAlignment = Alignment.CenterStart,
    ) {
        avatarUrls.forEachIndexed { index, url ->
            Box(
                modifier = Modifier
                    .offset(x = overlapStep * index)
                    .size(outerSize)
                    .clip(CircleShape)
                    .background(ringColor)
                    .padding(ringPadding),
                contentAlignment = Alignment.Center
            ) {
                Avatar(
                    data = url,
                    size = avatarSize,
                    contentDescription = null,
                )
            }
        }
    }
}

@Composable
private fun CollapseRepliesNeutralPill(
    replyCount: Int,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScaleState(interactionSource)

    Row(
        modifier = Modifier
            .graphicsLayer {
                val scale = pressScale.value
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(100))
            .background(ExtendedTheme.colors.chip)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = stringResource(id = R.string.tip_sub_post_collapse_count, replyCount),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = ExtendedTheme.colors.textSecondary,
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = stringResource(id = R.string.desc_sub_post_collapse),
            tint = ExtendedTheme.colors.textSecondary,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun SubPostItem(
    item: SubPostItemData,
    postedItem: PostedItem,
    threadAuthorId: Long? = null,
    avatarSize: Dp = Sizes.Small,
    horizontalStartPadding: Dp = 16.dp,
    topPadding: Dp = 12.dp,
    bottomPadding: Dp = 12.dp,
    contentSpacing: Dp = 8.dp,
    threadGuideAlpha: Float = 0f,
    isHighlighted: Boolean = false,
    highlightTrigger: Int = 0,
    canDelete: (SubPostList) -> Boolean = { false },
    onUserClick: (User) -> Unit = {},
    onAgree: (SubPostList) -> Unit = {},
    onReplyClick: (SubPostList) -> Unit = {},
    onMenuCopyClick: ((String) -> Unit)? = null,
    onMenuShareClick: ((SubPostList) -> Unit)? = null,
    onMenuDeleteClick: ((SubPostList) -> Unit)? = null,
) {
    val (subPost, contentRenders, blocked) = item
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val coroutineScope = rememberCoroutineScope()
    val author = remember(subPost) { subPost.get { author }?.wrapImmutable() }
    val hasAgreed = remember(subPost) {
        subPost.get { agree?.hasAgree == 1 }
    }
    val agreeNum = remember(subPost) {
        subPost.get { agree?.diffAgreeNum ?: 0L }
    }
    val menuState = rememberMenuState()
    val accentColor = ExtendedTheme.colors.accent
    val guideColor = nestedThreadGuideColor()
    val highlightAlpha = rememberHighlightFlashAlpha(isHighlighted, highlightTrigger)

    // Apply padding directly here (not via Card's built-in 16dp horizontal/vertical padding)
    // so level-1 sub-posts align pixel-for-pixel with the floor PostCard (16dp start/end, 36dp avatar)
    // in both Flat and Nested modes without double indentation.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val flashAlpha = highlightAlpha.value
                if (flashAlpha > 0f) {
                    drawRect(color = accentColor.copy(alpha = flashAlpha))
                }
                if (threadGuideAlpha > 0.01f) {
                    val railX = (horizontalStartPadding + avatarSize / 2).toPx()
                    val stemTopY = (topPadding + avatarSize + 6.dp).toPx()
                    if (stemTopY < size.height) {
                        drawLine(
                            color = guideColor.copy(alpha = guideColor.alpha * threadGuideAlpha),
                            start = Offset(railX, stemTopY),
                            end = Offset(railX, size.height),
                            strokeWidth = ThreadGuideStrokeWidth.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
            .padding(
                start = horizontalStartPadding,
                end = 16.dp,
                top = topPadding,
                bottom = bottomPadding
            )
    ) {
        BlockableContent(
            blocked = blocked,
            blockedTip = { BlockTip(text = { Text(text = stringResource(id = R.string.tip_blocked_sub_post)) }) },
        ) {
            LongClickMenu(
                menuState = menuState,
                indication = null,
                menuContent = {
                    if (!context.appPreferences.hideReply) {
                        DropdownMenuItem(
                            onClick = {
                                onReplyClick(subPost.get())
                                menuState.expanded = false
                            }
                        ) {
                            Text(text = stringResource(id = R.string.btn_reply))
                        }
                    }
                    if (onMenuCopyClick != null) {
                        DropdownMenuItem(
                            onClick = {
                                onMenuCopyClick(contentRenders.joinToString("\n") { it.toString() })
                                menuState.expanded = false
                            }
                        ) {
                            Text(text = stringResource(id = R.string.menu_copy))
                        }
                    }
                    if (onMenuShareClick != null) {
                        DropdownMenuItem(
                            onClick = {
                                onMenuShareClick(subPost.get())
                                menuState.expanded = false
                            }
                        ) {
                            Text(text = stringResource(id = R.string.title_share))
                        }
                    }
                    DropdownMenuItem(
                        onClick = {
                            coroutineScope.launch {
                                TiebaUtil.reportPost(context, navigator, subPost.get { id }.toString())
                            }
                            menuState.expanded = false
                        }
                    ) {
                        Text(text = stringResource(id = R.string.title_report))
                    }
                    if (canDelete(subPost.get()) && onMenuDeleteClick != null) {
                        DropdownMenuItem(
                            onClick = {
                                onMenuDeleteClick(subPost.get())
                                menuState.expanded = false
                            }
                        ) {
                            Text(text = stringResource(id = R.string.title_delete))
                        }
                    }
                },
                onClick = { onReplyClick(subPost.get()) }.takeUnless { context.appPreferences.hideReply }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (author != null) {
                        UserHeader(
                            avatar = {
                                Avatar(
                                    data = StringUtil.getAvatarUrl(author.get { portrait }),
                                    size = avatarSize,
                                    contentDescription = null
                                )
                            },
                            name = {
                                UserNameText(
                                    userName = StringUtil.getUsernameAnnotatedString(
                                        LocalContext.current,
                                        author.get { name },
                                        author.get { nameShow }
                                    ),
                                    userLevel = author.get { level_id },
                                    levelName = author.get { level_name },
                                    isLz = author.get { id } == threadAuthorId,
                                    bawuType = author.get { bawuType },
                                )
                            },
                            desc = {
                                PostDescription(
                                    text = DateTimeUtils.getRelativeTimeString(
                                        App.INSTANCE,
                                        subPost.get { time }.toLong()
                                    ),
                                    item = postedItem
                                )
                            },
                            onClick = {
                                onUserClick(author.get())
                            }
                        ) {
                            PostAgreeBtn(
                                hasAgreed = hasAgreed,
                                agreeNum = agreeNum,
                                onClick = { onAgree(subPost.get()) }
                            )
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(contentSpacing),
                        modifier = Modifier
                            .padding(start = avatarSize + 8.dp, top = 8.dp)
                            .fillMaxWidth()
                    ) {
                        contentRenders.fastForEach { it.Render() }
                    }
                }
            }
        }
    }
}
