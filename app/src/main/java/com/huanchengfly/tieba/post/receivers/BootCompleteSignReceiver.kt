package com.huanchengfly.tieba.post.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.huanchengfly.tieba.post.utils.AutoSignSchedule
import com.huanchengfly.tieba.post.utils.TiebaUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import java.util.Calendar

class BootCompleteSignReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Intent.ACTION_BOOT_COMPLETED != intent.action) return
        val preferences = context.appPreferences
        if (!preferences.autoSign) return
        // Alarms do not survive a restart
        TiebaUtil.scheduleAutoSign(context, true, preferences.autoSignTime)
        val now = Calendar.getInstance()
        if (AutoSignSchedule.isPassedToday(preferences.autoSignTime, now) &&
            preferences.signDay != AutoSignSchedule.dayKey(now)
        ) {
            TiebaUtil.startAutoSign(context)
        }
    }
}
