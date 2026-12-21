package com.ripple.chat.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ripple.chat.data.ReminderAlarmManager
import com.ripple.chat.data.ScheduledSmsManager

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            try {
                ScheduledSmsManager(context).rearmAllAlarms()
            } catch (_: Exception) {}
            try {
                ReminderAlarmManager(context).rearmAllReminders()
            } catch (_: Exception) {}
        }
    }
}
