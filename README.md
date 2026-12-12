# 极客硬件工具箱 (Geek Hardware Toolbox)

一款面向极客、工程师与硬件爱好者的**深色精密仪器风 Android 原生硬件工具箱**。采用 **Kotlin + Jetpack Compose + Material 3** 构建，直接调用设备真实传感器、音频、相机、Wi-Fi、蓝牙与 GNSS 硬件接口，提供五大专业工作台共 **15 项原生工具**。

> 详细架构与模块设计请参阅：[应用设计文档 (`doc/DESIGN.md`)](doc/DESIGN.md)

---

## 核心特性

- **深色精密仪器美学**：以 OLED 深炭黑底色、0.8dp 金属发丝边框与 `JetBrains Mono` 等宽表格数字（`tnum`）消除实时读数横向抖动，严格区分功能强调色。
- **全真硬件直连**：所有读数均来自 Android 原生传感器（`SensorManager`）、`AudioRecord` / `AudioTrack`、`LocationManager` / GNSS、`WifiManager`、`BluetoothLeScanner`、CameraX 与 ML Kit，不使用虚假模拟数据。
- **横竖屏自适应双栏工作台**：基于 `BoxWithConstraints` 容器感知实现 `AdaptiveInstrumentContainer` 与 `LandscapeTwoPane`，在横屏手机或平板下自动切换为左右双栏仪表布局，并完整支持屏幕旋转方向补偿。
- **米沃奇风格水平仪声学引擎**：内置 44.1 kHz 低延迟 PCM 压电蜂鸣实时合成器，复刻 REDSTICK™ 数字水平尺的 ±10° 捕获、±5° 加速、越界变调与 ±0.2° 清脆“滴-噔”双音锁定及 2 秒循环提示。
- **零侵入本地持久化**：基于 Jetpack DataStore 保存屏幕尺子 DPI 校准系数、海平面基准气压、分贝偏移量、GNSS 海拔修正、条码收藏及离线汇率缓存。

---

## 功能矩阵（5 大工作台 · 15 项工具）

| 分类工作台 | 工具名称 | 标识 | 核心能力 |
| :--- | :--- | :--- | :--- |
| **定向 (`NAV · 01`)** | 指南针 | `MAG · 360°` | 精密磁北/真北方位角表盘、三轴地磁强度与校准状态提示 |
| | 高度计与海拔 | `BARO · hPa` | 气压传感器实时海拔计算、相对高差归零与海平面基准气压校准 |
| | GPS / 北斗星空图 | `GNSS · L1/L5` | 多星系（GPS/北斗/GLONASS/Galileo 等）极坐标星空图、双频识别与载噪比 |
| **测量 (`MSR · 02`)** | 屏幕尺子 | `DPI · mm/in` | 纯黑高对比毫米/英寸双边刻度、双游标测距与标准银行卡物理校准 |
| | 温度监控 | `THERM · °C` | 电池/机身热态实时曲线、Open-Meteo 室外气象联动与 BLE 温湿度探头桥接 |
| | 分贝计 | `SPL · dB` | `AudioRecord` 实时环境声压级（dB）、动态波形曲线与手动偏移校准 |
| **力学 (`DYN · 03`)** | 水平仪 | `DUAL · 0.0°` | 平放圆水准/立放长管双态自动切换、ZERO 相对锁定、横竖屏联动与米沃奇声学引导 |
| | 振动计 | `ACC · m/s²` | 线性加速度实时三轴波形监测、峰值振幅追踪与结构振动分析 |
| | 磁场探测 | `FLUX · μT` | 三轴磁通量密度（μT）实时曲线与强磁/金属靠近警报 |
| **无线 (`RF · 04`)** | WiFi 扫描仪 | `2.4/5/6 GHz` | 多频段信道拥挤度可视化、信号强度（RSSI）排序与热点详细参数 |
| | BLE 蓝牙调试 | `GATT · BLE` | BLE 广播扫描、原始包解析、GATT 服务树读写与温湿度广播实时解码 |
| | 经典蓝牙 | `BT · LINK` | 已配对终端管理与周边经典蓝牙设备发现及链路状态监测 |
| **转换 (`CNV · 05`)** | 码制扫描与转换 | `QR · BARCODE` | CameraX + ML Kit 实时扫码解析、ZXing 二维码/条码互转与常用码收藏 |
| | 货币换算 | `FX · LIVE` | 基于 Frankfurter API 的多币种实时汇率换算、4 槽自定义与离线缓存 |
| | 长度换算 | `UNIT · mil` | 公制、英制与精密工程尺度（如 `mil`、`μm`）实时四槽联动换算 |

