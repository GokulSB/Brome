package com.ripple.chat.ui.finance

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ripple.chat.data.BromeSettings
import com.ripple.chat.data.SmsRepository
import com.ripple.chat.data.finance.AppCurrency
import com.ripple.chat.data.finance.CategoryTotal
import com.ripple.chat.data.finance.CurrencyManager
import com.ripple.chat.data.finance.CurrencySelectionMode
import com.ripple.chat.data.finance.FinanceMonthSummary
import com.ripple.chat.data.finance.FinanceParser
import com.ripple.chat.data.finance.FinanceStateManager
import com.ripple.chat.data.finance.FinanceTransaction
import com.ripple.chat.data.finance.TransactionDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DailySpendPoint(
    val dayLabel: String,
    val amount: Double,
    val isToday: Boolean
)

data class MonthlyCashflowPoint(
    val monthLabel: String,
    val income: Double,
    val expense: Double
)

class FinanceLedgerViewModel(private val context: Context) : ViewModel() {

    private val appContext = context.applicationContext
    private val repository = SmsRepository(appContext)
    private val bromeSettings = BromeSettings(appContext)

    private val _transactions = MutableStateFlow<List<FinanceTransaction>>(emptyList())

    private val _filteredTransactions = MutableStateFlow<Map<String, List<FinanceTransaction>>>(emptyMap())
    val filteredTransactions: StateFlow<Map<String, List<FinanceTransaction>>> = _filteredTransactions.asStateFlow()

    private val _summary = MutableStateFlow<FinanceMonthSummary?>(null)
    val summary: StateFlow<FinanceMonthSummary?> = _summary.asStateFlow()

    private val _selectedMonth = MutableStateFlow("")
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _activeCurrency = MutableStateFlow(AppCurrency.INR)
    val activeCurrency: StateFlow<AppCurrency> = _activeCurrency.asStateFlow()

    private val _currencyMode = MutableStateFlow(CurrencySelectionMode.AUTO)
    val currencyMode: StateFlow<CurrencySelectionMode> = _currencyMode.asStateFlow()

    private val _detectedCurrencySource = MutableStateFlow("")
    val detectedCurrencySource: StateFlow<String> = _detectedCurrencySource.asStateFlow()

    private val _hasClearedHistory = MutableStateFlow(false)
    val hasClearedHistory: StateFlow<Boolean> = _hasClearedHistory.asStateFlow()

    private val monthFormatter = DateTimeFormatter.ofPattern("MMM yyyy").withZone(ZoneId.systemDefault())
    private val dayFormatter = DateTimeFormatter.ofPattern("MMM d").withZone(ZoneId.systemDefault())

    val availableMonths = MutableStateFlow<List<String>>(emptyList())

    private val _dailySpendLast7Days = MutableStateFlow<List<DailySpendPoint>>(emptyList())
    val dailySpendLast7Days: StateFlow<List<DailySpendPoint>> = _dailySpendLast7Days.asStateFlow()

    private val _monthlyCashflowLast6Months = MutableStateFlow<List<MonthlyCashflowPoint>>(emptyList())
    val monthlyCashflowLast6Months: StateFlow<List<MonthlyCashflowPoint>> = _monthlyCashflowLast6Months.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private var loadJob: Job? = null
    private var trackedSmsIds: List<Long> = emptyList()
    private var trackedSimUiIds: List<Long> = emptyList()

