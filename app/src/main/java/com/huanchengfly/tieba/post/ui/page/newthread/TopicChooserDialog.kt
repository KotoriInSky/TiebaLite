package com.huanchengfly.tieba.post.ui.page.newthread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.BaseTextField
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import kotlinx.collections.immutable.ImmutableList

@Composable
fun TopicChooserDialog(
    dialogState: DialogState,
    selectedTopic: SelectedTopic?,
    groups: ImmutableList<TopicGroup>,
    isLoading: Boolean,
    error: String?,
    onSearch: (String) -> Unit,
    onSelect: (SelectedTopic?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    LaunchedEffect(dialogState.show) {
        if (dialogState.show) {
            query = ""
            onSearch("")
        }
    }

    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_choose_topic)) },
        buttons = {
            if (selectedTopic != null) {
                DialogNegativeButton(
                    text = stringResource(id = R.string.btn_remove_topic),
                    onClick = { onSelect(null) }
                )
            }
            DialogNegativeButton(text = stringResource(id = R.string.button_cancel))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ExtendedTheme.colors.chip)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = ExtendedTheme.colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                BaseTextField(
                    value = query,
                    onValueChange = {
                        query = it.replace("\n", "")
                        onSearch(query)
                    },
                    placeholder = { Text(text = stringResource(id = R.string.hint_search_topic)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            query = ""
                            onSearch("")
                        },
                        modifier = Modifier.size(20.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(id = R.string.btn_close),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isLoading && groups.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = ExtendedTheme.colors.accent
                        )
                    }
                } else if (error != null && groups.isEmpty()) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.body2,
                        color = ExtendedTheme.colors.textSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }

                val trimmed = query.trim()
                val hasExactMatch = groups.any { group ->
                    group.topics.any { it.name.equals(trimmed, ignoreCase = true) }
                }
                if (trimmed.isNotEmpty() && !hasExactMatch) {
                    TopicRow(
                        topic = SelectedTopic(id = "", name = trimmed),
                        isSelected = selectedTopic?.name == trimmed,
                        subtitle = stringResource(id = R.string.text_topic_use_custom),
                        onClick = {
                            onSelect(SelectedTopic(id = "", name = trimmed))
                            dialogState.show = false
                        }
                    )
                }

                groups.forEach { group ->
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    group.topics.forEach { topic ->
                        val isSelected = selectedTopic != null &&
                            ((topic.id.isNotEmpty() && topic.id == selectedTopic.id) ||
                                topic.name == selectedTopic.name)
                        TopicRow(
                            topic = topic,
                            isSelected = isSelected,
                            subtitle = buildTopicSubtitle(topic),
                            onClick = {
                                onSelect(topic)
                                dialogState.show = false
                            }
                        )
                    }
                }

                if (!isLoading && error == null && groups.isEmpty() && trimmed.isEmpty()) {
                    Text(
                        text = stringResource(id = R.string.text_topic_empty),
                        style = MaterialTheme.typography.body2,
                        color = ExtendedTheme.colors.textSecondary,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TopicRow(
    topic: SelectedTopic,
    isSelected: Boolean,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isSelected) ExtendedTheme.colors.accent.copy(alpha = 0.12f)
                else ExtendedTheme.colors.chip.copy(alpha = 0.5f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "#${topic.name}#",
                style = MaterialTheme.typography.body2,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) ExtendedTheme.colors.accent else ExtendedTheme.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.caption,
                    color = ExtendedTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = ExtendedTheme.colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun buildTopicSubtitle(topic: SelectedTopic): String = buildList {
    if (topic.discussNum > 0L) {
        add(
            if (topic.discussNum >= 10000L) {
                String.format("%.1f万讨论", topic.discussNum / 10000.0)
            } else {
                "${topic.discussNum}讨论"
            }
        )
    }
    if (topic.desc.isNotBlank()) add(topic.desc)
}.joinToString(" · ")
