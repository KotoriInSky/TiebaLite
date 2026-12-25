package com.huanchengfly.tieba.post.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.retrofit.doIfFailure
import com.huanchengfly.tieba.post.api.retrofit.doIfSuccess
import com.huanchengfly.tieba.post.components.dialogs.LoadingDialog
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.pendingIntentFlagMutable
import com.huanchengfly.tieba.post.receivers.AutoSignAlarm
import com.huanchengfly.tieba.post.services.OKSignService
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.page.destinations.WebViewPageDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import java.util.Calendar

object TiebaUtil {
    private fun ClipData.setIsSensitive(isSensitive: Boolean): ClipData = apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, isSensitive)
            }
        }
    }

    @JvmStatic
    @JvmOverloads
    fun copyText(
        context: Context,
        text: String?,
        toast: String = context.getString(R.string.toast_copy_success),
        isSensitive: Boolean = false
    ) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clipData = ClipData.newPlainText("Tieba Lite", text).setIsSensitive(isSensitive)
        cm.setPrimaryClip(clipData)
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            context.toastShort(toast)
        }
    }

    /** Makes sure that the alarm of the automatic sign-in matches the settings. */
    fun initAutoSign(context: Context) {
        val preferences = context.appPreferences
        // The system delivers the alarm late, so today's alarm may still be waiting
        val mayBeWaiting = preferences.autoSign &&
                AutoSignSchedule.isPassedToday(preferences.autoSignTime, Calendar.getInstance()) &&
                getAutoSignIntent(context, PendingIntent.FLAG_NO_CREATE) != null
        if (!mayBeWaiting) {
            scheduleAutoSign(context, preferences.autoSign, preferences.autoSignTime)
        }
    }

    /** Replaces the alarm of the automatic sign-in. */
    fun scheduleAutoSign(context: Context, enabled: Boolean, time: String?) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = getAutoSignIntent(context, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        if (enabled) {
            alarmManager.setRepeating(
                AlarmManager.RTC_WAKEUP,
                AutoSignSchedule.nextTrigger(time, Calendar.getInstance()),
                AlarmManager.INTERVAL_DAY,
                pendingIntent
            )
        } else {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun getAutoSignIntent(context: Context, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AutoSignAlarm::class.java),
            pendingIntentFlagMutable() or flag
        )

    /** Starts the one-tap sign-in on a tap of the user, who gets a message in any case. */
    @JvmStatic
    fun startSign(context: Context) {
        val account = AccountUtil.getLoginInfo()
        if (account == null) {
            context.toastShort(R.string.text_login_first)
            return
        }
        startSignService(context, account)
            .onSuccess {
                context.toastShort(
                    if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                        R.string.toast_oksign_start
                    } else {
                        R.string.toast_oksign_start_without_notification
                    }
                )
            }
            .onFailure {
                context.toastShort(R.string.toast_oksign_start_failed, it.message.orEmpty())
            }
    }

    /** Starts the sign-in without the user, so a problem is reported by a notification. */
    fun startAutoSign(context: Context) {
        val account = AccountUtil.getLoginInfo()
        if (account == null) {
            OKSignService.notifyNotStarted(context, R.string.text_login_first)
            return
        }
        startSignService(context, account).onFailure {
            // Since Android 12 apps without an exemption can not start such a service on their own
            OKSignService.notifyNotStarted(context, R.string.text_auto_sign_blocked)
        }
    }

    private fun startSignService(context: Context, account: Account): Result<Unit> = runCatching {
        val preferences = context.appPreferences
        val intent = OKSignService.createIntent(
            context,
            accountId = account.id,
            slowMode = preferences.oksignSlowMode,
            useOfficialSign = preferences.oksignUseOfficialOksign
        )
        val component = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        // A service that does not exist is only reported by null
        checkNotNull(component) { "OKSignService not found" }
        preferences.signDay = AutoSignSchedule.dayKey(Calendar.getInstance())
    }.onFailure { Log.e("TiebaUtil", "Could not start the sign-in service", it) }

    @JvmStatic
    @JvmOverloads
    fun shareText(context: Context, text: String, title: String? = null) {
        context.startActivity(Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "${if (title != null) "「$title」\n" else ""}$text\n（分享自贴吧 Lite）"
            )
        })
    }

    suspend fun reportPost(
        context: Context,
        navigator: DestinationsNavigator,
        postId: String,
    ) {
        val dialog = LoadingDialog(context).apply { show() }
        TiebaApi.getInstance()
            .checkReportPostAsync(postId)
            .doIfSuccess {
                dialog.dismiss()
                navigator.navigate(
                    WebViewPageDestination(it.data.url)
                )
            }
            .doIfFailure {
                dialog.dismiss()
                context.toastShort(R.string.toast_load_failed)
            }
    }
}