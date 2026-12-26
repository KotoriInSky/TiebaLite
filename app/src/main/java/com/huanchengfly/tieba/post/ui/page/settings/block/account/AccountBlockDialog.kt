package com.huanchengfly.tieba.post.ui.page.settings.block.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.Checkbox
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.AccountBlock
import com.huanchengfly.tieba.post.repository.BlockedAccount
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState

/**
 * Lets the user choose what the [account] must not do. It starts with what the server says about
 * them, whatever the [account] says, so nothing can be saved before that is known.
 */
@Composable
fun AccountBlockDialog(
    dialogState: DialogState,
    account: BlockedAccount,
    state: AccountBlacklistUiState,
    onRetry: () -> Unit,
    onSave: (BlockedAccount) -> Unit,
) {
    val saved = state.accounts?.takeUnless { state.isLoading || state.error != null }
        ?.let { accounts -> accounts.find { it.uid == account.uid }?.block ?: AccountBlock() }
    var block by remember(account.uid, saved, dialogState.show) {
        mutableStateOf(saved ?: AccountBlock())
    }
    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_account_black_list)) },
        buttons = {
            if (saved != null) {
                DialogPositiveButton(
                    text = stringResource(id = R.string.button_save),
                    onClick = { if (block != saved) onSave(account.copy(block = block)) }
                )
            }
            DialogNegativeButton(text = stringResource(id = R.string.button_cancel))
        }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            Text(
                text = stringResource(
                    id = R.string.tip_account_black_list,
                    account.nickname.ifEmpty { account.userName }.ifEmpty { account.uid.toString() }
                ),
                style = MaterialTheme.typography.body2,
                color = ExtendedTheme.colors.textSecondary,
                modifier = Modifier.fillMaxWidth()
            )
            when {
                saved != null -> {
                    BlockOption(R.string.option_forbid_follow, block.follow) {
                        block = block.copy(follow = it)
                    }
                    BlockOption(R.string.option_forbid_interact, block.interact) {
                        block = block.copy(interact = it)
                    }
                    BlockOption(R.string.option_forbid_chat, block.chat) {
                        block = block.copy(chat = it)
                    }
                }

                state.error != null -> {
                    Text(text = state.error.getErrorMessage())
                    TextButton(onClick = onRetry) {
                        Text(text = stringResource(id = R.string.button_retry))
                    }
                }

                else -> CircularProgressIndicator(
                    color = ExtendedTheme.colors.primary,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun BlockOption(text: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 12.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(text = stringResource(id = text))
    }
}
