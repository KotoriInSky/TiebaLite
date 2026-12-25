package com.huanchengfly.tieba.post.services

import android.Manifest
import android.app.IntentService
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.activities.OKSignActivity
import com.huanchengfly.tieba.post.api.models.SignResultBean
import com.huanchengfly.tieba.post.models.SignDataBean
import com.huanchengfly.tieba.post.pendingIntentFlagImmutable
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.ProgressListener
import com.huanchengfly.tieba.post.utils.SignTally
import com.huanchengfly.tieba.post.utils.SingleAccountSigner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class OKSignService : IntentService(TAG), ProgressListener {
    private val job = Job()

    private val notificationManager: NotificationManagerCompat by lazy {
        NotificationManagerCompat.from(this)
    }

    // Both are only used on the main thread
    private var isRunning = false
    private var lastStartId = 0

    /** What the notification shows during the current run. */
    private var progressNotification: Notification? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand")
        lastStartId = startId
        if (intent?.action != ACTION_START_SIGN) {
            return super.onStartCommand(intent, flags, startId)
        }
        // Required after every start, also when the service is in the foreground already
        startForeground(
            NOTIFICATION_ID,
            progressNotification ?: buildProgressNotification(
                getString(R.string.title_loading_data),
                getString(R.string.text_please_wait)
            )
        )
        // A second run would find nothing to sign and replace the result of the first one
        if (isRunning) return START_NOT_STICKY
        isRunning = true
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onHandleIntent(intent: Intent?) {
        Log.i(TAG, "onHandleWork")
        if (intent?.action != ACTION_START_SIGN) return
        // A foreground service alone does not keep the device awake between two requests
        val wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TiebaLite:$TAG")
        wakeLock.acquire(WAKE_LOCK_TIMEOUT)
        try {
            runBlocking(job) {
                try {
                    sign(intent)
                } finally {
                    withContext(Dispatchers.Main) {
                        isRunning = false
                        progressNotification = null
                        // Also covers the starts that were ignored during the run
                        stopSelf(lastStartId)
                    }
                }
            }
        } catch (e: CancellationException) {
            Log.w(TAG, "Sign-in cancelled", e)
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private suspend fun sign(intent: Intent) {
        val account = AccountUtil.loadLoginInfo(intent.getIntExtra(EXTRA_ACCOUNT_ID, -1))
        if (account == null) {
            withContext(Dispatchers.Main) { onAborted(getString(R.string.text_login_first)) }
            return
        }
        SingleAccountSigner(
            account = account,
            slowMode = intent.getBooleanExtra(EXTRA_SLOW_MODE, true),
            useOfficialSign = intent.getBooleanExtra(EXTRA_USE_OFFICIAL_SIGN, true)
        )
            .setProgressListener(this)
            .start()
    }

    private fun buildProgressNotification(title: String, text: String?): Notification =
        buildNotification(this, title, text)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
            .also { progressNotification = it }

    private fun updateNotification(title: String, text: String?) {
        notify(this, buildProgressNotification(title, text))
    }

    /** Shows the result, which stays after the service has stopped. */
    private fun showResult(title: String, text: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        notify(this, buildNotification(this, title, text, launchIntent).build())
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        if (!notificationManager.areNotificationsEnabled()) {
            toastShort("$title\n$text")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        job.cancel()
    }

    override fun onStart(total: Int) {
        updateNotification(getString(R.string.title_start_sign), null)
    }

    override fun onProgressStart(signDataBean: SignDataBean, current: Int, total: Int) {
        updateNotification(
            getString(
                R.string.title_signing_progress,
                signDataBean.userName,
                current,
                total
            ),
            getString(
                R.string.title_forum_name,
                signDataBean.forumName
            )
        )
    }

    override fun onProgressFinish(
        signDataBean: SignDataBean,
        signResultBean: SignResultBean,
        current: Int,
        total: Int
    ) {
        updateNotification(
            getString(
                R.string.title_signing_progress,
                signDataBean.userName,
                current + 1,
                total
            ),
            if (signResultBean.userInfo?.signBonusPoint != null)
                getString(
                    R.string.text_singing_progress_exp,
                    signDataBean.forumName,
                    signResultBean.userInfo.signBonusPoint
                )
            else
                getString(R.string.text_singing_progress, signDataBean.forumName)
        )
    }

    override fun onFailure(
        signDataBean: SignDataBean,
        current: Int,
        total: Int,
        errorMsg: String
    ) {
        updateNotification(
            getString(
                R.string.title_signing_progress,
                signDataBean.userName,
                current + 1,
                total
            ),
            getString(R.string.text_singing_progress_fail, signDataBean.forumName, errorMsg)
        )
    }

    override fun onFinish(tally: SignTally) {
        showResult(
            title = getString(
                if (tally.outcome == SignTally.Outcome.ALL_FAILED) R.string.title_oksign_fail
                else R.string.title_oksign_finish
            ),
            text = when (tally.outcome) {
                SignTally.Outcome.NOTHING_TO_SIGN -> getString(R.string.text_oksign_no_signable)
                SignTally.Outcome.ALL_SIGNED -> getString(R.string.text_oksign_done, tally.signed)
                SignTally.Outcome.SOME_FAILED,
                SignTally.Outcome.ALL_FAILED -> getString(
                    R.string.text_oksign_done_with_failures,
                    tally.signed,
                    tally.failed,
                    tally.lastError.orEmpty()
                )
            }
        )
    }

    override fun onAborted(errorMsg: String) {
        showResult(getString(R.string.title_oksign_fail), errorMsg)
    }

    companion object {
        const val TAG = "OKSignService"
        const val NOTIFICATION_CHANNEL_ID = "1"
        const val NOTIFICATION_ID = 1
        const val ACTION_START_SIGN = "com.huanchengfly.tieba.post.service.action.ACTION_SIGN_START"

        // The service has its own process, which does not see changes of the account and settings
        private const val EXTRA_ACCOUNT_ID = "account_id"
        private const val EXTRA_SLOW_MODE = "slow_mode"
        private const val EXTRA_USE_OFFICIAL_SIGN = "use_official_sign"

        private const val WAKE_LOCK_TIMEOUT = 30 * 60 * 1000L

        fun createIntent(
            context: Context,
            accountId: Int,
            slowMode: Boolean,
            useOfficialSign: Boolean
        ): Intent = Intent(context, OKSignService::class.java)
            .setAction(ACTION_START_SIGN)
            .putExtra(EXTRA_ACCOUNT_ID, accountId)
            .putExtra(EXTRA_SLOW_MODE, slowMode)
            .putExtra(EXTRA_USE_OFFICIAL_SIGN, useOfficialSign)

        /** Tells that the automatic sign-in did not start. A tap on the message starts it. */
        fun notifyNotStarted(context: Context, @StringRes reason: Int) {
            notify(
                context,
                buildNotification(
                    context,
                    context.getString(R.string.title_auto_sign_not_started),
                    context.getString(reason),
                    Intent(context, OKSignActivity::class.java)
                ).build()
            )
        }

        private fun buildNotification(
            context: Context,
            title: String,
            text: String?,
            intent: Intent? = null
        ): NotificationCompat.Builder {
            NotificationManagerCompat.from(context).createNotificationChannel(
                NotificationChannelCompat.Builder(
                    NOTIFICATION_CHANNEL_ID,
                    NotificationManagerCompat.IMPORTANCE_LOW
                )
                    .setName(context.getString(R.string.title_oksign))
                    .setLightsEnabled(false)
                    .setShowBadge(false)
                    .build()
            )
            return NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
                .setForegroundServiceBehavior(FOREGROUND_SERVICE_IMMEDIATE)
                .setContentText(text)
                .setContentTitle(title)
                .setSubText(context.getString(R.string.title_oksign))
                .setSmallIcon(R.drawable.ic_oksign)
                .setAutoCancel(true)
                .setStyle(NotificationCompat.BigTextStyle())
                .setColor(ThemeUtils.getColorByAttr(context, R.attr.colorPrimary))
                .setContentIntent(
                    intent?.let {
                        PendingIntent.getActivity(
                            context,
                            0,
                            it,
                            pendingIntentFlagImmutable() or PendingIntent.FLAG_UPDATE_CURRENT
                        )
                    }
                )
        }

        private fun notify(context: Context, notification: Notification) {
            if (ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
        }
    }
}
