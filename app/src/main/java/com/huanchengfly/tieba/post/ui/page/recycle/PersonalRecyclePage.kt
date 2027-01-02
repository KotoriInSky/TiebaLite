package com.huanchengfly.tieba.post.ui.page.recycle

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Tab
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.PersonalRecycleCategory
import com.huanchengfly.tieba.post.repository.PersonalRecycleItem
import com.huanchengfly.tieba.post.repository.RecycleRepository
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumRuleDetailPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.WebViewPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.ClickMenu
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.Container
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.PagerTabIndicator
import com.huanchengfly.tieba.post.ui.widgets.compose.TabRow
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberMenuState
import com.huanchengfly.tieba.post.ui.widgets.compose.slideToPage
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Destination
@Composable
fun PersonalRecyclePage(
    navigator: DestinationsNavigator,
    viewModel: PersonalRecycleViewModel = viewModel(),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    val categories = PersonalRecycleCategory.entries
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { categories.size })
    val currentCategory = categories[pagerState.currentPage]

    LaunchedEffect(Unit) {
        viewModel.preloadAllIfNeeded()
    }

    PersonalRecycleDialogsHost(
        viewModel = viewModel,
        uiState = uiState,
        navigator = navigator,
    ) { onDeleteItem, onClearAll, onAppealItem ->
        MyScaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                TitleCentredToolbar(
                    title = {
                        Text(text = stringResource(id = R.string.title_personal_recycle))
                    },
                    navigationIcon = {
                        BackNavigationIcon(onBackPressed = { navigator.navigateUp() })
                    },
                    actions = {
                        val menuState = rememberMenuState()
                        ClickMenu(
                            menuState = menuState,
                            menuContent = {
                                if (uiState.hasAnyLoadedItem) {
                                    DropdownMenuItem(
                                        enabled = !uiState.isClearingAll,
                                        onClick = {
                                            dismiss()
                                            onClearAll()
                                        },
                                    ) {
                                        Text(text = stringResource(id = R.string.btn_recycle_clear_all))
                                    }
                                }
                                DropdownMenuItem(
                                    onClick = {
                                        dismiss()
                                        navigator.navigate(
                                            WebViewPageDestination(
                                                initialUrl = RecycleRepository.buildPersonalRecycleWebUrl(
                                                    currentCategory
                                                )
                                            )
                                        )
                                    },
                                ) {
                                    Text(text = stringResource(id = R.string.btn_recycle_open_web))
                                }
                            },
                        ) {
                            IconButton(onClick = { menuState.expanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(id = R.string.btn_more),
                                )
                            }
                        }
                    },
                ) {
                    TabRow(
                        selectedTabIndex = pagerState.currentPage,
                        backgroundColor = Color.Transparent,
                        contentColor = ExtendedTheme.colors.onTopBar,
                        indicator = { tabPositions ->
                            PagerTabIndicator(
                                pagerState = pagerState,
                                tabPositions = tabPositions,
                            )
                        },
                        divider = {},
                    ) {
                        categories.forEachIndexed { index, category ->
                            val selected = pagerState.currentPage == index
                            Tab(
                                selected = selected,
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.slideToPage(index)
                                    }
                                },
                                text = {
                                    Text(
                                        text = categoryLabel(category),
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                    }
                }
            },
        ) { contentPadding ->
            HorizontalPager(
                state = pagerState,
                contentPadding = contentPadding,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxSize(),
            ) { pageIndex ->
                val category = categories[pageIndex]
                val tabState = uiState.tab(category)
                PersonalRecycleTabContent(
                    category = category,
                    tabState = tabState,
                    isVip = uiState.isVip,
                    deletingKeys = uiState.deletingKeys,
                    checkingPhoneKey = uiState.checkingPhoneKey,
                    onRefresh = { viewModel.refresh(category, showRefreshing = true) },
                    onLoadMore = { viewModel.loadMore(category) },
                    onOpenForum = { forumName ->
                        if (forumName.isNotBlank()) {
                            navigator.navigate(ForumPageDestination(forumName))
                        }
                    },
                    onOpenForumRule = { forumId ->
                        if (forumId > 0L) {
                            navigator.navigate(ForumRuleDetailPageDestination(forumId))
                        }
                    },
                    onDeleteClick = onDeleteItem,
                    onAppealClick = { item ->
                        if (item.category == PersonalRecycleCategory.SYSTEM && item.postTag == "2") {
                            context.toastShort(R.string.toast_recycle_unsupported_appeal)
                        } else {
                            onAppealItem(item)
                        }
                    },
                    onOpenWebFallback = {
                        navigator.navigate(
                            WebViewPageDestination(
                                initialUrl = RecycleRepository.buildPersonalRecycleWebUrl(category)
                            )
                        )
                    },
                    addBottomNavPadding = true,
                )
            }
        }
    }
}

