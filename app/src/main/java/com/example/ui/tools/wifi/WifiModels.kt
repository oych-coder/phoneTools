package com.example.ui.tools.wifi

import android.net.wifi.ScanResult
import android.os.Build
import java.util.Locale
import kotlin.math.abs

enum class WifiBand(val label: String, val minFreqMhz: Int, val maxFreqMhz: Int) {
    BAND_24("2.4 GHz", 2400, 2500),
    BAND_5("5 GHz", 5150, 5895),
    BAND_6("6 GHz", 5925, 7125)
}

enum class WifiSecurity(val label: String, val isWeak: Boolean = false) {
    WPA3("WPA3"),
    WPA2_WPA3("WPA2/3"),
    WPA2("WPA2"),
    WPA("WPA"),
    WEP("WEP", isWeak = true),
    OPEN("Open", isWeak = true)
}

enum class WifiProtocolStandard(
    val ieeeLabel: String,
    val generationLabel: String,
    val isHighGen: Boolean = false
) {
    WIFI_7("802.11be", "Wi-Fi 7", isHighGen = true),
    WIFI_6E("802.11ax", "Wi-Fi 6E", isHighGen = true),
    WIFI_6("802.11ax", "Wi-Fi 6", isHighGen = true),
    WIFI_5("802.11ac", "Wi-Fi 5"),
    WIFI_4("802.11n", "Wi-Fi 4"),
    WIFI_AD("802.11ad", "WiGig"),
    WIFI_LEGACY_A("802.11a", "Legacy"),
    WIFI_LEGACY_BG("802.11b/g", "Legacy"),
    UNKNOWN("802.11", "未知")
}

data class WifiAccessPoint(
    val ssid: String,
    val isHiddenSsid: Boolean,
    val bssid: String,
    val manufacturer: String,
    val isRandomizedMac: Boolean,
    val standard: WifiProtocolStandard,
    val rssiDbm: Int,
    val frequencyMhz: Int,
    val centerFreqMhz: Int,
    val primaryChannel: Int,
    val centerChannel: Int,
    val channelWidthMhz: Int,
    val band: WifiBand,
    val security: WifiSecurity,
    val capabilities: String,
    val colorIndex: Int
)

data class ConnectedWifiSummary(
    val ssid: String,
    val bssid: String,
    val manufacturer: String,
    val standard: WifiProtocolStandard,
    val band: WifiBand?,
    val frequencyMhz: Int,
    val channel: Int,
    val linkSpeedMbps: Int,
    val rssiDbm: Int,
    val ipAddress: String?
)

data class ChannelRecommendation(
    val bestChannels: List<Int>,
    val crowdingSummary: String
)

object WifiAnalyzerUtils {

    fun classifyBand(frequencyMhz: Int): WifiBand? = when (frequencyMhz) {
        in 2400..2500 -> WifiBand.BAND_24
        in 5150..5895 -> WifiBand.BAND_5
        in 5925..7125 -> WifiBand.BAND_6
        else -> null
    }

    fun frequencyToChannel(frequencyMhz: Int): Int = when {
        frequencyMhz == 2484 -> 14
        frequencyMhz in 2412..2472 -> (frequencyMhz - 2407) / 5
        frequencyMhz in 5160..5885 -> (frequencyMhz - 5000) / 5
        frequencyMhz == 5935 -> 2
        frequencyMhz in 5955..7115 -> (frequencyMhz - 5950) / 5
        else -> 0
    }

