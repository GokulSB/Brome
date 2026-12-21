package com.ripple.chat.ai

import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.SmsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartMessageAiEngineTest {

    private val now = 1_760_000_000_000L

    private val sampleBank = ChatThread(
        threadId = 10L,
        address = "AD-HDFCBK",
        body = "Rs. 1,250.00 debited from A/c XX4321 via UPI to Swiggy",
        date = now - 60_000L,
        read = true,
        type = 1,
        category = SmsCategory.FINANCE,
        unreadCount = 0
    )

    private val sampleExpiredOtp = ChatThread(
        threadId = 11L,
        address = "VK-AMAZON",
        body = "482910 is your Amazon OTP for login.",
        date = now - (3 * 3600 * 1000L),
        read = false,
        type = 1,
        category = SmsCategory.OTP,
        unreadCount = 1
    )

    private val sampleOldPromo = ChatThread(
        threadId = 12L,
        address = "AD-MYNTRA",
        body = "Flat 60% discount! Shop now at https://myntra.example/sale",
        date = now - (5 * 24 * 3600 * 1000L),
        read = false,
        type = 1,
        category = SmsCategory.PROMOTIONAL,
        unreadCount = 1
    )

    private val sampleSpam = ChatThread(
        threadId = 13L,
        address = "+1999888777",
        body = "You won a lucky draw cash prize!",
        date = now - 10_000L,
        read = true,
        type = 1,
        category = SmsCategory.SPAM,
        unreadCount = 0
    )

    @Test
    fun smartQuerySupportsAmountComparisonsAndRanges() {
        assertTrue(SmartMessageAiEngine.matchesSmartQuery(sampleBank, "over 1000", now))
        assertFalse(SmartMessageAiEngine.matchesSmartQuery(sampleBank, "under 500", now))
        assertTrue(SmartMessageAiEngine.matchesSmartQuery(sampleBank, "between 1000 and 1500", now))
        assertTrue(SmartMessageAiEngine.matchesSmartQuery(sampleBank, "₹1250", now))
        assertTrue(SmartMessageAiEngine.matchesSmartQuery(sampleBank, "1250", now))
    }

    @Test
    fun smartQuerySupportsSenderAndIntentKeywords() {
        assertTrue(SmartMessageAiEngine.matchesSmartQuery(sampleBank, "from hdfc", now))
        assertTrue(SmartMessageAiEngine.matchesSmartQuery(sampleBank, "hdfc swiggy", now))
        assertTrue(SmartMessageAiEngine.matchesSmartQuery(sampleOldPromo, "links", now))
        assertTrue(SmartMessageAiEngine.matchesSmartQuery(sampleOldPromo, "unread", now))
        assertFalse(SmartMessageAiEngine.matchesSmartQuery(sampleBank, "unread", now))
        assertTrue(SmartMessageAiEngine.matchesSmartQuery(sampleExpiredOtp, "otp", now))
    }

    @Test
    fun cleanupAdvisorFlagsClutterAndRespectsStarredThreads() {
        val candidates = SmartMessageAiEngine.findCleanupCandidates(
            threads = listOf(sampleBank, sampleExpiredOtp, sampleOldPromo, sampleSpam),
            starredThreadIds = setOf(sampleOldPromo.threadId),
            nowMs = now
        )

        val flaggedIds = candidates.map { it.thread.threadId }.toSet()
        assertFalse(sampleBank.threadId in flaggedIds)
        assertFalse(sampleOldPromo.threadId in flaggedIds) // Starred must never be flagged
        assertTrue(sampleExpiredOtp.threadId in flaggedIds)
        assertTrue(sampleSpam.threadId in flaggedIds)
        assertEquals(CleanupReason.EXPIRED_OTP, candidates.first { it.thread.threadId == sampleExpiredOtp.threadId }.reason)
    }
}
