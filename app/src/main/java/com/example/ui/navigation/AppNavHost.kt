package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.tools.altimeter.AltimeterScreen
import com.example.ui.tools.altimeter.AltimeterViewModel
import com.example.ui.tools.ble.BleScreen
import com.example.ui.tools.ble.BleViewModel
import com.example.ui.tools.classicbt.ClassicBtScreen
import com.example.ui.tools.classicbt.ClassicBtViewModel
import com.example.ui.tools.compass.CompassScreen
import com.example.ui.tools.compass.CompassViewModel
import com.example.ui.tools.currency.CurrencyConverterScreen
import com.example.ui.tools.currency.CurrencyConverterViewModel
import com.example.ui.tools.decibel.DecibelScreen
import com.example.ui.tools.decibel.DecibelViewModel
import com.example.ui.tools.gnss.GnssScreen
import com.example.ui.tools.gnss.GnssViewModel
import com.example.ui.tools.length.LengthConverterScreen
import com.example.ui.tools.length.LengthConverterViewModel
import com.example.ui.tools.level.SpiritLevelScreen
import com.example.ui.tools.level.SpiritLevelViewModel
import com.example.ui.tools.magnetometer.MagnetometerScreen
import com.example.ui.tools.magnetometer.MagnetometerViewModel
import com.example.ui.tools.radix.BarcodeViewModel
import com.example.ui.tools.radix.RadixConverterScreen
import com.example.ui.tools.ruler.RulerScreen
import com.example.ui.tools.ruler.RulerViewModel
import com.example.ui.tools.temperature.TemperatureScreen
import com.example.ui.tools.temperature.TemperatureViewModel
import com.example.ui.tools.vibrometer.VibrometerScreen
import com.example.ui.tools.vibrometer.VibrometerViewModel
import com.example.ui.tools.wifi.WifiScreen
import com.example.ui.tools.wifi.WifiViewModel

@Composable
fun AppNavHost(
    navController: NavHostController = rememberNavController()
) {
    val homeViewModel: HomeViewModel = viewModel()

    val navigateBack: () -> Unit = {
        navController.popBackStack()
    }

    NavHost(
        navController = navController,
        startDestination = AppRoutes.HOME
    ) {
        composable(route = AppRoutes.HOME) {
            HomeScreen(
                viewModel = homeViewModel,
                onToolSelected = { tool ->
                    navController.navigate(tool.route) {
                        launchSingleTop = true
                    }
                }
            )
        }

        // Tab 1: 定向
        composable(route = AppRoutes.COMPASS) {
            val compassViewModel: CompassViewModel = viewModel()
            CompassScreen(
                viewModel = compassViewModel,
                onNavigateBack = navigateBack
            )
        }

        composable(route = AppRoutes.ALTIMETER) {
            val altimeterViewModel: AltimeterViewModel = viewModel()
            AltimeterScreen(
                viewModel = altimeterViewModel,
                onNavigateBack = navigateBack
            )
        }

        composable(route = AppRoutes.GNSS) {
            val gnssViewModel: GnssViewModel = viewModel()
            GnssScreen(
                viewModel = gnssViewModel,
                onNavigateBack = navigateBack
            )
        }

        // Tab 2: 测量
        composable(route = AppRoutes.RULER) {
            val rulerViewModel: RulerViewModel = viewModel()
            RulerScreen(
                viewModel = rulerViewModel,
                onNavigateBack = navigateBack
            )
        }

        composable(route = AppRoutes.TEMPERATURE) {
            val temperatureViewModel: TemperatureViewModel = viewModel()
            TemperatureScreen(
                viewModel = temperatureViewModel,
                onNavigateBack = navigateBack,
                onNavigateToBle = {
                    navController.navigate(AppRoutes.BLE) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(route = AppRoutes.DECIBEL) {
            val decibelViewModel: DecibelViewModel = viewModel()
            DecibelScreen(
                viewModel = decibelViewModel,
                onNavigateBack = navigateBack
            )
        }

        // Tab 3: 力学
        composable(route = AppRoutes.SPIRIT_LEVEL) {
            val spiritLevelViewModel: SpiritLevelViewModel = viewModel()
            SpiritLevelScreen(
                viewModel = spiritLevelViewModel,
                onNavigateBack = navigateBack
            )
        }

        composable(route = AppRoutes.VIBROMETER) {
            val vibrometerViewModel: VibrometerViewModel = viewModel()
            VibrometerScreen(
                viewModel = vibrometerViewModel,
                onNavigateBack = navigateBack
            )
        }

        composable(route = AppRoutes.MAGNETOMETER) {
            val magnetometerViewModel: MagnetometerViewModel = viewModel()
            MagnetometerScreen(
                viewModel = magnetometerViewModel,
                onNavigateBack = navigateBack
            )
        }

        // Tab 4: 无线
        composable(route = AppRoutes.WIFI) {
            val wifiViewModel: WifiViewModel = viewModel()
            WifiScreen(
                viewModel = wifiViewModel,
                onNavigateBack = navigateBack
            )
        }

        composable(route = AppRoutes.BLE) {
            val bleViewModel: BleViewModel = viewModel()
            BleScreen(
                viewModel = bleViewModel,
                onNavigateBack = navigateBack
            )
        }

        composable(route = AppRoutes.CLASSIC_BT) {
            val classicBtViewModel: ClassicBtViewModel = viewModel()
            ClassicBtScreen(
                viewModel = classicBtViewModel,
                onNavigateBack = navigateBack
            )
        }

        // Tab 5: 转换
        composable(route = AppRoutes.RADIX_CONVERTER) {
            val barcodeViewModel: BarcodeViewModel = viewModel()
            RadixConverterScreen(
                onNavigateBack = navigateBack,
                viewModel = barcodeViewModel
            )
        }

        composable(route = AppRoutes.CURRENCY_CONVERTER) {
            val currencyViewModel: CurrencyConverterViewModel = viewModel()
            CurrencyConverterScreen(
                onNavigateBack = navigateBack,
                viewModel = currencyViewModel
            )
        }

        composable(route = AppRoutes.LENGTH_CONVERTER) {
            val lengthViewModel: LengthConverterViewModel = viewModel()
            LengthConverterScreen(
                onNavigateBack = navigateBack,
                viewModel = lengthViewModel
            )
        }
    }
}
