package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.conversionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "geek_toolbox_conversion"
)

data class BarcodeFavoriteRecord(
    val id: String,
    val content: String,
    val formatName: String,
    val savedAtMillis: Long
)

data class CachedExchangeRates(
    val ratesFromEur: Map<String, Double>,
    val apiDate: String,
    val updatedAtMillis: Long
)

class ConversionPreferences(private val context: Context) {

    companion object {
        const val MAX_BARCODE_FAVORITES = 5

        private val KEY_BARCODE_FAVORITES_JSON = stringPreferencesKey("barcode_favorites_json")
        private val KEY_CURRENCY_RATES_JSON = stringPreferencesKey("currency_rates_json")
        private val KEY_CURRENCY_API_DATE = stringPreferencesKey("currency_api_date")
        private val KEY_CURRENCY_UPDATED_AT = longPreferencesKey("currency_updated_at")
        private val KEY_CURRENCY_SLOTS = stringPreferencesKey("currency_slots")
        private val KEY_LENGTH_SLOTS = stringPreferencesKey("length_slots")

        val DEFAULT_CURRENCY_SLOTS = listOf("JPY", "CNY", "USD", "EUR")
        val DEFAULT_LENGTH_SLOTS = listOf("mm", "cm", "m", "inch")
    }

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val favoriteListAdapter = moshi.adapter<List<BarcodeFavoriteRecord>>(
        Types.newParameterizedType(List::class.java, BarcodeFavoriteRecord::class.java)
    )

    private val ratesMapAdapter = moshi.adapter<Map<String, Double>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Double::class.javaObjectType)
    )

    private val safeDataFlow: Flow<Preferences> = context.conversionDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    val barcodeFavoritesFlow: Flow<List<BarcodeFavoriteRecord>> = safeDataFlow.map { prefs ->
        val json = prefs[KEY_BARCODE_FAVORITES_JSON] ?: return@map emptyList()
        runCatching { favoriteListAdapter.fromJson(json).orEmpty() }
            .getOrDefault(emptyList())
            .take(MAX_BARCODE_FAVORITES)
    }

    val cachedExchangeRatesFlow: Flow<CachedExchangeRates?> = safeDataFlow.map { prefs ->
        val json = prefs[KEY_CURRENCY_RATES_JSON] ?: return@map null
        val parsed = runCatching { ratesMapAdapter.fromJson(json) }.getOrNull()
        if (parsed.isNullOrEmpty()) {
            null
        } else {
            CachedExchangeRates(
                ratesFromEur = parsed,
                apiDate = prefs[KEY_CURRENCY_API_DATE].orEmpty(),
                updatedAtMillis = prefs[KEY_CURRENCY_UPDATED_AT] ?: 0L
            )
        }
    }

    val currencySlotsFlow: Flow<List<String>> = safeDataFlow.map { prefs ->
        val raw = prefs[KEY_CURRENCY_SLOTS]
        val parsed = raw?.split(",")?.map { it.trim().uppercase() }?.filter { it.isNotEmpty() }
        if (parsed != null && parsed.size == 4 && parsed.distinct().size == 4) {
            parsed
        } else {
            DEFAULT_CURRENCY_SLOTS
        }
    }

    val lengthSlotsFlow: Flow<List<String>> = safeDataFlow.map { prefs ->
        val raw = prefs[KEY_LENGTH_SLOTS]
        val parsed = raw?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
        if (parsed != null && parsed.size == 4 && parsed.distinct().size == 4) {
            parsed
        } else {
            DEFAULT_LENGTH_SLOTS
        }
    }

    suspend fun saveBarcodeFavorites(records: List<BarcodeFavoriteRecord>) {
        val trimmed = records.take(MAX_BARCODE_FAVORITES)
        val json = favoriteListAdapter.toJson(trimmed)
        context.conversionDataStore.edit { prefs ->
            prefs[KEY_BARCODE_FAVORITES_JSON] = json
        }
    }

    suspend fun saveCachedExchangeRates(
        ratesFromEur: Map<String, Double>,
        apiDate: String,
        updatedAtMillis: Long
    ) {
        val json = ratesMapAdapter.toJson(ratesFromEur)
        context.conversionDataStore.edit { prefs ->
            prefs[KEY_CURRENCY_RATES_JSON] = json
            prefs[KEY_CURRENCY_API_DATE] = apiDate
            prefs[KEY_CURRENCY_UPDATED_AT] = updatedAtMillis
        }
    }

    suspend fun saveCurrencySlots(codes: List<String>) {
        if (codes.size != 4) return
        context.conversionDataStore.edit { prefs ->
            prefs[KEY_CURRENCY_SLOTS] = codes.joinToString(",")
        }
    }

    suspend fun saveLengthSlots(codes: List<String>) {
        if (codes.size != 4) return
        context.conversionDataStore.edit { prefs ->
            prefs[KEY_LENGTH_SLOTS] = codes.joinToString(",")
        }
    }
}
