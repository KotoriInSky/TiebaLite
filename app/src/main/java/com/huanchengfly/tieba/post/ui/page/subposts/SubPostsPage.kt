package com.huanchengfly.tieba.post.ui.page.subposts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.bawuType
import com.huanchengfly.tieba.post.api.models.protos.resolvedAuthorId
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.onEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.repository.DeletionRepository
import com.huanchengfly.tieba.post.repository.PostedItem
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.threadBottomBar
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
import com.huanchengfly.tieba.post.ui.widgets.compose.Card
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
import com.huanchengfly.tieba.post.ui.widgets.compose.smoothScrollToItem
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.StringUtil
import com.huanchengfly.tieba.post.utils.TiebaUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    viewModel.onEvent<SubPostsUiEvent.ScrollToSubPosts> {
        delay(20)
        // It can also be the floor itself, which is at the top
        if (subPostId != 0L && post?.get { id } == subPostId) return@onEvent
        val index = subPosts.indexOfFirst { it.id == subPostId }
        // At half height the floor would be out of sight, although nobody asked for a reply
        if (isSheet && index < 0) return@onEvent
        lazyListState.scrollToItem(2 + index)
    }
    viewModel.onEvent<SubPostsUiEvent.ScrollToMyReply> { event ->
        delay(20)
        val index = subPosts.indexOfFirst { it.id == event.replyId }
        // The entry before it goes to the top, where the header covers it
        if (index >= 0) lazyListState.smoothScrollToItem(1 + index)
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
                            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.h6)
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
//                            subPostId,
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
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    id = R.string.title_sub_posts_header,
                                    totalCount - subPosts.count { it.id in hiddenPostIds }
                                ),
                                style = MaterialTheme.typography.subtitle1
                            )
                        }
                    }
                    itemsIndexed(
                        items = subPosts,
                        key = { _, subPost -> subPost.id },
                        contentType = { _, _ -> "SubPostItem" }
                    ) { index, item ->
                        CollapsibleItem(
                            visible = item.id !in hiddenPostIds,
                            modifier = Modifier.animateItem(
                                placementSpec = null,
                                fadeOutSpec = null
                            )
                        ) {
                            SubPostItem(
                                item = item,
                                postedItem = remember(item.id, threadId, resolvedPostId) {
                                    PostedItem.SubPost(threadId, resolvedPostId, item.id)
                                },
                                canDelete = { it.resolvedAuthorId == account?.uid?.toLongOrNull() },
                                threadAuthorId = thread?.get { author?.id },
                                onUserClick = {
                                    navigator.navigate(UserProfilePageDestination(it.id))
                                },
                                onAgree = {
                                    val hasAgreed = it.agree?.hasAgree != 0
                                    viewModel.send(
                                        SubPostsUiIntent.Agree(
                                            resolvedForumId,
                                            threadId,
                                            resolvedPostId,
                                            subPostId = it.id,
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
                                            subPostId = it.id,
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
//                                TiebaUtil.copyText(context, it)
                                },
                                onMenuDeleteClick = {
                                    deleteSubPost = it.wrapImmutable()
                                    confirmDeleteDialogState.show()
                                },
                            )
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

@Composable
private fun SubPostItem(
    item: SubPostItemData,
    postedItem: PostedItem,
    threadAuthorId: Long? = null,
    canDelete: (SubPostList) -> Boolean = { false },
    onUserClick: (User) -> Unit = {},
    onAgree: (SubPostList) -> Unit = {},
    onReplyClick: (SubPostList) -> Unit = {},
    onMenuCopyClick: ((String) -> Unit)? = null,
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
    BlockableContent(
        blocked = blocked,
        blockedTip = { BlockTip(text = { Text(text = stringResource(id = R.string.tip_blocked_sub_post)) }) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
            Card(
                header = {
                    if (author != null) {
                        UserHeader(
                            avatar = {
                                Avatar(
                                    data = StringUtil.getAvatarUrl(author.get { portrait }),
                                    size = Sizes.Small,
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
                },
                content = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .padding(start = Sizes.Small + 8.dp)
                            .fillMaxWidth()
                    ) {
                        contentRenders.fastForEach { it.Render() }
                    }
                }
            )
        }
    }
}