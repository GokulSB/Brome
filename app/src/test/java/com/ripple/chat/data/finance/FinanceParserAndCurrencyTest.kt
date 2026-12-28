package com.ripple.chat.data.finance

import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.SmsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceParserAndCurrencyTest {

    private fun thread(
        id: Long = 1L,
        sender: String = "VM-HDFCBK",
        body: String,
        date: Long = 1_700_000_000_000L
    ) = ChatThread(
        threadId = id,
        address = sender,
        body = body,
        date = date,
        read = true,
        type = 1,
        category = SmsCategory.FINANCE
    )

    @Test
    fun parsesUsdEurAndInrCurrenciesWithoutConfusingBalancesOrOtp() {
        val usdTx = FinanceParser.parse(
            thread(sender = "CHASE", body = "You spent $42.50 at Starbucks. Available balance $1,250.00"),
            defaultCurrency = AppCurrency.USD
        )
        assertEquals(TransactionDirection.DEBIT, usdTx.direction)
        assertEquals("USD", usdTx.originalCurrencyCode)
        assertEquals(42.50, usdTx.originalAmount, 0.01)
        assertEquals("Food", usdTx.category)

        val otpOnly = FinanceParser.parse(
            thread(sender = "VM-HDFCBK", body = "Your OTP is 482913 for Rs. 5,000 transaction at Amazon."),
            defaultCurrency = AppCurrency.INR
        )
        assertEquals(TransactionDirection.UNKNOWN, otpOnly.direction)

        val failedTx = FinanceParser.parse(
            thread(sender = "VM-HDFCBK", body = "Transaction declined for Rs. 1,200 due to insufficient funds."),
            defaultCurrency = AppCurrency.INR
        )
        assertEquals(TransactionDirection.UNKNOWN, failedTx.direction)

        val rechargeTx = FinanceParser.parse(
            thread(sender = "AD-JIO", body = "Recharge of Rs 100.00 is successful for mobile 9876543210."),
            defaultCurrency = AppCurrency.INR
        )
        assertEquals(TransactionDirection.DEBIT, rechargeTx.direction)
        assertEquals(100.0, rechargeTx.amount, 0.01)

        val googlePlayTx = FinanceParser.parse(
            thread(sender = "AX-HDFCBK", body = "Txn Rs 100.00 done on card xx1234 at Google Play Store."),
            defaultCurrency = AppCurrency.INR
        )
        assertEquals(TransactionDirection.DEBIT, googlePlayTx.direction)
        assertEquals(100.0, googlePlayTx.amount, 0.01)
    }

    @Test
    fun deduplicateRemovesDualSimAndUtrDuplicatesWhileKeepingDistinctPurchases() {
        val baseTime = 1_700_000_000_000L
        val tx1 = FinanceParser.parse(
            thread(id = 10L, sender = "VM-HDFCBK", body = "Debited Rs.500 at Swiggy UPI Ref 123456789012", date = baseTime),
            defaultCurrency = AppCurrency.INR,
            uniqueMessageId = "sms_100"
        )
        val tx1DualSimDup = FinanceParser.parse(
            thread(id = 11L, sender = "+91-HDFCBK", body = "Debited Rs.500 at Swiggy UPI Ref 123456789012", date = baseTime + 5_000L),
            defaultCurrency = AppCurrency.INR,
            uniqueMessageId = "sms_101"
        )
        val tx2Distinct = FinanceParser.parse(
            thread(id = 10L, sender = "VM-HDFCBK", body = "Debited Rs.250 at Uber UPI Ref 987654321099", date = baseTime + 60_000L),
            defaultCurrency = AppCurrency.INR,
            uniqueMessageId = "sms_102"
        )

        val deduped = FinanceParser.deduplicate(listOf(tx1, tx1DualSimDup, tx2Distinct))
        assertEquals(2, deduped.size)
        assertEquals(750.0, deduped.sumOf { it.amount }, 0.01)
    }

    @Test
    fun convertsAndFormatsMixedCurrenciesAccurately() {
        val converted = CurrencyManager.convertAmount(10.0, "USD", AppCurrency.INR)
        assertEquals(845.0, converted, 0.01)

        assertEquals(AppCurrency.INR, AppCurrency.fromCountryIso("in"))
        assertEquals(AppCurrency.USD, AppCurrency.fromCountryIso("US"))
        assertEquals(AppCurrency.EUR, AppCurrency.fromCountryIso("DE"))

        val inrText = CurrencyManager.formatWithSymbol(150_000.0, AppCurrency.INR)
        val usdText = CurrencyManager.formatWithSymbol(150_000.0, AppCurrency.USD)
        assertTrue(inrText.startsWith("₹") && inrText.endsWith("L"))
        assertTrue(usdText.startsWith("$") && usdText.endsWith("k"))
    }
}
