# 极客硬件工具箱 · 应用设计文档

> **Application ID**：`com.aistudio.geektoolbox.k7m2x9`  
> **Namespace**：`com.example`  
> **最低/目标 SDK**：Android 7.0 (API 24) / Android 16 (API 36)  
> **核心技术**：Kotlin · Jetpack Compose · Material 3 · MVVM · Coroutines/Flow · DataStore

---

## 1. 产品定位与设计原则

**极客硬件工具箱**定位于面向工程师、硬件发烧友与 DIY 用户的个人随身精密测量工作台。产品围绕以下四项核心原则设计：

1. **真实硬件优先（Zero Mock Telemetry）**：所有传感器与无线模块均直接对接 Android 原生硬件 API；若目标设备缺少某类物理传感器（例如气压计或陀螺仪），界面明确降级提示而不伪造读数。
2. **仪器级可读性**：强调高对比度、零视觉噪音和实时读数稳定，避免花哨装饰干扰测量读数。
3. **单手/双手全姿态适配**：既满足常规竖屏单手操作，也针对横屏持握（如手机贴墙测水平、横向观察振动波形或无线频谱）提供无裁剪的左右双栏布局。
4. **轻量本地化，零账号负担**：无强制登录、无后台常驻轮询；仪器离开可见界面立即释放传感器监听、音频合成线程与蓝牙扫描，兼顾续航与系统资源占用。

---

## 2. 视觉与交互设计系统

### 2.1 深色精密仪器色板 (`ui/theme/Color.kt`)

应用采用统一的深炭黑仪表盘材质层级，将纯黑严格限定于高对比物理工具（屏幕尺子、条码全屏展示）：

| 语义层级 | Token | 色值 | 用途 |
| :--- | :--- | :--- | :--- |
| 物理纯黑 | `PureBlack` | `#000000` | 屏幕尺子、全屏条码/二维码高对比底色 |
| 主画布 | `OledBlack` | `#080A0F` | 全局深炭黑仪器主背景 |
| 凹槽/轨道 | `SurfaceRecessed` | `#0B0E15` | 波形图凹槽、滑轨与仪表内腔 |
| 卡片层 | `SurfaceCard` | `#13161E` | 工具主卡片与数据面板 |
| 浮层/弹窗 | `SurfaceSheet` | `#151923` | 校准面板、BottomSheet 与对话框 |
| 交互控件 | `SurfaceControl` | `#1D222E` | 药丸按钮、分段选择器与次级按钮 |
| 金属发丝边 | `SurfaceBorder` | `#252B3A` | 0.8dp 精密卡片描边 |
| 精密蓝 | `PrecisionBlue` | `#0A84FF` | 主交互态、水平仪自定义 ZERO/PIN 锁定色 |
| 国际橙 | `InternationalOrange` | `#FF5E1A` | 严格限定于指南针指北针与阈值警报 |
| 精密绿 | `PrecisionGreen` | `#30D158` | 严格限定于水平仪 `0.0° / 90.0°` 精密锁定态 |

五大首页分类工作台各自使用低干扰区分色：
- **定向 (`NAV · 01`)**：`#0A84FF`（精密蓝）
- **测量 (`MSR · 02`)**：`#32ADE6`（冷青）
- **力学 (`DYN · 03`)**：`#FF8A3D`（机械琥珀）
- **无线 (`RF · 04`)**：`#6B85EE`（射频靛蓝）
- **转换 (`CNV · 05`)**：`#2EC4B6`（精密青绿）

### 2.2 字体与排版层级 (`ui/theme/Type.kt`)

- **数值字体**：内置本地 `JetBrains Mono`（`res/font/jetbrains_mono.ttf`），全部 `display*` 与 `label*` 样式强制开启 `fontFeatureSettings = "tnum"`（等宽表格数字），确保毫秒级刷新读数时数字绝不横向抖动。
- **文本字体**：采用系统原生无衬线体（`FontFamily.SansSerif`），保证中英文混排基线对齐及多字重层级（Regular / Medium / SemiBold / Bold）自然清晰。

### 2.3 触觉反馈与响应式布局 (`ui/components/`)

