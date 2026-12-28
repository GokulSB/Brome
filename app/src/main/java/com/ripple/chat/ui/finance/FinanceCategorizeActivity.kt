package com.ripple.chat.ui.finance

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ripple.chat.data.BromeAppearance
import com.ripple.chat.data.BromeSettings
import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.ThemeSettings
import com.ripple.chat.data.finance.*
import com.ripple.chat.data.isDarkMode
import com.ripple.chat.notification.FinanceNotificationTrigger
import com.ripple.chat.theme.*
import com.ripple.chat.utils.CategoryClassifier

class FinanceCategorizeActivity : ComponentActivity() {

    private var activeIntentState by mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        activeIntentState = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activeIntentState = intent

        setContent {
            val currentIntent = activeIntentState ?: intent
            val senderAddr = currentIntent.getStringExtra("extra_sender_address").orEmpty()
            val senderName = currentIntent.getStringExtra("extra_sender_name")?.takeIf { it.isNotBlank() } ?: senderAddr
            val bodyText = currentIntent.getStringExtra("extra_sms_body").orEmpty()
            val msgDate = currentIntent.getLongExtra("extra_message_date", System.currentTimeMillis())
            val msgId = currentIntent.getStringExtra("extra_message_id") ?: "sms_${System.currentTimeMillis()}"
            val notifId = currentIntent.getIntExtra(FinanceNotificationTrigger.EXTRA_CATEGORIZE_NOTIFICATION_ID, -1)

            val context = LocalContext.current
            val themeSettings = remember { ThemeSettings(context) }
            val bromeSettings = remember { BromeSettings(context) }
            val themeConfig by themeSettings.themeConfigFlow.collectAsState(initial = null)
            val appearance by bromeSettings.appearanceFlow.collectAsState(initial = BromeAppearance())

            val systemDark = isSystemInDarkTheme()
            val darkTheme = themeConfig?.themeMode.isDarkMode(systemDark)
            val resolvedCurrency = remember(appearance.currencyMode, appearance.manualCurrencyCode) {
                CurrencyManager.resolveActiveCurrency(context, appearance.currencyMode, appearance.manualCurrencyCode).currency
            }

            val detectedSmsCat = remember(senderAddr, bodyText, senderName) {
                CategoryClassifier.classify(senderAddr, bodyText, senderName)
            }

            val syntheticThread = remember(senderAddr, bodyText, msgDate, detectedSmsCat) {
                ChatThread(0L, senderAddr, bodyText, msgDate, read = true, type = 1, category = detectedSmsCat)
            }

            val parsedTx = remember(syntheticThread, resolvedCurrency, msgId) {
                FinanceParser.parse(syntheticThread, resolvedCurrency, context, msgId)
            }

            var selectedType by remember(msgId, parsedTx.direction) {
                mutableStateOf(
                    when (parsedTx.direction) {
                        TransactionDirection.DEBIT -> "EXPENSE"
                        TransactionDirection.CREDIT -> "INCOME"
                        else -> "IGNORE"
                    }
                )
            }

            var selectedCategory by remember(msgId, selectedType) {
                mutableStateOf(
                    if (selectedType == "EXPENSE") {
                        FinanceCategorizer.getExpenseCategory(senderAddr, bodyText, context).label
                    } else if (selectedType == "INCOME") {
                        FinanceCategorizer.getIncomeCategory(senderAddr, bodyText, context).label
                    } else {
                        "Ignore / Not Finance"
                    }
                )
            }

            val dismissAndClose: () -> Unit = {
                if (notifId != -1) {
                    (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                        ?.cancel(notifId)
                }
                finish()
            }

            CompositionLocalProvider(
                LocalThemeConfig provides themeConfig,
                LocalBromeAppearance provides appearance,
                LocalIsDarkTheme provides darkTheme
            ) {
                BromeTheme(
                    dynamicColorEnabled = themeConfig?.useDynamicColor ?: false,
                    darkTheme = darkTheme,
                    themeMode = themeConfig?.themeMode ?: com.ripple.chat.data.ThemeMode.SYSTEM,
                    seedColor = themeConfig?.customSeedColor ?: ThemeSettings.DEFAULT_COLOR,
                    appearance = appearance
                ) {
                    val backdropInteraction = remember { MutableInteractionSource() }
                    val cardInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.48f))
                            .clickable(
                                interactionSource = backdropInteraction,
                                indication = null,
                                onClick = dismissAndClose
                            )
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shadowElevation = 16.dp,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 20.dp)
                                .widthIn(max = 440.dp)
                                .fillMaxWidth()
                                .heightIn(max = 680.dp)
                                .clickable(
                                    interactionSource = cardInteraction,
                                    indication = null,
                                    onClick = {}
                                )
                        ) {
                        Column(
                            modifier = Modifier
                                .padding(20.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Header
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Categorize New Message",
                                        fontFamily = BricolageFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Classify for Finance & Inbox",
                                        fontFamily = FigtreeFontFamily,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // SMS Preview Card
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = senderName,
                                            fontFamily = BricolageFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (parsedTx.amount > 0.0) {
                                            val amountLabel = CurrencyManager.formatWithSymbol(
                                                parsedTx.amount,
                                                AppCurrency.fromCode(parsedTx.currencyCode)
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = amountLabel,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = bodyText,
                                        fontFamily = FigtreeFontFamily,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Finance Type (Expense / Income / Ignore)
                            Text(
                                text = "FINANCE TYPE",
                                fontFamily = FigtreeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.primary
                            )

                            val amountBadgeText = if (parsedTx.amount > 0.0) {
                                CurrencyManager.formatWithSymbol(
                                    parsedTx.amount,
                                    AppCurrency.fromCode(parsedTx.currencyCode)
                                )
                            } else null

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val isExp = selectedType == "EXPENSE"
                                Surface(
                                    onClick = {
                                        selectedType = "EXPENSE"
                                        selectedCategory = FinanceCategorizer.getExpenseCategory(senderAddr, bodyText, context).label
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isExp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = "Expense",
                                            fontFamily = FigtreeFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (isExp) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (amountBadgeText != null) {
                                            Text(
                                                text = amountBadgeText,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                color = (if (isExp) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.88f)
                                            )
                                        }
                                    }
                                }

                                val isInc = selectedType == "INCOME"
                                Surface(
                                    onClick = {
                                        selectedType = "INCOME"
                                        selectedCategory = FinanceCategorizer.getIncomeCategory(senderAddr, bodyText, context).label
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isInc) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = "Income",
                                            fontFamily = FigtreeFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (isInc) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (amountBadgeText != null) {
                                            Text(
                                                text = amountBadgeText,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                color = (if (isInc) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.88f)
                                            )
                                        }
                                    }
                                }

                                val isIgn = selectedType == "IGNORE"
                                Surface(
                                    onClick = {
                                        selectedType = "IGNORE"
                                        selectedCategory = "Ignore / Not Finance"
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isIgn) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Ignore",
                                            fontFamily = FigtreeFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (isIgn) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            // Category Selection
                            if (selectedType != "IGNORE") {
                                Text(
                                    text = "CATEGORY",
                                    fontFamily = FigtreeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    letterSpacing = 1.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                val categories = if (selectedType == "EXPENSE") {
                                    ExpenseCategory.entries.map { it.label }
                                } else {
                                    IncomeCategory.entries.map { it.label }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    categories.chunked(2).forEach { rowCats ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Max),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowCats.forEach { catLabel ->
                                                val isSelected = selectedCategory == catLabel
                                                Surface(
                                                    onClick = { selectedCategory = catLabel },
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                                    border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .defaultMinSize(minHeight = 44.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = catLabel,
                                                            fontFamily = FigtreeFontFamily,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp,
                                                            lineHeight = 15.sp,
                                                            textAlign = TextAlign.Center,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                }
                                            }
                                            if (rowCats.size == 1) Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }

                            // Action Buttons
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = dismissAndClose) {
                                    Text("Dismiss", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.SemiBold)
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Button(
                                    onClick = {
                                        when (selectedType) {
                                            "EXPENSE" -> {
                                                FinanceStateManager.setTransactionDirectionOverride(context, msgId, TransactionDirection.DEBIT)
                                                FinanceStateManager.setTransactionCategoryOverride(context, msgId, selectedCategory)
                                                FinanceCategorizer.setOverride(senderAddr, selectedCategory, context)
                                            }
                                            "INCOME" -> {
                                                FinanceStateManager.setTransactionDirectionOverride(context, msgId, TransactionDirection.CREDIT)
                                                FinanceStateManager.setTransactionCategoryOverride(context, msgId, selectedCategory)
                                                FinanceCategorizer.setOverride(senderAddr, selectedCategory, context)
                                            }
                                            "IGNORE" -> {
                                                FinanceStateManager.setTransactionDirectionOverride(context, msgId, TransactionDirection.UNKNOWN)
                                            }
                                        }
                                        Toast.makeText(context, "Categorized as $selectedCategory", Toast.LENGTH_SHORT).show()
                                        dismissAndClose()
                                    },
                                    shape = CircleShape
                                ) {
                                    Text("OK", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold)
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
