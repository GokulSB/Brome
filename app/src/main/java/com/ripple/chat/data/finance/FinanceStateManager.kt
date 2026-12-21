package com.ripple.chat.data.finance

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks permanent Finance ledger clears and category override updates.
 * Once [cleared_before_ms] is advanced via Clear Finance, rescanning SMS only evaluates
 * messages newer than that watermark so cleared history never comes back.
 */
object FinanceStateManager {
    private const val PREFS_NAME = "brome_finance_state_prefs"
    private const val KEY_CLEARED_BEFORE_MS = "cleared_before_ms"

    private val _financeVersion = MutableStateFlow(0)
    val financeVersion: StateFlow<Int> = _financeVersion.asStateFlow()

    fun getClearedBeforeMs(context: Context): Long {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_CLEARED_BEFORE_MS, 0L)
    }

    fun clearFinanceData(
        context: Context,
        clearCategoryOverrides: Boolean = true,
        latestTransactionTimestampMs: Long = 0L
    ) {
        val prev = getClearedBeforeMs(context)
        val watermark = maxOf(prev, System.currentTimeMillis(), latestTransactionTimestampMs)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_CLEARED_BEFORE_MS, watermark)
            .apply()
        if (clearCategoryOverrides) {
            FinanceCategorizer.clearAllOverrides(context)
        }
        _financeVersion.value += 1
    }

    fun notifyChanged() {
        _financeVersion.value += 1
    }
}
