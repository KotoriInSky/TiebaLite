package com.huanchengfly.tieba.post.repository

import androidx.annotation.StringRes
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.im.ChannelConnection
import com.huanchengfly.tieba.post.api.im.ChannelMessageApi
import com.huanchengfly.tieba.post.api.im.ChannelServerException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaUnknownException
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.CuidUtils
import com.huanchengfly.tieba.post.utils.isNetworkConnected
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/**
 * Reading neither enters a channel nor tells the server what was read. Only writing enters it,
 * until the page is closed.
 */
object ChannelRepository {
    private const val MAX_CACHED_FORUMS = 128

    private val recentKey = stringPreferencesKey("recent_channels")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val messageApi by lazy { ChannelMessageApi() }
    private val forums = object : LinkedHashMap<Long, ForumChannels>(MAX_CACHED_FORUMS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ForumChannels>): Boolean =
            size > MAX_CACHED_FORUMS
    }
    private val consentKey = booleanPreferencesKey("channel_connection_risk_accepted")

    private val rooms = ChannelRooms(
        enter = ::enter,
        isUsable = ChannelConnection::isOpen,
        exit = { room, connection ->
            if (connection.isOpen) connection.quit(room.channelId)
            accountOf(room.uid)?.let {
                messageApi.exit(it.bduss, CuidUtils.getNewCuid(), room.channelId)
            }
        }
    )

    /** Here instead of in the page, so that leaving the page does not interrupt anything. */
    internal val outbox = ChannelOutbox(scope) { message ->
        if (!isNetworkConnected()) {
            throw MessageNotSentException(
                App.INSTANCE.getString(R.string.no_internet_connectivity)
            )
        }
        rooms.inside(ChannelRooms.Room(message.author.uid, message.channelId)) {
            it.send(message.channelId, message.key, message.content)
        }
    }

    private fun accountOf(uid: Long) = AccountUtil.currentAccount?.takeIf { it.uid == "$uid" }

    /** Does what the official app does when it opens a channel. */
    private suspend fun enter(room: ChannelRooms.Room): ChannelConnection {
        val bduss = accountOf(room.uid)?.bduss
            ?: throw MessageNotSentException(App.INSTANCE.getString(R.string.title_not_logged_in))
        val deviceId = CuidUtils.getNewCuid()
        val connection = step(R.string.text_channel_connect_failed) {
            ChannelConnection.open(messageApi.requestPass(deviceId), bduss, deviceId)
        }
        try {
            step(R.string.text_channel_log_in_failed) { connection.logIn() }
            step(R.string.text_channel_enter_failed) {
                messageApi.enter(bduss, deviceId, room.channelId)
            }
            step(R.string.text_channel_join_failed) { connection.join(room.channelId) }
        } catch (e: Throwable) {
            connection.close()
            throw e
        }
        return connection
    }

    /** Whatever goes wrong before sending, the message is still here. */
    private suspend fun <T> step(@StringRes failure: Int, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val reason = e.message.orEmpty().ifEmpty { App.INSTANCE.getString(R.string.error_unknown) }
        val code = (e as? ChannelServerException)?.let { " (${it.code})" }.orEmpty()
        throw MessageNotSentException(App.INSTANCE.getString(failure, reason + code))
    }

    /** Whether the user knows what could happen when writing into a channel */
    val isRiskAccepted: Flow<Boolean>
        get() = App.INSTANCE.dataStore.data.map { it[consentKey] == true }.distinctUntilChanged()

    fun acceptRisk() {
        scope.launch { App.INSTANCE.dataStore.edit { it[consentKey] = true } }
    }

    /** The channels last opened on this device, the latest first. */
    val recentChannels: Flow<List<RecentChannel>>
        get() = App.INSTANCE.dataStore.data
            .map { it[recentKey] }
            .distinctUntilChanged()
            .map(::decodeRecentChannels)

    private fun forumsKey(uid: String) = stringPreferencesKey("channel_forums_$uid")

    /** The forums with channels as far as they are known for this account. */
    fun channelForums(uid: String): Flow<List<ChannelForum>> = App.INSTANCE.dataStore.data
        .map { it[forumsKey(uid)] }
        .distinctUntilChanged()
        .map { decodeChannelForumIndex(it).forums }

    /** Takes a while the first time, but what was found so far already shows up. */
    suspend fun refreshChannelForums(uid: String) {
        val saved = decodeChannelForumIndex(App.INSTANCE.dataStore.data.first()[forumsKey(uid)])
        val listed = runCatchingExceptions {
            parseChannelForums(TiebaApi.getInstance().channelForumsFlow().first().data)
                ?: throw TiebaUnknownException
        }
        val followed = runCatchingExceptions {
            TiebaApi.getInstance().allForumGuideFlow().first()
                .map { ChannelForum(it.forumId, it.forumName, it.avatar.orEmpty()) }
        }
        val index = saved.copy(
            listed = listed.getOrDefault(saved.listed),
            followed = followed.getOrDefault(saved.followed)
        )
        saveForums(uid, index)
        index.checkForums(
            nowMillis = System.currentTimeMillis(),
            hasChannels = { loadForumChannels(it.id, it.name).channels.isNotEmpty() },
            save = { saveForums(uid, it) }
        )
        listed.getOrThrow()
        followed.getOrThrow()
    }

    private suspend fun saveForums(uid: String, index: ChannelForumIndex) {
        // The answers belong to whoever was logged in
        if (AccountUtil.getUid() != uid) throw CancellationException("Another account")
        App.INSTANCE.dataStore.edit { it[forumsKey(uid)] = encodeChannelForumIndex(index) }
    }

    fun cachedForumChannels(forumId: Long): ForumChannels? = synchronized(forums) { forums[forumId] }

    suspend fun loadForumChannels(forumId: Long, forumName: String): ForumChannels {
        val data = TiebaApi.getInstance().forumChannelsFlow(forumId).first().data
        return parseForumChannels(data, forumName).also {
            synchronized(forums) { forums[forumId] = it }
        }
    }

    /** Most forums have none. Asks the server once per forum. */
    suspend fun hasChannels(forumId: Long, forumName: String): Boolean = try {
        (synchronized(forums) { forums[forumId] } ?: loadForumChannels(forumId, forumName))
            .channels.isNotEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    suspend fun loadSubscribedChannels(): List<Channel> =
        parseSubscribedChannels(TiebaApi.getInstance().subscribedChannelsFlow().first().data)

    suspend fun fetchMessages(channelId: Long, begin: Long, end: Long, count: Int): List<JsonObject> {
        val account = AccountUtil.currentAccount ?: throw TiebaNotLoggedInException()
        return messageApi.fetch(
            bduss = account.bduss,
            deviceId = CuidUtils.getNewCuid(),
            channelId = channelId,
            begin = begin,
            end = end,
            count = count
        )
    }

    suspend fun loadAccess(channelId: Long): ChannelAccess = parseChannelAccess(
        TiebaApi.getInstance().channelDetailFlow(channelId).first().data
    ) ?: throw TiebaUnknownException

    fun sendText(channelId: Long, access: ChannelAccess, text: String) {
        val account = AccountUtil.currentAccount ?: return
        val author = ChannelAuthor(
            uid = account.uid.toLongOrNull() ?: return,
            name = account.nameShow?.takeIf(String::isNotEmpty) ?: account.name,
            portrait = account.portrait
        )
        outbox.add(channelId, author, access, text)
    }

    fun leave(channelId: Long) {
        scope.launch {
            try {
                rooms.leave(channelId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing depends on it
            }
        }
    }

    fun rememberOpened(channel: Channel) = updateRecent { it.withOpened(channel) }

    fun markRead(channelId: Long, messageId: Long) =
        updateRecent { it.withRead(channelId, messageId) }

    private fun updateRecent(change: (List<RecentChannel>) -> List<RecentChannel>) {
        scope.launch {
            App.INSTANCE.dataStore.edit {
                it[recentKey] = encodeRecentChannels(change(decodeRecentChannels(it[recentKey])))
            }
        }
    }
}
