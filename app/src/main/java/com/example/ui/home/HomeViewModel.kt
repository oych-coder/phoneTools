package com.example.ui.home

import android.app.Application
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.AlignHorizontalCenter
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SquareFoot
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.AndroidViewModel
import com.example.ui.navigation.AppRoutes
import com.example.ui.theme.CategoryConversionAccent
import com.example.ui.theme.CategoryMeasurementAccent
import com.example.ui.theme.CategoryMechanicsAccent
import com.example.ui.theme.CategoryOrientationAccent
import com.example.ui.theme.CategoryWirelessAccent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class HomeTab(
    val label: String,
    val subtitle: String,
    val codeLabel: String,
    val icon: ImageVector,
    val filledIcon: ImageVector,
    val accentColor: Color
) {
    ORIENTATION(
        label = "定向",
        subtitle = "方位角、气压海拔与卫星导航",
        codeLabel = "NAV · 01",
        icon = Icons.Outlined.Explore,
        filledIcon = Icons.Filled.Explore,
        accentColor = CategoryOrientationAccent
    ),
    MEASUREMENT(
        label = "测量",
        subtitle = "物理尺距、热态与环境声学",
        codeLabel = "MSR · 02",
        icon = Icons.Outlined.Straighten,
        filledIcon = Icons.Filled.Straighten,
        accentColor = CategoryMeasurementAccent
    ),
    MECHANICS(
        label = "力学",
        subtitle = "水平姿态、振动波形与磁场",
        codeLabel = "DYN · 03",
        icon = Icons.Outlined.Speed,
        filledIcon = Icons.Filled.Speed,
        accentColor = CategoryMechanicsAccent
    ),
    WIRELESS(
        label = "无线",
        subtitle = "射频信道与蓝牙链路调试",
        codeLabel = "RF · 04",
        icon = Icons.Outlined.Wifi,
        filledIcon = Icons.Filled.Wifi,
        accentColor = CategoryWirelessAccent
    ),
    CONVERSION(
        label = "转换",
        subtitle = "码制扫描、汇率与物理单位",
        codeLabel = "CNV · 05",
        icon = Icons.Outlined.SwapHoriz,
        filledIcon = Icons.Filled.SwapHoriz,
        accentColor = CategoryConversionAccent
    )
}

data class ToolCatalogItem(
    val route: String,
    val tab: HomeTab,
    val title: String,
    val shortDesc: String,
    val specTag: String,
    val icon: ImageVector,
    val isImplemented: Boolean,
    val plannedCapabilityDesc: String = ""
)

