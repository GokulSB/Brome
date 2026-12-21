package com.ripple.chat.data.finance

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import java.util.Locale

enum class CurrencySelectionMode(val label: String) {
    AUTO("Auto (Location)"),
    MANUAL("Manual")
}

enum class AppCurrency(
    val code: String,
    val symbol: String,
    val displayName: String,
    val ratePerUsd: Double,
    val usesLakhs: Boolean,
    val localeTag: String
) {
    INR("INR", "₹", "Indian Rupee", 84.5, true, "en-IN"),
    USD("USD", "$", "US Dollar", 1.0, false, "en-US"),
    EUR("EUR", "€", "Euro", 0.92, false, "de-DE"),
    GBP("GBP", "£", "British Pound", 0.79, false, "en-GB"),
    AED("AED", "AED ", "UAE Dirham", 3.67, false, "en-AE"),
    SAR("SAR", "SAR ", "Saudi Riyal", 3.75, false, "en-SA"),
    SGD("SGD", "S$", "Singapore Dollar", 1.34, false, "en-SG"),
    AUD("AUD", "A$", "Australian Dollar", 1.54, false, "en-AU"),
    CAD("CAD", "C$", "Canadian Dollar", 1.40, false, "en-CA"),
    JPY("JPY", "¥", "Japanese Yen", 153.0, false, "ja-JP");

    companion object {
        private val euroCountries = setOf(
            "AT", "BE", "CY", "DE", "EE", "ES", "FI", "FR", "GR",
            "HR", "IE", "IT", "LT", "LU", "LV", "MT", "NL", "PT", "SI", "SK"
        )

        fun fromCode(code: String?): AppCurrency {
            val upper = code?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.code == upper } ?: INR
        }

        fun fromCodeOrNull(code: String?): AppCurrency? {
            val upper = code?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.code == upper }
        }

        fun fromCountryIso(countryIso: String?): AppCurrency? {
            val iso = countryIso?.trim()?.uppercase().orEmpty()
            if (iso.length != 2) return null
            return when {
                iso == "IN" -> INR
                iso == "US" -> USD
                iso == "GB" || iso == "UK" -> GBP
                iso == "AE" -> AED
                iso == "SA" -> SAR
                iso == "SG" -> SGD
                iso == "AU" -> AUD
                iso == "CA" -> CAD
                iso == "JP" -> JPY
                iso in euroCountries -> EUR
                else -> null
            }
        }
    }
}

data class DetectedCurrencyInfo(
    val currency: AppCurrency,
    val sourceLabel: String
)

object CurrencyManager {

    fun detectDeviceCurrency(context: Context): DetectedCurrencyInfo {
        try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val networkIso = tm?.networkCountryIso?.trim()?.uppercase().orEmpty()
            AppCurrency.fromCountryIso(networkIso)?.let {
                return DetectedCurrencyInfo(it, "$networkIso · Network")
            }

            val simIso = tm?.simCountryIso?.trim()?.uppercase().orEmpty()
            AppCurrency.fromCountryIso(simIso)?.let {
                return DetectedCurrencyInfo(it, "$simIso · SIM")
            }
        } catch (_: Exception) {}

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                val subMgr = context.getSystemService(SubscriptionManager::class.java)
                val firstCountry = subMgr?.activeSubscriptionInfoList
                    ?.firstOrNull { !it.countryIso.isNullOrBlank() }
                    ?.countryIso
                    ?.trim()
                    ?.uppercase()
                AppCurrency.fromCountryIso(firstCountry)?.let {
                    return DetectedCurrencyInfo(it, "$firstCountry · SIM")
                }
            } catch (_: Exception) {}
        }

        val locale = Locale.getDefault()
        val localeCountry = locale.country.trim().uppercase()
        AppCurrency.fromCountryIso(localeCountry)?.let {
            return DetectedCurrencyInfo(it, "$localeCountry · Locale")
        }

        try {
            val sysCode = java.util.Currency.getInstance(locale)?.currencyCode
            AppCurrency.fromCodeOrNull(sysCode)?.let {
                return DetectedCurrencyInfo(it, "${localeCountry.ifBlank { it.code }} · Locale")
            }
        } catch (_: Exception) {}

        return DetectedCurrencyInfo(AppCurrency.USD, "Default")
    }

    fun resolveActiveCurrency(
        context: Context,
        mode: CurrencySelectionMode,
        manualCode: String
    ): DetectedCurrencyInfo {
        return if (mode == CurrencySelectionMode.MANUAL) {
            val cur = AppCurrency.fromCode(manualCode)
            DetectedCurrencyInfo(cur, "Manual · ${cur.code}")
        } else {
            detectDeviceCurrency(context)
        }
    }

    fun convertAmount(amount: Double, fromCode: String, to: AppCurrency): Double {
        if (amount <= 0.0) return 0.0
        val from = AppCurrency.fromCodeOrNull(fromCode) ?: return amount
        if (from == to) return amount
        return (amount / from.ratePerUsd) * to.ratePerUsd
    }

    fun formatCompact(amount: Double, currency: AppCurrency): String {
        val absVal = kotlin.math.abs(amount)
        return if (currency.usesLakhs) {
            when {
                absVal >= 10_000_000.0 -> String.format(Locale.US, "%.2fCr", absVal / 10_000_000.0)
                absVal >= 100_000.0 -> String.format(Locale.US, "%.1fL", absVal / 100_000.0)
                absVal >= 1_000.0 -> String.format(Locale.US, "%.1fk", absVal / 1_000.0)
                absVal % 1.0 < 0.005 || absVal >= 100.0 -> String.format(Locale.US, "%.0f", absVal)
                else -> String.format(Locale.US, "%.2f", absVal)
            }
        } else {
            when {
                absVal >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", absVal / 1_000_000.0)
                absVal >= 1_000.0 -> String.format(Locale.US, "%.1fk", absVal / 1_000.0)
                currency == AppCurrency.JPY || absVal % 1.0 < 0.005 -> String.format(Locale.US, "%.0f", absVal)
                else -> String.format(Locale.US, "%.2f", absVal)
            }
        }
    }

    fun formatWithSymbol(amount: Double, currency: AppCurrency, signedPrefix: String = ""): String {
        return "$signedPrefix${currency.symbol}${formatCompact(amount, currency)}"
    }
}