---

## 技术栈

- **语言与构建**：Kotlin `2.4.21` · Android Gradle Plugin `9.1.1` · Gradle Kotlin DSL
- **SDK 要求**：`minSdk = 24` (Android 7.0) · `targetSdk = 36` · `compileSdk = 36`
- **UI 框架**：Jetpack Compose (BOM `2024.09.00`) · Material 3 · Navigation Compose `2.8.9`
- **架构与异步**：MVVM · `ViewModel` · Kotlin Coroutines & `StateFlow` · `collectAsStateWithLifecycle`
- **本地存储**：Jetpack DataStore Preferences `1.1.7`
- **网络与序列化**：Retrofit `2.12.0` · OkHttp `4.10.0` · Moshi `1.15.2`
- **视觉与扫码**：CameraX `1.5.0` · Google ML Kit Barcode Scanning `17.3.0` · ZXing Core `3.5.3`
- **测试框架**：JUnit 4 · Robolectric `4.16.1` · `kotlinx-coroutines-test`

---

## 目录结构

```text
.
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt                  # Edge-to-Edge 单 Activity 入口
│       │   │   ├── data/
│       │   │   │   ├── network/                     # Frankfurter 汇率 & Open-Meteo 气象 API
│       │   │   │   ├── preferences/                 # 仪器校准与换算偏好 DataStore
│       │   │   │   └── wireless/                    # BLE 温湿度广播协议解析与共享仓库
│       │   │   └── ui/
│       │   │       ├── components/                  # 通用仪表盘、触觉反馈、自适应布局原语
│       │   │       ├── home/                        # 5 分类工作台首页
│       │   │       ├── navigation/                  # 路由表与 AppNavHost
│       │   │       ├── theme/                       # 深色仪器色板与 JetBrains Mono 字体排版
│       │   │       └── tools/                       # 15 个独立硬件工具模块 (Screen/ViewModel/Canvas)
│       │   └── res/                                 # 字符串资源、自适应图标与本地字体
│       └── test/java/com/example/                   # JVM 与 Robolectric 单元测试
├── doc/
│   └── DESIGN.md                                    # 应用架构与详细设计文档
├── gradle/libs.versions.toml                        # 集中依赖版本目录
├── build.gradle.kts
└── settings.gradle.kts
```

---

## 快速构建与测试

### 环境准备

- JDK 11 及以上
- Android SDK（API 36）

### 常用命令

```bash
# 编译 Debug APK
./gradlew :app:assembleDebug

# 运行全部本地 JVM 单元测试（含水平仪声学引擎校验等）
./gradlew :app:testDebugUnitTest

# 仅运行水平仪声学引擎单元测试
./gradlew :app:testDebugUnitTest --tests com.example.ui.tools.level.MilwaukeeLevelAudioEngineTest
```

> 外部接口（Open-Meteo 气象与 Frankfurter 汇率）均为免密钥公开只读接口，开箱即可运行，无需额外配置 API Key。

---

## 权限说明

应用遵循**最小权限原则**，所有硬件特性均声明 `android:required="false"`，所有危险权限均在对应工具页面运行时按需申请并优雅处理拒绝状态：

- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`：GNSS 星空图、室外气象定位及 Wi-Fi 扫描
- `RECORD_AUDIO`：分贝计实时环境声压采样
- `CAMERA`：码制扫描与转换工具的实时扫码预览
- `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT` / `BLUETOOTH_ADVERTISE`（及 Android 11 以下兼容权限）：BLE 调试与经典蓝牙扫描
- `INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE` / `CHANGE_WIFI_STATE` / `VIBRATE`：安装时普通权限，用于实时汇率/气象查询、Wi-Fi 信息读取与精密触觉反馈
