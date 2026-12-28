package com.ripple.chat.ui.finance

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.ripple.chat.ui.components.BromeHeaderIconButton
import com.ripple.chat.ui.components.BromeToast
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import com.ripple.chat.theme.ExpressiveMotion
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ripple.chat.data.SmsCategory
import com.ripple.chat.data.finance.*
import com.ripple.chat.theme.*
import java.text.NumberFormat
import java.util.Locale

enum class FinanceMode { EXPENSES, INCOME }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceLedgerScreen(
    viewModel: FinanceLedgerViewModel,
    onBack: () -> Unit,
    showBack: Boolean = true
) {
    val context = LocalContext.current
    val dark = LocalIsDarkTheme.current
    val financeQuad = BromeCategoryColors.getColors(SmsCategory.FINANCE, dark)
    val promoQuad = BromeCategoryColors.getColors(SmsCategory.PROMOTIONAL, dark)

    val summary by viewModel.summary.collectAsState()
    val groupedTransactions by viewModel.filteredTransactions.collectAsState()
    val selectedMonth by viewModel.selectedMonth.collectAsState()
    val availableMonths by viewModel.availableMonths.collectAsState()
    val dailySpendLast7Days by viewModel.dailySpendLast7Days.collectAsState()
    val monthlyCashflowLast6Months by viewModel.monthlyCashflowLast6Months.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val activeCurrency by viewModel.activeCurrency.collectAsState()
    val currencyMode by viewModel.currencyMode.collectAsState()
    val detectedCurrencySource by viewModel.detectedCurrencySource.collectAsState()
    val hasClearedHistory by viewModel.hasClearedHistory.collectAsState()

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                val csv = viewModel.buildCsvReport()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
                BromeToast.show(context, "Finance CSV exported")
            } catch (_: Exception) {
                BromeToast.show(context, "Failed to export CSV")
            }
        }
    }

    var currentMode by remember { mutableStateOf(FinanceMode.EXPENSES) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var showCurrencySheet by remember { mutableStateOf(false) }
    var showClearFinanceDialog by remember { mutableStateOf(false) }
    var recategorizeTx by remember { mutableStateOf<FinanceTransaction?>(null) }
    var showLedgerSheet by remember { mutableStateOf(false) }
    var selectedChartCategory by remember { mutableStateOf<String?>(null) }

    val allTransactions = remember(groupedTransactions) {
        groupedTransactions.flatMap { it.value }
    }

    val totalExpense = summary?.totalExpense ?: 0.0
    val totalIncome = summary?.totalIncome ?: 0.0

    // Categorized Expenses Data (consistent with FinanceParser unified categories)
    val expenseCategoryMap = remember(allTransactions) {
        val map = linkedMapOf<ExpenseCategory, Double>()
        val totals = mutableMapOf<ExpenseCategory, Double>()
        allTransactions.filter { it.direction == TransactionDirection.DEBIT }.forEach { tx ->
            val cat = ExpenseCategory.entries.firstOrNull { it.label == tx.category }
                ?: FinanceCategorizer.getExpenseCategory(tx.senderId, tx.smsBody, context)
            totals[cat] = (totals[cat] ?: 0.0) + tx.amount
        }
        totals.entries.sortedByDescending { it.value }.forEach { map[it.key] = it.value }
        map
    }

    // Categorized Income Data (consistent with FinanceParser unified categories)
    val incomeCategoryMap = remember(allTransactions) {
        val map = linkedMapOf<IncomeCategory, Double>()
        val totals = mutableMapOf<IncomeCategory, Double>()
        allTransactions.filter { it.direction == TransactionDirection.CREDIT }.forEach { tx ->
            val cat = IncomeCategory.entries.firstOrNull { it.label == tx.category }
                ?: FinanceCategorizer.getIncomeCategory(tx.senderId, tx.smsBody, context)
            totals[cat] = (totals[cat] ?: 0.0) + tx.amount
        }
        totals.entries.sortedByDescending { it.value }.forEach { map[it.key] = it.value }
        map
    }

    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            com.ripple.chat.ui.components.ExpressiveScreenHeader(
                eyebrow = "TRANSACTIONS · ${activeCurrency.code}",
                title = "Finance",
                subtitle = selectedMonth.ifEmpty { if (currencyMode == CurrencySelectionMode.AUTO) "Auto · $detectedCurrencySource" else "Manual · ${activeCurrency.displayName}" },
                onBack = if (showBack) onBack else null,
                actions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = { showCurrencySheet = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.height(40.dp).pressScale()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${activeCurrency.symbol.trim()} ${activeCurrency.code}",
                                    fontFamily = FigtreeFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        Surface(
                            onClick = { showClearFinanceDialog = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.size(40.dp).pressScale()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.DeleteSweep,
                                    contentDescription = "Clear finance",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                val fileTag = selectedMonth.replace(" ", "_").ifEmpty { "all" }
                                exportCsvLauncher.launch("brome_finance_$fileTag.csv")
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(40.dp).pressScale()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = "Export CSV",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp).expressiveIconPulse(minScale = 0.96f, maxScale = 1.04f, durationMs = 2600)
                                )
                            }
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Dedicated Action Toolbar (Month Selector + Passbook Ledger Toggle) so title stays uncrowded
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (availableMonths.isNotEmpty()) {
                    Surface(
                        onClick = { showMonthPicker = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f).height(40.dp).pressScale()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = selectedMonth.ifEmpty { "Month" },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FigtreeFontFamily,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                Icons.Rounded.ArrowDropDown,
                                contentDescription = "Select month",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Surface(
                    onClick = { showLedgerSheet = !showLedgerSheet },
                    shape = CircleShape,
                    color = if (showLedgerSheet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f).height(40.dp).pressScale()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = if (showLedgerSheet) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp).expressiveIconBounce(trigger = showLedgerSheet)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (showLedgerSheet) "Analytics" else "Ledger",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FigtreeFontFamily,
                            color = if (showLedgerSheet) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Mode Segmented Control (52dp, surfaceContainer)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isExp = currentMode == FinanceMode.EXPENSES
                    Surface(
                        onClick = { currentMode = FinanceMode.EXPENSES },
                        shape = CircleShape,
                        color = if (isExp) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier.weight(1f).fillMaxHeight().pressScale()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Expenses",
                                fontFamily = FigtreeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (isExp) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val isInc = currentMode == FinanceMode.INCOME
                    Surface(
                        onClick = { currentMode = FinanceMode.INCOME },
                        shape = CircleShape,
                        color = if (isInc) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier.weight(1f).fillMaxHeight().pressScale()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Income",
                                fontFamily = FigtreeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (isInc) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedContent(
                targetState = Triple(isLoading, showLedgerSheet, currentMode),
                transitionSpec = {
                    (fadeIn(ExpressiveMotion.defaultEffects()) +
                        scaleIn(initialScale = 0.97f, animationSpec = ExpressiveMotion.fastSpatial())) togetherWith
                        fadeOut(ExpressiveMotion.fastEffects())
                },
                label = "financeModeTransition",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { (loadingState, ledgerMode, modeState) ->
                if (loadingState) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (allTransactions.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(32.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(Sunny12Shape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Text(
                                    text = if (hasClearedHistory) "Finance Ledger Cleared" else "No Financial Transactions",
                                    fontFamily = BricolageFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (hasClearedHistory) {
                                        "Cleared earlier activity permanently. Only new transactions arriving after clearing will appear."
                                    } else {
                                        "Bank, card, and UPI transaction SMS will appear automatically in ${activeCurrency.code}."
                                    },
                                    fontFamily = FigtreeFontFamily,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.rescanNewMessages()
                                        BromeToast.show(context, "Scanned for new transactions")
                                    },
                                    shape = CircleShape
                                ) {
                                    Text("Rescan New Messages", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else if (ledgerMode) {
                    // PASSBOOK LEDGER VIEW
                    val passbookListState = rememberLazyListState()
                    val scrollAnim = LocalBromeAppearance.current.listScrollAnimation
                    val filteredPassbookTransactions = remember(groupedTransactions, currentMode) {
                        val targetDirection = if (currentMode == FinanceMode.INCOME) TransactionDirection.CREDIT else TransactionDirection.DEBIT
                        groupedTransactions.mapValues { (_, txList) ->
                            txList.filter { it.direction == targetDirection }
                        }.filterValues { it.isNotEmpty() }
                    }

                    if (filteredPassbookTransactions.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(32.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (currentMode == FinanceMode.INCOME) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Text(
                                        text = if (currentMode == FinanceMode.INCOME) "No Income Records" else "No Expense Records",
                                        fontFamily = BricolageFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "No ${if (currentMode == FinanceMode.INCOME) "income" else "expense"} transactions found for ${selectedMonth.ifEmpty { "this period" }}.",
                                        fontFamily = FigtreeFontFamily,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = passbookListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 140.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            filteredPassbookTransactions.entries.forEach { entry ->
                                val dateHeader = entry.key
                                val transactions = entry.value

                                item(key = "hdr_$dateHeader") {
                                    Text(
                                        text = dateHeader.uppercase(),
                                        fontFamily = FigtreeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        letterSpacing = 1.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 6.dp)
                                    )
                                }

                                itemsIndexed(transactions, key = { _, tx -> tx.id }) { idx, tx ->
                                    val rowKey = tx.id
                                    val isCredit = tx.direction == TransactionDirection.CREDIT
                                    val origCurrency = AppCurrency.fromCodeOrNull(tx.originalCurrencyCode)
                                    val railPart = if (tx.paymentRail.isNotBlank()) " · ${tx.paymentRail}" else ""
                                    val convertedNote = if (origCurrency != null && origCurrency.code != activeCurrency.code) {
                                        " · ${CurrencyManager.formatWithSymbol(tx.originalAmount, origCurrency)}"
                                    } else ""
                                    Surface(
                                        shape = expressiveGroupedShape(idx, transactions.size, outerRadius = 28.dp, innerRadius = 8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .expressiveListScrollTransform(passbookListState, rowKey, scrollAnim)
                                            .then(expressiveItemMotion(scrollAnim))
                                            .combinedClickable(
                                                onClick = { recategorizeTx = tx },
                                                onLongClick = { recategorizeTx = tx }
                                            )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(if (isCredit) ExpressiveShieldBadgeShape else CircleShape)
                                                    .background(if (isCredit) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = tx.avatarInitial.toString(),
                                                    fontFamily = BricolageFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 18.sp,
                                                    color = if (isCredit) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(14.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = tx.accountLabel,
                                                    fontFamily = BricolageFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 15.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "${tx.senderId} · ${tx.category}$railPart$convertedNote",
                                                    fontFamily = FigtreeFontFamily,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            Text(
                                                text = CurrencyManager.formatWithSymbol(
                                                    tx.amount,
                                                    activeCurrency,
                                                    signedPrefix = if (isCredit) "+" else "−"
                                                ),
                                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = if (isCredit) (if (dark) VerifiedGreen else VerifiedGreenLight) else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // CHARTS & CATEGORIZED VIEW
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (modeState == FinanceMode.EXPENSES) {
                        // 1. DONUT CHART CARD (160dp Canvas Donut)
                        item {
                            val expSum = expenseCategoryMap.values.sum().coerceAtLeast(1.0)
                            val maxCat = expenseCategoryMap.maxByOrNull { it.value }

                            Surface(
                                shape = RoundedCornerShape(32.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(20.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Donut Canvas (160dp)
                                    Box(
                                        modifier = Modifier.size(160.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            var startAngle = -90f
                                            val strokeWidthPx = 18.dp.toPx()
                                            val diameter = size.minDimension - strokeWidthPx
                                            val topLeft = Offset(strokeWidthPx / 2f, strokeWidthPx / 2f)

                                            expenseCategoryMap.forEach { (cat, amt) ->
                                                val sweepAngle = ((amt / expSum) * 360f).toFloat()
                                                val col = FinanceCategorizer.getChartColor(cat.label, dark)

                                                drawArc(
                                                    color = col,
                                                    startAngle = startAngle,
                                                    sweepAngle = (sweepAngle - 3f).coerceAtLeast(1f),
                                                    useCenter = false,
                                                    topLeft = topLeft,
                                                    size = Size(diameter, diameter),
                                                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                                                )
                                                startAngle += sweepAngle
                                            }
                                        }

                                        // Center text
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "Spent",
                                                fontSize = 12.sp,
                                                fontFamily = FigtreeFontFamily,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = CurrencyManager.formatWithSymbol(
                                                    selectedChartCategory?.let { label -> expenseCategoryMap.entries.firstOrNull { it.key.label == label }?.value ?: expSum } ?: totalExpense,
                                                    activeCurrency
                                                ),
                                                fontFamily = BricolageFontFamily,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 20.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(16.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selectedMonth.ifEmpty { "This Month" },
                                            fontSize = 12.sp,
                                            fontFamily = FigtreeFontFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = CurrencyManager.formatWithSymbol(totalExpense, activeCurrency),
                                            fontFamily = BricolageFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 28.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "${expenseCategoryMap.size} categories",
                                            fontSize = 13.sp,
                                            fontFamily = FigtreeFontFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (maxCat != null) {
                                            val share = ((maxCat.value / expSum) * 100).toInt()
                                            Text(
                                                text = "Top: ${maxCat.key.label} ($share%)",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FigtreeFontFamily,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. BAR CHART CARD ("Last 7 days")
                        item {
                            Surface(
                                shape = RoundedCornerShape(32.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text(
                                        text = "LAST 7 DAYS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth().height(110.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        val points = if (dailySpendLast7Days.isNotEmpty()) dailySpendLast7Days else {
                                            listOf("M", "T", "W", "T", "F", "S", "S").mapIndexed { idx, lbl ->
                                                DailySpendPoint(lbl, 0.0, idx == 6)
                                            }
                                        }
                                        val peakAmount = points.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
                                        val maxAmtIndex = points.indexOfFirst { it.amount == points.maxOfOrNull { p -> p.amount } && it.amount > 0.0 }

                                        points.forEachIndexed { idx, pt ->
                                            val ratio = (pt.amount / peakAmount).toFloat().coerceIn(0f, 1f)
                                            val targetBarH = if (pt.amount <= 0.0) 6.dp else (10f + ratio * 54f).dp
                                            val barH by animateDpAsState(
                                                targetValue = targetBarH,
                                                animationSpec = ExpressiveMotion.defaultSpatial(),
                                                label = "dailyBar_$idx"
                                            )
                                            val highlight = pt.isToday || idx == maxAmtIndex
                                            val barCol = if (pt.isToday) MaterialTheme.colorScheme.primary else if (pt.amount > 0.0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHighest

                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Bottom
                                            ) {
                                                if (pt.amount > 0.0) {
                                                    Text(
                                                        text = CurrencyManager.formatWithSymbol(pt.amount, activeCurrency),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        color = if (pt.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .width(18.dp)
                                                        .height(barH)
                                                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomEnd = 6.dp, bottomStart = 6.dp))
                                                        .background(barCol)
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = pt.dayLabel,
                                                    fontSize = 12.sp,
                                                    fontFamily = FigtreeFontFamily,
                                                    fontWeight = if (pt.isToday) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (pt.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. "BY CATEGORY" GROUP CARD
                        item {
                            Text(
                                text = "BY CATEGORY",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        item {
                            val maxVal = expenseCategoryMap.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
                            val expSum = expenseCategoryMap.values.sum().coerceAtLeast(1.0)
                            val entries = expenseCategoryMap.entries.toList()

                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                entries.forEachIndexed { idx, entry ->
                                    val (cat, amt) = entry
                                    val chartCol = FinanceCategorizer.getChartColor(cat.label, dark)
                                    val sharePct = ((amt / expSum) * 100).toInt()
                                    val progress = (amt / maxVal).toFloat()

                                    Surface(
                                        shape = expressiveGroupedShape(idx, entries.size, outerRadius = 28.dp, innerRadius = 8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedChartCategory = if (selectedChartCategory == cat.label) null else cat.label
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(Cookie8Shape)
                                                    .background(chartCol),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Category,
                                                    contentDescription = null,
                                                    tint = if (dark) Color(0xFF10140F) else Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(12.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = cat.label,
                                                        fontFamily = BricolageFontFamily,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 15.sp,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = CurrencyManager.formatWithSymbol(amt, activeCurrency),
                                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 15.sp,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }

                                                Spacer(modifier = Modifier.height(6.dp))

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(6.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxHeight()
                                                                .fillMaxWidth(progress)
                                                                .clip(CircleShape)
                                                                .background(chartCol)
                                                        )
                                                    }
                                                    Text(
                                                        text = "$sharePct%",
                                                        fontSize = 12.sp,
                                                        fontFamily = FigtreeFontFamily,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // INCOME MODE
                        // 1. Summary Card in Transactions container color
                        item {
                            val netAmount = totalIncome - totalExpense

                            Surface(
                                shape = getTideCornerShape(0, baseRadius = 30.dp, sharpRadius = 10.dp),
                                color = financeQuad.container,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text(
                                        text = "RECEIVED THIS MONTH",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = financeQuad.onContainer.copy(alpha = 0.8f)
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Text(
                                        text = CurrencyManager.formatWithSymbol(totalIncome, activeCurrency),
                                        fontFamily = BricolageFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 42.sp,
                                        color = financeQuad.onContainer
                                    )

                                    Spacer(modifier = Modifier.height(16.dp))

                                    // Two Stat Boxes: Spent and Net
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = financeQuad.accent.copy(alpha = 0.2f),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                                Text("Spent", fontSize = 11.sp, fontFamily = FigtreeFontFamily, color = financeQuad.onContainer.copy(alpha = 0.8f))
                                                Text(CurrencyManager.formatWithSymbol(totalExpense, activeCurrency), fontSize = 15.sp, fontFamily = BricolageFontFamily, fontWeight = FontWeight.Bold, color = financeQuad.onContainer)
                                            }
                                        }

                                        Surface(
                                            shape = CircleShape,
                                            color = financeQuad.accent.copy(alpha = 0.2f),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                                Text("Net", fontSize = 11.sp, fontFamily = FigtreeFontFamily, color = financeQuad.onContainer.copy(alpha = 0.8f))
                                                Text(
                                                    CurrencyManager.formatWithSymbol(
                                                        kotlin.math.abs(netAmount),
                                                        activeCurrency,
                                                        signedPrefix = if (netAmount >= 0) "+" else "−"
                                                    ),
                                                    fontSize = 15.sp,
                                                    fontFamily = BricolageFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    color = financeQuad.onContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Grouped Bar Chart ("Last 6 months")
                        item {
                            Surface(
                                shape = RoundedCornerShape(32.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text(
                                        text = "LAST 6 MONTHS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth().height(110.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        val monthlyPoints = monthlyCashflowLast6Months
                                        val peakCashflow = monthlyPoints.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1.0) ?: 1.0
                                        monthlyPoints.forEach { mp ->
                                            val incH by animateDpAsState(
                                                targetValue = if (mp.income <= 0.0) 6.dp else (10f + ((mp.income / peakCashflow).toFloat() * 58f)).dp,
                                                animationSpec = ExpressiveMotion.defaultSpatial(),
                                                label = "incBar_${mp.monthLabel}"
                                            )
                                            val expH by animateDpAsState(
                                                targetValue = if (mp.expense <= 0.0) 6.dp else (10f + ((mp.expense / peakCashflow).toFloat() * 58f)).dp,
                                                animationSpec = ExpressiveMotion.defaultSpatial(),
                                                label = "expBar_${mp.monthLabel}"
                                            )
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Bottom
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    verticalAlignment = Alignment.Bottom
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(8.dp)
                                                            .height(incH)
                                                            .clip(CircleShape)
                                                            .background(financeQuad.accent)
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .width(8.dp)
                                                            .height(expH)
                                                            .clip(CircleShape)
                                                            .background(promoQuad.accent)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = mp.monthLabel,
                                                    fontSize = 11.sp,
                                                    fontFamily = FigtreeFontFamily,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. "BY SOURCE" LIST
                        item {
                            Text(
                                text = "BY SOURCE",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        item {
                            Surface(
                                shape = getTideCornerShape(2, baseRadius = 30.dp, sharpRadius = 10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    incomeCategoryMap.entries.forEachIndexed { idx, entry ->
                                        val (cat, amt) = entry
                                        val chartCol = FinanceCategorizer.getChartColor(cat.label, dark)

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 64.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(Flower5Shape)
                                                    .background(chartCol),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Rounded.AccountBalanceWallet,
                                                    contentDescription = null,
                                                    tint = if (dark) Color(0xFF10140F) else Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(12.dp))

                                            Text(
                                                text = cat.label,
                                                fontFamily = BricolageFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )

                                            Text(
                                                text = CurrencyManager.formatWithSymbol(amt, activeCurrency, signedPrefix = "+"),
                                                fontFamily = BricolageFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = financeQuad.accent
                                            )
                                        }

                                        if (idx < incomeCategoryMap.size - 1) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(vertical = 4.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        }

        if (showMonthPicker) {
            ModalBottomSheet(
                onDismissRequest = { showMonthPicker = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                LazyColumn(modifier = Modifier.padding(bottom = 32.dp)) {
                    items(availableMonths) { month ->
                        Text(
                            text = month,
                            fontFamily = FigtreeFontFamily,
                            fontSize = 16.sp,
                            fontWeight = if (month == selectedMonth) FontWeight.Bold else FontWeight.Normal,
                            color = if (month == selectedMonth) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.selectMonth(month)
                                    showMonthPicker = false
                                }
                                .padding(20.dp)
                        )
                    }
                }
            }
        }

        if (showCurrencySheet) {
            ModalBottomSheet(
                onDismissRequest = { showCurrencySheet = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Finance Currency",
                        fontFamily = BricolageFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp
                    )
                    Text(
                        text = "Auto detects from your cellular location/SIM/locale, or choose a manual currency. Mixed currencies convert into your active currency.",
                        fontFamily = FigtreeFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        onClick = {
                            viewModel.setCurrencyModeAuto()
                            showCurrencySheet = false
                            BromeToast.show(context, "Currency set to Auto (Location)")
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = if (currencyMode == CurrencySelectionMode.AUTO) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-Detect by Location", fontFamily = BricolageFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    text = if (currencyMode == CurrencySelectionMode.AUTO) "Active: $detectedCurrencySource" else "Detect from network/SIM/device region",
                                    fontFamily = FigtreeFontFamily,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (currencyMode == CurrencySelectionMode.AUTO) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    AppCurrency.entries.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { cur ->
                                val isManualSel = currencyMode == CurrencySelectionMode.MANUAL && activeCurrency == cur
                                Surface(
                                    onClick = {
                                        viewModel.setManualCurrency(cur)
                                        showCurrencySheet = false
                                        BromeToast.show(context, "Finance currency: ${cur.code} (${cur.symbol.trim()})")
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isManualSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.weight(1f).pressScale()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = cur.symbol.trim(),
                                            fontFamily = BricolageFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp,
                                            color = if (isManualSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cur.code,
                                                fontFamily = FigtreeFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = if (isManualSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = cur.displayName,
                                                fontFamily = FigtreeFontFamily,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = if (isManualSel) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (showClearFinanceDialog) {
            var alsoDeleteSms by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { showClearFinanceDialog = false },
                icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                title = { Text("Clear Finance Ledger?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Permanently clears all current transactions, charts, and merchant category rules. Rescanning afterward will NOT bring cleared entries back.",
                            fontFamily = FigtreeFontFamily,
                            fontSize = 13.sp
                        )
                        Surface(
                            onClick = { alsoDeleteSms = !alsoDeleteSms },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = alsoDeleteSms,
                                    onCheckedChange = { alsoDeleteSms = it }
                                )
                                Text(
                                    text = "Also delete these transaction SMS from device & SIM",
                                    fontFamily = FigtreeFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.clearFinanceData(deleteUnderlyingMessages = alsoDeleteSms)
                            showClearFinanceDialog = false
                            BromeToast.show(
                                context,
                                if (alsoDeleteSms) "Finance cleared & transaction SMS deleted" else "Finance ledger cleared permanently"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("Clear Finance") }
                },
                dismissButton = {
                    TextButton(onClick = { showClearFinanceDialog = false }) { Text("Cancel") }
                }
            )
        }

        recategorizeTx?.let { tx ->
            val categoryOptions = if (tx.direction == TransactionDirection.CREDIT) {
                IncomeCategory.entries.map { it.name to it.label }
            } else {
                ExpenseCategory.entries.map { it.name to it.label }
            }
            AlertDialog(
                onDismissRequest = { recategorizeTx = null },
                title = { Text("Manage ${tx.accountLabel}", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold) },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "${CurrencyManager.formatWithSymbol(tx.amount, activeCurrency)} · ${tx.senderId}",
                            fontFamily = FigtreeFontFamily,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "TRANSACTION TYPE",
                            fontFamily = FigtreeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (tx.direction == TransactionDirection.DEBIT) {
                            Surface(
                                onClick = {
                                    FinanceStateManager.setTransactionDirectionOverride(context, tx.id, TransactionDirection.CREDIT)
                                    recategorizeTx = null
                                    BromeToast.show(context, "Moved transaction to Income")
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.fillMaxWidth().pressScale()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                    Text("Move Expense to Income", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        } else if (tx.direction == TransactionDirection.CREDIT) {
                            Surface(
                                onClick = {
                                    FinanceStateManager.setTransactionDirectionOverride(context, tx.id, TransactionDirection.DEBIT)
                                    recategorizeTx = null
                                    BromeToast.show(context, "Moved transaction to Expense")
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth().pressScale()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text("Move Income to Expense", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                FinanceStateManager.setTransactionDirectionOverride(context, tx.id, TransactionDirection.UNKNOWN)
                                recategorizeTx = null
                                BromeToast.show(context, "Transaction ignored from Finance")
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth().pressScale()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                Text("Ignore Completely (Don't count)", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "CHANGE CATEGORY",
                            fontFamily = FigtreeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        categoryOptions.forEach { (enumName, label) ->
                            val isCur = label == tx.category
                            Surface(
                                onClick = {
                                    FinanceStateManager.setTransactionCategoryOverride(context, tx.id, label)
                                    FinanceCategorizer.setOverride(tx.senderId, enumName, context)
                                    recategorizeTx = null
                                    BromeToast.show(context, "Category updated → $label")
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isCur) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth().pressScale()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    if (isCur) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { recategorizeTx = null }) { Text("Close") } }
            )
        }
    }
}
