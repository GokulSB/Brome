package com.ripple.chat.data.finance

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks permanent Finance ledger clears, category overrides, and transaction direction overrides.
 */
object FinanceStateManager {
    private const val PREFS_NAME = "brome_finance_state_prefs"
    private const val OVERRIDES_PREFS_NAME = "brome_finance_tx_overrides"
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
            clearAllTransactionOverrides(context)
        }
        notifyChanged()
    }

    fun setTransactionDirectionOverride(context: Context, txId: String, direction: TransactionDirection) {
        val prefs = context.applicationContext.getSharedPreferences(OVERRIDES_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("dir_$txId", direction.name).apply()
        notifyChanged()
    }

    fun getTransactionDirectionOverride(context: Context, txId: String): TransactionDirection? {
        val prefs = context.applicationContext.getSharedPreferences(OVERRIDES_PREFS_NAME, Context.MODE_PRIVATE)
        val value = prefs.getString("dir_$txId", null) ?: return null
        return try { TransactionDirection.valueOf(value) } catch (_: Exception) { null }
    }

    fun setTransactionCategoryOverride(context: Context, txId: String, categoryLabel: String) {
        val prefs = context.applicationContext.getSharedPreferences(OVERRIDES_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("cat_$txId", categoryLabel).apply()
        notifyChanged()
    }

    fun getTransactionCategoryOverride(context: Context, txId: String): String? {
        val prefs = context.applicationContext.getSharedPreferences(OVERRIDES_PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString("cat_$txId", null)
    }

    fun clearTransactionOverride(context: Context, txId: String) {
        val prefs = context.applicationContext.getSharedPreferences(OVERRIDES_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove("dir_$txId").remove("cat_$txId").apply()
        notifyChanged()
    }

    fun clearAllTransactionOverrides(context: Context) {
        context.applicationContext
            .getSharedPreferences(OVERRIDES_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        notifyChanged()
    }

    fun notifyChanged() {
        _financeVersion.value += 1
    }
}
