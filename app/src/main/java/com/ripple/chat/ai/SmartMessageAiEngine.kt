package com.ripple.chat.ai

import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.SmsCategory
import com.ripple.chat.utils.OtpParser
import java.util.Calendar

enum class CleanupReason(val label: String) {
    EXPIRED_OTP("Expired verification code"),
    SPAM_SCAM("Likely spam or scam alert"),
    UNREAD_PROMO("Old promotional clutter"),
    OLD_DELIVERY_ALERT("Old transient alert")
}

data class CleanupCandidate(
    val thread: ChatThread,
    val reason: CleanupReason,
    val detail: String
)

object SmartMessageAiEngine {

    private val CURRENCY_AMOUNT_REGEX = Regex(
        """(?:₹|rs\.?|inr|\$)\s?(\d[\d,]*(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val COMPARISON_OVER_REGEX = Regex(
        """(?:over|above|more than|greater than|>=|>)\s*(?:₹|rs\.?|inr|\$)?\s*(\d[\d,]*(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val COMPARISON_UNDER_REGEX = Regex(
        """(?:under|below|less than|<=|<)\s*(?:₹|rs\.?|inr|\$)?\s*(\d[\d,]*(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val RANGE_REGEX = Regex(
        """between\s*(?:₹|rs\.?|inr|\$)?\s*(\d[\d,]*(?:\.\d+)?)\s*(?:and|to|-)\s*(?:₹|rs\.?|inr|\$)?\s*(\d[\d,]*(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE
    )
    private val STANDALONE_NUMBER_REGEX = Regex("""\b(\d{1,8}(?:\.\d{1,2})?)\b""")
    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    fun extractAmounts(text: String): List<Double> {
        val amounts = mutableListOf<Double>()
        CURRENCY_AMOUNT_REGEX.findAll(text).forEach { match ->
            match.groupValues.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()?.let { amounts.add(it) }
        }
        return amounts
    }

    /**
     * AI-assisted local natural-language & entity search across threads:
     * - Amount queries ("over 500", "< 200", "between 100 and 500", "₹1200", "499")
     * - Intent tags ("unread", "otp", "finance", "money", "promo", "spam", "links", "today", "yesterday")
     * - Sender qualifier ("from <name/number>")
     * - Multi-token fuzzy/AND matching across contactName, address, body, and category name.
     */
    fun matchesSmartQuery(thread: ChatThread, rawQuery: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val query = rawQuery.trim()
        if (query.isEmpty()) return true

        val lowerQuery = query.lowercase()
        val msgTime = if (thread.date in 1L..99_999_999_999L) thread.date * 1000L else thread.date
        val bodyAmounts = extractAmounts(thread.body)

        // 1. Numeric / Currency comparisons
        val rangeMatch = RANGE_REGEX.find(lowerQuery)
        if (rangeMatch != null) {
            val minV = rangeMatch.groupValues[1].replace(",", "").toDoubleOrNull()
            val maxV = rangeMatch.groupValues[2].replace(",", "").toDoubleOrNull()
            if (minV != null && maxV != null) {
                val lo = minOf(minV, maxV)
                val hi = maxOf(minV, maxV)
                if (bodyAmounts.none { it in lo..hi }) return false
                val remaining = lowerQuery.replace(rangeMatch.value, "").trim()
                if (remaining.isEmpty()) return true
            }
        }

        val overMatch = COMPARISON_OVER_REGEX.find(lowerQuery)
        if (overMatch != null) {
            val threshold = overMatch.groupValues[1].replace(",", "").toDoubleOrNull()
            if (threshold != null) {
                if (bodyAmounts.none { it >= threshold }) return false
                val remaining = lowerQuery.replace(overMatch.value, "").trim()
                if (remaining.isEmpty()) return true
            }
        }

        val underMatch = COMPARISON_UNDER_REGEX.find(lowerQuery)
        if (underMatch != null) {
            val threshold = underMatch.groupValues[1].replace(",", "").toDoubleOrNull()
            if (threshold != null) {
                if (bodyAmounts.none { it <= threshold }) return false
                val remaining = lowerQuery.replace(underMatch.value, "").trim()
                if (remaining.isEmpty()) return true
            }
        }

        // Exact amount lookup like "₹500" or "rs 500"
        val currencyMatch = CURRENCY_AMOUNT_REGEX.find(lowerQuery)
        if (currencyMatch != null && overMatch == null && underMatch == null && rangeMatch == null) {
            val targetAmt = currencyMatch.groupValues[1].replace(",", "").toDoubleOrNull()
            if (targetAmt != null && bodyAmounts.any { kotlin.math.abs(it - targetAmt) < 0.01 }) {
                return true
            }
        }

        // 2. Direct intent keywords
        when (lowerQuery) {
            "unread" -> return !thread.read
            "links", "urls", "link" -> return URL_REGEX.containsMatchIn(thread.body)
            "otp", "code", "verification" -> return thread.category == SmsCategory.OTP || OtpParser.parseOtp(thread.body, msgTime) != null
            "finance", "money", "bank", "spent", "transactions" -> return thread.category == SmsCategory.FINANCE || bodyAmounts.isNotEmpty()
            "today" -> {
                val c1 = Calendar.getInstance().apply { timeInMillis = msgTime }
                val c2 = Calendar.getInstance().apply { timeInMillis = nowMs }
                return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) && c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
            }
            "yesterday" -> {
                val c1 = Calendar.getInstance().apply { timeInMillis = msgTime }
                val c2 = Calendar.getInstance().apply {
                    timeInMillis = nowMs
                    add(Calendar.DAY_OF_YEAR, -1)
                }
                return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) && c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
            }
        }

        // 3. "from <sender>" syntax
        val fromMatch = Regex("""\bfrom\s+([a-z0-9_+.\-]+)""", RegexOption.IGNORE_CASE).find(lowerQuery)
        if (fromMatch != null) {
            val senderToken = fromMatch.groupValues[1]
            val matchesSender = thread.contactName?.contains(senderToken, ignoreCase = true) == true ||
                thread.address.contains(senderToken, ignoreCase = true)
            if (!matchesSender) return false
            val leftover = lowerQuery.replace(fromMatch.value, "").trim()
            if (leftover.isEmpty()) return true
        }

        // 4. Direct substring match
        if (thread.contactName?.contains(query, ignoreCase = true) == true ||
            thread.address.contains(query, ignoreCase = true) ||
            thread.body.contains(query, ignoreCase = true) ||
            thread.category.name.contains(query, ignoreCase = true)
        ) {
            return true
        }

        // 5. Multi-word token matching (handles e.g. "hdfc 500", "amazon order", "debited upi")
        val stopWords = setOf("find", "show", "messages", "with", "over", "under", "above", "below", "from", "the", "and", "for")
        val tokens = lowerQuery.split(Regex("\\s+")).filter { it.isNotBlank() && it !in stopWords }
        if (tokens.size >= 2) {
            val haystack = "${thread.contactName.orEmpty()} ${thread.address} ${thread.body} ${thread.category.name}".lowercase()
            return tokens.all { tok ->
                haystack.contains(tok) ||
                    (tok == "links" && URL_REGEX.containsMatchIn(thread.body)) ||
                    (tok == "unread" && !thread.read) ||
                    (tok.toDoubleOrNull() != null && bodyAmounts.any { kotlin.math.abs(it - tok.toDouble()) < 0.01 })
            }
        }

        // Pure numeric query matching extracted transaction numbers
        val pureNum = STANDALONE_NUMBER_REGEX.matchEntire(lowerQuery)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        if (pureNum != null && bodyAmounts.any { kotlin.math.abs(it - pureNum) < 0.01 }) {
            return true
        }

        return false
    }

    /**
     * Automatically identifies low-value clutter messages the user may want to clean up.
     * Never flags starred threads or personal conversations without spam/clutter signals.
     */
    fun findCleanupCandidates(
        threads: List<ChatThread>,
        starredThreadIds: Set<Long>,
        nowMs: Long = System.currentTimeMillis()
    ): List<CleanupCandidate> {
        val candidates = mutableListOf<CleanupCandidate>()
        val oneHourMs = 60 * 60 * 1000L
        val threeDaysMs = 3 * 24 * 60 * 60 * 1000L
        val thirtyDaysMs = 30L * 24 * 60 * 60 * 1000L

        for (thread in threads) {
            if (thread.threadId in starredThreadIds) continue
            val msgTime = if (thread.date in 1L..99_999_999_999L) thread.date * 1000L else thread.date
            val ageMs = (nowMs - msgTime).coerceAtLeast(0L)

            val hasOtp = thread.category == SmsCategory.OTP || OtpParser.parseOtp(thread.body, msgTime) != null
            when {
                thread.category == SmsCategory.SPAM -> {
                    candidates.add(
                        CleanupCandidate(
                            thread = thread,
                            reason = CleanupReason.SPAM_SCAM,
                            detail = "Flagged as spam or suspicious link"
                        )
                    )
                }
                hasOtp && ageMs >= oneHourMs -> {
                    val hrs = (ageMs / oneHourMs).coerceAtLeast(1)
                    candidates.add(
                        CleanupCandidate(
                            thread = thread,
                            reason = CleanupReason.EXPIRED_OTP,
                            detail = if (hrs >= 24) "OTP from ${hrs / 24}d ago · no longer valid" else "OTP from ${hrs}h ago · likely used"
                        )
                    )
                }
                thread.category == SmsCategory.PROMOTIONAL && !thread.read && ageMs >= threeDaysMs -> {
                    candidates.add(
                        CleanupCandidate(
                            thread = thread,
                            reason = CleanupReason.UNREAD_PROMO,
                            detail = "Unread offer (${ageMs / (24 * oneHourMs)}d old)"
                        )
                    )
                }
                thread.category == SmsCategory.SHOPPING && ageMs >= thirtyDaysMs && !thread.lastMessageIsFromMe -> {
                    candidates.add(
                        CleanupCandidate(
                            thread = thread,
                            reason = CleanupReason.OLD_DELIVERY_ALERT,
                            detail = "Delivery update over 30 days old"
                        )
                    )
                }
            }
        }
        return candidates
    }
}
