package com.example.ui.tools.wifi

import java.util.Locale

/**
 * Offline IEEE OUI (Organizationally Unique Identifier) prefix lookup table for Wi-Fi AP & router
 * manufacturers. Supports standard OUI lookup, Vendor-Specific IE OUI fallback, and Locally
 * Administered / Randomized MAC detection (RFC 7042 bit 1 of first octet).
 */
object WifiOuiLookup {

    data class VendorResolution(
        val manufacturer: String,
        val isRandomizedMac: Boolean
    )

    fun resolve(bssid: String?, vendorIeOuis: List<String> = emptyList()): VendorResolution {
        val cleaned = bssid.orEmpty().uppercase(Locale.US).replace(":", "").replace("-", "")
        if (cleaned.length < 6) {
            return VendorResolution("未知厂商", false)
        }
        val prefix = cleaned.substring(0, 6)
        val firstByte = cleaned.substring(0, 2).toIntOrNull(16) ?: 0
        val isLocallyAdministered = (firstByte and 0x02) != 0

        // 1. Direct IEEE OUI table hit on BSSID
        ouiMap[prefix]?.let { vendor ->
            return VendorResolution(vendor, isLocallyAdministered)
        }

        // 2. Fallback to Vendor-Specific Information Element (IE 221) OUI if BSSID is randomized or unlisted
        for (ieOui in vendorIeOuis) {
            val norm = ieOui.uppercase(Locale.US).replace(":", "").replace("-", "")
            if (norm.length >= 6) {
                ouiMap[norm.substring(0, 6)]?.let { vendor ->
                    val label = if (isLocallyAdministered) "$vendor (虚拟/随机MAC)" else vendor
                    return VendorResolution(label, isLocallyAdministered)
                }
            }
        }

        // 3. Locally administered / randomized BSSID fallback (common on mesh sub-BSSIDs & phone hotspots)
        if (isLocallyAdministered) {
            return VendorResolution("随机 MAC / 虚拟 BSSID", true)
        }

        return VendorResolution("未知厂商 (${prefix.chunked(2).joinToString(":")})", false)
    }

