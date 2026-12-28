package com.ripple.chat.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.text.HtmlCompat
import com.ripple.chat.MainActivity
import com.ripple.chat.R
import com.ripple.chat.data.finance.AppCurrency
import com.ripple.chat.data.finance.CurrencyManager
import com.ripple.chat.data.finance.FinanceTransaction
import com.ripple.chat.data.finance.TransactionDirection
import com.ripple.chat.receiver.NotificationActionReceiver

object MessageNotificationHelper {
    const val CHANNEL_ID = "ripplechat_sms_channel"
    const val FINANCE_CHANNEL_ID = "ripplechat_finance_channel"

    fun showIncomingNotification(
        context: Context,
        address: String,
        senderName: String,
        body: String,
        otpCode: String? = null,
        notificationId: Int = 1001,
        categorizeIntent: Intent? = null
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming SMS & MMS notifications"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            if (address.isNotEmpty()) {
                putExtra("contact_address", address)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(senderName)
            .setContentText("New message received")
            .build()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(senderName)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)

        if (otpCode != null) {
            val formattedOtp = otpCode.toList().joinToString(" ")
            val htmlText = "$body<br><br><b>$formattedOtp</b>"
            val styledText = HtmlCompat.fromHtml(htmlText, HtmlCompat.FROM_HTML_MODE_LEGACY)

            builder.setContentText(body)
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(styledText))

            val copyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_COPY_OTP
                putExtra(NotificationActionReceiver.EXTRA_OTP_CODE, otpCode)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val copyPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 1,
                copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Copy code", copyPendingIntent)

            val dismissIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_DISMISS
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val dismissPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 2,
                dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Dismiss", dismissPendingIntent)
        } else {
            builder.setContentText(body)
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))

            if (address.isNotBlank() && !address.any { it.isLetter() }) {
                val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_TEXT_REPLY)
                    .setLabel("Reply")
                    .build()
                val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_REPLY
                    putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                    putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address)
                }
                val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val replyPendingIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId * 10 + 3,
                    replyIntent,
                    replyFlags
                )
                builder.addAction(
                    NotificationCompat.Action.Builder(0, "Reply", replyPendingIntent)
                        .addRemoteInput(remoteInput)
                        .setAllowGeneratedReplies(true)
                        .build()
                )
            }

            if (address.isNotBlank()) {
                val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_MARK_READ
                    putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                    putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address)
                }
                val markReadPendingIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId * 10 + 4,
                    markReadIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "Mark as read", markReadPendingIntent)
            }

            if (categorizeIntent != null) {
                val catPendingIntent = PendingIntent.getActivity(
                    context,
                    notificationId * 10 + 5,
                    categorizeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "Categorize", catPendingIntent)
            }
        }

        notificationManager.notify(notificationId, builder.build())
    }

    /**
     * Posts a high-priority actionable notification whenever a debit or credit SMS/MMS arrives.
     * Tapping the notification launches [com.ripple.chat.ui.finance.FinanceCategorizeActivity] as an overlay dialog.
     */
    fun showTransactionCategorizeNotification(
        context: Context,
        senderName: String,
        body: String,
        parsedTx: FinanceTransaction,
        categorizeIntent: Intent,
        notificationId: Int
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                FINANCE_CHANNEL_ID,
                "Transaction Categorization",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Prompts to categorize debit and credit transactions into Finance Ledger"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val amountStr = CurrencyManager.formatWithSymbol(
            parsedTx.amount,
            AppCurrency.fromCode(parsedTx.currencyCode)
        )
        val kindLabel = if (parsedTx.direction == TransactionDirection.CREDIT) "Income" else "Expense"
        val title = "Categorize $kindLabel · $amountStr"
        val summary = "From $senderName — Tap to classify"

        val overlayPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            categorizeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_DISMISS
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId xor 0x1001,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, FINANCE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText("From $senderName\n$body\n\nTap to categorize as Expense, Income, or Ignore.")
            )
            .setContentIntent(overlayPendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(0, "Categorize", overlayPendingIntent)
            .addAction(0, "Dismiss", dismissPendingIntent)
            .build()

        notificationManager.notify(notificationId, notification)
    }
}