object ToolCatalog {
    val allTools: List<ToolCatalogItem> = listOf(
        // Tab 1: 定向 (3 cards)
        ToolCatalogItem(
            route = AppRoutes.COMPASS,
            tab = HomeTab.ORIENTATION,
            title = "指南针",
            shortDesc = "精密方位角与地磁强度检测",
            specTag = "MAG · 360°",
            icon = Icons.Outlined.Explore,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.ALTIMETER,
            tab = HomeTab.ORIENTATION,
            title = "高度计与海拔",
            shortDesc = "气压海拔、相对高差与基准校准",
            specTag = "BARO · hPa",
            icon = Icons.Outlined.Landscape,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.GNSS,
            tab = HomeTab.ORIENTATION,
            title = "GPS / 北斗星空图",
            shortDesc = "多星系极坐标分布、双频识别与载噪比",
            specTag = "GNSS · L1/L5",
            icon = Icons.Outlined.SatelliteAlt,
            isImplemented = true
        ),

        // Tab 2: 测量 (3 cards)
        ToolCatalogItem(
            route = AppRoutes.RULER,
            tab = HomeTab.MEASUREMENT,
            title = "屏幕尺子",
            shortDesc = "毫米英寸双边刻度与银行卡校准",
            specTag = "DPI · mm/in",
            icon = Icons.Outlined.Straighten,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.TEMPERATURE,
            tab = HomeTab.MEASUREMENT,
            title = "温度监控",
            shortDesc = "机身热态实时曲线、室外气象与蓝牙探头",
            specTag = "THERM · °C",
            icon = Icons.Outlined.Thermostat,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.DECIBEL,
            tab = HomeTab.MEASUREMENT,
            title = "分贝计",
            shortDesc = "实时环境声压级、波形曲线与校准偏移",
            specTag = "SPL · dB",
            icon = Icons.Outlined.GraphicEq,
            isImplemented = true
        ),

        // Tab 3: 力学 (3 cards)
        ToolCatalogItem(
            route = AppRoutes.SPIRIT_LEVEL,
            tab = HomeTab.MECHANICS,
            title = "水平仪",
            shortDesc = "双态数字水准管与 0.0° 精密锁定",
            specTag = "DUAL · 0.0°",
            icon = Icons.Outlined.AlignHorizontalCenter,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.VIBROMETER,
            tab = HomeTab.MECHANICS,
            title = "振动计",
            shortDesc = "实时线性振动波形与三轴振幅监测",
            specTag = "ACC · m/s²",
            icon = Icons.Outlined.Vibration,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.MAGNETOMETER,
            tab = HomeTab.MECHANICS,
            title = "磁场探测",
            shortDesc = "三轴磁通量 μT 与金属强磁警报",
            specTag = "FLUX · μT",
            icon = Icons.Outlined.Sensors,
            isImplemented = true
        ),

        // Tab 4: 无线 (3 cards)
        ToolCatalogItem(
            route = AppRoutes.WIFI,
            tab = HomeTab.WIRELESS,
            title = "WiFi 扫描仪",
            shortDesc = "2.4 / 5 / 6 GHz 信道拥挤分析与热点明细",
            specTag = "2.4/5/6 GHz",
            icon = Icons.Outlined.Wifi,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.BLE,
            tab = HomeTab.WIRELESS,
            title = "BLE 蓝牙调试",
            shortDesc = "广播包解析、GATT 服务树与温湿度联动",
            specTag = "GATT · BLE",
            icon = Icons.Outlined.BluetoothSearching,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.CLASSIC_BT,
            tab = HomeTab.WIRELESS,
            title = "经典蓝牙",
            shortDesc = "已配对终端与周边发现设备链路状态",
            specTag = "BT · LINK",
            icon = Icons.Outlined.Bluetooth,
            isImplemented = true
        ),

        // Tab 5: 转换 (3 cards)
        ToolCatalogItem(
            route = AppRoutes.RADIX_CONVERTER,
            tab = HomeTab.CONVERSION,
            title = "码制扫描与转换",
            shortDesc = "扫码解析复制 · 二维码/条码互转",
            specTag = "QR · BARCODE",
            icon = Icons.Outlined.QrCode2,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.CURRENCY_CONVERTER,
            tab = HomeTab.CONVERSION,
            title = "货币换算",
            shortDesc = "多币种实时汇率换算与离线缓存",
            specTag = "FX · LIVE",
            icon = Icons.Outlined.CurrencyExchange,
            isImplemented = true
        ),
        ToolCatalogItem(
            route = AppRoutes.LENGTH_CONVERTER,
            tab = HomeTab.CONVERSION,
            title = "长度换算",
            shortDesc = "公制、英制与精密工程尺度联动",
            specTag = "UNIT · mil",
            icon = Icons.Outlined.SquareFoot,
            isImplemented = true
        )
    )

    fun findByRoute(route: String): ToolCatalogItem =
        allTools.first { it.route == route }
}

data class HomeUiState(
    val selectedTab: HomeTab = HomeTab.ORIENTATION,
    val tools: List<ToolCatalogItem> = ToolCatalog.allTools
) {
    val activeTabTools: List<ToolCatalogItem>
        get() = tools.filter { it.tab == selectedTab }
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun selectTab(tab: HomeTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }
}