- **Edge-to-Edge 全屏沉浸**：`MainActivity` 强制启用 `enableEdgeToEdge` 深色透明系统栏，所有页面通过 `Scaffold` 正确处理 `WindowInsets`。
- **容器感知响应式框架 (`AdaptiveLayoutPrimitives.kt`)**：
  - 不依赖固定像素常量，使用 `BoxWithConstraints` 动态判断当前可用容器宽高。
  - 当 `maxWidth > maxHeight && maxWidth >= 500.dp` 时触发横屏宽容器模式（`AdaptiveInstrumentContainer`），切换为 `LandscapeTwoPane` 左右双栏工作台；竖屏下内容自动居中并限制最大宽度（`600.dp`）以适配平板与折叠屏。
  - 提供跨 API 24–36 安全的 `currentDisplayRotation()` 扩展方法，用于传感器的屏幕方向矩阵重映射。
- **精密触觉反馈 (`HardwareHaptics.kt`)**：在水平仪锁定、刻度步进、按钮触发等关键交互点提供细腻震动回馈。

---

## 3. 总体软件架构

### 3.1 分层设计

应用采用轻量级 **Clean MVVM** 分层架构，避免过度设计，依赖关系单向收敛：

```text
┌────────────────────────────────────────────────────────────────┐
│                     UI Layer (Jetpack Compose)                 │
│  HomeScreen / 15 Tool Screens / Custom Canvas / Adaptive UI    │
│           collectAsStateWithLifecycle() + Event Dispatch       │
└───────────────────────────────┬────────────────────────────────┘
                                │ StateFlow<UiState> / Actions
┌───────────────────────────────▼────────────────────────────────┐
│                  Presentation Layer (ViewModels)               │
│  AndroidViewModel per tool · Sensor/Audio/BLE Lifecycle Guard  │
└───────────────┬───────────────────────────────┬────────────────┘
                │                               │
┌───────────────▼───────────────┐ ┌─────────────▼────────────────┐
│     Hardware & DSP Layer      │ │          Data Layer          │
│ SensorManager / LocationMgr   │ │ DataStore (Calibration /     │
│ AudioRecord / AudioTrack PCM  │ │   Conversion Preferences)    │
│ WifiManager / BLE / CameraX   │ │ Retrofit (Open-Meteo /       │
│ ML Kit / ZXing                │ │   Frankfurter FX)            │
│                               │ │ BleHygrometerRepository      │
└───────────────────────────────┘ └──────────────────────────────┘
```

### 3.2 导航与页面组织 (`ui/navigation/`)

- 单 `Activity` + `Navigation Compose`（`AppNavHost`），以 `AppRoutes.HOME` 为起始目的地。
- `HomeScreen` 通过 5 个分类 Tab 切换展示对应的 3 张工具卡片（共 15 个已完整实现工具），点击卡片以 `launchSingleTop = true` 路由至对应工具页。
- 支持跨工具快捷联动：例如“温度监控”页面可直接跳转至“BLE 蓝牙调试”以连接或监听蓝牙温湿度探头，并通过应用级 `BleHygrometerRepository` 共享解析结果。

### 3.3 配置变更与生命周期安全

- 工具页的传感器采集、麦克风采样、蓝牙扫描及音频合成均与 Compose 生命周期绑定，退出页面立即释放。
- 针对支持横竖屏实时切换的精密仪器（如 `SpiritLevelScreen`），在 `DisposableEffect` 的 `onDispose` 中检测 `activity?.isChangingConfigurations == true`，确保屏幕旋转重建 UI 时不中断传感器流与声学合成管线，彻底消除旋转瞬间的音频爆音或读数跳变。

---

## 4. 五大工作台与核心模块设计

### 4.1 定向工作台 (`NAV · 01`)

- **指南针 (`tools/compass/`)**：融合加速度计与地磁传感器（或旋转矢量）计算方位角，Canvas 绘制精密刻度盘与国际橙指北针，实时监测地磁总场强（μT）与传感器精度等级以提示 8 字校准。
- **高度计与海拔 (`tools/altimeter/`)**：监听 `TYPE_PRESSURE` 气压传感器，按标准大气压公式换算绝对海拔；支持一键归零测相对高差，并通过 `CalibrationPreferences` 持久化用户自定义海平面基准气压（`800.0..1150.0 hPa`，默认 `1013.25 hPa`）。
- **GPS / 北斗星空图 (`tools/gnss/`)**：基于 `LocationManager` 注册 `GnssStatus.Callback`，实时绘制多星系（GPS、北斗 BDS、GLONASS、Galileo、QZSS、IRNSS）极坐标方位/仰角星空图，支持 L1/L5 双频载波识别、载噪比（C/N0）柱状分布及海拔手动修正（`-100..+100 m`）。

