package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.calibrationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "geek_toolbox_calibration"
)

class CalibrationPreferences(private val context: Context) {

    companion object {
        private val KEY_RULER_SCALE_FACTOR = floatPreferencesKey("ruler_scale_factor")
        private val KEY_SEA_LEVEL_PRESSURE_HPA = floatPreferencesKey("sea_level_pressure_hpa")
        private val KEY_DECIBEL_OFFSET_DB = floatPreferencesKey("decibel_offset_db")
        private val KEY_GNSS_ALTITUDE_OFFSET_M = floatPreferencesKey("gnss_altitude_offset_m")

        const val DEFAULT_RULER_SCALE_FACTOR = 1.0f
        const val MIN_RULER_SCALE_FACTOR = 0.75f
        const val MAX_RULER_SCALE_FACTOR = 1.25f

        const val DEFAULT_SEA_LEVEL_PRESSURE_HPA = 1013.25f
        const val MIN_SEA_LEVEL_PRESSURE_HPA = 800.0f
        const val MAX_SEA_LEVEL_PRESSURE_HPA = 1150.0f

        const val DEFAULT_DECIBEL_OFFSET_DB = 0.0f
        const val MIN_DECIBEL_OFFSET_DB = -30.0f
        const val MAX_DECIBEL_OFFSET_DB = 30.0f

        const val DEFAULT_GNSS_ALTITUDE_OFFSET_M = 0.0f
        const val MIN_GNSS_ALTITUDE_OFFSET_M = -100.0f
        const val MAX_GNSS_ALTITUDE_OFFSET_M = 100.0f
    }

    private val safeDataFlow: Flow<Preferences> = context.calibrationDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    val rulerScaleFactorFlow: Flow<Float> = safeDataFlow.map { prefs ->
        (prefs[KEY_RULER_SCALE_FACTOR] ?: DEFAULT_RULER_SCALE_FACTOR)
            .coerceIn(MIN_RULER_SCALE_FACTOR, MAX_RULER_SCALE_FACTOR)
    }

    val seaLevelPressureFlow: Flow<Float> = safeDataFlow.map { prefs ->
        (prefs[KEY_SEA_LEVEL_PRESSURE_HPA] ?: DEFAULT_SEA_LEVEL_PRESSURE_HPA)
            .coerceIn(MIN_SEA_LEVEL_PRESSURE_HPA, MAX_SEA_LEVEL_PRESSURE_HPA)
    }

    val decibelOffsetDbFlow: Flow<Float> = safeDataFlow.map { prefs ->
        (prefs[KEY_DECIBEL_OFFSET_DB] ?: DEFAULT_DECIBEL_OFFSET_DB)
            .coerceIn(MIN_DECIBEL_OFFSET_DB, MAX_DECIBEL_OFFSET_DB)
    }

    val gnssAltitudeOffsetMetersFlow: Flow<Float> = safeDataFlow.map { prefs ->
        (prefs[KEY_GNSS_ALTITUDE_OFFSET_M] ?: DEFAULT_GNSS_ALTITUDE_OFFSET_M)
            .coerceIn(MIN_GNSS_ALTITUDE_OFFSET_M, MAX_GNSS_ALTITUDE_OFFSET_M)
    }

    suspend fun saveRulerScaleFactor(factor: Float) {
        val clamped = factor.coerceIn(MIN_RULER_SCALE_FACTOR, MAX_RULER_SCALE_FACTOR)
        context.calibrationDataStore.edit { prefs ->
            prefs[KEY_RULER_SCALE_FACTOR] = clamped
        }
    }

    suspend fun saveSeaLevelPressure(pressureHpa: Float) {
        val clamped = pressureHpa.coerceIn(MIN_SEA_LEVEL_PRESSURE_HPA, MAX_SEA_LEVEL_PRESSURE_HPA)
        context.calibrationDataStore.edit { prefs ->
            prefs[KEY_SEA_LEVEL_PRESSURE_HPA] = clamped
        }
    }

    suspend fun saveDecibelOffsetDb(offsetDb: Float) {
        val clamped = offsetDb.coerceIn(MIN_DECIBEL_OFFSET_DB, MAX_DECIBEL_OFFSET_DB)
        context.calibrationDataStore.edit { prefs ->
            prefs[KEY_DECIBEL_OFFSET_DB] = clamped
        }
    }

    suspend fun saveGnssAltitudeOffsetMeters(offsetMeters: Float) {
        val clamped = offsetMeters.coerceIn(MIN_GNSS_ALTITUDE_OFFSET_M, MAX_GNSS_ALTITUDE_OFFSET_M)
        context.calibrationDataStore.edit { prefs ->
            prefs[KEY_GNSS_ALTITUDE_OFFSET_M] = clamped
        }
    }
}
