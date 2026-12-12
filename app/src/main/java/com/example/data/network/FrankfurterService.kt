package com.example.data.network

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class FrankfurterLatestResponse(
    @Json(name = "amount")
    val amount: Double? = 1.0,
    @Json(name = "base")
    val base: String? = "EUR",
    @Json(name = "date")
    val date: String? = null,
    @Json(name = "rates")
    val rates: Map<String, Double>? = null
)

data class ExchangeRateSnapshot(
    val base: String,
    val apiDate: String,
    val ratesFromEur: Map<String, Double>,
    val fetchedAtMillis: Long
)

interface FrankfurterApi {
    @GET("latest")
    suspend fun getLatestRates(
        @Query("from") baseCurrency: String = "EUR"
    ): FrankfurterLatestResponse
}

object FrankfurterRepository {
    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
    }

    private val api: FrankfurterApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.frankfurter.app/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FrankfurterApi::class.java)
    }

    suspend fun fetchLatestEurRates(): Result<ExchangeRateSnapshot> {
        return runCatching {
            val response = api.getLatestRates(baseCurrency = "EUR")
            val rawRates = response.rates
            if (rawRates.isNullOrEmpty()) {
                error("汇率接口返回为空")
            }
            val mergedRates = LinkedHashMap<String, Double>(rawRates.size + 1)
            mergedRates["EUR"] = 1.0
            rawRates.forEach { (code, rate) ->
                if (rate > 0.0) {
                    mergedRates[code.uppercase()] = rate
                }
            }
            ExchangeRateSnapshot(
                base = response.base ?: "EUR",
                apiDate = response.date ?: "",
                ratesFromEur = mergedRates,
                fetchedAtMillis = System.currentTimeMillis()
            )
        }
    }
}