    private val smsChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            loadData()
        }
    }

    init {
        val filter = IntentFilter("com.ripple.chat.NEW_SMS")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(smsChangeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(smsChangeReceiver, filter)
            }
        } catch (_: Exception) {}

        viewModelScope.launch {
            bromeSettings.appearanceFlow.collectLatest { app ->
                _currencyMode.value = app.currencyMode
                val resolved = CurrencyManager.resolveActiveCurrency(appContext, app.currencyMode, app.manualCurrencyCode)
                _activeCurrency.value = resolved.currency
                _detectedCurrencySource.value = resolved.sourceLabel
                loadData()
            }
        }

        viewModelScope.launch {
            FinanceStateManager.financeVersion.collectLatest {
                loadData()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            appContext.unregisterReceiver(smsChangeReceiver)
        } catch (_: Exception) {}
    }

    fun refresh() {
        loadData()
    }

    fun setCurrencyModeAuto() {
        viewModelScope.launch {
            bromeSettings.setCurrencyMode(CurrencySelectionMode.AUTO)
        }
    }

    fun setManualCurrency(currency: AppCurrency) {
        viewModelScope.launch {
            bromeSettings.setManualCurrencyCode(currency.code)
            bromeSettings.setCurrencyMode(CurrencySelectionMode.MANUAL)
        }
    }

    fun clearFinanceData(deleteUnderlyingMessages: Boolean = false) {
        val latestTxTs = _transactions.value.maxOfOrNull { it.timestamp } ?: 0L
        val smsIdsToDelete = trackedSmsIds.toList()
        val simIdsToDelete = trackedSimUiIds.toList()
        trackedSmsIds = emptyList()
        trackedSimUiIds = emptyList()
        _transactions.value = emptyList()
        _filteredTransactions.value = emptyMap()
        _summary.value = FinanceMonthSummary(0.0, 0.0, 0, 0, 0, emptyList())
        availableMonths.value = emptyList()
        _selectedMonth.value = ""
        computeAnalytics(emptyList())
        FinanceStateManager.clearFinanceData(
            context = appContext,
            clearCategoryOverrides = true,
            latestTransactionTimestampMs = latestTxTs
        )
        if (deleteUnderlyingMessages && (smsIdsToDelete.isNotEmpty() || simIdsToDelete.isNotEmpty())) {
            viewModelScope.launch {
                repository.deleteSpecificMessagesAndSim(smsIdsToDelete, simIdsToDelete)
            }
        }
    }

    fun rescanNewMessages() {
        // Only rescans messages arriving strictly after the permanent clear watermark
        loadData()
    }

    private fun loadData() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _isLoading.value = true
            try {
                val app = bromeSettings.appearanceFlow.first()
                val resolved = CurrencyManager.resolveActiveCurrency(appContext, app.currencyMode, app.manualCurrencyCode)
                _currencyMode.value = app.currencyMode
                _activeCurrency.value = resolved.currency
                _detectedCurrencySource.value = resolved.sourceLabel

                val clearedBefore = FinanceStateManager.getClearedBeforeMs(appContext)
                _hasClearedHistory.value = clearedBefore > 0L

                val parsed = withContext(Dispatchers.IO) {
                    val financeEntries = repository.getAllFinanceEntries(
                        clearedBeforeMs = clearedBefore,
                        defaultCurrency = resolved.currency
                    )
                    trackedSmsIds = financeEntries.mapNotNull { (key, _) ->
                        if (key.startsWith("sms_")) key.removePrefix("sms_").toLongOrNull() else null
                    }
                    trackedSimUiIds = financeEntries.mapNotNull { (key, _) ->
                        if (key.startsWith("sim_")) key.removePrefix("sim_").toLongOrNull() else null
                    }
                    val rawTransactions = financeEntries.map { (msgId, thread) ->
                        FinanceParser.parse(
                            thread = thread,
                            defaultCurrency = resolved.currency,
                            context = appContext,
                            uniqueMessageId = msgId
                        )
                    }.filter { it.amount > 0.0 && it.direction != TransactionDirection.UNKNOWN }
                    FinanceParser.deduplicate(rawTransactions)
                }

                _transactions.value = parsed

                val months = parsed.map {
                    monthFormatter.format(Instant.ofEpochMilli(it.timestamp))
                }.distinct()

                availableMonths.value = months
                if (months.isEmpty()) {
                    _selectedMonth.value = ""
                } else if (_selectedMonth.value !in months) {
                    _selectedMonth.value = months.first()
                }
                computeAnalytics(parsed)
                updateFilteredData()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun selectMonth(month: String) {
        _selectedMonth.value = month
        _selectedCategory.value = null
        updateFilteredData()
    }

    fun toggleCategory(category: String) {
        _selectedCategory.value = if (_selectedCategory.value == category) null else category
        updateFilteredData()
    }

    private fun updateFilteredData() {
        val allTx = _transactions.value
        val currentMonth = _selectedMonth.value

        val monthTx = if (currentMonth.isBlank()) {
            emptyList()
        } else {
            allTx.filter { monthFormatter.format(Instant.ofEpochMilli(it.timestamp)) == currentMonth }
        }

        var income = 0.0
        var expense = 0.0
        var creditCount = 0
        var debitCount = 0
        val categoryMap = mutableMapOf<String, Pair<Double, Int>>()
        val accounts = mutableSetOf<String>()

        for (tx in monthTx) {
            if (tx.direction == TransactionDirection.CREDIT) {
                income += tx.amount
                creditCount++
            } else if (tx.direction == TransactionDirection.DEBIT) {
                expense += tx.amount
                debitCount++
            }
            if (tx.accountRef.isNotEmpty()) {
                accounts.add(tx.accountRef)
            }
            val current = categoryMap[tx.category] ?: Pair(0.0, 0)
            categoryMap[tx.category] = Pair(current.first + tx.amount, current.second + 1)
        }

        val categoryTotals = categoryMap.map {
            CategoryTotal(it.key, it.value.first, it.value.second)
        }.sortedByDescending { it.totalAmount }

        _summary.value = FinanceMonthSummary(
            totalIncome = income,
            totalExpense = expense,
            creditCount = creditCount,
            debitCount = debitCount,
            accountCount = accounts.size,
            categoryTotals = categoryTotals
        )

        val categoryFilter = _selectedCategory.value
        val finalTx = if (categoryFilter != null) {
            monthTx.filter { it.category == categoryFilter }
        } else {
            monthTx
        }

        val grouped = finalTx.groupBy { tx ->
            val date = Instant.ofEpochMilli(tx.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
            val today = LocalDate.now()
            val yesterday = today.minusDays(1)
            when (date) {
                today -> "Today"
                yesterday -> "Yesterday"
                else -> dayFormatter.format(Instant.ofEpochMilli(tx.timestamp)).uppercase()
            }
        }

        _filteredTransactions.value = grouped
    }

    private fun computeAnalytics(allTx: List<FinanceTransaction>) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        val spendByDay = allTx
            .filter { it.direction == TransactionDirection.DEBIT }
            .groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val dailyList = (6L downTo 0L).map { offset ->
            val date = today.minusDays(offset)
            val label = date.dayOfWeek.name.take(1)
            DailySpendPoint(
                dayLabel = label,
                amount = spendByDay[date] ?: 0.0,
                isToday = offset == 0L
            )
        }
        _dailySpendLast7Days.value = dailyList

        val currentYm = YearMonth.now(zone)
        val shortMonthFmt = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
        val byYm = allTx.groupBy {
            YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone))
        }
        val monthlyList = (5L downTo 0L).map { offset ->
            val ym = currentYm.minusMonths(offset)
            val txList = byYm[ym].orEmpty()
            val inc = txList.filter { it.direction == TransactionDirection.CREDIT }.sumOf { it.amount }
            val exp = txList.filter { it.direction == TransactionDirection.DEBIT }.sumOf { it.amount }
            MonthlyCashflowPoint(
                monthLabel = ym.format(shortMonthFmt),
                income = inc,
                expense = exp
            )
        }
        _monthlyCashflowLast6Months.value = monthlyList
    }

    fun buildCsvReport(): String {
        val currentMonth = _selectedMonth.value
        val monthTx = _transactions.value.filter {
            currentMonth.isEmpty() || monthFormatter.format(Instant.ofEpochMilli(it.timestamp)) == currentMonth
        }
        val sb = StringBuilder()
        sb.appendLine("Date,Sender,Category,Rail,Direction,Currency,Amount,OriginalCurrency,OriginalAmount,Account,SMS")
        val isoFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
        monthTx.forEach { tx ->
            val dateStr = isoFmt.format(Instant.ofEpochMilli(tx.timestamp))
            val senderEsc = tx.senderId.replace("\"", "\"\"")
            val catEsc = tx.category.replace("\"", "\"\"")
            val railEsc = tx.paymentRail.replace("\"", "\"\"")
            val accEsc = tx.accountRef.replace("\"", "\"\"")
            val bodyEsc = tx.smsBody.replace("\r", " ").replace("\n", " ").replace("\"", "\"\"")
            sb.appendLine(
                "\"$dateStr\",\"$senderEsc\",\"$catEsc\",\"$railEsc\",\"${tx.direction.name}\",\"${tx.currencyCode}\",${tx.amount},\"${tx.originalCurrencyCode}\",${tx.originalAmount},\"$accEsc\",\"$bodyEsc\""
            )
        }
        return sb.toString()
    }
}
