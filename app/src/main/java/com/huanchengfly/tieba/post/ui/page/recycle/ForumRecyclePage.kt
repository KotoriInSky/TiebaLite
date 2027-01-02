package com.huanchengfly.tieba.post.ui.page.recycle

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Checkbox
import androidx.compose.material.CheckboxDefaults
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.panpf.sketch.compose.AsyncImage
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.models.PhotoViewData
import com.huanchengfly.tieba.post.models.PicItem
import com.huanchengfly.tieba.post.repository.ForumRecoverContentType
import com.huanchengfly.tieba.post.repository.ForumRecoverItem
import com.huanchengfly.tieba.post.repository.RecycleRepository
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewActivity
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.StringUtil
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

@OptIn(ExperimentalMaterialApi::class)
@Destination
@Composable
fun ForumRecyclePage(
    forumId: Long,
    forumName: String,
    tbs: String? = null,
    navigator: DestinationsNavigator,
    viewModel: ForumRecycleViewModel = viewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val effectiveTbs = remember(tbs) {
        tbs?.takeIf { it.isNotBlank() } ?: AccountUtil.getAccountInfo { this.tbs }.orEmpty()
    }

    LaunchedEffect(forumId) {
        viewModel.loadIfNeeded(forumId)
    }

    var pendingRecoverItem by remember { mutableStateOf<ForumRecoverItem?>(null) }
    val singleRecoverDialogState = rememberDialogState()
    val batchRecoverDialogState = rememberDialogState()
    val detailDialogState = rememberDialogState()

    LaunchedEffect(uiState.detailItem) {
        if (uiState.detailItem != null && !detailDialogState.show) {
            detailDialogState.show()
        } else if (uiState.detailItem == null && detailDialogState.show) {
            detailDialogState.show = false
        }
    }

    ConfirmDialog(
        dialogState = singleRecoverDialogState,
        onConfirm = {
            val target = pendingRecoverItem ?: return@ConfirmDialog
            pendingRecoverItem = null
            viewModel.recoverSingle(
                forumId = forumId,
                forumName = forumName,
                tbs = effectiveTbs,
                item = target,
            ) { _, msg -> context.toastShort(msg) }
        },
        onCancel = { pendingRecoverItem = null },
        title = {
            Text(
                text = stringResource(
                    id = if (pendingRecoverItem?.isHide == true) {
                        R.string.title_forum_recycle_unhide_confirm
                    } else {
                        R.string.title_forum_recycle_recover_confirm
                    }
                )
            )
        },
        confirmText = stringResource(
            id = if (pendingRecoverItem?.isHide == true) {
                R.string.btn_forum_recycle_unhide
            } else {
                R.string.btn_forum_recycle_recover
            }
        ),
        cancelText = stringResource(id = R.string.button_cancel),
    ) {
        val target = pendingRecoverItem
        val summary = target?.let {
            it.abstractText.ifBlank { it.thread.title }
        }.orEmpty()
        Text(
            text = summary.ifBlank {
                stringResource(id = R.string.message_forum_recycle_recover_confirm)
            },
            color = ExtendedTheme.colors.textSecondary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
    }

    ConfirmDialog(
        dialogState = batchRecoverDialogState,
        onConfirm = {
            viewModel.recoverSelected(
                forumId = forumId,
                forumName = forumName,
                tbs = effectiveTbs,
            ) { _, msg -> context.toastShort(msg) }
        },
        title = { Text(text = stringResource(id = R.string.title_forum_recycle_batch_confirm)) },
        confirmText = stringResource(
            id = R.string.btn_forum_recycle_batch_recover,
            uiState.selectedKeys.size,
        ),
        cancelText = stringResource(id = R.string.button_cancel),
    ) {
        Text(
            text = stringResource(
                id = R.string.message_forum_recycle_batch_confirm,
                uiState.selectedKeys.size,
            ),
            color = ExtendedTheme.colors.textSecondary,
        )
    }

    // Native full-width bottom sheet preview for deleted thread/post detail
    Dialog(
        dialogState = detailDialogState,
        onDismiss = { viewModel.closeDetail() },
        title = {
            val item = uiState.detailItem
            Text(
                text = when (item?.contentType) {
                    ForumRecoverContentType.THREAD -> stringResource(id = R.string.title_forum_recycle_detail_thread)
                    ForumRecoverContentType.COMMENT -> stringResource(id = R.string.title_forum_recycle_detail_comment)
                    else -> stringResource(id = R.string.title_forum_recycle_detail_post)
                }
            )
        },
        buttons = {
            val item = uiState.detailItem
            if (item != null) {
                DialogPositiveButton(
                    text = stringResource(
                        id = if (item.isHide) {
                            R.string.btn_forum_recycle_unhide
                        } else {
                            R.string.btn_forum_recycle_recover
                        }
                    ),
                    onClick = {
                        viewModel.recoverSingle(
                            forumId = forumId,
                            forumName = forumName,
                            tbs = effectiveTbs,
                            item = item,
                        ) { _, msg -> context.toastShort(msg) }
                    },
                )
            }
            DialogNegativeButton(
                text = stringResource(id = R.string.btn_close),
                onClick = { viewModel.closeDetail() },
            )
        },
    ) {
        ForumRecycleDetailContent(
            uiState = uiState,
            onRetry = {
                uiState.detailItem?.let { viewModel.openDetail(forumId, it) }
            },
            onImageClick = { images, index ->
                val photoViewData = PhotoViewData(
                    picItems = images.mapIndexed { idx, img ->
                        PicItem(
                            picId = "${uiState.detailItem?.threadId}_${uiState.detailItem?.postId}_$idx",
                            picIndex = idx,
                            url = img.url,
                            originUrl = img.url,
                            showOriginBtn = false,
                            originSize = 0,
                        )
                    },
                    index = index,
                )
                context.startActivity(
                    Intent(context, PhotoViewActivity::class.java).apply {
                        putExtra(PhotoViewActivity.EXTRA_PHOTO_VIEW_DATA, photoViewData)
                    }
                )
            },
        )
    }

    val listState = rememberLazyListState()
    val pullRefreshState = rememberPullRefreshState(
        refreshing = uiState.isRefreshing,
        onRefresh = { viewModel.refresh(forumId, showRefreshing = true) },
    )

    MyScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            if (uiState.isMultiSelect) {
                Toolbar(
                    title = stringResource(
                        id = R.string.title_forum_recycle_selected_count,
                        uiState.selectedKeys.size,
                        RecycleRepository.MAX_BATCH_RECOVER_COUNT,
                    ),
                    navigationIcon = {
                        IconButton(onClick = { viewModel.toggleMultiSelect() }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(id = R.string.button_cancel),
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.selectVisibleUpToLimit() }) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = stringResource(id = R.string.btn_select_all),
                            )
                        }
                    },
                )
            } else {
                Toolbar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(id = R.string.title_forum_recycle),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(id = R.string.title_forum, forumName),
                                style = MaterialTheme.typography.caption,
                                color = ExtendedTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        BackNavigationIcon(onBackPressed = { navigator.navigateUp() })
                    },
                    actions = {
                        if (uiState.items.isNotEmpty()) {
                            IconButton(onClick = { viewModel.toggleMultiSelect() }) {
                                Icon(
                                    imageVector = Icons.Rounded.Checklist,
                                    contentDescription = stringResource(id = R.string.btn_forum_recycle_multi_select),
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.refresh(forumId, showRefreshing = true) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(id = R.string.title_refresh),
                            )
                        }
                    },
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = uiState.isMultiSelect && uiState.selectedKeys.isNotEmpty(),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ExtendedTheme.colors.windowBackground)
                        .navigationBarsPadding(),
                ) {
                    VerticalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(
                                id = R.string.tip_forum_recycle_batch_limit,
                                uiState.selectedKeys.size,
                                RecycleRepository.MAX_BATCH_RECOVER_COUNT,
                            ),
                            style = MaterialTheme.typography.caption,
                            color = ExtendedTheme.colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { batchRecoverDialogState.show() },
                            enabled = !uiState.isBatchRecovering,
                            shape = RoundedCornerShape(100),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                        ) {
                            if (uiState.isBatchRecovering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = ExtendedTheme.colors.onAccent,
                                )
                            } else {
                                Text(
                                    text = stringResource(
                                        id = R.string.btn_forum_recycle_batch_recover,
                                        uiState.selectedKeys.size,
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            // Filter pills row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ForumRecycleFilter.entries.forEach { filter ->
                    val selected = uiState.filter == filter
                    Text(
                        text = filterLabel(filter),
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) ExtendedTheme.colors.onAccent else ExtendedTheme.colors.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100))
                            .background(
                                if (selected) ExtendedTheme.colors.accent else ExtendedTheme.colors.chip
                            )
                            .clickable { viewModel.setFilter(filter) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            VerticalDivider()

            val visibleItems = uiState.visibleItems
            StateScreen(
                isEmpty = visibleItems.isEmpty(),
                isError = uiState.error != null && uiState.items.isEmpty(),
                isLoading = uiState.isLoading || !uiState.initialized,
                onReload = { viewModel.refresh(forumId, showRefreshing = false) },
                errorScreen = {
                    ErrorScreen(error = uiState.error)
                },
                emptyScreen = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pullRefresh(pullRefreshState)
                            .padding(horizontal = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(id = R.string.empty_forum_recycle),
                                style = MaterialTheme.typography.subtitle1,
                                fontWeight = FontWeight.SemiBold,
                                color = ExtendedTheme.colors.text,
                            )
                            Text(
                                text = stringResource(id = R.string.empty_forum_recycle_sub),
                                style = MaterialTheme.typography.caption,
                                color = ExtendedTheme.colors.textSecondary,
                            )
                        }
                        PullRefreshIndicator(
                            refreshing = uiState.isRefreshing,
                            state = pullRefreshState,
                            modifier = Modifier.align(Alignment.TopCenter),
                            backgroundColor = ExtendedTheme.colors.pullRefreshIndicator,
                            contentColor = ExtendedTheme.colors.primary,
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pullRefresh(pullRefreshState),
                ) {
                    LoadMoreLayout(
                        isLoading = uiState.isLoadingMore,
                        loadEnd = !uiState.hasMore,
                        onLoadMore = { viewModel.loadMore(forumId) },
                        lazyListState = listState,
                        isEmpty = visibleItems.isEmpty(),
                    ) {
                        MyLazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(bottom = 16.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                        ) {
                            items(
                                items = visibleItems,
                                key = { it.stableKey },
                            ) { item ->
                                ForumRecycleItemRow(
                                    item = item,
                                    isMultiSelect = uiState.isMultiSelect,
                                    isSelected = item.stableKey in uiState.selectedKeys,
                                    isRecovering = item.stableKey in uiState.recoveringKeys,
                                    onToggleSelect = {
                                        if (!viewModel.toggleSelect(item)) {
                                            context.toastShort(
                                                context.getString(
                                                    R.string.toast_forum_recycle_max_select,
                                                    RecycleRepository.MAX_BATCH_RECOVER_COUNT,
                                                )
                                            )
                                        }
                                    },
                                    onViewDetail = { viewModel.openDetail(forumId, item) },
                                    onRecoverClick = {
                                        pendingRecoverItem = item
                                        singleRecoverDialogState.show()
                                    },
                                )
                                VerticalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }

                    PullRefreshIndicator(
                        refreshing = uiState.isRefreshing,
                        state = pullRefreshState,
                        modifier = Modifier.align(Alignment.TopCenter),
                        backgroundColor = ExtendedTheme.colors.pullRefreshIndicator,
                        contentColor = ExtendedTheme.colors.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ForumRecycleItemRow(
    item: ForumRecoverItem,
    isMultiSelect: Boolean,
    isSelected: Boolean,
    isRecovering: Boolean,
    onToggleSelect: () -> Unit,
    onViewDetail: () -> Unit,
    onRecoverClick: () -> Unit,
) {
    val context = LocalContext.current
    val timeText = remember(item.operateTimeSeconds) {
        if (item.operateTimeSeconds > 0L) {
            DateTimeUtils.getRelativeTimeString(context, item.operateTimeSeconds)
        } else {
            ""
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (isMultiSelect) onToggleSelect() else onViewDetail()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (isMultiSelect) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                colors = CheckboxDefaults.colors(
                    checkedColor = ExtendedTheme.colors.accent,
                    uncheckedColor = ExtendedTheme.colors.textSecondary,
                ),
                modifier = Modifier.size(24.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top row: author avatar + displayName + type & hide badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (item.user.portrait.isNotBlank()) {
                    Avatar(
                        data = StringUtil.getAvatarUrl(item.user.portrait),
                        size = Sizes.Tiny,
                        contentDescription = null,
                    )
                }
                Text(
                    text = item.user.displayName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = ExtendedTheme.colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = contentTypeLabel(item.contentType),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = ExtendedTheme.colors.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ExtendedTheme.colors.chip)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Text(
                    text = stringResource(
                        id = if (item.isHide) R.string.tag_forum_recycle_hidden else R.string.tag_forum_recycle_deleted
                    ),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (item.isHide) ExtendedTheme.colors.accent else ExtendedTheme.colors.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (item.isHide) {
                                ExtendedTheme.colors.accent.copy(alpha = 0.12f)
                            } else {
                                ExtendedTheme.colors.chip
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            // Content body
            when (item.contentType) {
                ForumRecoverContentType.THREAD -> {
                    if (item.thread.title.isNotBlank()) {
                        Text(
                            text = item.thread.title,
                            style = MaterialTheme.typography.subtitle1,
                            fontWeight = FontWeight.SemiBold,
                            color = ExtendedTheme.colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (item.abstractText.isNotBlank() && item.abstractText != item.thread.title) {
                        Text(
                            text = item.abstractText,
                            style = MaterialTheme.typography.body2,
                            color = ExtendedTheme.colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                ForumRecoverContentType.POST -> {
                    Text(
                        text = item.abstractText.ifBlank { stringResource(id = R.string.placeholder_recycle_no_content) },
                        style = MaterialTheme.typography.body1,
                        color = ExtendedTheme.colors.text,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.thread.title.isNotBlank()) {
                        QuotedThreadLine(text = item.thread.title)
                    }
                }

                ForumRecoverContentType.COMMENT -> {
                    Text(
                        text = item.abstractText.ifBlank { stringResource(id = R.string.placeholder_recycle_no_content) },
                        style = MaterialTheme.typography.body1,
                        color = ExtendedTheme.colors.text,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val parentLine = buildString {
                        val parent = item.parentPost
                        if (parent != null && parent.abstractText.isNotBlank()) {
                            append(parent.user.displayName)
                            append("：")
                            append(parent.abstractText)
                        } else if (item.thread.title.isNotBlank()) {
                            append(item.thread.title)
                        }
                    }
                    if (parentLine.isNotBlank()) {
                        QuotedThreadLine(text = parentLine)
                    }
                }
            }

            // Operator meta + actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val opSummary = listOfNotNull(
                    item.operatorName.takeIf { it.isNotBlank() }?.let {
                        stringResource(id = R.string.text_forum_recycle_operator, it)
                    },
                    timeText.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                Text(
                    text = opSummary,
                    fontSize = 11.sp,
                    color = ExtendedTheme.colors.textDisabled,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (!isMultiSelect) {
                    Text(
                        text = stringResource(id = R.string.btn_forum_recycle_detail),
                        fontSize = 12.sp,
                        color = ExtendedTheme.colors.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100))
                            .clickable(onClick = onViewDetail)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100))
                            .background(ExtendedTheme.colors.accent.copy(alpha = 0.14f))
                            .then(
                                if (!isRecovering) Modifier.clickable(onClick = onRecoverClick) else Modifier
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isRecovering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = ExtendedTheme.colors.accent,
                            )
                        } else {
                            Text(
                                text = stringResource(
                                    id = if (item.isHide) {
                                        R.string.btn_forum_recycle_unhide
                                    } else {
                                        R.string.btn_forum_recycle_recover
                                    }
                                ),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ExtendedTheme.colors.accent,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotedThreadLine(text: String) {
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
            text = text,
            style = MaterialTheme.typography.caption,
            color = ExtendedTheme.colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ForumRecycleDetailContent(
    uiState: ForumRecycleUiState,
    onRetry: () -> Unit,
    onImageClick: (List<com.huanchengfly.tieba.post.repository.ForumRecoverImage>, Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            uiState.isDetailLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = ExtendedTheme.colors.accent,
                    )
                }
            }

            uiState.detailError != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = uiState.detailError,
                        style = MaterialTheme.typography.body2,
                        color = ExtendedTheme.colors.textSecondary,
                    )
                    Text(
                        text = stringResource(id = R.string.btn_retry),
                        style = MaterialTheme.typography.button,
                        color = ExtendedTheme.colors.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100))
                            .clickable(onClick = onRetry)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            uiState.detail != null -> {
                val detail = uiState.detail
                if (detail.user.displayName.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (detail.user.portrait.isNotBlank()) {
                            Avatar(
                                data = StringUtil.getAvatarUrl(detail.user.portrait),
                                size = Sizes.Tiny,
                                contentDescription = null,
                            )
                        }
                        Text(
                            text = detail.user.displayName,
                            style = MaterialTheme.typography.subtitle2,
                            fontWeight = FontWeight.Medium,
                            color = ExtendedTheme.colors.text,
                        )
                    }
                }
                if (detail.title.isNotBlank()) {
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.subtitle1,
                        fontWeight = FontWeight.Bold,
                        color = ExtendedTheme.colors.text,
                    )
                }
                if (detail.contentText.isNotBlank()) {
                    Text(
                        text = detail.contentText,
                        style = MaterialTheme.typography.body1,
                        color = ExtendedTheme.colors.text,
                    )
                } else if (detail.images.isEmpty()) {
                    Text(
                        text = stringResource(id = R.string.placeholder_recycle_no_content),
                        style = MaterialTheme.typography.body2,
                        color = ExtendedTheme.colors.textSecondary,
                    )
                }
                if (detail.images.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        detail.images.forEachIndexed { idx, img ->
                            AsyncImage(
                                imageUri = img.url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(96.dp)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ExtendedTheme.colors.chip)
                                    .clickable { onImageClick(detail.images, idx) },
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

@Composable
private fun filterLabel(filter: ForumRecycleFilter): String = when (filter) {
    ForumRecycleFilter.ALL -> stringResource(id = R.string.filter_forum_recycle_all)
    ForumRecycleFilter.THREAD -> stringResource(id = R.string.tag_recycle_thread)
    ForumRecycleFilter.POST -> stringResource(id = R.string.tag_recycle_post)
    ForumRecycleFilter.COMMENT -> stringResource(id = R.string.tag_recycle_comment)
}

@Composable
private fun contentTypeLabel(type: ForumRecoverContentType): String = when (type) {
    ForumRecoverContentType.THREAD -> stringResource(id = R.string.tag_recycle_thread)
    ForumRecoverContentType.POST -> stringResource(id = R.string.tag_recycle_post)
    ForumRecoverContentType.COMMENT -> stringResource(id = R.string.tag_recycle_comment)
}
