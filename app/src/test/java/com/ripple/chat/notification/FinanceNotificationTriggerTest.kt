package com.ripple.chat.notification

import com.ripple.chat.data.finance.AppCurrency
import com.ripple.chat.data.finance.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceNotificationTriggerTest {

    @Test
    fun detectDebitOrCredit_returnsParsedTransactionForDebitAndCreditSms() {
        val now = 1_700_000_000_000L

        val debit = FinanceNotificationTrigger.detectDebitOrCredit(
            address = "VM-HDFCBK",
            body = "Rs.450.00 debited from a/c xx1234 at Swiggy UPI Ref 123456789",
            messageDate = now,
            messageIdKey = "sms_101",
            defaultCurrency = AppCurrency.INR
        )
        assertNotNull(debit)
        assertEquals(TransactionDirection.DEBIT, debit!!.direction)
        assertEquals(450.0, debit.amount, 0.01)

        val credit = FinanceNotificationTrigger.detectDebitOrCredit(
            address = "CHASE",
            body = "Direct deposit of $1,250.00 credited to your checking account.",
            messageDate = now,
            messageIdKey = "sms_102",
            defaultCurrency = AppCurrency.USD
        )
        assertNotNull(credit)
        assertEquals(TransactionDirection.CREDIT, credit!!.direction)
        assertEquals(1250.0, credit.amount, 0.01)
    }

    @Test
    fun detectDebitOrCredit_ignoresOtpPersonalAndReminderMessages() {
        val now = 1_700_000_000_000L

        val otp = FinanceNotificationTrigger.detectDebitOrCredit(
            address = "VK-AMAZON",
            body = "Your OTP is 839201 for Rs. 2,999 order. Valid for 5 minutes. Do not share.",
            messageDate = now,
            messageIdKey = "sms_201"
        )
        assertNull(otp)

        val personal = FinanceNotificationTrigger.detectDebitOrCredit(
            address = "+919876543210",
            body = "Hey, can you call me back when free?",
            messageDate = now,
            messageIdKey = "sms_202"
        )
        assertNull(personal)

        val reminder = FinanceNotificationTrigger.detectDebitOrCredit(
            address = "AX-HDFCBK",
            body = "Reminder: Credit card bill of Rs. 8,500 is due on 15 Nov.",
            messageDate = now,
            messageIdKey = "sms_203"
        )
        assertNull(reminder)
    }

    @Test
    fun categorizeNotificationId_isStableAndPositive() {
        val id1 = FinanceNotificationTrigger.categorizeNotificationIdFor("sms_42")
        val id2 = FinanceNotificationTrigger.categorizeNotificationIdFor("sms_42")
        assertEquals(id1, id2)
        assert(id1 > 0)
    }

    @Test
    fun shouldPostTransactionNotification_deduplicatesWithinWindowAndAllowsLaterDifferentOrExpired() {
        FinanceNotificationTrigger.clearDedupeCacheForTesting()
        val now = 1_700_000_000_000L
        val tx = FinanceNotificationTrigger.detectDebitOrCredit(
            address = "VM-HDFCBK",
            body = "Rs.500.00 debited from a/c xx1234 UPI Ref 9988776655",
            messageDate = now,
            messageIdKey = "sms_301"
        )!!
        val sig = FinanceNotificationTrigger.transactionSignature("VM-HDFCBK", tx.smsBody, tx)
        val sameSigDiffCircle = FinanceNotificationTrigger.transactionSignature("AD-HDFCBK", tx.smsBody, tx)
        assertEquals(sig, sameSigDiffCircle)

        val phoneTx = FinanceNotificationTrigger.detectDebitOrCredit(
            address = "+919876543210",
            body = "Paid Rs.250.00 via UPI",
            messageDate = now,
            messageIdKey = "sms_302"
        )!!
        assertEquals(
            FinanceNotificationTrigger.transactionSignature("+919876543210", phoneTx.smsBody, phoneTx),
            FinanceNotificationTrigger.transactionSignature("9876543210", phoneTx.smsBody, phoneTx)
        )

        assertTrue(FinanceNotificationTrigger.shouldPostTransactionNotification(sig, now))
        // Immediate duplicate (SMS_RECEIVED / dual-SIM retry 2s later) is suppressed
        assertFalse(FinanceNotificationTrigger.shouldPostTransactionNotification(sig, now + 2_000L))
        assertFalse(FinanceNotificationTrigger.shouldPostTransactionNotification(sig, now + 30_000L))
        // Different transaction later or expired window is allowed
        assertTrue(FinanceNotificationTrigger.shouldPostTransactionNotification(sig, now + 95_000L))
    }
}
