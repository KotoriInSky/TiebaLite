package com.huanchengfly.tieba.post.repository

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.UserRelationBean
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.Mentions
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class UserRelation { FOLLOWS, FANS }

@Immutable
data class RelatedUser(
    val uid: Long,
    val userName: String,
    val nickname: String,
    val portrait: String,
    val intro: String = "",
)

data class RelatedUsers(val users: List<RelatedUser>, val hasMore: Boolean)

object UserRelationRepository {
    suspend fun load(uid: Long, relation: UserRelation, page: Int): RelatedUsers {
        // As in the official app, the lists of the account itself are asked for without an ID
        val otherUid = uid.takeIf { it.toString() != AccountUtil.currentAccount?.uid }
        val api = TiebaApi.getInstance()
        return when (relation) {
            UserRelation.FOLLOWS -> api.userFollowsFlow(otherUid, page).first().toFollows()
            UserRelation.FANS -> api.userFansFlow(otherUid, page).first().toFans()
        }
    }
}

internal fun UserRelationBean.toFollows() =
    RelatedUsers(users = follows.toUsers(), hasMore = hasMoreFollows.isTrue())

internal fun UserRelationBean.toFans() = RelatedUsers(
    users = fans.toUsers(),
    hasMore = (fansPage as? JsonObject)?.get("has_more").isTrue()
)

private fun JsonElement?.toUsers(): List<RelatedUser> =
    (this as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.toRelatedUser() }

private fun JsonElement?.isTrue(): Boolean = (this as? JsonPrimitive)?.contentOrNull == "1"

private fun JsonObject.toRelatedUser(): RelatedUser? = RelatedUser(
    uid = number("id") ?: return null,
    userName = text("name").orEmpty(),
    nickname = text("name_show").orEmpty(),
    portrait = Mentions.portraitId(text("portrait").orEmpty()),
    intro = text("intro").orEmpty().trim()
)
