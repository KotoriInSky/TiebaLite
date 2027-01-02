package com.huanchengfly.tieba.post.repository

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import com.huanchengfly.tieba.post.utils.CuidUtils
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

private const val RECYCLE_CLIENT_VERSION = "12.52.1.0"

// ==================== Personal Recycle Bin Models ====================

enum class PersonalRecycleCategory(
    val byWho: String,
    val responseKey: String,
) {
    SYSTEM(byWho = "system", responseKey = "systemPosts"),
    BAWU(byWho = "bawu", responseKey = "barServicePosts"),
    LOUZHU(byWho = "louzhu", responseKey = "landlordPosts"),
    SELF(byWho = "self", responseKey = "selfPosts"),
}

@Immutable
data class PersonalRecycleItem(
    val category: PersonalRecycleCategory,
    val threadId: Long,
    val postId: Long,
    val postType: Int,
    val isThread: Boolean,
    val title: String,
    val content: String,
    val forumId: Long,
    val forumName: String,
    val deleteTime: String,
    val deleteReason: String,
    val appealTimes: Int,
    val applyStatusName: String,
    val postTag: String,
) {
    val stableKey: String
        get() = "${category.byWho}_${threadId}_${postId}_${postType}"

    val isActionDisabled: Boolean
        get() = applyStatusName == "审核中" || applyStatusName == "恢复失败"

    val canAppealOrRestore: Boolean
        get() = when (category) {
            PersonalRecycleCategory.LOUZHU -> false
            PersonalRecycleCategory.SELF -> isThread && applyStatusName.isNotBlank()
            PersonalRecycleCategory.SYSTEM,
            PersonalRecycleCategory.BAWU -> applyStatusName.isNotBlank()
        }

    val isRuleViolationReason: Boolean
        get() = category == PersonalRecycleCategory.BAWU &&
            deleteReason.contains("违反自设吧规") &&
            forumId > 0L
}

@Immutable
data class PersonalRecyclePageData(
    val items: List<PersonalRecycleItem>,
    val hasMore: Boolean,
    val mobileLeftCount: Int = 0,
)

@Immutable
data class PersonalRecycleUnread(
    val counts: Map<PersonalRecycleCategory, Int> = emptyMap(),
) {
    operator fun get(category: PersonalRecycleCategory): Int = counts[category] ?: 0
}

@Immutable
data class PersonalCheckPhoneResult(
    val canQuickRestore: Boolean,
    val mobileLeftCount: Int,
)

// ==================== Forum Moderator Recycle Bin Models ====================

enum class ForumRecoverContentType {
    THREAD,
    POST,
    COMMENT,
}

@Immutable
data class ForumRecoverUser(
    val userName: String = "",
    val nickName: String = "",
    val portrait: String = "",
) {
    val displayName: String
        get() = nickName.ifBlank { userName }.ifBlank { "匿名用户" }
}

@Immutable
data class ForumRecoverThread(
    val threadId: Long = 0L,
    val title: String = "",
    val abstractText: String = "",
    val user: ForumRecoverUser = ForumRecoverUser(),
)

@Immutable
data class ForumRecoverParentPost(
    val postId: Long = 0L,
    val abstractText: String = "",
    val user: ForumRecoverUser = ForumRecoverUser(),
)

@Immutable
data class ForumRecoverItem(
    val threadId: Long,
    val postId: Long,
    val contentType: ForumRecoverContentType,
    val abstractText: String,
    val user: ForumRecoverUser,
    val thread: ForumRecoverThread,
    val parentPost: ForumRecoverParentPost? = null,
    val operatorName: String = "",
    val operateTimeSeconds: Long = 0L,
    val isHide: Boolean = false,
) {
    val stableKey: String
        get() = "${threadId}_${postId}_${contentType.name}_${if (isHide) 1 else 0}"

    val typeParam: Int
        get() = if (contentType == ForumRecoverContentType.THREAD) 0 else 1

    val isFrsMaskParam: Int
        get() = if (isHide) 1 else 0
}

@Immutable
data class ForumRecoverPageData(
    val items: List<ForumRecoverItem>,
    val currentPage: Int,
    val pageSize: Int,
    val hasMore: Boolean,
)

@Immutable
data class ForumRecoverImage(
    val url: String,
    val width: Int = 0,
    val height: Int = 0,
)