    fun channelWidthToMhz(channelWidthCode: Int): Int = when (channelWidthCode) {
        ScanResult.CHANNEL_WIDTH_20MHZ -> 20
        ScanResult.CHANNEL_WIDTH_40MHZ -> 40
        ScanResult.CHANNEL_WIDTH_80MHZ -> 80
        ScanResult.CHANNEL_WIDTH_160MHZ -> 160
        ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                channelWidthCode == ScanResult.CHANNEL_WIDTH_320MHZ
            ) {
                320
            } else {
                20
            }
        }
    }

    fun parseSecurity(capabilities: String): WifiSecurity {
        val caps = capabilities.uppercase(Locale.US)
        val hasWpa3 = caps.contains("SAE") || caps.contains("WPA3") || caps.contains("OWE")
        val hasWpa2 = caps.contains("RSN") || caps.contains("WPA2") || caps.contains("PSK")
        return when {
            hasWpa3 && (caps.contains("PSK") || caps.contains("WPA2")) -> WifiSecurity.WPA2_WPA3
            hasWpa3 -> WifiSecurity.WPA3
            hasWpa2 -> WifiSecurity.WPA2
            caps.contains("WPA") -> WifiSecurity.WPA
            caps.contains("WEP") -> WifiSecurity.WEP
            else -> WifiSecurity.OPEN
        }
    }

    /**
     * Maps Android's ScanResult/WifiInfo wifiStandard constant to [WifiProtocolStandard],
     * distinguishing Wi-Fi 6 vs Wi-Fi 6E when operating on the 6 GHz band.
     */
    fun mapWifiStandardCode(standardCode: Int, band: WifiBand?): WifiProtocolStandard {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            standardCode == ScanResult.WIFI_STANDARD_11BE
        ) {
            return WifiProtocolStandard.WIFI_7
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            standardCode == ScanResult.WIFI_STANDARD_11AD
        ) {
            return WifiProtocolStandard.WIFI_AD
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return when (standardCode) {
                ScanResult.WIFI_STANDARD_11AX ->
                    if (band == WifiBand.BAND_6) WifiProtocolStandard.WIFI_6E else WifiProtocolStandard.WIFI_6
                ScanResult.WIFI_STANDARD_11AC -> WifiProtocolStandard.WIFI_5
                ScanResult.WIFI_STANDARD_11N -> WifiProtocolStandard.WIFI_4
                ScanResult.WIFI_STANDARD_LEGACY ->
                    if (band == WifiBand.BAND_5) WifiProtocolStandard.WIFI_LEGACY_A else WifiProtocolStandard.WIFI_LEGACY_BG
                else -> WifiProtocolStandard.UNKNOWN
            }
        }
        return WifiProtocolStandard.UNKNOWN
    }

    /**
     * Extracts full UTF-8 SSID safely across Android 13+ (WifiSsid raw bytes) and legacy APIs.
     * Avoids WifiSsid.toString() hex-encoding issues on Chinese/Unicode SSIDs.
     */
    fun decodeScanResultSsid(result: ScanResult): Pair<String, Boolean> {
        val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val rawBytes = result.wifiSsid?.bytes
            if (rawBytes != null && rawBytes.isNotEmpty()) {
                val utf8 = rawBytes.toString(Charsets.UTF_8).replace("\u0000", "").trim()
                if (utf8.isNotEmpty()) utf8 else ""
            } else {
                @Suppress("DEPRECATION")
                result.SSID.orEmpty().trim('"').trim()
            }
        } else {
            @Suppress("DEPRECATION")
            result.SSID.orEmpty().trim('"').trim()
        }

        return if (decoded.isBlank() || decoded == "<unknown ssid>") {
            "<隐藏 SSID>" to true
        } else {
            decoded to false
        }
    }

    /**
     * Resolves 802.11 protocol standard from ScanResult.wifiStandard (API 30+),
     * with InformationElement (HT/VHT/HE/EHT) & bandwidth fallback for older Android versions.
     */
    fun resolveWifiStandard(result: ScanResult, band: WifiBand, widthMhz: Int): WifiProtocolStandard {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val fromApi = mapWifiStandardCode(result.wifiStandard, band)
            if (fromApi != WifiProtocolStandard.UNKNOWN) return fromApi

            // Secondary check via Information Elements (802.11 HT=45, VHT=191, Ext=255 [HE=35, EHT=108])
            val ies = try {
                result.informationElements
            } catch (_: Exception) {
                emptyList()
            }
            var hasEht = false
            var hasHe = false
            var hasVht = false
            var hasHt = false
            for (ie in ies) {
                when (ie.id) {
                    45 -> hasHt = true
                    191 -> hasVht = true
                    255 -> when (ie.idExt) {
                        108 -> hasEht = true
                        35 -> hasHe = true
                    }
                }
            }
            when {
                hasEht -> return WifiProtocolStandard.WIFI_7
                hasHe -> return if (band == WifiBand.BAND_6) WifiProtocolStandard.WIFI_6E else WifiProtocolStandard.WIFI_6
                hasVht -> return WifiProtocolStandard.WIFI_5
                hasHt -> return WifiProtocolStandard.WIFI_4
            }
        }

        // Heuristic fallback for API 24..29 where wifiStandard & informationElements are unavailable
        return when {
            widthMhz >= 320 -> WifiProtocolStandard.WIFI_7
            band == WifiBand.BAND_6 -> WifiProtocolStandard.WIFI_6E
            widthMhz >= 80 && band == WifiBand.BAND_5 -> WifiProtocolStandard.WIFI_5
            widthMhz >= 40 -> WifiProtocolStandard.WIFI_4
            band == WifiBand.BAND_5 -> WifiProtocolStandard.WIFI_5
            else -> WifiProtocolStandard.WIFI_4
        }
    }

    /**
     * Extracts 3-byte OUI strings from Vendor-Specific Information Elements (IE ID 221) on API 30+.
     */
    private fun extractVendorIeOuis(result: ScanResult): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val ouis = mutableListOf<String>()
        val ies = try {
            result.informationElements
        } catch (_: Exception) {
            return emptyList()
        }
        for (ie in ies) {
            if (ie.id == 221) {
                val buf = ie.bytes
                if (buf != null && buf.remaining() >= 3) {
                    val dup = buf.duplicate()
                    val b0 = dup.get().toInt() and 0xFF
                    val b1 = dup.get().toInt() and 0xFF
                    val b2 = dup.get().toInt() and 0xFF
                    val oui = String.format(Locale.US, "%02X%02X%02X", b0, b1, b2)
                    // Skip generic Wi-Fi Alliance / Microsoft WPA/WMM OUIs unless needed
                    if (oui != "0050F2" && oui != "506F9A") {
                        ouis.add(oui)
                    }
                }
            }
        }
        return ouis
    }

    fun mapScanResult(result: ScanResult): WifiAccessPoint? {
        val band = classifyBand(result.frequency) ?: return null
        val bssid = result.BSSID?.uppercase(Locale.US) ?: return null
        val (ssid, isHidden) = decodeScanResultSsid(result)
        val widthMhz = channelWidthToMhz(result.channelWidth)
        val centerFreq = if (result.centerFreq0 > 0 && widthMhz > 20) result.centerFreq0 else result.frequency
        val primaryCh = frequencyToChannel(result.frequency)
        val centerCh = frequencyToChannel(centerFreq).takeIf { it > 0 } ?: primaryCh
        val colorIdx = abs(bssid.hashCode()) % 4
        val standard = resolveWifiStandard(result, band, widthMhz)
        val vendorResolution = WifiOuiLookup.resolve(bssid, extractVendorIeOuis(result))

        return WifiAccessPoint(
            ssid = ssid,
            isHiddenSsid = isHidden,
            bssid = bssid,
            manufacturer = vendorResolution.manufacturer,
            isRandomizedMac = vendorResolution.isRandomizedMac,
            standard = standard,
            rssiDbm = result.level.coerceIn(-100, -20),
            frequencyMhz = result.frequency,
            centerFreqMhz = centerFreq,
            primaryChannel = primaryCh,
            centerChannel = centerCh,
            channelWidthMhz = widthMhz,
            band = band,
            security = parseSecurity(result.capabilities.orEmpty()),
            capabilities = result.capabilities.orEmpty(),
            colorIndex = colorIdx
        )
    }

    /**
     * Recommends the least congested standard channels in the active band based on
     * overlapping AP bandwidth and RSSI weight.
     */
    fun recommendBestChannels(band: WifiBand, aps: List<WifiAccessPoint>): ChannelRecommendation {
        val candidates = when (band) {
            WifiBand.BAND_24 -> listOf(1, 6, 11)
            WifiBand.BAND_5 -> listOf(36, 40, 44, 48, 149, 153, 157, 161, 165)
            WifiBand.BAND_6 -> listOf(5, 21, 37, 53, 69, 85, 101, 117)
        }

        if (aps.isEmpty()) {
            return ChannelRecommendation(
                bestChannels = candidates.take(2),
                crowdingSummary = "当前频段空闲"
            )
        }

        val scored = candidates.map { ch ->
            val candidateFreq = channelToFrequency(band, ch)
            var interference = 0f
            for (ap in aps) {
                val halfSpanMhz = ap.channelWidthMhz / 2f + 10f
                val distMhz = abs(candidateFreq - ap.centerFreqMhz).toFloat()
                if (distMhz < halfSpanMhz) {
                    val overlapRatio = 1f - (distMhz / halfSpanMhz)
                    val signalWeight = ((ap.rssiDbm + 100f) / 70f).coerceIn(0.1f, 1.0f)
                    interference += overlapRatio * signalWeight
                }
            }
            ch to interference
        }.sortedBy { it.second }

        val best = scored.take(2).map { it.first }
        val maxScore = scored.maxOfOrNull { it.second } ?: 0f
        val summary = when {
            maxScore < 0.6f -> "信道宽松"
            maxScore < 1.8f -> "中度占用"
            else -> "局部拥挤"
        }
        return ChannelRecommendation(bestChannels = best, crowdingSummary = summary)
    }

    fun channelToFrequency(band: WifiBand, channel: Int): Int = when (band) {
        WifiBand.BAND_24 -> if (channel == 14) 2484 else 2407 + channel * 5
        WifiBand.BAND_5 -> 5000 + channel * 5
        WifiBand.BAND_6 -> if (channel == 2) 5935 else 5950 + channel * 5
    }
}