### 4.2 测量工作台 (`MSR · 02`)

- **屏幕尺子 (`tools/ruler/`)**：纯黑底色物理测距仪，基于 `DisplayMetrics` 的真实 `xdpi`/`ydpi` 绘制毫米（mm）与英寸（inch）双边刻度；内置标准 ISO/IEC 7810 ID-1 银行卡（85.60 mm × 53.98 mm）物理对齐校准模式，校准缩放系数（`0.75..1.25`）持久化至 DataStore。
- **温度监控 (`tools/temperature/`)**：三源融合热态监测：
  1. 机身/电池温度：监听 `ACTION_BATTERY_CHANGED` 实时提取温度与电压，绘制趋势曲线；
  2. 室外气象：按需获取经纬度并调用 Open-Meteo API 获取当前气温、体感温度与相对湿度；
  3. BLE 蓝牙探头：订阅 `BleHygrometerRepository.latestReading`，实时展示周边已解码的蓝牙温湿度计读数。
- **分贝计 (`tools/decibel/`)**：在 `RECORD_AUDIO` 授权后启动 `AudioRecord` PCM 实时采样，计算 RMS 声压级并转换为分贝值，绘制实时声压波形与 Min/Avg/Max 统计，支持 `-30..+30 dB` 校准偏移持久化。

### 4.3 力学工作台 (`DYN · 03`)

- **水平仪 (`tools/level/`)**：支持平放（360° 圆水准泡 `FLAT_BULLSEYE`）与立放（单轴精密水准管 `VERTICAL_VIAL`）自动切换，结合屏幕方向矩阵重映射适配横竖屏贴边测量；支持 `HOLD` 读数锁定、`ZERO` 相对角度基准（PIN 自定义角度）与米沃奇风格声学引导（详见第 5.1 节）。
- **振动计 (`tools/vibrometer/`)**：优先使用 `TYPE_LINEAR_ACCELERATION`（无硬件时通过高通滤波剥离重力加速度），实时绘制 X/Y/Z 三轴及合加速度振幅波形，记录瞬时峰值与振动等级。
- **磁场探测 (`tools/magnetometer/`)**：监听 `TYPE_MAGNETIC_FIELD` 计算三维磁通量模长 $|\vec{B}| = \sqrt{B_x^2 + B_y^2 + B_z^2}$，实时曲线监测并在接近强磁源/金属物体时触发国际橙视觉与触觉警报。

### 4.4 无线工作台 (`RF · 04`)

- **WiFi 扫描仪 (`tools/wifi/`)**：调用 `WifiManager` 获取周边接入点，按 `2.4 GHz`、`5 GHz`、`6 GHz` 频段分组绘制信道频谱拥挤图与热点列表（SSID、BSSID、频宽、RSSI 信号质量、安全加密方式）。
- **BLE 蓝牙调试 (`tools/ble/`)**：基于 `BluetoothLeScanner` 扫描周边低功耗蓝牙设备，支持按名称/RSSI 过滤、原始广播包（AD Structure）解析、建立 `BluetoothGatt` 连接浏览服务/特征值树并支持读写/Notify；同时在扫描与 GATT 回调中自动将温湿度数据推送至共享仓库（详见第 5.2 节）。
- **经典蓝牙 (`tools/classicbt/`)**：管理已配对设备列表，调用经典蓝牙发现流程扫描周边设备，展示设备类型、绑定状态、链路信息与信号强度。

### 4.5 转换工作台 (`CNV · 05`)

- **码制扫描与转换 (`tools/radix/`)**：集成 CameraX 实时预览与 Google ML Kit Barcode Scanning 自动识别常见一维码/二维码，支持一键复制；同时集成 ZXing Core 支持文本生成多种码制与全屏高对比展示，支持最多 5 条常用码持久化收藏。
- **货币换算 (`tools/currency/`)**：对接 Frankfurter 公开汇率接口（EUR 基准），计算任意币种交叉汇率；支持 4 槽联动自定义、极简自定义数字键盘（`AppleMinimalKeypad`）以及完整离线汇率缓存回退。
- **长度换算 (`tools/length/`)**：覆盖公制（`μm`、`mm`、`cm`、`m`、`km`）、英制（`inch`、`ft`、`yd`、`mi`）及 PCB/精密制造常用单位（`mil`），支持四槽自定义记忆与高精度即时联动换算。