@Immutable
data class ForumRecoverDetail(
    val threadId: Long,
    val postId: Long,
    val title: String,
    val contentText: String,
    val images: List<ForumRecoverImage>,
    val user: ForumRecoverUser,
)

// ==================== Repository & Parsers ====================

object RecycleRepository {
    const val PERSONAL_PAGE_SIZE = 10
    const val FORUM_PAGE_SIZE = 20
    const val MAX_BATCH_RECOVER_COUNT = 20

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    private val htmlDecimalEntityRegex = Regex("&#(\\d+);")
    private val htmlHexEntityRegex = Regex("&#x([0-9a-fA-F]+);", RegexOption.IGNORE_CASE)

    // --- Personal Recycle Bin API Calls ---

    suspend fun getPersonalUnreadCounts(): PersonalRecycleUnread = withContext(Dispatchers.IO) {
        val raw = RetrofitTiebaApi.WEB_TIEBA_API
            .getPersonalRecycleUnreadFlow()
            .first()
            .use { it.string() }
        parsePersonalUnreadCounts(raw)
    }

    suspend fun isPersonalVipRestoreAvailable(): Boolean = withContext(Dispatchers.IO) {
        val raw = RetrofitTiebaApi.WEB_TIEBA_API
            .getPersonalRecycleMemberInfoFlow()
            .first()
            .use { it.string() }
        parsePersonalMemberVip(raw)
    }

    suspend fun getPersonalRecyclePage(
        category: PersonalRecycleCategory,
        page: Int,
        pageSize: Int = PERSONAL_PAGE_SIZE,
    ): PersonalRecyclePageData = withContext(Dispatchers.IO) {
        val raw = RetrofitTiebaApi.WEB_TIEBA_API
            .getPersonalRecycleThreadsFlow(
                byWho = category.byWho,
                page = page,
                pageSize = pageSize,
            )
            .first()
            .use { it.string() }
        parsePersonalRecyclePage(raw, category, pageSize)
    }

    suspend fun deletePersonalRecycleItem(item: PersonalRecycleItem) = withContext(Dispatchers.IO) {
        val raw = RetrofitTiebaApi.WEB_TIEBA_API
            .deletePersonalRecycleItemFlow(
                threadId = item.threadId,
                postId = item.postId,
                postType = item.postType,
            )
            .first()
            .use { it.string() }
        verifyPmcErrno(raw, defaultError = "删除回收记录失败")
    }

    suspend fun clearPersonalRecycleBin() = withContext(Dispatchers.IO) {
        val raw = RetrofitTiebaApi.WEB_TIEBA_API
            .clearPersonalRecycleBinFlow()
            .first()
            .use { it.string() }
        verifyPmcErrno(raw, defaultError = "清空回收站失败")
    }

    suspend fun checkSystemQuickRestore(
        threadId: Long,
        postId: Long,
    ): PersonalCheckPhoneResult = withContext(Dispatchers.IO) {
        val raw = RetrofitTiebaApi.WEB_TIEBA_API
            .checkPersonalRecyclePhoneFlow(threadId = threadId, postId = postId)
            .first()
            .use { it.string() }
        parseCheckPhoneResult(raw)
    }

    // --- Forum Moderator Recycle Bin API Calls ---

    suspend fun getForumRecoverList(
        forumId: Long,
        page: Int,
        pageSize: Int = FORUM_PAGE_SIZE,
        userId: Long? = null,
    ): ForumRecoverPageData = withContext(Dispatchers.IO) {
        val raw = RetrofitTiebaApi.WEB_TIEBA_API
            .getForumRecoverListFlow(
                forumId = forumId,
                page = page,
                pageSize = pageSize,
                userId = userId,
            )
            .first()
            .use { it.string() }
        parseForumRecoverList(raw, fallbackPage = page, fallbackPageSize = pageSize)
    }

    suspend fun getForumRecoverDetail(
        forumId: Long,
        threadId: Long,
        postId: Long,
    ): ForumRecoverDetail = withContext(Dispatchers.IO) {
        val raw = RetrofitTiebaApi.WEB_TIEBA_API
            .getForumRecoverInfoFlow(
                forumId = forumId,
                threadId = threadId,
                postId = postId,
            )
            .first()
            .use { it.string() }
        parseForumRecoverDetail(raw, fallbackThreadId = threadId, fallbackPostId = postId)
    }

