package com.ripple.chat.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.provider.Telephony
import androidx.core.app.RemoteInput
import com.ripple.chat.data.SmsRepository
import com.ripple.chat.sms.SmsSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_COPY_OTP = "com.ripple.chat.ACTION_COPY_OTP"
        const val ACTION_DISMISS = "com.ripple.chat.ACTION_DISMISS"
        const val ACTION_MARK_READ = "com.ripple.chat.ACTION_MARK_READ"
        const val ACTION_REPLY = "com.ripple.chat.ACTION_REPLY"
        const val EXTRA_OTP_CODE = "extra_otp_code"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_ADDRESS = "extra_address"
        const val KEY_TEXT_REPLY = "key_text_reply"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val address = intent.getStringExtra(EXTRA_ADDRESS)

        when (intent.action) {
            ACTION_COPY_OTP -> {
                val otpCode = intent.getStringExtra(EXTRA_OTP_CODE)
                if (!otpCode.isNullOrEmpty()) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("OTP Code", otpCode)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        clip.description.extras = PersistableBundle().apply {
                            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                        }
                    }
                    clipboard.setPrimaryClip(clip)
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        com.ripple.chat.ui.components.BromeToast.show(context, "OTP $otpCode copied")
                    }
                }
                cancelNotification(context, notificationId)
            }
            ACTION_MARK_READ -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        if (!address.isNullOrBlank()) {
                            val tid = Telephony.Threads.getOrCreateThreadId(context, setOf(address))
                            if (tid > 0L) {
                                SmsRepository(context).markAsRead(tid)
                            }
                            context.sendBroadcast(Intent("com.ripple.chat.NEW_SMS").apply { setPackage(context.packageName) })
                        }
                    } catch (_: Exception) {} finally {
                        cancelNotification(context, notificationId)
                        pending.finish()
                    }
                }
            }
            ACTION_REPLY -> {
                val replyText = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_TEXT_REPLY)
                    ?.toString()
                    ?.trim()
                if (!replyText.isNullOrBlank() && !address.isNullOrBlank()) {
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val tid = Telephony.Threads.getOrCreateThreadId(context, setOf(address))
                            if (tid > 0L) SmsRepository(context).markAsRead(tid)
                            SmsSender(context).send(rawTo = address, body = replyText)
                            context.sendBroadcast(Intent("com.ripple.chat.NEW_SMS").apply { setPackage(context.packageName) })
                        } catch (_: Exception) {} finally {
                            cancelNotification(context, notificationId)
                            pending.finish()
                        }
                    }
                } else {
                    cancelNotification(context, notificationId)
                }
            }
            ACTION_DISMISS -> {
                cancelNotification(context, notificationId)
            }
        }
    }

    private fun cancelNotification(context: Context, notificationId: Int) {
        if (notificationId != -1) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(notificationId)
        }
    }
}
