package com.huanchengfly.tieba.post.ui.page.settings.block.account

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.AccountBlacklistRepository
import com.huanchengfly.tieba.post.repository.BlockedAccount
import com.huanchengfly.tieba.post.repository.runCatchingExceptions
import com.huanchengfly.tieba.post.repository.with
import com.huanchengfly.tieba.post.toastShort
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class AccountBlacklistViewModel : ViewModel() {
    var state by mutableStateOf(AccountBlacklistUiState())
        private set

    private var loadJob: Job? = null

    fun load() {
        loadJob?.cancel()
        state = state.copy(isLoading = true, error = null)
        loadJob = viewModelScope.launch {
            state = runCatchingExceptions { AccountBlacklistRepository.load() }.fold(
                onSuccess = { state.copy(isLoading = false, accounts = it.toImmutableList()) },
                onFailure = { state.copy(isLoading = false, error = it) }
            )
        }
    }

    fun save(account: BlockedAccount) {
        viewModelScope.launch {
            // Leaving the page must not leave it open whether this was saved
            withContext(NonCancellable) {
                val message = runCatchingExceptions {
                    AccountBlacklistRepository.set(account.uid, account.block)
                }.fold(
                    onSuccess = {
                        state = state.copy(
                            accounts = state.accounts?.with(account)?.toImmutableList()
                        )
                        App.INSTANCE.getString(R.string.toast_account_block_saved)
                    },
                    onFailure = {
                        App.INSTANCE.getString(
                            R.string.toast_account_block_failed, it.getErrorMessage()
                        )
                    }
                )
                App.INSTANCE.toastShort(message)
            }
        }
    }
}

@Immutable
data class AccountBlacklistUiState(
    val isLoading: Boolean = false,
    val error: Throwable? = null,
    /** Null until they were loaded */
    val accounts: ImmutableList<BlockedAccount>? = null,
)