    suspend fun recoverForumItems(
        forumId: Long,
        forumName: String,
        tbs: String,
        items: List<ForumRecoverItem>,
    ) = withContext(Dispatchers.IO) {
        require(items.isNotEmpty()) { "请选择需要恢复的贴子" }
        val batch = items.take(MAX_BATCH_RECOVER_COUNT)
        val raw = RetrofitTiebaApi.WEB_TIEBA_API
            .recoverForumThreadsFlow(
                tbs = tbs,
                forumName = forumName,
                forumId = forumId,
                threadIds = batch.map { it.threadId },
                postIds = batch.map { it.postId },
                types = batch.map { it.typeParam },
                isFrsMasks = batch.map { it.isFrsMaskParam },
            )
            .first()
            .use { it.string() }
        verifyNoError(raw, defaultError = "恢复失败")
    }

    // --- WebView Handoff URL Builders ---

    fun buildPersonalRecycleWebUrl(category: PersonalRecycleCategory = PersonalRecycleCategory.SYSTEM): String {
        val cuid = encodeQuery(CuidUtils.getNewCuid())
        return "https://tieba.baidu.com/mo/q/pmc" +
            "?cuid=$cuid&timestamp=${System.currentTimeMillis()}" +
            "&_client_version=$RECYCLE_CLIENT_VERSION&nohead=1&referer=c.tieba.baidu.com#${category.byWho}"
    }

    fun buildSystemQuickRestoreUrl(threadId: Long, postId: Long): String =
        "https://tieba.baidu.com/mo/q/pmc/auth?tid=$threadId&pid=$postId&_client_version=$RECYCLE_CLIENT_VERSION"

    fun buildSystemAppealUrl(threadId: Long, postId: Long): String =
        "https://tieba.baidu.com/mo/q/pmc/dismissSys?tid=$threadId&pid=$postId&_client_version=$RECYCLE_CLIENT_VERSION"

    fun buildBawuAppealUrl(item: PersonalRecycleItem): String =
        "https://tieba.baidu.com/mo/q/pmc/dismissBawu" +
            "?pid=${item.postId}" +
            "&tid=${item.threadId}" +
            "&deleteReason=${encodeQuery(item.deleteReason)}" +
            "&appealTimes=${item.appealTimes}" +
            "&deleteTime=${encodeQuery(item.deleteTime)}" +
            "&forumId=${item.forumId}" +
            "&_client_version=$RECYCLE_CLIENT_VERSION"

    fun buildSelfRestoreUrl(threadId: Long, postId: Long): String =
        "https://tieba.baidu.com/mo/q/pmc/dismissSelf?pid=$postId&tid=$threadId&_client_version=$RECYCLE_CLIENT_VERSION"

    fun buildSvipUrl(): String {
        val redirect = encodeQuery("https://tieba.baidu.com/mo/q/pmc#self")
        return "https://tieba.baidu.com/mo/q/tbeantshow?tbeanmall=$redirect&_client_version=$RECYCLE_CLIENT_VERSION"
    }

