package com.example.ui.tools.currency

import com.example.ui.components.NumericInputEngine
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CurrencyInfo(
    val code: String,
    val zhName: String,
    val symbol: String
)

object CurrencyCatalog {
    val supportedCurrencies: List<CurrencyInfo> = listOf(
        CurrencyInfo("JPY", "日元", "¥"),
        CurrencyInfo("CNY", "人民币", "¥"),
        CurrencyInfo("USD", "美元", "$"),
        CurrencyInfo("EUR", "欧元", "€"),
        CurrencyInfo("HKD", "港币", "HK$"),
        CurrencyInfo("GBP", "英镑", "£"),
        CurrencyInfo("KRW", "韩元", "₩"),
        CurrencyInfo("AUD", "澳元", "A$"),
        CurrencyInfo("CAD", "加元", "C$"),
        CurrencyInfo("SGD", "新加坡元", "S$"),
        CurrencyInfo("CHF", "瑞士法郎", "Fr"),
        CurrencyInfo("THB", "泰铢", "฿"),
        CurrencyInfo("MYR", "马来西亚林吉特", "RM"),
        CurrencyInfo("NZD", "新西兰元", "NZ$"),
        CurrencyInfo("INR", "印度卢比", "₹"),
        CurrencyInfo("SEK", "瑞典克朗", "kr"),
        CurrencyInfo("NOK", "挪威克朗", "kr"),
        CurrencyInfo("MXN", "墨西哥比索", "MX$"),
        CurrencyInfo("BRL", "巴西雷亚尔", "R$"),
        CurrencyInfo("TRY", "土耳其里拉", "₺"),
        CurrencyInfo("ZAR", "南非兰特", "R"),
        CurrencyInfo("IDR", "印尼盾", "Rp"),
        CurrencyInfo("PHP", "菲律宾比索", "₱")
    )

    private val byCode: Map<String, CurrencyInfo> = supportedCurrencies.associateBy { it.code }

    fun find(code: String): CurrencyInfo =
        byCode[code.uppercase()] ?: CurrencyInfo(code.uppercase(), code.uppercase(), "")

    /**
     * Built-in EUR-based fallback rates so first cold launch works smoothly even offline.
     */
    val fallbackRatesFromEur: Map<String, Double> = mapOf(
        "EUR" to 1.0,
        "USD" to 1.08,
        "CNY" to 7.82,
        "JPY" to 164.5,
        "HKD" to 8.41,
        "GBP" to 0.85,
        "KRW" to 1495.0,
        "AUD" to 1.65,
        "CAD" to 1.50,
        "SGD" to 1.44,
        "CHF" to 0.94,
        "THB" to 36.8,
        "MYR" to 4.78,
        "NZD" to 1.81,
        "INR" to 91.2,
        "SEK" to 11.45,
        "NOK" to 11.78,
        "MXN" to 21.6,
        "BRL" to 6.25,
        "TRY" to 37.5,
        "ZAR" to 19.6,
        "IDR" to 17150.0,
        "PHP" to 63.2
    )

    fun convertAmount(
        amount: Double,
        fromCode: String,
        toCode: String,
        ratesFromEur: Map<String, Double>
    ): Double {
        if (fromCode == toCode) return amount
        val fromRate = ratesFromEur[fromCode] ?: fallbackRatesFromEur[fromCode] ?: 1.0
        val toRate = ratesFromEur[toCode] ?: fallbackRatesFromEur[toCode] ?: 1.0
        if (fromRate <= 0.0) return 0.0
        return (amount / fromRate) * toRate
    }

    fun formatConvertedCurrency(value: Double): String {
        if (!value.isFinite() || value == 0.0) return "0"
        val bd = BigDecimal.valueOf(value)
        val scale = when {
            value >= 10000.0 -> 2
            value >= 1.0 -> 2
            value >= 0.01 -> 3
            else -> 5
        }
        val rounded = bd.setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros()
        val plain = rounded.toPlainString()
        val parts = plain.split('.')
        val formattedInt = NumericInputEngine.addThousandsSeparators(parts[0])
        return if (parts.size > 1) {
            "$formattedInt.${parts[1]}"
        } else {
            formattedInt
        }
    }

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return ""
        val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        return sdf.format(Date(millis))
    }
}
