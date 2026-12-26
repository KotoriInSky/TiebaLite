package com.huanchengfly.tieba.post.repository

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.AccountBlacklistBean
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** What someone on the black list of the account must not do. */
@Immutable
data class AccountBlock(
    val follow: Boolean = false,
    val interact: Boolean = false,
    val chat: Boolean = false,
) {
    val isEmpty: Boolean get() = !follow && !interact && !chat
}

@Immutable
data class BlockedAccount(
    val uid: Long,
    val userName: String,
    val nickname: String,
    val portrait: String,
    val block: AccountBlock,
)

/** The black list of the account, which has nothing to do with the lists on this phone. */
object AccountBlacklistRepository {
    suspend fun load(): List<BlockedAccount> =
        TiebaApi.getInstance().accountBlacklistFlow().first().accounts

    /** Takes them off the list if the [block] is empty. */
    suspend fun set(uid: Long, block: AccountBlock) {
        TiebaApi.getInstance()
            .setAccountBlacklistFlow(uid, block.follow, block.interact, block.chat)
            .first()
    }
}

internal val AccountBlacklistBean.accounts: List<BlockedAccount>
    get() = (users as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.toBlockedAccount() }

private fun JsonObject.toBlockedAccount(): BlockedAccount? {
    val permissions = child("perm_list")
    fun isForbidden(name: String) = permissions?.text(name) == FORBIDDEN
    return BlockedAccount(
        uid = number("uid") ?: return null,
        userName = text("user_name").orEmpty(),
        nickname = text("name_show").orEmpty(),
        portrait = text("portrait").orEmpty().substringBefore('?'),
        block = AccountBlock(
            follow = isForbidden("follow"),
            interact = isForbidden("interact"),
            chat = isForbidden("chat")
        )
    )
}

/** The list after the [account] was saved. */
internal fun List<BlockedAccount>.with(account: BlockedAccount): List<BlockedAccount> = when {
    account.block.isEmpty -> filterNot { it.uid == account.uid }
    any { it.uid == account.uid } -> map { if (it.uid == account.uid) account else it }
    else -> listOf(account) + this
}

private const val FORBIDDEN = "1"