    private fun encodeQuery(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8") }.getOrDefault(value)

    // ==================== Pure JSON Parsers (Unit-Tested) ====================

    internal fun parsePersonalUnreadCounts(raw: String): PersonalRecycleUnread {
        val root = parseJsonObjectOrNull(raw) ?: return PersonalRecycleUnread()
        val ret = root["data"].asObjectOrNull()?.get("ret").asObjectOrNull()
            ?: return PersonalRecycleUnread()
        val counts = PersonalRecycleCategory.entries.associateWith { cat ->
            ret[cat.byWho].asIntOrZero().coerceAtLeast(0)
        }
        return PersonalRecycleUnread(counts)
    }

    internal fun parsePersonalMemberVip(raw: String): Boolean {
        val root = parseJsonObjectOrNull(raw) ?: return false
        val memType = root["memType"].asIntOrZero()
        val left = root["left"].asIntOrZero()
        return memType == 2 && left > 0
    }

    internal fun parsePersonalRecyclePage(
        raw: String,
        category: PersonalRecycleCategory,
        pageSize: Int = PERSONAL_PAGE_SIZE,
    ): PersonalRecyclePageData {
        val root = parseJsonObjectRequired(raw, "获取回收站记录失败")
        checkNotLoggedInError(root)

        val mobileLeftCount = root["mobile_left_cnt"].asIntOrZero()
        val bucketObj = root[category.responseKey].asObjectOrNull()
        val dataArray = bucketObj?.get("userthreadinfo")
            .asObjectOrNull()
            ?.get("data")
            .asArrayOrEmpty()

        val items = dataArray.mapNotNull { elem ->
            val obj = elem.asObjectOrNull() ?: return@mapNotNull null
            val postType = obj["post_type"].asIntOrZero()
            val rawReason = when (category) {
                PersonalRecycleCategory.SYSTEM -> obj["new_sys_del_reason"].asText()
                PersonalRecycleCategory.BAWU -> obj["new_bawu_del_reason"].asText()
                else -> ""
            }
            PersonalRecycleItem(
                category = category,
                threadId = obj["thread_id"].asLongOrZero(),
                postId = obj["post_id"].asLongOrZero(),
                postType = postType,
                isThread = postType == 1,
                title = decodeHtmlEntities(obj["title"].asText()).trim(),
                content = decodeHtmlEntities(obj["content"].asText()).trim(),
                forumId = obj["forum_id"].asLongOrZero(),
                forumName = decodeHtmlEntities(obj["forum_name"].asText()).trim(),
                deleteTime = obj["delete_time"].asText().trim(),
                deleteReason = decodeHtmlEntities(rawReason).trim(),
                appealTimes = obj["appeal_times"].asIntOrZero(),
                applyStatusName = obj["apply_status_name"].asText().trim(),
                postTag = obj["post_tag"].asText().trim(),
            )
        }
        return PersonalRecyclePageData(
            items = items,
            hasMore = items.size >= pageSize,
            mobileLeftCount = mobileLeftCount,
        )
    }

    internal fun parseCheckPhoneResult(raw: String): PersonalCheckPhoneResult {
        val root = parseJsonObjectOrNull(raw) ?: return PersonalCheckPhoneResult(false, 0)
        val dataElement = root["data"]
        val inner = when (dataElement) {
            is JsonObject -> dataElement
            is JsonPrimitive -> parseJsonObjectOrNull(dataElement.contentOrNull.orEmpty())
            else -> null
        } ?: root
        val errno = inner["errno"].asIntOrNull() ?: inner["no"].asIntOrNull() ?: -1
        val left = inner["mobile_left_cnt"].asIntOrZero()
        return PersonalCheckPhoneResult(
            canQuickRestore = errno == 0 && left > 0,
            mobileLeftCount = left.coerceAtLeast(0),
        )
    }

    internal fun verifyPmcErrno(raw: String, defaultError: String) {
        val root = parseJsonObjectRequired(raw, defaultError)
        checkNotLoggedInError(root)
        val errno = root["errno"].asIntOrNull()
            ?: root["no"].asIntOrNull()
            ?: root["error_code"].asIntOrNull()
            ?: 0
        if (errno != 0) {
            val msg = listOf(
                root["errmsg"].asText(),
                root["error"].asText(),
                root["error_msg"].asText(),
            ).firstOrNull { it.isNotBlank() } ?: defaultError
            throw TiebaApiException(CommonResponse(errorCode = errno, errorMsg = msg))
        }
    }

    internal fun parseForumRecoverList(
        raw: String,
        fallbackPage: Int = 1,
        fallbackPageSize: Int = FORUM_PAGE_SIZE,
    ): ForumRecoverPageData {
        val root = parseJsonObjectRequired(raw, "获取本吧回收站失败")
        verifyNoErrorObject(root, "获取本吧回收站失败")

        val dataObj = root["data"].asObjectOrNull()
            ?: return ForumRecoverPageData(emptyList(), fallbackPage, fallbackPageSize, false)
        val threadList = dataObj["thread_list"].asArrayOrEmpty()
        val pageObj = dataObj["page"].asObjectOrNull()

        val items = threadList.mapNotNull { elem ->
            val obj = elem.asObjectOrNull() ?: return@mapNotNull null
            val threadObj = obj["thread_info"].asObjectOrNull()
            val postObj = obj["post_info"].asObjectOrNull()
            val subPostObj = obj["sub_post_info"].asObjectOrNull()
            val opObj = obj["op_info"].asObjectOrNull()

            val thread = ForumRecoverThread(
                threadId = threadObj?.get("tid").asLongOrZero(),
                title = decodeHtmlEntities(threadObj?.get("title").asText()).trim(),
                abstractText = decodeHtmlEntities(threadObj?.get("abstract").asText()).trim(),
                user = parseRecoverListUser(threadObj),
            )
            if (thread.threadId == 0L && postObj == null && subPostObj == null) {
                return@mapNotNull null
            }

            val hasSubPost = subPostObj != null && subPostObj.isNotEmpty()
            val hasPost = postObj != null && postObj.isNotEmpty()

            val contentType: ForumRecoverContentType
            val parentPost: ForumRecoverParentPost?
            val abstractText: String
            val postId: Long
            val author: ForumRecoverUser

            when {
                hasSubPost -> {
                    contentType = ForumRecoverContentType.COMMENT
                    parentPost = if (hasPost) {
                        ForumRecoverParentPost(
                            postId = postObj["pid"].asLongOrZero(),
                            abstractText = decodeHtmlEntities(postObj["abstract"].asText()).trim(),
                            user = parseRecoverListUser(postObj),
                        )
                    } else {
                        null
                    }
                    abstractText = decodeHtmlEntities(subPostObj["abstract"].asText()).trim()
                    postId = subPostObj["pid"].asLongOrZero()
                    author = parseRecoverListUser(subPostObj)
                }

                hasPost -> {
                    contentType = ForumRecoverContentType.POST
                    parentPost = null
                    abstractText = decodeHtmlEntities(postObj["abstract"].asText()).trim()
                    postId = postObj["pid"].asLongOrZero()
                    author = parseRecoverListUser(postObj)
                }

                else -> {
                    contentType = ForumRecoverContentType.THREAD
                    parentPost = null
                    abstractText = thread.abstractText
                    postId = 0L
                    author = thread.user
                }
            }

            ForumRecoverItem(
                threadId = thread.threadId,
                postId = postId,
                contentType = contentType,
                abstractText = abstractText,
                user = author,
                thread = thread,
                parentPost = parentPost,
                operatorName = decodeHtmlEntities(opObj?.get("name").asText()).trim(),
                operateTimeSeconds = opObj?.get("time").asLongOrZero(),
                isHide = obj["is_frs_mask"].asIntOrZero() != 0,
            )
        }

        val currentPage = pageObj?.get("pn").asIntOrNull()?.takeIf { it > 0 } ?: fallbackPage
        val pageSize = pageObj?.get("rn").asIntOrNull()?.takeIf { it > 0 } ?: fallbackPageSize
        val hasMore = pageObj?.get("has_more").asBooleanOrFalse()

        return ForumRecoverPageData(
            items = items,
            currentPage = currentPage,
            pageSize = pageSize,
            hasMore = hasMore,
        )
    }

    internal fun parseForumRecoverDetail(
        raw: String,
        fallbackThreadId: Long = 0L,
        fallbackPostId: Long = 0L,
    ): ForumRecoverDetail {
        val root = parseJsonObjectRequired(raw, "获取贴子详情失败")
        verifyNoErrorObject(root, "获取贴子详情失败")

        val dataObj = root["data"].asObjectOrNull()
            ?: throw TiebaApiException(CommonResponse(-1, "未找到该贴子详情"))
        val threadInfo = dataObj["thread_info"].asObjectOrNull()
            ?: throw TiebaApiException(CommonResponse(-1, "未找到该贴子详情"))
        val userInfo = dataObj["user_info"].asObjectOrNull()

        val textParts = threadInfo["content_detail"].asArrayOrEmpty().mapNotNull { elem ->
            val frag = elem.asObjectOrNull() ?: return@mapNotNull null
            val type = frag["type"].asIntOrZero()
            val value = decodeHtmlEntities(frag["value"].asText())
            when {
                type == 1 -> value
                type == 3 -> null // image fragment handled via all_pics
                value.isNotBlank() -> value
                else -> null
            }
        }
        val images = threadInfo["all_pics"].asArrayOrEmpty().mapNotNull { elem ->
            val pic = elem.asObjectOrNull() ?: return@mapNotNull null
            val url = pic["url"].asText().trim()
            if (url.isEmpty()) return@mapNotNull null
            ForumRecoverImage(
                url = url,
                width = pic["width"].asIntOrZero(),
                height = pic["height"].asIntOrZero(),
            )
        }

        val user = ForumRecoverUser(
            userName = userInfo?.get("user_name").asText().trim(),
            nickName = userInfo?.get("show_nickname").asText()
                .ifBlank { userInfo?.get("user_nickname").asText() }
                .trim(),
            portrait = normalizePortrait(userInfo?.get("portrait").asText()),
        )

        return ForumRecoverDetail(
            threadId = threadInfo["thread_id"].asLongOrZero().takeIf { it > 0L } ?: fallbackThreadId,
            postId = threadInfo["post_id"].asLongOrZero().takeIf { it > 0L } ?: fallbackPostId,
            title = decodeHtmlEntities(threadInfo["title"].asText()).trim(),
            contentText = textParts.joinToString("").trim(),
            images = images,
            user = user,
        )
    }

    internal fun verifyNoError(raw: String, defaultError: String) {
        val root = parseJsonObjectRequired(raw, defaultError)
        verifyNoErrorObject(root, defaultError)
    }

    private fun verifyNoErrorObject(root: JsonObject, defaultError: String) {
        checkNotLoggedInError(root)
        val no = root["no"].asIntOrNull()
            ?: root["errno"].asIntOrNull()
            ?: root["error_code"].asIntOrNull()
            ?: 0
        if (no != 0) {
            val msg = listOf(
                root["error"].asText(),
                root["errmsg"].asText(),
                root["error_msg"].asText(),
            ).firstOrNull { it.isNotBlank() } ?: defaultError
            throw TiebaApiException(CommonResponse(errorCode = no, errorMsg = msg))
        }
    }

    private fun checkNotLoggedInError(root: JsonObject) {
        val code = root["no"].asIntOrNull()
            ?: root["errno"].asIntOrNull()
            ?: root["error_code"].asIntOrNull()
            ?: 0
        if (code == 110000 || code == 230004 || PostSubmissionError.isNotLoggedInCode(code)) {
            throw TiebaNotLoggedInException()
        }
    }

    private fun parseRecoverListUser(obj: JsonObject?): ForumRecoverUser {
        if (obj == null) return ForumRecoverUser()
        return ForumRecoverUser(
            userName = obj["user_name"].asText().trim(),
            nickName = obj["user_nickname"].asText()
                .ifBlank { obj["show_nickname"].asText() }
                .trim(),
            portrait = normalizePortrait(obj["portrait"].asText()),
        )
    }

    internal fun normalizePortrait(raw: String): String {
        val trimmed = raw.trim()
        val queryIndex = trimmed.indexOf('?')
        return if (queryIndex >= 0) trimmed.substring(0, queryIndex) else trimmed
    }

    internal fun decodeHtmlEntities(input: String): String {
        if (input.isEmpty() || !input.contains('&')) return input
        var out = input
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
        out = htmlDecimalEntityRegex.replace(out) { match ->
            val codePoint = match.groupValues[1].toIntOrNull()
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                match.value
            }
        }
        out = htmlHexEntityRegex.replace(out) { match ->
            val codePoint = match.groupValues[1].toIntOrNull(16)
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                match.value
            }
        }
        return out
    }

    private fun parseJsonObjectOrNull(raw: String): JsonObject? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
    }

    private fun parseJsonObjectRequired(raw: String, fallbackError: String): JsonObject {
        val trimmed = raw.trim()
        if (trimmed.startsWith("<") &&
            (trimmed.contains("passport.baidu.com", ignoreCase = true) ||
                trimmed.contains("login", ignoreCase = true))
        ) {
            throw TiebaNotLoggedInException()
        }
        return parseJsonObjectOrNull(trimmed)
            ?: throw TiebaApiException(CommonResponse(-1, fallbackError))
    }

    private fun JsonElement?.asObjectOrNull(): JsonObject? = this as? JsonObject

    private fun JsonElement?.asArrayOrEmpty(): JsonArray = (this as? JsonArray) ?: JsonArray(emptyList())

    private fun JsonElement?.asText(): String =
        (this as? JsonPrimitive)?.takeUnless { this is JsonNull }?.contentOrNull.orEmpty()

    private fun JsonElement?.asIntOrNull(): Int? =
        (this as? JsonPrimitive)?.intOrNull ?: asText().trim().toIntOrNull()

    private fun JsonElement?.asIntOrZero(): Int = asIntOrNull() ?: 0

    private fun JsonElement?.asLongOrZero(): Long =
        (this as? JsonPrimitive)?.longOrNull ?: asText().trim().toLongOrNull() ?: 0L

    private fun JsonElement?.asBooleanOrFalse(): Boolean {
        val primitive = this as? JsonPrimitive ?: return false
        val text = primitive.contentOrNull?.trim()?.lowercase().orEmpty()
        return text == "true" || text == "1"
    }
}