---

## 5. 重点专项技术深潜

### 5.1 水平仪米沃奇声学合成引擎 (`MilwaukeeLevelAudioEngine.kt`)

为实现双手作业盲听找平，水平仪内置了不依赖外部音频文件的实时 DSP 合成引擎，完整复刻 **Milwaukee REDSTICK™ 数字水平尺（说明书 58-14-0575D1 + PINPOINT™ 实测逻辑）**：

- **音频管线**：采用 `AudioTrack`（44.1 kHz / 16-bit PCM / 单声道，`USAGE_MEDIA` + `CONTENT_TYPE_SONIFICATION`，优先开启 `PERFORMANCE_MODE_LOW_LATENCY` 低延迟模式，不支持时平滑回退标准模式），每次 chunk 为 512 采样点（约 11.6 ms）以实现毫秒级节奏响应。
- **并发与线程隔离**：通过单调递增的 `generationCounter` 令牌与 `audioHardwareLock` 串行保护，保证开关切换或快速切页时无并发 `AudioTrack` 竞争、无资源泄漏。
- **压电蜂鸣器音色合成**：采用奇次谐波叠加模拟硬件压电蜂鸣器的干脆质感：
  $$s(\phi) = 0.76\sin(\phi) + 0.20\sin(3\phi) + 0.06\sin(5\phi)$$
  配合 2 ms 快速起音（attack）与 5–6 ms 余弦收尾（release），既保留清脆颗粒感又杜绝 PCM 相位截断爆音。
- **三段式声学状态机**：
  1. **逼近捕获区（`±10°` 以内、公差外）**：
     - `5° ~ 10°`：缓节奏提示短音（周期 `560 ms → 440 ms`，单音 `55 ms`）；
     - `±5°` 以内：节奏产生明显阶跃（跳变至 `280 ms`）并随角度逼近加速至颗粒分明的急促短连响（最快 `105 ms`，约 9.5 Hz，单音 `36 ms`）；
     - **越界变调**：单轴模式下越过 `0°/90°` 两侧音高清晰分离（负侧 `1480 Hz / F#6` vs 正侧 `1760 Hz / A6`；平放径向 `1661.2 Hz / G#6`）。
  2. **瞬间到位锁定（进入 `±0.2°` 公差区）**：
     - 立即切断急促单音（若正在发声仅插入 `16 ms` 干净切口），立刻切换为由低到高的清脆纯四度双音确认声 **“滴-噔”**（`C7 2093.0 Hz` 持续 `70 ms` → `50 ms` 纯静音间隔 → `F7 2793.8 Hz` 持续 `105 ms`），与开启声音时的就绪提示音一致；
     - 冷启动增加 `50 ms` 静音预热（`TRACK_WARMUP_MS`），避免手机功放唤醒截断首音；
     - 界面同步点亮视觉背景辉光：**绿色**表示 `0°/90°` 绝对基准，**蓝色**表示 `ZERO/PIN` 自定义角度。
  3. **持续保持到位**：
     - 避免刺耳持续长鸣，稳定保持在公差内时以 **2000 ms** 周期循环播放“滴-噔”双音；
     - 引入 **`0.35°` 退出迟滞阈值**（`LOCK_EXIT_HYSTERESIS_DEG`），有效吸收手持微抖而不反复误触发。
- **状态更新线程安全**：`SpiritLevelViewModel` 将纯函数评估（`evaluateAudioCue`）放在 `MutableStateFlow.updateAndGet` 内部，将硬件引擎推流（`pushAudioTelemetry`）放在 CAS 外部，彻底规避状态重试引发的重复副作用。

### 5.2 BLE 温湿度协议解码与跨模块桥接 (`BleHygrometerRepository.kt`)

为打通“无线调试”与“环境测量”两个工作台，数据层内置了零后台轮询的内存共享总线与纯 Kotlin 二进制解码器（`BleHygrometerParser`）：

