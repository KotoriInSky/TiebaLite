package com.huanchengfly.tieba.post.services

import android.app.job.JobParameters
import android.app.job.JobService
import android.content.Intent
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.MsgBean
import com.huanchengfly.tieba.post.utils.AccountUtil
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class NotifyJobService : JobService() {
    private var call: Call<MsgBean>? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val account = AccountUtil.currentAccount?.uid ?: return false
        call = TiebaApi.getInstance().msg().also {
            it.enqueue(object : Callback<MsgBean> {
                override fun onFailure(call: Call<MsgBean>, t: Throwable) {
                    if (!call.isCanceled) jobFinished(params, true)
                }

                override fun onResponse(call: Call<MsgBean>, response: Response<MsgBean>) {
                    val message = response.body()?.message
                    if (message != null && account == AccountUtil.currentAccount?.uid) show(message)
                    jobFinished(params, false)
                }
            })
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        call?.cancel()
        return true
    }

    private fun show(message: MsgBean.MessageBean) {
        val replies = message.replyMe.toCount()
        val mentions = message.atMe.toCount()
        UnreadNotifier(this).apply {
            update(UnreadKind.REPLY, replies)
            update(UnreadKind.MENTION, mentions)
            update(UnreadKind.PRIVATE, message.privateMessages.toCount())
        }
        // For the badge of the page with the replies, which does not show private messages
        sendBroadcast(
            Intent(ACTION_NEW_MESSAGE)
                .setPackage(packageName)
                .putExtra("channel", CHANNEL_TOTAL)
                .putExtra("count", replies + mentions)
        )
    }

    private fun String?.toCount(): Int = this?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    companion object {
        const val ACTION_NEW_MESSAGE = "com.huanchengfly.tieba.post.action.NEW_MESSAGE"
        const val CHANNEL_TOTAL = "total"
    }
}
