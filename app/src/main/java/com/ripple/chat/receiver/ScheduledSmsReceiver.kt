package com.ripple.chat.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ripple.chat.data.ScheduledSmsManager
import com.ripple.chat.sms.SmsSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduledSmsReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_SEND_SCHEDULED = "com.ripple.chat.ACTION_SEND_SCHEDULED_SMS"
        const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SEND_SCHEDULED) return
        val id = intent.getStringExtra(EXTRA_SCHEDULE_ID) ?: return
        val manager = ScheduledSmsManager(context)
        val item = manager.getById(id) ?: return
        manager.cancel(id)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                SmsSender(context).send(
                    rawTo = item.address,
                    body = item.body,
                    subId = item.subId
                )
                context.sendBroadcast(Intent("com.ripple.chat.NEW_SMS").apply {
                    setPackage(context.packageName)
                })
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
