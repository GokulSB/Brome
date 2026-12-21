package com.ripple.chat.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpBannerManagerTest {

    private fun otpThread(
        threadId: Long = 10L,
        sender: String = "VK-HDFCBK",
        body: String = "Your OTP is 482913. Valid for 5 mins.",
        date: Long,
        read: Boolean = false,
        fromMe: Boolean = false
    ): ChatThread {
        return ChatThread(
            threadId = threadId,
            address = sender,
            body = body,
            date = date,
            read = read,
            type = if (fromMe) 2 else 1,
            category = SmsCategory.OTP,
            unreadCount = if (read) 0 else 1,
            lastMessageIsFromMe = fromMe
        )
    }

    @Test
    fun expiredOtpFromEarlierNightDoesNotAppearOnScan() {
        val manager = OtpBannerManager()
        val msgTime = 1_700_000_000_000L
        val reopenTime = msgTime + 15 * 60 * 1000L // 15 mins later (past 5 min expiry)

        manager.scanThreads(listOf(otpThread(date = msgTime)), now = reopenTime)

        assertTrue(manager.items.value.isEmpty())
    }

    @Test
    fun unexpiredOtpAppearsWithOriginalExpiryAndDoesNotRestartTimer() {
        val manager = OtpBannerManager()
        val msgTime = 1_700_000_000_000L
        val firstScan = msgTime + 60_000L
        val secondScan = msgTime + 120_000L
        val expectedExpiry = msgTime + 5 * 60 * 1000L

        val thread = otpThread(date = msgTime)
        manager.scanThreads(listOf(thread), now = firstScan)

        assertEquals(1, manager.items.value.size)
        assertEquals(expectedExpiry, manager.items.value.first().expiresAt)

        // Rescanning later (like app reopen or refresh) must NOT push expiresAt forward
        manager.scanThreads(listOf(thread), now = secondScan)
        assertEquals(1, manager.items.value.size)
        assertEquals(expectedExpiry, manager.items.value.first().expiresAt)
    }

    @Test
    fun expiredBannerIsRemovedAndDoesNotReappearOnRescan() {
        val manager = OtpBannerManager()
        val msgTime = 1_700_000_000_000L
        val thread = otpThread(date = msgTime)

        manager.scanThreads(listOf(thread), now = msgTime + 60_000L)
        assertEquals(1, manager.items.value.size)
        val itemId = manager.items.value.first().id

        // Time finishes (exactly at 5m)
        manager.pruneExpired(now = msgTime + 5 * 60 * 1000L)
        assertTrue(manager.items.value.isEmpty())
        assertTrue(itemId in manager.dismissedIds.value)

        // Even if thread is still unread when app reopens, it never comes back
        manager.scanThreads(listOf(thread), now = msgTime + 5 * 60 * 1000L + 10_000L)
        assertTrue(manager.items.value.isEmpty())
    }

    @Test
    fun dismissedOrReadOrOutgoingOtpNeverAppears() {
        val manager = OtpBannerManager()
        val msgTime = 1_700_000_000_000L
        val unread = otpThread(threadId = 1L, date = msgTime, read = false)
        val alreadyRead = otpThread(threadId = 2L, date = msgTime, read = true)
        val outgoing = otpThread(threadId = 3L, date = msgTime, read = false, fromMe = true)

        manager.scanThreads(listOf(unread, alreadyRead, outgoing), now = msgTime + 10_000L)
        assertEquals(1, manager.items.value.size)
        assertEquals(1L, manager.items.value.first().threadId)

        val dismissedId = manager.items.value.first().id
        manager.dismissItem(dismissedId)
        assertTrue(manager.items.value.isEmpty())

        manager.scanThreads(listOf(unread), now = msgTime + 20_000L)
        assertTrue(manager.items.value.isEmpty())
    }

    @Test
    fun pureWhiteAndAmoledResolveExpectedDarkState() {
        assertFalse(ThemeMode.LIGHT.isDarkMode(systemDark = true))
        assertFalse(ThemeMode.PURE_WHITE.isDarkMode(systemDark = true))
        assertTrue(ThemeMode.DARK.isDarkMode(systemDark = false))
        assertTrue(ThemeMode.AMOLED.isDarkMode(systemDark = false))
        assertFalse(ThemeMode.SYSTEM.isDarkMode(systemDark = false))
        assertTrue(ThemeMode.SYSTEM.isDarkMode(systemDark = true))
    }
}
