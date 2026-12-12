package com.example.ui.tools.length

import com.example.ui.components.NumericInputEngine
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

enum class LengthUnit(
    val code: String,
    val zhName: String,
    val categoryDesc: String,
    val metersPerUnit: BigDecimal
) {
    MM("mm", "毫米", "公制 · 1/1000 米", BigDecimal("0.001")),
    CM("cm", "厘米", "公制 · 1/100 米", BigDecimal("0.01")),
    M("m", "米", "国际标准基准单位", BigDecimal("1")),
    INCH("inch", "英寸", "英制 · 25.4 毫米", BigDecimal("0.0254")),
    KM("km", "千米", "公制 · 1000 米", BigDecimal("1000")),
    FT("ft", "英尺", "英制 · 12 英寸", BigDecimal("0.3048")),
    YD("yd", "码", "英制 · 3 英尺", BigDecimal("0.9144")),
    MIL("mil", "密耳", "PCB/精密 · 1/1000 英寸", BigDecimal("0.0000254"));

    companion object {
        fun fromCode(code: String): LengthUnit =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: MM
    }
}

enum class LengthPresetGroup(
    val label: String,
    val unitCodes: List<String>
) {
    CORE("常用 mm·cm·m·in", listOf("mm", "cm", "m", "inch")),
    ENGINEERING("工程 mm·in·mil·cm", listOf("mm", "inch", "mil", "cm")),
    DISTANCE("长距 m·km·ft·yd", listOf("m", "km", "ft", "yd"))
}

object LengthMath {
    private val MATH_CTX = MathContext(14, RoundingMode.HALF_UP)

    fun convert(amount: BigDecimal, from: LengthUnit, to: LengthUnit): BigDecimal {
        if (from == to) return amount
        if (amount.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO
        val inMeters = amount.multiply(from.metersPerUnit, MATH_CTX)
        return inMeters.divide(to.metersPerUnit, MATH_CTX)
    }

    fun formatLengthValue(value: BigDecimal): String {
        if (value.compareTo(BigDecimal.ZERO) == 0) return "0"
        val absVal = value.abs()
        val maxFractionDigits = when {
            absVal >= BigDecimal("10000") -> 2
            absVal >= BigDecimal("100") -> 3
            absVal >= BigDecimal("1") -> 4
            absVal >= BigDecimal("0.001") -> 6
            else -> 8
        }
        val rounded = value.setScale(maxFractionDigits, RoundingMode.HALF_UP).stripTrailingZeros()
        val plain = if (rounded.compareTo(BigDecimal.ZERO) == 0) {
            // Very small non-zero value: show compact scientific notation
            value.round(MathContext(4, RoundingMode.HALF_UP)).stripTrailingZeros().toString()
        } else {
            rounded.toPlainString()
        }

        if (plain.contains('E', ignoreCase = true)) {
            return plain
        }
        val parts = plain.split('.')
        val formattedInt = NumericInputEngine.addThousandsSeparators(parts[0])
        return if (parts.size > 1) {
            "$formattedInt.${parts[1]}"
        } else {
            formattedInt
        }
    }
}
