package com.ripple.chat.notification

import android.content.Context
import android.content.Intent
import com.ripple.chat.data.BromeSettings
import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.SmsCategory
import com.ripple.chat.data.finance.AppCurrency
import com.ripple.chat.data.finance.CurrencyManager
import com.ripple.chat.data.finance.FinanceParser
import com.ripple.chat.data.finance.FinanceTransaction
import com.ripple.chat.data.finance.TransactionDirection
import com.ripple.chat.ui.finance.FinanceCategorizeActivity
import com.ripple.chat.utils.CategoryClassifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Evaluates incoming SMS/MMS messages for debit/credit financial activity and
 * builds the overlay prompt Intent / notification instead of blocked background startActivity calls.
 */
object FinanceNotificationTrigger {
    const val EXTRA_CATEGORIZE_NOTIFICATION_ID = "extra_categorize_notification_id"

    /**
     * Pure detection helper: returns [FinanceTransaction] only when the message is a valid
     * DEBIT or CREDIT transaction with positive amount. Returns null for OTPs, promos, personal chats, etc.
     */
    fun detectDebitOrCredit(
        address: String,
        body: String,
        messageDate: Long,
        messageIdKey: String? = null,
        defaultCurrency: AppCurrency = AppCurrency.INR,
        context: Context? = null,
        senderName: String? = null
    ): FinanceTransaction? {
        if (body.isBlank()) return null
        val category = try {
            CategoryClassifier.classify(address, body, senderName)
        } catch (_: Exception) {
            SmsCategory.OTHERS
        }
        val syntheticThread = ChatThread(
            threadId = 0L,
            address = address,
            body = body,
            date = messageDate,
            read = true,
            type = 1,
            category = category
        )
        val parsed = FinanceParser.parse(
            thread = syntheticThread,
            defaultCurrency = defaultCurrency,
            context = context,
            uniqueMessageId = messageIdKey
        )
        val isDebitOrCredit = parsed.direction == TransactionDirection.DEBIT ||
            parsed.direction == TransactionDirection.CREDIT
        return if (isDebitOrCredit && parsed.amount > 0.0) parsed else null
    }

    fun detectForIncomingContext(
        context: Context,
        address: String,
        senderName: String,
        body: String,
        messageDate: Long,
        messageIdKey: String
    ): FinanceTransaction? {
        val defaultCurrency = try {
            val appearance = runBlocking { BromeSettings(context).appearanceFlow.first() }
            CurrencyManager.resolveActiveCurrency(context, appearance.currencyMode, appearance.manualCurrencyCode).currency
        } catch (_: Exception) {
            AppCurrency.INR
        }
        return detectDebitOrCredit(
            address = address,
            body = body,
            messageDate = messageDate,
            messageIdKey = messageIdKey,
            defaultCurrency = defaultCurrency,
            context = context,
            senderName = senderName
        )
    }

    private const val PREFS_DEDUPE = "brome_fin_notif_dedupe"
    private const val DEDUPE_WINDOW_MS = 90_000L
    private val recentTxNotifs = object : LinkedHashMap<String, Long>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 64
    }

    /**
     * Builds a canonical signature for an incoming transaction so dual-SIM copies,
     * SMS_DELIVER + SMS_RECEIVED echoes, or immediate carrier retries don't post duplicate prompts.
     */
    fun transactionSignature(
        address: String,
        body: String,
        tx: FinanceTransaction
    ): String {
        val amountCents = kotlin.math.round(tx.originalAmount * 100.0).toLong()
        if (tx.referenceKey.isNotBlank()) {
            return "REF_${tx.direction.name}_${amountCents}_${tx.originalCurrencyCode}_${tx.referenceKey}"
        }
        val senderKey = if (com.ripple.chat.sms.AddressNormalizer.isAlphanumericSender(address)) {
            address.trim().uppercase().replace(Regex("^[A-Z]{2}-"), "")
        } else {
            com.ripple.chat.sms.AddressNormalizer.canonicalKey(address)
        }
        val bodySig = body.trim().lowercase().hashCode()
        return "${senderKey}_${tx.direction.name}_${amountCents}_${tx.originalCurrencyCode}_$bodySig"
    }

    /**
     * Pure + stateful deduplication check (thread-safe). Returns true only on the first sighting
     * of a transaction within [DEDUPE_WINDOW_MS], preventing multiple categorize notifications.
     */
    fun shouldPostTransactionNotification(
        signature: String,
        nowMs: Long = System.currentTimeMillis(),
        context: Context? = null
    ): Boolean {
        synchronized(recentTxNotifs) {
            val prevInMem = recentTxNotifs[signature]
            if (prevInMem != null && (nowMs - prevInMem) in 0L..DEDUPE_WINDOW_MS) {
                return false
            }
            if (context != null) {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_DEDUPE, Context.MODE_PRIVATE)
                val prevSaved = prefs.getLong(signature, 0L)
                if (prevSaved > 0L && (nowMs - prevSaved) in 0L..DEDUPE_WINDOW_MS) {
                    recentTxNotifs[signature] = prevSaved
                    return false
                }
                prefs.edit().putLong(signature, nowMs).apply()
            }
            recentTxNotifs[signature] = nowMs
            return true
        }
    }

    internal fun clearDedupeCacheForTesting() {
        synchronized(recentTxNotifs) {
            recentTxNotifs.clear()
        }
    }

    fun categorizeNotificationIdFor(msgIdKey: String): Int {
        return 0x40000000 or (msgIdKey.hashCode() and 0x1FFFFFFF)
    }

    fun buildCategorizeIntent(
        context: Context,
        address: String,
        senderName: String,
        body: String,
        messageDate: Long,
        msgIdKey: String,
        categorizeNotificationId: Int
    ): Intent {
        return Intent(context, FinanceCategorizeActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putExtra("extra_sender_address", address)
            putExtra("extra_sender_name", senderName)
            putExtra("extra_sms_body", body)
            putExtra("extra_message_date", messageDate)
            putExtra("extra_message_id", msgIdKey)
            putExtra(EXTRA_CATEGORIZE_NOTIFICATION_ID, categorizeNotificationId)
        }
    }
}
