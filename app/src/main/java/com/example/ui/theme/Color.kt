package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Precision Dark Instrument Atmospheric Base (Deep Charcoal Obsidian + Layered Graphite)
val PureBlack = Color(0xFF000000)                 // Reserved strictly for physical Ruler & Barcode fullscreen contrast
val OledBlack = Color(0xFF080A0F)                 // Primary deep charcoal instrument canvas
val CanvasAmbientGlow = Color(0xFF141E30)         // Subtle cool top ambient radial glow
val SurfaceRecessed = Color(0xFF0B0E15)           // Recessed chart wells, tracks & inner instrument cavities
val SurfaceCard = Color(0xFF13161E)               // Primary instrument card surface
val SurfaceSheet = Color(0xFF151923)              // Elevated modal bottom sheets & dialogs
val SurfaceControl = Color(0xFF1D222E)            // Interactive controls, pills & secondary buttons
val SurfaceBorder = Color(0xFF252B3A)             // Crisp 0.8dp metallic hairline card border
val SurfaceBorderHighlight = Color(0xFF333B4F)    // Subtle top sheen / active neutral hairline
val SurfaceDivider = Color(0xFF293040)            // Hairline separators & gauge rings

// Strictly Controlled Core Functional Accents
val PrecisionBlue = Color(0xFF0A84FF)
val PrecisionBlueContainer = Color(0xFF0E2544)
val OnPrecisionBlue = Color(0xFFFFFFFF)

// Reserved strictly for Compass North Pointer & Critical/Threshold Warnings
val InternationalOrange = Color(0xFFFF5E1A)
val InternationalOrangeContainer = Color(0xFF34160A)

// Reserved strictly for Spirit Level 0.0° / 90.0° Exact Lock State
val PrecisionGreen = Color(0xFF30D158)
val PrecisionGreenContainer = Color(0xFF0C2E18)

// Restrained 5-Category Instrument Accents (Home Dashboard & Tab Identity)
val CategoryOrientationAccent = Color(0xFF0A84FF) // Precision Blue
val CategoryMeasurementAccent = Color(0xFF32ADE6) // Cool Instrument Cyan
val CategoryMechanicsAccent = Color(0xFFFF8A3D)   // Warm Mechanical Amber (distinct from warning orange)
val CategoryWirelessAccent = Color(0xFF6B85EE)    // RF Signal Indigo
val CategoryConversionAccent = Color(0xFF2EC4B6)  // Precision Teal-Mint (preserves PrecisionGreen for level lock)

// Muted Low-Saturation Professional Chart Palette (Max 4 Data Series for Multi-Channel / GNSS)
val ChartSeriesSteelBlue = Color(0xFF5E8AB4)
val ChartSeriesMistTeal = Color(0xFF569A96)
val ChartSeriesMutedSand = Color(0xFFC0A472)
val ChartSeriesSlateViolet = Color(0xFF9687B3)

// WCAG AA Compliant Neutral Instrument Typography
val TextPureWhite = Color(0xFFF5F7FA)             // Soft crisp instrument white (>17:1 on canvas)
val TextNeutralGray = Color(0xFFA0A6B4)           // High-legibility secondary label (~7.4:1 on card)
val TextMutedGray = Color(0xFF7E8698)             // WCAG AA compliant tertiary/meta text (~4.7:1 on card)
