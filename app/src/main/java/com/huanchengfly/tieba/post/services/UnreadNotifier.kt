package com.huanchengfly.tieba.post.services

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.pendingIntentFlagImmutable
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.utils.AccountUtil

/** The kinds of messages there are notifications for. */
enum class UnreadKind(
    val key: String,
    val notificationId: Int,
    val channelId: String,
    val channelName: String,
    @StringRes val textId: Int,
    val link: String,
) {
    REPLY("reply", 20, "2", "回复我的", R.string.tips_message_reply, "tblite://notifications/0"),
    MENTION("at", 21, "3", "提到我的", R.string.tips_message_at, "tblite://notifications/1"),
    PRIVATE("private", 22, "4", "私信", R.string.tips_message_private, "tblite://chats/true"),
}

/**
 * A count that was there at the last check is no news. The counts start again from 0 once the
 * messages were read, so fewer messages than before are new ones too.
 */
internal fun hasNewMessages(count: Int, lastCount: Int): Boolean = count > 0 && count != lastCount

/** Shows how many messages are unread, once for each new count. */
class UnreadNotifier(private val context: Context) {
    private val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val lastCounts =
        context.getSharedPreferences("unread_notifications", Context.MODE_PRIVATE)

    private val UnreadKind.preferenceKey: String?
        get() = AccountUtil.currentAccount?.let { "${it.uid}_$key" }

    fun update(kind: UnreadKind, count: Int) {
        val key = kind.preferenceKey ?: return
        if (count == 0) {
            manager.cancel(kind.notificationId)
        } else if (hasNewMessages(count, lastCounts.getInt(key, 0))) {
            show(kind, count)
        }
        lastCounts.edit { putInt(key, count) }
    }

    /** The user looks at the messages now, so the same number of messages would be new ones. */
    fun onRead(kind: UnreadKind) {
        kind.preferenceKey?.let { lastCounts.edit { remove(it) } }
        dismiss(kind)
    }

    fun dismiss(kind: UnreadKind) = manager.cancel(kind.notificationId)

    private fun show(kind: UnreadKind, count: Int) {
        createChannel(kind)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(kind.link)).setPackage(context.packageName)
        val notification = NotificationCompat.Builder(context, kind.channelId)
            .setSubText(kind.channelName)
            .setContentTitle(context.getString(kind.textId, count.toString()))
            .setContentText(context.getString(R.string.tip_touch_to_view))
            .setSmallIcon(R.drawable.ic_round_drafts)
            .setWhen(System.currentTimeMillis())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(
                PendingIntent.getActivity(context, 0, intent, pendingIntentFlagImmutable())
            )
            .setColor(ThemeUtils.getColorByAttr(context, R.attr.colorPrimary))
            .build()
        manager.notify(kind.notificationId, notification)
    }

    private fun createChannel(kind: UnreadKind) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val group = NotificationChannelGroup(CHANNEL_GROUP, "消息通知")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            group.description = "贴吧的各种消息通知"
        }
        manager.createNotificationChannelGroup(group)
        manager.createNotificationChannel(
            NotificationChannel(
                kind.channelId, kind.channelName, NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                this.group = CHANNEL_GROUP
                setShowBadge(true)
            }
        )
    }

    private companion object {
        const val CHANNEL_GROUP = "20"
    }
}
