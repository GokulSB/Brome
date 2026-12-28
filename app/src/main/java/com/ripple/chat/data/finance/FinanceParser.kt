package com.ripple.chat.data.finance

import android.content.Context
import com.ripple.chat.data.ChatThread
import com.ripple.chat.sms.AddressNormalizer
import kotlin.math.abs
import kotlin.math.roundToLong

object FinanceParser {

    private data class CurrencyPattern(val currency: AppCurrency, val regex: Regex)

    private val currencyAmountPatterns = listOf(
        CurrencyPattern(AppCurrency.INR, Regex("""(?i)(?:₹|rs\.?|inr)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.SGD, Regex("""(?i)(?:s\$|sgd)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.AUD, Regex("""(?i)(?:a\$|aud)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.CAD, Regex("""(?i)(?:c\$|cad)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.USD, Regex("""(?i)(?:us\$|usd|\$)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.EUR, Regex("""(?i)(?:€|eur)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.GBP, Regex("""(?i)(?:£|gbp)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.AED, Regex("""(?i)(?:aed|dhs\.?)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.SAR, Regex("""(?i)(?:sar)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.JPY, Regex("""(?i)(?:¥|jpy)\s*([\d,]+(?:\.\d{1,2})?)""")),
        CurrencyPattern(AppCurrency.INR, Regex("""(?i)([\d,]+(?:\.\d{1,2})?)\s*(?:rs\.?|inr|rupees|\/-)"""))
    )

    private val verbAmountRegex = Regex(
        """(?i)(?:debited|credited|paid|spent|withdrawn|charged|deducted|received|deposited|recharged|recharge|txn|transaction|payment)(?:\s+(?:by|for|with|of|at|on|to|rs\.?|inr|₹))?\s*([\d,]+(?:\.\d{1,2})?)"""
    )

    private val accountRegexes = listOf(
        Regex("""(?i)(?:a/c|acct|account)\s*(?:no\.?)?\s*([x\d\*]+)"""),
        Regex("""(?i)card\s*([x\d\*]{4,})"""),
        Regex("""(?i)(?:ending with|ending in)\s*([x\d\*]{4,})""")
    )

    private val refIdRegex = Regex("""(?i)(?:utr|upi\s*ref|ref\s*(?:no\.?|id)?|txn\s*(?:id|no\.?)|imps|neft)\s*[:#\-]?\s*([A-Za-z0-9]{6,24})""")

    private val stripBalanceClauses = listOf(
        Regex("""(?i)(?:available|avl|total|current|closing|clear|remaining)\s*(?:balance|bal|limit)\s*(?:is|of|:|-|=)?\s*(?:₹|rs\.?|inr|us\$|usd|\$|€|eur|£|gbp|aed|sar|s\$|a\$|c\$|¥|jpy)?\s*[\d,]+(?:\.\d{1,2})?"""),
        Regex("""(?i)(?:min|minimum|total)\s*(?:amt|amount)?\s*due\s*(?:is|of|:|-|=)?\s*(?:₹|rs\.?|inr|us\$|usd|\$|€|eur|£|gbp|aed|sar|s\$|a\$|c\$|¥|jpy)?\s*[\d,]+(?:\.\d{1,2})?"""),
        Regex("""(?i)\b(?:otp|verification\s*code|passcode)\s*(?:is|:|-)?\s*\d{4,8}\b""")
    )

    fun parse(
        thread: ChatThread,
        defaultCurrency: AppCurrency = AppCurrency.INR,
        context: Context? = null,
        uniqueMessageId: String? = null
    ): FinanceTransaction {
        val rawBody = thread.body
        val bodyLower = rawBody.lowercase()
        val addressUpper = thread.address.uppercase()

        val looksFailedOrOtpOnly = (
            bodyLower.contains("failed") ||
                bodyLower.contains("declined") ||
                bodyLower.contains("unsuccessful") ||
                bodyLower.contains("could not be processed")
            ) && !bodyLower.contains("reversed")

        val hasTransactionVerb = bodyLower.containsAny(
            "debited", "credited", "paid", "spent", "withdrawn", "charged",
            "deducted", "received", "deposited", "refund", "cashback",
            "salary", "sent", "emi", "purchase", "purchased", "txn", "transaction",
            "recharge", "recharged", "payment", "bill", "autopay", "auto-pay",
            "vpa", "upi", "gpay", "phonepe", "paytm", "card", "google play", "play store"
        )

        val isOtpAlertWithoutTxn = (
            bodyLower.contains("otp") ||
                bodyLower.contains("one time password") ||
                bodyLower.contains("verification code")
            ) && (
            bodyLower.contains("your otp") ||
                bodyLower.contains("otp is") ||
                bodyLower.contains("is your") ||
                bodyLower.contains("do not share") ||
                bodyLower.contains("valid for") ||
                bodyLower.contains("use code") ||
                bodyLower.contains("use otp") ||
                bodyLower.contains("secret code")
            ) && !bodyLower.containsAny(
            "debited", "credited", "paid", "spent", "charged", "deducted",
            "received", "recharged", "recharge of", "successful", "done", "txn rs", "txn of rs"
        )

        var direction = when {
            looksFailedOrOtpOnly || isOtpAlertWithoutTxn -> TransactionDirection.UNKNOWN
            bodyLower.containsAny(
                "credited", "received", "refund", "cashback", "deposited", "salary", "reversed", "reversal"
            ) && !bodyLower.containsAny("debited", "paid", "spent", "charged", "deducted", "recharge", "txn") -> TransactionDirection.CREDIT

            bodyLower.containsAny(
                "debited", "paid", "spent", "withdrawn", "charged", "deducted", "purchase", "purchased",
                "sent", "emi", "autopay", "auto-pay", "recharge", "recharged", "txn", "transaction",
                "payment of", "payment for", "payment to", "bill paid", "spent on", "used at", "used on",
                "google play", "play store", "app store"
            ) && !bodyLower.contains("refund") && !bodyLower.contains("cashback") -> TransactionDirection.DEBIT

            bodyLower.containsAny("credited", "received", "refund", "cashback", "deposited", "salary", "reversed") -> TransactionDirection.CREDIT

            else -> TransactionDirection.UNKNOWN
        }

        val idKey = uniqueMessageId ?: "${thread.threadId}_${thread.date}"
        val dirOverride = if (context != null) FinanceStateManager.getTransactionDirectionOverride(context, idKey) else null
        val catOverride = if (context != null) FinanceStateManager.getTransactionCategoryOverride(context, idKey) else null

        if (dirOverride != null) {
            direction = dirOverride
        }

        // Ignore credit card payment confirmations from inflating Income
        if (bodyLower.contains("credit card") &&
            (bodyLower.contains("payment received") || bodyLower.contains("payment of")) &&
            !bodyLower.contains("refund")
        ) {
            direction = TransactionDirection.UNKNOWN
        }

        // Ignore due reminders without settlement
        if (bodyLower.containsAny("is due on", "payment due", "due date") &&
            !bodyLower.containsAny("debited", "paid", "credited", "deducted", "charged")
        ) {
            direction = TransactionDirection.UNKNOWN
        }

        // Clean distracting numbers (balances, OTPs, ref numbers) before parsing transaction amount
        var sanitized = rawBody
        stripBalanceClauses.forEach { sanitized = sanitized.replace(it, " ") }

        var detectedCurrency: AppCurrency? = null
        var amount = 0.0
        for (pattern in currencyAmountPatterns) {
            val match = pattern.regex.find(sanitized)
            if (match != null) {
                val parsed = match.groupValues.getOrNull(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
                if (parsed > 0.0) {
                    detectedCurrency = pattern.currency
                    amount = parsed
                    break
                }
            }
        }

        if (amount <= 0.0 && hasTransactionVerb && !looksFailedOrOtpOnly && !isOtpAlertWithoutTxn) {
            val verbMatch = verbAmountRegex.find(sanitized)
            if (verbMatch != null) {
                amount = verbMatch.groupValues.getOrNull(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
                detectedCurrency = defaultCurrency
            }
        }

        if (direction == TransactionDirection.UNKNOWN || amount <= 0.0) {
            return FinanceTransaction(
                id = uniqueMessageId ?: "${thread.threadId}_${thread.date}",
                senderId = thread.address,
                accountLabel = extractBankName(addressUpper).ifEmpty { "Account" },
                accountRef = "",
                amount = 0.0,
                direction = TransactionDirection.UNKNOWN,
                category = "Other",
                timestamp = thread.date,
                smsBody = rawBody,
                avatarInitial = addressUpper.firstOrNull { it.isLetter() } ?: '?',
                originalAmount = 0.0,
                originalCurrencyCode = defaultCurrency.code,
                currencyCode = defaultCurrency.code
            )
        }

        val resolvedCurrency = detectedCurrency ?: defaultCurrency
        val convertedAmount = CurrencyManager.convertAmount(amount, resolvedCurrency.code, defaultCurrency)

        var accountRef = ""
        for (regex in accountRegexes) {
            val match = regex.find(rawBody)
            if (match != null) {
                accountRef = match.groupValues.getOrNull(1) ?: ""
                break
            }
        }

        val paymentRail = when {
            bodyLower.contains("upi") || bodyLower.contains("vpa") -> "UPI"
            bodyLower.contains("atm") -> "ATM"
            bodyLower.contains("card") -> "Card"
            bodyLower.contains("imps") || bodyLower.contains("neft") || bodyLower.contains("rtgs") -> "Bank Transfer"
            else -> ""
        }

        // Unified spend / income category so Donut, Bar Chart, Passbook & CSV match cleanly
        val baseCategory = if (direction == TransactionDirection.CREDIT) {
            FinanceCategorizer.getIncomeCategory(thread.address, rawBody, context).label
        } else {
            FinanceCategorizer.getExpenseCategory(thread.address, rawBody, context).label
        }
        val category = catOverride ?: baseCategory

        val referenceKey = refIdRegex.find(rawBody)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()

        val bankName = extractBankName(addressUpper)
        val accountLabel = if (accountRef.isNotEmpty()) {
            if (bankName.isNotEmpty()) "$bankName · $accountRef" else accountRef
        } else {
            bankName.ifEmpty { thread.contactName?.takeIf { it.isNotBlank() } ?: thread.address }
        }

        val avatarChar = if (bankName.isNotEmpty()) bankName.first() else (addressUpper.firstOrNull { it.isLetter() } ?: '?')

        return FinanceTransaction(
            id = uniqueMessageId ?: "${thread.threadId}_${thread.date}",
            senderId = thread.address,
            accountLabel = accountLabel,
            accountRef = accountRef,
            amount = convertedAmount,
            direction = direction,
            category = category,
            timestamp = thread.date,
            smsBody = rawBody,
            avatarInitial = avatarChar,
            originalAmount = amount,
            originalCurrencyCode = resolvedCurrency.code,
            currencyCode = defaultCurrency.code,
            paymentRail = paymentRail,
            referenceKey = referenceKey
        )
    }

    /**
     * Removes duplicate transaction entries caused by dual-SIM alerts, carrier redeliveries,
     * identical reference/UTR numbers, or identical alerts arriving within 2 minutes.
     */
    fun deduplicate(transactions: List<FinanceTransaction>): List<FinanceTransaction> {
        if (transactions.isEmpty()) return emptyList()
        val sorted = transactions.sortedByDescending { it.timestamp }
        val seenIds = mutableSetOf<String>()
        val seenRefs = mutableSetOf<String>()
        val kept = mutableListOf<FinanceTransaction>()

        for (tx in sorted) {
            if (!seenIds.add(tx.id)) continue
            val amountCents = (tx.originalAmount * 100.0).roundToLong()

            if (tx.referenceKey.isNotBlank()) {
                val refSig = "${tx.referenceKey}_${tx.direction.name}_${amountCents}_${tx.originalCurrencyCode}"
                if (!seenRefs.add(refSig)) continue
            }

            val txSenderKey = AddressNormalizer.canonicalKey(tx.senderId)
            val normBody = tx.smsBody.lowercase().replace(Regex("\\s+"), " ").trim()
            val isNearDup = kept.any { existing ->
                val exCents = (existing.originalAmount * 100.0).roundToLong()
                if (existing.direction != tx.direction ||
                    exCents != amountCents ||
                    existing.originalCurrencyCode != tx.originalCurrencyCode
                ) {
                    return@any false
                }
                val timeDiff = abs(existing.timestamp - tx.timestamp)
                val sameSender = AddressNormalizer.canonicalKey(existing.senderId) == txSenderKey ||
                    (existing.accountLabel.isNotBlank() && existing.accountLabel == tx.accountLabel)
                val exBody = existing.smsBody.lowercase().replace(Regex("\\s+"), " ").trim()
                timeDiff <= 120_000L && (sameSender || exBody == normBody)
            }
            if (!isNearDup) {
                kept.add(tx)
            }
        }
        return kept
    }

    private fun extractBankName(address: String): String {
        return when {
            address.contains("HDFCBK") || address.contains("HDFC") -> "HDFC Bank"
            address.contains("ICICI") -> "ICICI Bank"
            address.contains("SBINB") || address.contains("SBI") -> "SBI"
            address.contains("KOTAK") -> "Kotak Bank"
            address.contains("AXIS") -> "Axis Bank"
            address.contains("PNB") -> "PNB"
            address.contains("IDFC") -> "IDFC First"
            address.contains("YESB") -> "Yes Bank"
            address.contains("INDUS") -> "IndusInd"
            address.contains("AMEX") -> "Amex"
            address.contains("CHASE") -> "Chase"
            address.contains("BOFA") -> "Bank of America"
            address.contains("CITI") -> "Citibank"
            address.contains("HSBC") -> "HSBC"
            address.contains("REVOLUT") -> "Revolut"
            address.contains("MONZO") -> "Monzo"
            else -> ""
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean {
        return keywords.any { this.contains(it) }
    }
}
