package com.ripple.chat.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMuteManagerTest {

    @Test
    fun canonicalKeyNormalizesPhoneFormatsAndAlphanumericSenders() {
        assertEquals("9876543210", ContactMuteManager.canonicalKey("+91 98765 43210"))
        assertEquals("9876543210", ContactMuteManager.canonicalKey("09876543210"))
        assertEquals("vk-hdfcbk", ContactMuteManager.canonicalKey("VK-HDFCBK"))
    }

    @Test
    fun matchesMutedKeysSupportsSingleAndGroupAddresses() {
        val muted = setOf(ContactMuteManager.canonicalKey("+919876543210"), "ad-amazon")
        assertTrue(ContactMuteManager.matchesMutedKeys("9876543210", muted))
        assertTrue(ContactMuteManager.matchesMutedKeys("AD-AMAZON", muted))
        assertTrue(ContactMuteManager.matchesMutedKeys("+11234567890,+919876543210", muted))
        assertFalse(ContactMuteManager.matchesMutedKeys("+919999988888", muted))
        assertFalse(ContactMuteManager.matchesMutedKeys(null, muted))
    }
}