@Composable
private fun PersonalRecycleDialogsHost(
    viewModel: PersonalRecycleViewModel,
    uiState: PersonalRecycleUiState,
    navigator: DestinationsNavigator,
    content: @Composable (
        onDeleteItem: (PersonalRecycleItem) -> Unit,
        onClearAll: () -> Unit,
        onAppealItem: (PersonalRecycleItem) -> Unit,
    ) -> Unit,
) {
    val context = LocalContext.current

    var pendingDeleteItem by remember { mutableStateOf<PersonalRecycleItem?>(null) }
    val deleteOneDialogState = rememberDialogState()
    val clearAllDialogState = rememberDialogState()

    var quickRestoreTarget by remember { mutableStateOf<Pair<PersonalRecycleItem, Int>?>(null) }
    val quickRestoreDialogState = rememberDialogState()
    val svipTipDialogState = rememberDialogState()

    ConfirmDialog(
        dialogState = deleteOneDialogState,
        onConfirm = {
            val target = pendingDeleteItem ?: return@ConfirmDialog
            pendingDeleteItem = null
            viewModel.deleteItem(target) { _, msg -> context.toastShort(msg) }
        },
        onCancel = { pendingDeleteItem = null },
        title = { Text(text = stringResource(id = R.string.title_recycle_delete_item)) },
        confirmText = stringResource(id = R.string.btn_delete),
        cancelText = stringResource(id = R.string.button_cancel),
    ) {
        Text(
            text = stringResource(id = R.string.message_recycle_delete_irreversible),
            color = ExtendedTheme.colors.textSecondary,
        )
    }

    ConfirmDialog(
        dialogState = clearAllDialogState,
        onConfirm = {
            viewModel.clearAll { _, msg -> context.toastShort(msg) }
        },
        title = { Text(text = stringResource(id = R.string.title_recycle_clear_all)) },
        confirmText = stringResource(id = R.string.btn_recycle_clear_all),
        cancelText = stringResource(id = R.string.button_cancel),
    ) {
        Text(
            text = stringResource(id = R.string.message_recycle_clear_all_irreversible),
            color = ExtendedTheme.colors.textSecondary,
        )
    }

    Dialog(
        dialogState = quickRestoreDialogState,
        onDismiss = { quickRestoreTarget = null },
        title = { Text(text = stringResource(id = R.string.title_recycle_quick_restore)) },
        buttons = {
            DialogPositiveButton(
                text = stringResource(id = R.string.btn_recycle_quick_restore),
                onClick = {
                    val target = quickRestoreTarget?.first ?: return@DialogPositiveButton
                    navigator.navigate(
                        WebViewPageDestination(
                            initialUrl = RecycleRepository.buildSystemQuickRestoreUrl(
                                threadId = target.threadId,
                                postId = target.postId,
                            )
                        )
                    )
                },
            )
            DialogNegativeButton(
                text = stringResource(id = R.string.btn_recycle_manual_appeal),
                onClick = {
                    val target = quickRestoreTarget?.first ?: return@DialogNegativeButton
                    navigator.navigate(
                        WebViewPageDestination(
                            initialUrl = RecycleRepository.buildSystemAppealUrl(
                                threadId = target.threadId,
                                postId = target.postId,
                            )
                        )
                    )
                },
            )
        },
    ) {
        val left = quickRestoreTarget?.second ?: 0
        Text(
            text = stringResource(id = R.string.message_recycle_quick_restore, left),
            color = ExtendedTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }

    Dialog(
        dialogState = svipTipDialogState,
        title = { Text(text = stringResource(id = R.string.title_recycle_svip_required)) },
        buttons = {
            DialogPositiveButton(
                text = stringResource(id = R.string.btn_recycle_open_svip),
                onClick = {
                    navigator.navigate(
                        WebViewPageDestination(initialUrl = RecycleRepository.buildSvipUrl())
                    )
                },
            )
            DialogNegativeButton(text = stringResource(id = R.string.button_cancel))
        },
    ) {
        Text(
            text = stringResource(id = R.string.message_recycle_svip_required),
            color = ExtendedTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }

    fun handleAppealOrRestore(item: PersonalRecycleItem) {
        if (item.isActionDisabled) return
        when (item.category) {
            PersonalRecycleCategory.SYSTEM -> {
                viewModel.checkSystemQuickRestore(item) { result ->
                    if (result.canQuickRestore) {
                        quickRestoreTarget = item to result.mobileLeftCount
                        quickRestoreDialogState.show()
                    } else {
                        navigator.navigate(
                            WebViewPageDestination(
                                initialUrl = RecycleRepository.buildSystemAppealUrl(
                                    threadId = item.threadId,
                                    postId = item.postId,
                                )
                            )
                        )
                    }
                }
            }

            PersonalRecycleCategory.BAWU -> {
                navigator.navigate(
                    WebViewPageDestination(
                        initialUrl = RecycleRepository.buildBawuAppealUrl(item)
                    )
                )
            }

            PersonalRecycleCategory.SELF -> {
                if (uiState.isVip) {
                    navigator.navigate(
                        WebViewPageDestination(
                            initialUrl = RecycleRepository.buildSelfRestoreUrl(
                                threadId = item.threadId,
                                postId = item.postId,
                            )
                        )
                    )
                } else {
                    svipTipDialogState.show()
                }
            }

            PersonalRecycleCategory.LOUZHU -> Unit
        }
    }

    content(
        { item ->
            pendingDeleteItem = item
            deleteOneDialogState.show()
        },
        { clearAllDialogState.show() },
        ::handleAppealOrRestore,
    )
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
private fun PersonalRecycleTabContent(
    category: PersonalRecycleCategory,
    tabState: PersonalRecycleTabState,
    isVip: Boolean,
    deletingKeys: Set<String>,
    checkingPhoneKey: String?,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenForum: (String) -> Unit,
    onOpenForumRule: (Long) -> Unit,
    onDeleteClick: (PersonalRecycleItem) -> Unit,
    onAppealClick: (PersonalRecycleItem) -> Unit,
    onOpenWebFallback: () -> Unit,
    addBottomNavPadding: Boolean,
) {
    val listState = rememberLazyListState()
    val showSpinner = tabState.isRefreshing || (tabState.isLoading && tabState.items.isEmpty())
    val pullRefreshState = rememberPullRefreshState(
        refreshing = showSpinner,
        onRefresh = onRefresh,
    )

    val bannerText = when (category) {
        PersonalRecycleCategory.LOUZHU -> stringResource(id = R.string.tip_recycle_louzhu_banner)
        PersonalRecycleCategory.SELF -> if (isVip) {
            stringResource(id = R.string.tip_recycle_self_vip_banner)
        } else {
            stringResource(id = R.string.tip_recycle_self_banner)
        }
        else -> null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState),
    ) {
        LoadMoreLayout(
            isLoading = tabState.isLoadingMore,
            loadEnd = !tabState.hasMore,
            onLoadMore = onLoadMore,
            lazyListState = listState,
            isEmpty = tabState.items.isEmpty(),
        ) {
            MyLazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 4.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (addBottomNavPadding) Modifier.navigationBarsPadding() else Modifier),
            ) {
                if (bannerText != null) {
                    item(key = "banner_${category.byWho}") {
                        Container {
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.caption,
                                color = ExtendedTheme.colors.textSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ExtendedTheme.colors.chip.copy(alpha = 0.65f))
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }

                if (tabState.items.isEmpty() && !showSpinner && tabState.initialized) {
                    item(key = "status_${category.byWho}") {
                        Container {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 32.dp, vertical = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val error = tabState.error
                                if (error != null) {
                                    Text(
                                        text = error.getErrorMessage(),
                                        style = MaterialTheme.typography.body2,
                                        color = ExtendedTheme.colors.textSecondary,
                                        textAlign = TextAlign.Center,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.btn_retry),
                                            style = MaterialTheme.typography.button,
                                            color = ExtendedTheme.colors.accent,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(100))
                                                .clickable(onClick = onRefresh)
                                                .padding(horizontal = 14.dp, vertical = 6.dp),
                                        )
                                        Text(
                                            text = stringResource(id = R.string.btn_recycle_open_web),
                                            style = MaterialTheme.typography.button,
                                            color = ExtendedTheme.colors.textSecondary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(100))
                                                .clickable(onClick = onOpenWebFallback)
                                                .padding(horizontal = 14.dp, vertical = 6.dp),
                                        )
                                    }
                                } else {
                                    Text(
                                        text = stringResource(id = R.string.empty_personal_recycle),
                                        style = MaterialTheme.typography.body1,
                                        color = ExtendedTheme.colors.textSecondary,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }

                items(
                    items = tabState.items,
                    key = { it.stableKey },
                ) { item ->
                    Container {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            PersonalRecycleItemRow(
                                item = item,
                                isDeleting = item.stableKey in deletingKeys,
                                isCheckingPhone = checkingPhoneKey == item.stableKey,
                                onForumClick = { onOpenForum(item.forumName) },
                                onRuleClick = { onOpenForumRule(item.forumId) },
                                onDeleteClick = { onDeleteClick(item) },
                                onAppealClick = { onAppealClick(item) },
                            )
                            VerticalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }
        }

        PullRefreshIndicator(
            refreshing = showSpinner,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            backgroundColor = ExtendedTheme.colors.pullRefreshIndicator,
            contentColor = ExtendedTheme.colors.primary,
        )
    }
}

@Composable
private fun PersonalRecycleItemRow(
    item: PersonalRecycleItem,
    isDeleting: Boolean,
    isCheckingPhone: Boolean,
    onForumClick: () -> Unit,
    onRuleClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onAppealClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Meta row: type tag + forum name (left) + delete time (right aligned)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(
                    id = if (item.isThread) R.string.tag_recycle_thread else R.string.tag_recycle_post
                ),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (item.isThread) ExtendedTheme.colors.accent else ExtendedTheme.colors.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (item.isThread) {
                            ExtendedTheme.colors.accent.copy(alpha = 0.12f)
                        } else {
                            ExtendedTheme.colors.chip
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (item.forumName.isNotBlank()) {
                Text(
                    text = stringResource(id = R.string.title_forum, item.forumName),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ExtendedTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onForumClick),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            if (item.deleteTime.isNotBlank()) {
                Text(
                    text = item.deleteTime,
                    fontSize = 11.sp,
                    color = ExtendedTheme.colors.textDisabled,
                    maxLines = 1,
                )
            }
        }

        // Content: Thread title or Reply body + quoted parent thread
        if (item.isThread) {
            Text(
                text = item.title.ifBlank { stringResource(id = R.string.placeholder_recycle_no_title) },
                style = MaterialTheme.typography.subtitle1,
                fontWeight = FontWeight.SemiBold,
                color = ExtendedTheme.colors.text,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = item.content.ifBlank { item.title },
                style = MaterialTheme.typography.body1,
                color = ExtendedTheme.colors.text,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.title.isNotBlank() && item.title != item.content) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(1.dp))
                            .background(ExtendedTheme.colors.divider),
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Delete reason (if present)
        if (item.deleteReason.isNotBlank()) {
            val reasonColor = if (item.isRuleViolationReason) {
                ExtendedTheme.colors.accent
            } else {
                ExtendedTheme.colors.textSecondary
            }
            Text(
                text = stringResource(id = R.string.text_recycle_delete_reason, item.deleteReason),
                style = MaterialTheme.typography.caption,
                color = reasonColor,
                modifier = if (item.isRuleViolationReason) {
                    Modifier.clickable(onClick = onRuleClick)
                } else {
                    Modifier
                },
            )
        }

        // Action row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (item.appealTimes > 0) {
                Text(
                    text = stringResource(id = R.string.text_recycle_appeal_times, item.appealTimes),
                    fontSize = 12.sp,
                    color = ExtendedTheme.colors.textSecondary,
                )
            }
            Spacer(modifier = Modifier.weight(1f))

            if (isDeleting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = ExtendedTheme.colors.textSecondary,
                )
            } else {
                Text(
                    text = stringResource(id = R.string.btn_delete),
                    fontSize = 13.sp,
                    color = ExtendedTheme.colors.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(100))
                        .clickable(onClick = onDeleteClick)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            if (item.canAppealOrRestore) {
                val enabled = !item.isActionDisabled && !isCheckingPhone
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100))
                        .background(
                            if (item.isActionDisabled) {
                                ExtendedTheme.colors.chip
                            } else {
                                ExtendedTheme.colors.accent.copy(alpha = 0.14f)
                            }
                        )
                        .then(
                            if (enabled) Modifier.clickable(onClick = onAppealClick) else Modifier
                        )
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isCheckingPhone) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = ExtendedTheme.colors.accent,
                        )
                    } else {
                        Text(
                            text = item.applyStatusName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (item.isActionDisabled) {
                                ExtendedTheme.colors.textDisabled
                            } else {
                                ExtendedTheme.colors.accent
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun categoryLabel(category: PersonalRecycleCategory): String = when (category) {
    PersonalRecycleCategory.SYSTEM -> stringResource(id = R.string.tab_recycle_system)
    PersonalRecycleCategory.BAWU -> stringResource(id = R.string.tab_recycle_bawu)
    PersonalRecycleCategory.LOUZHU -> stringResource(id = R.string.tab_recycle_louzhu)
    PersonalRecycleCategory.SELF -> stringResource(id = R.string.tab_recycle_self)
}

