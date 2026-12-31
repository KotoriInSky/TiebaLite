package com.huanchengfly.tieba.post.ui.page.newthread

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.QuestionTag
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.BaseTextField
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionTagDialog(
    dialogState: DialogState,
    isQuestion: Boolean,
    selectedTag: SelectedQuestionTag?,
    tags: ImmutableList<QuestionTag>,
    isLoading: Boolean,
    isCreating: Boolean,
    error: String?,
    onToggleQuestion: (Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onSelectTag: (SelectedQuestionTag?) -> Unit,
    onCreateTag: (String, onSuccess: (SelectedQuestionTag) -> Unit, onError: (String) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    LaunchedEffect(dialogState.show) {
        if (dialogState.show) {
            query = ""
            onSearch("")
        }
    }

    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_question_thread)) },
        buttons = {
            if (selectedTag != null) {
                DialogNegativeButton(
                    text = stringResource(id = R.string.btn_clear_question_tag),
                    onClick = { onSelectTag(null) }
                )
            }
            DialogNegativeButton(text = stringResource(id = R.string.button_ok))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(id = R.string.label_enable_question_mode),
                        style = MaterialTheme.typography.subtitle2,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(id = R.string.desc_enable_question_mode),
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary
                    )
                }
                Switch(
                    checked = isQuestion,
                    onCheckedChange = {
                        onToggleQuestion(it)
                        if (it && tags.isEmpty()) onSearch(query)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = ExtendedTheme.colors.accent)
                )
            }

            if (isQuestion) {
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
                        placeholder = { Text(text = stringResource(id = R.string.hint_search_question_tag)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                val trimmed = query.trim()
                val exactMatch = tags.any { it.name.equals(trimmed, ignoreCase = true) }
                if (trimmed.isNotEmpty() && !exactMatch) {
                    Button(
                        onClick = {
                            onCreateTag(
                                trimmed,
                                { created ->
                                    context.toastShort(
                                        context.getString(R.string.toast_question_tag_created, created.name)
                                    )
                                },
                                { msg -> context.toastShort(msg) }
                            )
                        },
                        enabled = !isCreating,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isCreating) {
                                stringResource(id = R.string.text_creating_question_tag)
                            } else {
                                stringResource(id = R.string.btn_create_question_tag, trimmed)
                            }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isLoading && tags.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = ExtendedTheme.colors.accent
                            )
                        }
                    } else if (error != null && tags.isEmpty()) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.body2,
                            color = ExtendedTheme.colors.textSecondary
                        )
                    } else if (tags.isEmpty()) {
                        Text(
                            text = stringResource(id = R.string.text_question_tag_empty),
                            style = MaterialTheme.typography.body2,
                            color = ExtendedTheme.colors.textSecondary
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tags.forEach { tag ->
                                val isSelected = selectedTag?.id == tag.id
                                Chip(
                                    text = tag.name,
                                    invertColor = isSelected,
                                    onClick = {
                                        onSelectTag(
                                            if (isSelected) null
                                            else SelectedQuestionTag(id = tag.id, name = tag.name)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