    private val ouiMap: Map<String, String> = mapOf(
        // Huawei / Honor
        "001882" to "Huawei", "001E10" to "Huawei", "00259E" to "Huawei", "00464B" to "Huawei",
        "00E0FC" to "Huawei", "04021F" to "Huawei", "04BD70" to "Huawei", "04F938" to "Huawei",
        "0819A6" to "Huawei", "0C37DC" to "Huawei", "101B54" to "Huawei", "104780" to "Huawei",
        "14B968" to "Huawei", "18C58A" to "Huawei", "200BC7" to "Huawei", "240995" to "Huawei",
        "283CE4" to "Huawei", "286ED4" to "Huawei", "2C9D1E" to "Huawei", "30D17E" to "Huawei",
        "346BD3" to "Huawei", "38BC01" to "Huawei", "404D8E" to "Huawei", "4846FB" to "Huawei",
        "4C5499" to "Huawei", "548998" to "Huawei", "5C7D5E" to "Huawei", "60DE44" to "Huawei",
        "68A0F6" to "Huawei", "70723C" to "Huawei", "74A528" to "Huawei", "78F5FD" to "Huawei",
        "80B686" to "Huawei", "84A8E4" to "Huawei", "8828B3" to "Huawei", "8C34FD" to "Huawei",
        "94049C" to "Huawei", "9C28EF" to "Huawei", "A4CAAB" to "Huawei", "AC853D" to "Huawei",
        "B41513" to "Huawei", "BC7670" to "Huawei", "C4F081" to "Huawei", "CC96A0" to "Huawei",
        "D46AA8" to "Huawei", "DC094C" to "Huawei", "E0247F" to "Huawei", "E8CD2D" to "Huawei",
        "F4559C" to "Huawei", "FC48EF" to "Huawei",
        "3412F9" to "Honor", "50016B" to "Honor", "7C11CB" to "Honor", "A8A159" to "Honor",

        // Xiaomi / Redmi / MiJia
        "04CF8C" to "Xiaomi", "0C1DAF" to "Xiaomi", "102AB3" to "Xiaomi", "14F65A" to "Xiaomi",
        "185936" to "Xiaomi", "2047DA" to "Xiaomi", "286C07" to "Xiaomi", "28E31F" to "Xiaomi",
        "3480B3" to "Xiaomi", "34CE00" to "Xiaomi", "38A4ED" to "Xiaomi", "3C06A7" to "Xiaomi",
        "40313C" to "Xiaomi", "44237C" to "Xiaomi", "50642B" to "Xiaomi", "508F4C" to "Xiaomi",
        "584498" to "Xiaomi", "640980" to "Xiaomi", "64B473" to "Xiaomi", "68DFDD" to "Xiaomi",
        "742344" to "Xiaomi", "7451BA" to "Xiaomi", "7802F8" to "Xiaomi", "7811DC" to "Xiaomi",
        "7C1DD9" to "Xiaomi", "80AD16" to "Xiaomi", "88C397" to "Xiaomi", "8CBEBE" to "Xiaomi",
        "98FAE3" to "Xiaomi", "9C99A0" to "Xiaomi", "A45046" to "Xiaomi", "AC233F" to "Xiaomi",
        "B0E235" to "Xiaomi", "C40BCB" to "Xiaomi", "C82832" to "Xiaomi", "D4970B" to "Xiaomi",
        "DC9B9C" to "Xiaomi", "E446DA" to "Xiaomi", "EC4118" to "Xiaomi", "F0B429" to "Xiaomi",
        "F48B32" to "Xiaomi", "F8A45F" to "Xiaomi", "FC64BA" to "Xiaomi",

        // TP-Link / Mercusys / Mercury
        "001D0F" to "TP-Link", "0023CD" to "TP-Link", "002719" to "TP-Link", "10FEED" to "TP-Link",
        "14CC20" to "TP-Link", "14CF92" to "TP-Link", "18A6F7" to "TP-Link", "1C3BF3" to "TP-Link",
        "20DC93" to "TP-Link", "242FD0" to "TP-Link", "28EE52" to "TP-Link", "30B5C2" to "TP-Link",
        "34E894" to "TP-Link", "3C846A" to "TP-Link", "40ED00" to "TP-Link", "482254" to "TP-Link",
        "50C7BF" to "TP-Link", "54A703" to "TP-Link", "5C628B" to "TP-Link", "6032B1" to "TP-Link",
        "60E327" to "TP-Link", "647002" to "TP-Link", "6C5AB0" to "TP-Link", "74DA88" to "TP-Link",
        "784476" to "TP-Link", "8416F9" to "TP-Link", "8C210A" to "TP-Link", "90F652" to "TP-Link",
        "98DAC4" to "TP-Link", "A0F3C1" to "TP-Link", "A842A1" to "TP-Link", "AC84C6" to "TP-Link",
        "B04E26" to "TP-Link", "B09575" to "TP-Link", "B4B024" to "TP-Link", "BC4699" to "TP-Link",
        "C006C3" to "TP-Link", "C025E9" to "TP-Link", "C46E1F" to "TP-Link", "C83A35" to "TP-Link",
        "D46E0E" to "TP-Link", "D807B6" to "TP-Link", "E4D332" to "TP-Link", "E894F6" to "TP-Link",
        "EC086B" to "TP-Link", "F4F26D" to "TP-Link", "F81A67" to "TP-Link",
        "0C4B54" to "Mercury", "388345" to "Mercury", "882593" to "Mercury", "E4F3F5" to "Mercusys",

        // Apple
        "000393" to "Apple", "0017F2" to "Apple", "001CB3" to "Apple", "0025BC" to "Apple",
        "040CCE" to "Apple", "0C4DE9" to "Apple", "14109F" to "Apple", "18AF61" to "Apple",
        "20C9D0" to "Apple", "28CFE9" to "Apple", "34159E" to "Apple", "3C0754" to "Apple",
        "40A6D9" to "Apple", "48D705" to "Apple", "542696" to "Apple", "60F81D" to "Apple",
        "68AB1E" to "Apple", "705681" to "Apple", "7831C1" to "Apple", "80E650" to "Apple",
        "8863DF" to "Apple", "90840D" to "Apple", "9801A7" to "Apple", "A45E60" to "Apple",
        "ACBC32" to "Apple", "B8E856" to "Apple", "C82A14" to "Apple", "D02598" to "Apple",
        "DC2B2A" to "Apple", "E0F847" to "Apple", "F0DCE2" to "Apple", "F81EDF" to "Apple",

        // Asus
        "00112F" to "ASUS", "0015F2" to "ASUS", "001FC6" to "ASUS", "04421A" to "ASUS",
        "049226" to "ASUS", "08606E" to "ASUS", "107B44" to "ASUS", "10BF48" to "ASUS",
        "14DDA9" to "ASUS", "1831BF" to "ASUS", "1C872C" to "ASUS", "244BFE" to "ASUS",
        "2C4D54" to "ASUS", "2CFDA1" to "ASUS", "305A3A" to "ASUS", "38D547" to "ASUS",
        "40B076" to "ASUS", "4CEDFB" to "ASUS", "50465D" to "ASUS", "54A050" to "ASUS",
        "6045CB" to "ASUS", "708BCD" to "ASUS", "74D02B" to "ASUS", "88D7F6" to "ASUS",
        "9C5C8E" to "ASUS", "AC9E17" to "ASUS", "B06EBF" to "ASUS", "BC7737" to "ASUS",
        "C87F54" to "ASUS", "D45D64" to "ASUS", "E03F49" to "ASUS", "F02F74" to "ASUS",
        "F46D04" to "ASUS", "FC3497" to "ASUS",

        // Netgear / Linksys / D-Link / Tenda
        "00095B" to "Netgear", "00146C" to "Netgear", "001E2A" to "Netgear", "08BD43" to "Netgear",
        "10DA43" to "Netgear", "20E52A" to "Netgear", "28C68E" to "Netgear", "2C3033" to "Netgear",
        "3894ED" to "Netgear", "4494FC" to "Netgear", "6CB0CE" to "Netgear", "841B5E" to "Netgear",
        "9C3DCF" to "Netgear", "A040A0" to "Netgear", "B07FB9" to "Netgear", "C03F0E" to "Netgear",
        "C40415" to "Netgear", "E0469A" to "Netgear", "E4F4C6" to "Netgear",
        "0014BF" to "Linksys", "001A70" to "Linksys", "149182" to "Linksys", "24F5A2" to "Linksys",
        "302303" to "Linksys", "58EF68" to "Linksys", "6038E0" to "Linksys", "C05627" to "Linksys",
        "00179A" to "D-Link", "00265A" to "D-Link", "14D64D" to "D-Link", "1C7EE5" to "D-Link",
        "28107B" to "D-Link", "340804" to "D-Link", "78542E" to "D-Link", "B8A386" to "D-Link",
        "0495E6" to "Tenda", "500FF5" to "Tenda", "C83A35" to "Tenda", "CC2D21" to "Tenda",
        "D83214" to "Tenda", "E865D4" to "Tenda",

        // Enterprise & Campus APs: Cisco / Aruba / Ubiquiti / Ruijie / H3C / Ruckus / MikroTik
        "00000C" to "Cisco", "001B0D" to "Cisco", "002497" to "Cisco", "004096" to "Cisco",
        "08CC68" to "Cisco", "1C1D86" to "Cisco", "34A84E" to "Cisco", "58AC78" to "Cisco",
        "6886A7" to "Cisco", "70CA9B" to "Cisco", "885A92" to "Cisco", "A0EC80" to "Cisco",
        "BCE63F" to "Cisco", "D46D50" to "Cisco", "F4CF E2".replace(" ", "") to "Cisco",
        "000B86" to "Aruba / HPE", "001A1E" to "Aruba / HPE", "186472" to "Aruba / HPE",
        "204C03" to "Aruba / HPE", "24DE9A" to "Aruba / HPE", "40E3D6" to "Aruba / HPE",
        "6CF37F" to "Aruba / HPE", "84D47E" to "Aruba / HPE", "9C1C12" to "Aruba / HPE",
        "AC A3 1E".replace(" ", "") to "Aruba / HPE", "D8C7C8" to "Aruba / HPE",
        "00156D" to "Ubiquiti", "002722" to "Ubiquiti", "0418D6" to "Ubiquiti", "18E829" to "Ubiquiti",
        "24A43C" to "Ubiquiti", "44D9E7" to "Ubiquiti", "687251" to "Ubiquiti", "7483C2" to "Ubiquiti",
        "788A20" to "Ubiquiti", "802AA8" to "Ubiquiti", "B4FBE4" to "Ubiquiti", "DC9FDB" to "Ubiquiti",
        "E063DA" to "Ubiquiti", "F09FC2" to "Ubiquiti", "FC EC DA".replace(" ", "") to "Ubiquiti",
        "001A2B" to "Ruijie (锐捷)", "14144B" to "Ruijie (锐捷)", "300D9E" to "Ruijie (锐捷)",
        "58696C" to "Ruijie (锐捷)", "800588" to "Ruijie (锐捷)", "C0B8E6" to "Ruijie (锐捷)",
        "000FE2" to "H3C (新华三)", "002389" to "H3C (新华三)", "3891D5" to "H3C (新华三)",
        "5866BA" to "H3C (新华三)", "74258A" to "H3C (新华三)", "B8AF67" to "H3C (新华三)",
        "C4CA D9".replace(" ", "") to "H3C (新华三)", "D461FE" to "H3C (新华三)",
        "001F41" to "Ruckus", "2C5D93" to "Ruckus", "589396" to "Ruckus", "74911A" to "Ruckus",
        "000C42" to "MikroTik", "2CC81B" to "MikroTik", "488F5A" to "MikroTik", "64D154" to "MikroTik",
        "744D28" to "MikroTik", "B869F4" to "MikroTik", "CC2DE0" to "MikroTik", "D4CA6D" to "MikroTik",
        "E48D8C" to "MikroTik",

        // Chinese Telco / CPE / FiberHome / ZTE / CMCC
        "0019C6" to "ZTE (中兴)", "002512" to "ZTE (中兴)", "146080" to "ZTE (中兴)", "2C957F" to "ZTE (中兴)",
        "344DEA" to "ZTE (中兴)", "48282F" to "ZTE (中兴)", "5422F8" to "ZTE (中兴)", "681AB2" to "ZTE (中兴)",
        "74A78E" to "ZTE (中兴)", "8C7967" to "ZTE (中兴)", "98F428" to "ZTE (中兴)", "B49842" to "ZTE (中兴)",
        "CC1AFA" to "ZTE (中兴)", "DC7144" to "ZTE (中兴)", "F8DF15" to "ZTE (中兴)",
        "000AC2" to "FiberHome (烽火)", "2816AD" to "FiberHome (烽火)", "487B6B" to "FiberHome (烽火)",
        "8482F4" to "FiberHome (烽火)", "B068E6" to "FiberHome (烽火)",
        "145A05" to "China Mobile (CMCC)", "3C6105" to "Espressif", "704A0E" to "China Mobile (CMCC)",

        // Mobile, SoC, IoT & Other Major Vendors
        "001247" to "Samsung", "08D42B" to "Samsung", "14F42A" to "Samsung", "244B81" to "Samsung",
        "3423BA" to "Samsung", "5001BB" to "Samsung", "78471D" to "Samsung", "8C7712" to "Samsung",
        "A0821F" to "Samsung", "BC1485" to "Samsung", "D022BE" to "Samsung", "F409D8" to "Samsung",
        "001A11" to "Google", "3C5AB4" to "Google", "546009" to "Google", "94EB2C" to "Google",
        "A47733" to "Google", "D86C63" to "Google", "F4F5D8" to "Google",
        "00904C" to "Broadcom", "001018" to "Broadcom",
        "00037F" to "Qualcomm / Atheros", "001374" to "Qualcomm / Atheros", "8CFDF0" to "Qualcomm",
        "000C43" to "MediaTek / Ralink", "0017A5" to "MediaTek",
        "00E04C" to "Realtek", "525400" to "Realtek / QEMU", "801F02" to "Realtek",
        "001B21" to "Intel", "00216A" to "Intel", "3C970E" to "Intel", "4851B7" to "Intel",
        "6805CA" to "Intel", "8086F2" to "Intel", "A4C494" to "Intel", "D43B04" to "Intel",
        "18FE34" to "Espressif", "240AC4" to "Espressif", "246F28" to "Espressif", "30AEA4" to "Espressif",
        "3C71BF" to "Espressif", "483FDA" to "Espressif", "5CCF7F" to "Espressif", "7CDF A1".replace(" ", "") to "Espressif",
        "84CCA8" to "Espressif", "84F3EB" to "Espressif", "A4CF12" to "Espressif", "B4E62D" to "Espressif",
        "BCFF4D" to "Espressif", "C8C9A3" to "Espressif", "CC50E3" to "Espressif", "DC4F22" to "Espressif",
        "ECFAB C".replace(" ", "") to "Espressif",
        "9483C4" to "GL.iNet", "001132" to "Synology", "9009D0" to "Synology",
        "74AC B9".replace(" ", "") to "Starlink", "2CF05D" to "MSI",
        "1C77F6" to "OPPO", "2C5BB8" to "OPPO", "884477" to "OPPO", "A43BFA" to "OPPO",
        "10F681" to "vivo", "3880DF" to "vivo", "9C9D7E" to "vivo", "D463C6" to "vivo",
        "94652D" to "OnePlus", "C0EEFB" to "OnePlus",
        "B827EB" to "Raspberry Pi", "DCA632" to "Raspberry Pi", "E45F01" to "Raspberry Pi", "28CDC1" to "Raspberry Pi",
        "0050F2" to "Microsoft", "7C1E52" to "Microsoft", "0017FA" to "Microsoft",
        "44650D" to "Amazon", "6854FD" to "Amazon", "FC65DE" to "Amazon"
    )
}
