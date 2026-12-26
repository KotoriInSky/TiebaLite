package com.huanchengfly.tieba.post.ui.page.settings.block.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.repository.AccountBlock
import com.huanchengfly.tieba.post.repository.BlockedAccount
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.UserHeader
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.userNameString
import com.huanchengfly.tieba.post.utils.StringUtil
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/** The black list of the account. New entries are made on the page of a user. */
@Destination
@Composable
fun AccountBlacklistPage(navigator: DestinationsNavigator) {
    val viewModel: AccountBlacklistViewModel = viewModel()
    val state = viewModel.state
    LaunchedEffect(viewModel) { viewModel.load() }

    val dialogState = rememberDialogState()
    var selected by remember { mutableStateOf<BlockedAccount?>(null) }
    selected?.let {
        AccountBlockDialog(
            dialogState = dialogState,
            account = it,
            state = state,
            onRetry = viewModel::load,
            onSave = viewModel::save
        )
    }

    MyScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            TitleCentredToolbar(
                title = {
                    Text(
                        text = stringResource(id = R.string.title_account_black_list),
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.h6
                    )
                },
                navigationIcon = {
                    BackNavigationIcon(onBackPressed = { navigator.navigateUp() })
                }
            )
        },
    ) { paddingValues ->
        val accounts = state.accounts
        StateScreen(
            isEmpty = accounts.isNullOrEmpty(),
            isError = state.error != null,
            isLoading = state.isLoading || accounts == null,
            onReload = viewModel::load,
            errorScreen = { state.error?.let { ErrorScreen(error = it) } },
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
        ) {
            MyLazyColumn(modifier = Modifier.fillMaxSize()) {
                items(items = accounts.orEmpty(), key = { it.uid }) { account ->
                    UserHeader(
                        avatar = {
                            Avatar(
                                data = StringUtil.getAvatarUrl(account.portrait),
                                size = Sizes.Small,
                                contentDescription = null
                            )
                        },
                        name = {
                            Text(text = userNameString(account.userName, account.nickname))
                        },
                        desc = { Text(text = account.block.description()) },
                        onClick = {
                            navigator.navigate(UserProfilePageDestination(account.uid))
                        },
                        modifier = Modifier
                            .clickable {
                                selected = account
                                dialogState.show()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountBlock.description(): String = listOfNotNull(
    R.string.option_forbid_follow.takeIf { follow },
    R.string.option_forbid_interact.takeIf { interact },
    R.string.option_forbid_chat.takeIf { chat }
).map { stringResource(id = it) }.joinToString("、")