- **支持的广播协议**：
  - `0x181A` Environmental Sensing：**ATC1441**（13 字节大端）与 **PVVX Custom**（15 字节小端）固件广播；
  - `0xFCD2` **BTHome v2**（支持明文 TLV 对象解析与加密帧识别）；
  - `0xFE95` **Xiaomi MiBeacon**（支持温度 `0x1004`、湿度 `0x1006`、电量 `0x100A`、温湿复合 `0x100D` 及已知型号加密提示，并对交替分包做按 MAC 自动合并）；
  - `0xFDCD` **Qingping / ClearGrass** 青萍 TLV 广播。
- **支持的 GATT 特征值**：标准温度 `0x2A6E`、标准湿度 `0x2A6F` 以及小米 LYWSD03MMC 自定义 Notify 特征值（`ebe0ccc1-...`）。

---

## 6. 数据持久化与外部接口设计

### 6.1 本地 DataStore 存储

应用不使用云端数据库，仅通过两个轻量 Preferences DataStore 文件存储设备本地校准值与换算偏好：

| DataStore 名称 | 类名 | 持久化字段与范围 |
| :--- | :--- | :--- |
| `geek_toolbox_calibration` | `CalibrationPreferences` | `ruler_scale_factor` (`0.75..1.25`)<br>`sea_level_pressure_hpa` (`800..1150`)<br>`decibel_offset_db` (`-30..+30`)<br>`gnss_altitude_offset_m` (`-100..+100`) |
| `geek_toolbox_conversion` | `ConversionPreferences` | `barcode_favorites_json`（最多 5 条，Moshi JSON）<br>`currency_rates_json` / `currency_api_date` / `currency_updated_at`<br>`currency_slots`（默认 `JPY,CNY,USD,EUR`）<br>`length_slots`（默认 `mm,cm,m,inch`） |

所有读取流均捕获 `IOException` 并回退至 `emptyPreferences()` 与安全默认值，确保文件损坏时应用不崩溃。

### 6.2 外部只读网络接口 (`data/network/`)

均基于 `Retrofit + OkHttp + Moshi` 构建，带明确连接/读取超时与 `runCatching` 失败封装：

- **Open-Meteo (`https://api.open-meteo.com/v1/forecast`)**：超时 8s，按设备当前经纬度拉取 `temperature_2m`、`apparent_temperature`、`relative_humidity_2m`。
- **Frankfurter (`https://api.frankfurter.app/latest?from=EUR`)**：超时 10s，获取欧洲央行参考汇率并写入本地缓存，断网时自动降级展示缓存数据与更新日期。

---

## 7. 权限策略与隐私合规

- **硬件特性非强制**：`AndroidManifest.xml` 中相机、麦克风、GPS、Wi-Fi、蓝牙与 BLE 均声明 `android:required="false"`，保证平板及部分裁剪硬件设备可正常安装。
- **Android 12+ 蓝牙权限细分**：`BLUETOOTH` / `BLUETOOTH_ADMIN` 限定 `maxSdkVersion="30"`；Android 12+ 使用 `BLUETOOTH_SCAN`（声明 `neverForLocation` 标记）与 `BLUETOOTH_CONNECT`。
- **零侵入运行时请求**：所有危险权限均在 Compose 层使用 `ActivityResultContracts.RequestPermission` / `RequestMultiplePermissions` 按需触发；拒绝后展示清晰引导而不阻断其他工具。

---

## 8. 测试与质量保障

项目采用快速、无需模拟器的本地 JVM 测试体系（JUnit 4 + Robolectric）：

- **`MilwaukeeLevelAudioEngineTest.kt`**：验证水平仪声学引擎的关键数学与时序契约：
  - 确认“滴-噔”双音包络的两个独立波峰、中间 50 ms 纯静音断口及音高递增关系（`2093 Hz → 2793.8 Hz`）；
  - 验证 `±5°` 边界处的节奏明显阶跃与极近目标时的可分辨急促短响（`100..125 ms`）；
  - 验证越过 `0°/90°` 时的音高切换及 `2000 ms` 到位循环周期。
- **`ExampleRobolectricTest.kt` / `ExampleUnitTest.kt`**：基础 JVM 与组件回归验证入口。

构建与验证命令：
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
