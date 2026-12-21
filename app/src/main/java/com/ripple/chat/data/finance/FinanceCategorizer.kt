package com.ripple.chat.data.finance

import android.content.Context
import androidx.compose.ui.graphics.Color

enum class ExpenseCategory(val label: String) {
    BILLS("Bills"),
    FOOD("Food"),
    SHOPPING("Shopping"),
    TRANSPORT("Transport"),
    SUBSCRIPTIONS("Subscriptions"),
    OTHER("Other")
}

enum class IncomeCategory(val label: String) {
    SALARY("Salary"),
    TRANSFERS("Transfers"),
    REFUNDS("Refunds"),
    INTEREST("Interest")
}

object FinanceCategorizer {

    private const val PREFS_NAME = "finance_category_overrides"

    fun getExpenseCategory(sender: String, body: String, context: Context? = null): ExpenseCategory {
        if (context != null) {
            val override = getOverride(sender, context)
            if (override != null) {
                try {
                    return ExpenseCategory.valueOf(override)
                } catch (_: Exception) {}
            }
        }

        val text = "$sender $body".lowercase()
        return when {
            text.containsAny(
                "swiggy", "zomato", "restaurant", "food", "cafe", "coffee", "dining",
                "mcdonalds", "starbucks", "dominos", "kfc", "eats", "ubereats", "doordash",
                "grubhub", "burger", "pizza", "bakery", "blinkit", "zepto", "instamart", "bigbasket"
            ) -> ExpenseCategory.FOOD
            text.containsAny(
                "uber", "ola", "rapido", "lyft", "irctc", "metro", "fuel", "petrol", "diesel",
                "gas station", "shell", "bpcl", "hpcl", "iocl", "parking", "toll", "fastag",
                "cab", "ride", "airline", "indigo", "flight", "transit", "rail"
            ) -> ExpenseCategory.TRANSPORT
            text.containsAny(
                "amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "walmart", "target",
                "bestbuy", "ebay", "retail", "store", "fashion", "mall", "purchase", "mart",
                "supermarket", "grocery", "dmart", "ikea", "shopping"
            ) -> ExpenseCategory.SHOPPING
            text.containsAny(
                "netflix", "spotify", "prime", "youtube", "apple", "hotstar", "disney",
                "hulu", "google one", "icloud", "chatgpt", "openai", "subscription", "membership",
                "recurring", "autopay"
            ) -> ExpenseCategory.SUBSCRIPTIONS
            text.containsAny(
                "bill", "utility", "electricity", "water", "gas", "recharge", "mobile",
                "broadband", "wifi", "fiber", "dth", "bescom", "airtel", "jio", "vi ",
                "bsnl", "verizon", "att", "t-mobile", "comcast", "rent", "insurance", "emi", "loan"
            ) -> ExpenseCategory.BILLS
            else -> ExpenseCategory.OTHER
        }
    }

    fun getIncomeCategory(sender: String, body: String, context: Context? = null): IncomeCategory {
        if (context != null) {
            val override = getOverride(sender, context)
            if (override != null) {
                try {
                    return IncomeCategory.valueOf(override)
                } catch (_: Exception) {}
            }
        }

        val text = "$sender $body".lowercase()
        return when {
            text.containsAny("salary", "payroll", "stipend", "wages", "paycheck", "direct deposit") -> IncomeCategory.SALARY
            text.containsAny("refund", "cashback", "reversed", "reversal", "chargeback") -> IncomeCategory.REFUNDS
            text.containsAny("interest", "dividend", "yield", "bonus") -> IncomeCategory.INTEREST
            else -> IncomeCategory.TRANSFERS
        }
    }

    fun setOverride(merchant: String, categoryName: String, context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(merchant.lowercase().trim(), categoryName).apply()
        FinanceStateManager.notifyChanged()
    }

    fun clearAllOverrides(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }

    private fun getOverride(merchant: String, context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(merchant.lowercase().trim(), null)
    }

    private fun String.containsAny(vararg keywords: String): Boolean {
        return keywords.any { this.contains(it) }
    }

    fun getChartColor(categoryLabel: String, isDark: Boolean): Color {
        return when (categoryLabel) {
            "Bills" -> if (isDark) Color(0xFF6FE0D0) else Color(0xFF1F7A3E)
            "Food" -> if (isDark) Color(0xFFFF8F6B) else Color(0xFFB4510F)
            "Shopping" -> if (isDark) Color(0xFFB8A9FF) else Color(0xFF6B3FD4)
            "Transport" -> if (isDark) Color(0xFFFCD36A) else Color(0xFF8A6D00)
            "Subscriptions" -> if (isDark) Color(0xFF8FD0FF) else Color(0xFF1565C0)
            "Salary" -> if (isDark) Color(0xFF6FE0D0) else Color(0xFF1F7A3E)
            "Transfers" -> if (isDark) Color(0xFFB8A9FF) else Color(0xFF6B3FD4)
            "Refunds" -> if (isDark) Color(0xFFFF8F6B) else Color(0xFFB4510F)
            "Interest" -> if (isDark) Color(0xFFFCD36A) else Color(0xFF8A6D00)
            else -> if (isDark) Color(0xFF9BAA9F) else Color(0xFF5F6B63)
        }
    }
}
