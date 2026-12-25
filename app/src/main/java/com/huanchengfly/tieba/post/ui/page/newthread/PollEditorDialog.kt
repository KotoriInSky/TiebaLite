package com.huanchengfly.tieba.post.ui.page.newthread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.BaseTextField
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState

@Composable
fun PollEditorDialog(
    dialogState: DialogState,
    poll: NewPoll?,
    onConfirm: (NewPoll) -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(poll ?: NewPoll()) }
    LaunchedEffect(dialogState.show) {
        if (dialogState.show) draft = poll ?: NewPoll()
    }
    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_edit_poll)) },
        buttons = {
            Button(
                onClick = {
                    val problem = draft.findProblem()
                    if (problem == null) {
                        onConfirm(draft)
                        dismiss()
                    } else {
                        context.toastShort(problem.messageId)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(id = R.string.button_sure_default))
            }
            if (poll != null) {
                DialogNegativeButton(
                    text = stringResource(id = R.string.btn_remove_poll),
                    onClick = onRemove
                )
            }
            DialogNegativeButton(text = stringResource(id = R.string.button_cancel))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorTextField(
                value = draft.title,
                onValueChange = {
                    draft = draft.copy(title = NewPoll.limitWidth(it, NewPoll.MAX_TITLE_WIDTH))
                },
                placeholder = stringResource(id = R.string.hint_poll_title)
            )
            draft.options.forEachIndexed { index, option ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EditorTextField(
                        value = option,
                        onValueChange = { value ->
                            // The official client allows no spaces in options
                            val text = NewPoll.limitWidth(
                                value.filterNot { it.isWhitespace() },
                                NewPoll.MAX_OPTION_WIDTH
                            )
                            draft = draft.copy(
                                options = draft.options.toMutableList().also { it[index] = text }
                            )
                        },
                        placeholder = stringResource(id = R.string.hint_poll_option, index + 1),
                        modifier = Modifier.weight(1f)
                    )
                    if (draft.options.size > NewPoll.MIN_OPTIONS) {
                        IconButton(
                            onClick = {
                                draft = draft.copy(
                                    options = draft.options.filterIndexed { i, _ -> i != index }
                                )
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(
                                    id = R.string.desc_remove_poll_option,
                                    index + 1
                                )
                            )
                        }
                    }
                }
            }
            if (draft.options.size < NewPoll.MAX_OPTIONS) {
                Text(
                    text = stringResource(id = R.string.btn_add_poll_option),
                    color = ExtendedTheme.colors.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { draft = draft.copy(options = draft.options + "") }
                        .padding(vertical = 12.dp)
                )
            }
            ChoiceRow(
                choices = listOf(false, true),
                selected = draft.isMultiChoice,
                label = {
                    stringResource(id = if (it) R.string.text_poll_multi else R.string.text_poll_single)
                },
                onSelect = { draft = draft.copy(isMultiChoice = it) }
            )
            ChoiceRow(
                choices = NewPoll.DURATIONS,
                selected = draft.durationDays,
                label = { pollDurationText(it) },
                onSelect = { draft = draft.copy(durationDays = it) }
            )
        }
    }
}

@Composable
internal fun pollDurationText(days: Int): String =
    if (days == NewPoll.NO_TIME_LIMIT) {
        stringResource(id = R.string.text_poll_no_time_limit)
    } else {
        stringResource(id = R.string.text_poll_days, days)
    }

private val NewPoll.Problem.messageId: Int
    get() = when (this) {
        NewPoll.Problem.NO_TITLE -> R.string.toast_poll_no_title
        NewPoll.Problem.TOO_FEW_OPTIONS,
        NewPoll.Problem.EMPTY_OPTION -> R.string.toast_poll_empty_option

        NewPoll.Problem.DUPLICATE_OPTION -> R.string.toast_poll_duplicate_option
    }

@Composable
internal fun EditorTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    BaseTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        placeholder = { Text(text = placeholder) },
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(ExtendedTheme.colors.floorCard)
            .padding(12.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(
    choices: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        choices.forEach { choice ->
            val isSelected = choice == selected
            Text(
                text = label(choice),
                color = if (isSelected) ExtendedTheme.colors.onAccent else ExtendedTheme.colors.text,
                modifier = Modifier
                    .clip(RoundedCornerShape(100))
                    .background(if (isSelected) ExtendedTheme.colors.accent else ExtendedTheme.colors.chip)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(choice) }
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}
