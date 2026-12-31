package com.huanchengfly.tieba.post.ui.page.newthread

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.BaseTextField
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PublishOptionsDialog(
    dialogState: DialogState,
    visibility: ThreadVisibility,
    isRepostToDynamic: Boolean,
    contentStatement: String,
    statementOptions: ImmutableList<String>,
    onVisibilityChange: (ThreadVisibility) -> Unit,
    onRepostToDynamicChange: (Boolean) -> Unit,
    onContentStatementChange: (String) -> Unit,
) {
    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_publish_options)) },
        buttons = {
            DialogPositiveButton(text = stringResource(id = R.string.button_ok))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(id = R.string.label_visibility_range),
                    style = MaterialTheme.typography.subtitle2,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Chip(
                        text = stringResource(id = R.string.visibility_public),
                        invertColor = visibility == ThreadVisibility.PUBLIC,
                        onClick = { onVisibilityChange(ThreadVisibility.PUBLIC) }
                    )
                    Chip(
                        text = stringResource(id = R.string.visibility_private),
                        invertColor = visibility == ThreadVisibility.PRIVATE,
                        onClick = { onVisibilityChange(ThreadVisibility.PRIVATE) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(id = R.string.label_repost_to_dynamic),
                        style = MaterialTheme.typography.subtitle2,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(id = R.string.desc_repost_to_dynamic),
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary
                    )
                }
                Switch(
                    checked = isRepostToDynamic,
                    onCheckedChange = onRepostToDynamicChange,
                    colors = SwitchDefaults.colors(checkedThumbColor = ExtendedTheme.colors.accent)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(id = R.string.label_content_statement),
                    style = MaterialTheme.typography.subtitle2,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Chip(
                        text = stringResource(id = R.string.statement_none),
                        invertColor = contentStatement.isBlank(),
                        onClick = { onContentStatementChange("") }
                    )
                    statementOptions.forEach { option ->
                        Chip(
                            text = option,
                            invertColor = contentStatement == option,
                            onClick = {
                                onContentStatementChange(if (contentStatement == option) "" else option)
                            }
                        )
                    }
                }
                BaseTextField(
                    value = contentStatement,
                    onValueChange = { onContentStatementChange(it.replace("\n", "").take(30)) },
                    placeholder = { Text(text = stringResource(id = R.string.hint_custom_statement)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ExtendedTheme.colors.chip)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}
