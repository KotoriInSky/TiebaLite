package com.huanchengfly.tieba.post.utils

import android.util.Log
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.SignResultBean
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.models.SignDataBean
import com.huanchengfly.tieba.post.models.database.Account
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withContext
import java.util.concurrent.ThreadLocalRandom

/** Signs in to every followed forum of one account that has not been signed today. */
class SingleAccountSigner(
    private val account: Account,
    private val slowMode: Boolean,
    private val useOfficialSign: Boolean,
) {
    companion object {
        const val TAG = "SingleAccountSigner"
    }

    private var mProgressListener: ProgressListener? = null

    fun setProgressListener(listener: ProgressListener?): SingleAccountSigner {
        mProgressListener = listener
        return this
    }

    suspend fun start() {
        val signData = try {
            loadSignData()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not load the forums to sign", e)
            notifyListener { onAborted(e.getErrorMessage()) }
            return
        }
        var tally = SignTally(signData.size)
        notifyListener { onStart(tally.total) }

        val signedForumIds =
            if (useOfficialSign && signData.isNotEmpty()) signWithOfficialSign(signData) else emptySet()
        tally = tally.withSigned(signData.count { it.forumId in signedForumIds })

        val remaining = signData.filter { it.forumId !in signedForumIds }
        remaining.forEachIndexed { index, forum ->
            if (index > 0) delay(getSignDelay())
            val current = tally
            notifyListener { onProgressStart(forum, current.processed, current.total) }
            // A banned or closed forum must not stop signing the remaining forums
            tally = try {
                val result = sign(forum)
                notifyListener { onProgressFinish(forum, result, current.processed, current.total) }
                tally.withSigned()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.getErrorMessage()
                notifyListener { onFailure(forum, current.processed, current.total, message) }
                tally.withFailure(message)
            }
        }
        notifyListener { onFinish(tally) }
    }

    private suspend fun loadSignData(): List<SignDataBean> {
        val account = AccountUtil.fetchAccountFlow(account).first()
        return TiebaApi.getInstance().allForumGuideFlow().first()
            .filter { it.isSign != 1 }
            .map {
                SignDataBean(
                    forumName = it.forumName,
                    forumId = it.forumId.toString(),
                    userName = account.name,
                    tbs = account.tbs,
                    level = it.levelId
                )
            }
    }

    /**
     * Signs the forums the official one-tap sign-in accepts. It is only a shortcut, so after any
     * problem the forums are signed one by one.
     *
     * @return the IDs of the signed forums
     */
    private suspend fun signWithOfficialSign(signData: List<SignDataBean>): Set<String> {
        val signedForumIds = mutableSetOf<String>()
        try {
            val minLevel = TiebaApi.getInstance().getForumListFlow().first().level.toInt()
            officialSignBatches(signData, minLevel).forEachIndexed { index, batch ->
                if (index > 0) delay(getSignDelay())
                TiebaApi.getInstance()
                    .mSign(batch.joinToString(",") { it.forumId }, batch.first().tbs)
                    .first()
                    .info
                    .orEmpty()
                    .filter { it.signed == "1" }
                    .mapTo(signedForumIds) { it.forumId }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Official sign-in failed", e)
        }
        return signedForumIds
    }

    private suspend fun sign(forum: SignDataBean): SignResultBean =
        try {
            TiebaApi.getInstance()
                .signFlow(forum.forumId, forum.forumName, forum.tbs)
                .retryWhen { e, retriesDone ->
                    SignRetryPolicy.shouldRetry(e, retriesDone).also { retry ->
                        if (retry) {
                            Log.w(TAG, "Retry signing ${forum.forumName}", e)
                            delay(getSignDelay())
                        }
                    }
                }
                .first()
        } catch (e: Exception) {
            if (!SignRetryPolicy.isAlreadySigned(e)) throw e
            SignResultBean()
        }

    private fun getSignDelay(): Long =
        if (slowMode) {
            ThreadLocalRandom.current().nextInt(3500, 8000).toLong()
        } else {
            2000
        }

    private suspend fun notifyListener(block: ProgressListener.() -> Unit) {
        withContext(Dispatchers.Main) { mProgressListener?.block() }
    }
}

interface ProgressListener {
    fun onStart(
        total: Int
    )

    fun onProgressStart(
        signDataBean: SignDataBean,
        current: Int,
        total: Int
    )

    fun onProgressFinish(
        signDataBean: SignDataBean,
        signResultBean: SignResultBean,
        current: Int,
        total: Int
    )

    fun onFailure(
        signDataBean: SignDataBean,
        current: Int,
        total: Int,
        errorMsg: String
    )

    /** Every forum was tried. */
    fun onFinish(tally: SignTally)

    /** The forums to sign could not be loaded, so none was tried. */
    fun onAborted(errorMsg: String)
}
