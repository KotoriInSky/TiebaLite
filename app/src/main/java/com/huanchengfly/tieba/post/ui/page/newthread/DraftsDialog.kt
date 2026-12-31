package com.huanchengfly.tieba.post.ui.page.newthread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.repository.SavedThreadDraft
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import kotlinx.collections.immutable.ImmutableList
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DraftsBoxDialog(
    dialogState: DialogState,
    drafts: ImmutableList<SavedThreadDraft>,
    activeDraftId: String?,
    canSaveCurrent: Boolean,
    onSaveCurrent: () -> Unit,
    onRestore: (SavedThreadDraft) -> Unit,
    onDelete: (String) -> Unit,
) {
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_draft_box, drafts.size)) },
        buttons = {
            if (canSaveCurrent) {
                Button(
                    onClick = {
                        onSaveCurrent()
                        dismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(id = R.string.btn_save_current_draft))
                }
            }
            DialogNegativeButton(text = stringResource(id = R.string.btn_close))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 100.dp, max = 360.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (drafts.isEmpty()) {
                Text(
                    text = stringResource(id = R.string.text_draft_box_empty),
                    style = MaterialTheme.typography.body2,
                    color = ExtendedTheme.colors.textSecondary,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                drafts.forEach { item ->
                    val isActive = item.id == activeDraftId
                    val d = item.draft
                    val headline = d.title.trim().ifEmpty {
                        d.text.trim().ifEmpty { stringResource(id = R.string.text_draft_untitled) }
                    }
                    val tags = buildList {
                        if (item.forumName.isNotBlank()) add("${item.forumName}吧")
                        d.topic?.let { add("#${it.name}#") }
                        if (d.isQuestion) add(d.questionTag?.let { "求助·${it.name}" } ?: "求助")
                        if (d.video != null) add("视频")
                        if (d.poll != null) add("投票")
                        if (d.score != null) add("打分")
                        if (d.isHide == 1) add("仅自己可见")
                        if (d.contentStatement.isNotBlank()) add("已声明")
                        add(dateFormat.format(Date(item.updatedAt)))
                    }.joinToString(" · ")

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isActive) ExtendedTheme.colors.accent.copy(alpha = 0.12f)
                                else ExtendedTheme.colors.chip.copy(alpha = 0.55f)
                            )
                            .clickable {
                                onRestore(item)
                                dialogState.show = false
                            }
                            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.body2,
                                fontWeight = FontWeight.Medium,
                                color = if (isActive) ExtendedTheme.colors.accent else ExtendedTheme.colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (d.title.isNotBlank() && d.text.isNotBlank()) {
                                Text(
                                    text = d.text.trim(),
                                    style = MaterialTheme.typography.caption,
                                    color = ExtendedTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = tags,
                                style = MaterialTheme.typography.caption,
                                color = ExtendedTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onDelete(item.id) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(id = R.string.btn_delete_draft),
                                tint = ExtendedTheme.colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExitDraftPromptDialog(
    dialogState: DialogState,
    onSaveAndExit: () -> Unit,
    onDiscardAndExit: () -> Unit,
) {
    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_exit_draft_prompt)) },
        buttons = {
            DialogPositiveButton(
                text = stringResource(id = R.string.btn_save_draft_and_exit),
                onClick = onSaveAndExit
            )
            DialogNegativeButton(
                text = stringResource(id = R.string.btn_discard_and_exit),
                onClick = onDiscardAndExit
            )
            DialogNegativeButton(text = stringResource(id = R.string.btn_continue_editing))
        }
    ) {
        Text(
            text = stringResource(id = R.string.message_exit_draft_prompt),
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
}
