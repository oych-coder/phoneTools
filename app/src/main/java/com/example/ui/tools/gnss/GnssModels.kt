package com.example.ui.tools.gnss

import android.location.GnssStatus
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.ChartSeriesMistTeal
import com.example.ui.theme.ChartSeriesMutedSand
import com.example.ui.theme.ChartSeriesSlateViolet
import com.example.ui.theme.ChartSeriesSteelBlue
import com.example.ui.theme.TextNeutralGray
import kotlin.math.abs

enum class ConstellationGroup(
    val shortCode: String,
    val chineseName: String,
    val color: Color
) {
    BEIDOU("BDS", "北斗", ChartSeriesMutedSand),
    GPS("GPS", "GPS", ChartSeriesSteelBlue),
    GLONASS("GLO", "GLONASS", ChartSeriesMistTeal),
    GALILEO("GAL", "Galileo", ChartSeriesSlateViolet),
    OTHER("OTH", "其他", TextNeutralGray)
}

enum class GnssChartTab {
    SKY_PLOT,
    SNR_BARS
}

data class SatelliteInfo(
    val uniqueKey: String,
    val svid: Int,
    val constellation: ConstellationGroup,
    val cn0DbHz: Float,
    val elevationDeg: Float,
    val azimuthDeg: Float,
    val usedInFix: Boolean,
    val carrierFrequencyHz: Float?,
    val bandLabel: String,
    val isSecondaryBand: Boolean
)

data class ConstellationCount(
    val group: ConstellationGroup,
    val usedCount: Int,
    val visibleCount: Int
)

object GnssSignalClassifier {

    fun toConstellationGroup(constellationType: Int): ConstellationGroup {
        return when (constellationType) {
            GnssStatus.CONSTELLATION_BEIDOU -> ConstellationGroup.BEIDOU
            GnssStatus.CONSTELLATION_GPS -> ConstellationGroup.GPS
            GnssStatus.CONSTELLATION_GLONASS -> ConstellationGroup.GLONASS
            GnssStatus.CONSTELLATION_GALILEO -> ConstellationGroup.GALILEO
            else -> ConstellationGroup.OTHER
        }
    }

    /**
     * Maps carrier frequency in Hz to human-readable GNSS frequency band label and whether it is a secondary
     * dual-frequency band (e.g., L5, L2, B2a, B2b, E5a, E5b).
     */
    fun classifyBand(group: ConstellationGroup, carrierFreqHz: Float?): Pair<String, Boolean> {
        if (carrierFreqHz == null || carrierFreqHz <= 0f) {
            return "--" to false
        }
        val mhz = carrierFreqHz / 1_000_000f
        return when (group) {
            ConstellationGroup.GPS -> when {
                abs(mhz - 1575.42f) < 12f -> "L1" to false
                abs(mhz - 1176.45f) < 12f -> "L5" to true
                abs(mhz - 1227.60f) < 12f -> "L2" to true
                else -> "${mhz.toInt()}M" to false
            }
            ConstellationGroup.BEIDOU -> when {
                abs(mhz - 1561.098f) < 8f -> "B1I" to false
                abs(mhz - 1575.42f) < 8f -> "B1C" to false
                abs(mhz - 1176.45f) < 12f -> "B2a" to true
                abs(mhz - 1207.14f) < 12f -> "B2b" to true
                abs(mhz - 1268.52f) < 12f -> "B3I" to true
                else -> "${mhz.toInt()}M" to false
            }
            ConstellationGroup.GALILEO -> when {
                abs(mhz - 1575.42f) < 12f -> "E1" to false
                abs(mhz - 1176.45f) < 12f -> "E5a" to true
                abs(mhz - 1207.14f) < 12f -> "E5b" to true
                abs(mhz - 1278.75f) < 12f -> "E6" to true
                else -> "${mhz.toInt()}M" to false
            }
            ConstellationGroup.GLONASS -> when {
                mhz in 1592f..1612f -> "L1" to false
                mhz in 1236f..1256f -> "L2" to true
                abs(mhz - 1202.025f) < 12f -> "L3" to true
                else -> "${mhz.toInt()}M" to false
            }
            ConstellationGroup.OTHER -> when {
                abs(mhz - 1575.42f) < 12f -> "L1" to false
                abs(mhz - 1176.45f) < 12f -> "L5" to true
                else -> "${mhz.toInt()}M" to false
            }
        }
    }

    /**
     * Computes dual-frequency status and concise band badge (e.g. "双频 L1/L5 · B1/B2a").
     */
    fun summarizeFrequencyBands(satellites: List<SatelliteInfo>): Pair<Boolean, String> {
        val detectedBands = satellites
            .map { it.bandLabel }
            .filter { it != "--" }
            .toSet()

        if (detectedBands.isEmpty()) {
            return false to "等待载波信号"
        }

        val hasDualBand = satellites.any { it.isSecondaryBand }
        val gpsDual = ("L1" in detectedBands) && ("L5" in detectedBands || "L2" in detectedBands)
        val bdsDual = ("B1I" in detectedBands || "B1C" in detectedBands) &&
            ("B2a" in detectedBands || "B2b" in detectedBands || "B3I" in detectedBands)
        val galDual = ("E1" in detectedBands) && ("E5a" in detectedBands || "E5b" in detectedBands)

        val segments = buildList {
            if (gpsDual) add(if ("L5" in detectedBands) "L1/L5" else "L1/L2")
            if (bdsDual) add(if ("B2a" in detectedBands) "B1/B2a" else "B1/B2")
            if (galDual) add("E1/E5a")
        }

        return if (hasDualBand || segments.isNotEmpty()) {
            val suffix = if (segments.isNotEmpty()) {
                segments.joinToString(" · ")
            } else {
                detectedBands.take(3).joinToString("/")
            }
            true to "双频 $suffix"
        } else {
            val single = detectedBands.take(2).joinToString("/")
            false to "单频 $single"
        }
    }
}
