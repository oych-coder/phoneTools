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

data class OpenMeteoResponse(
    @Json(name = "current")
    val current: OpenMeteoCurrent?
)

data class OpenMeteoCurrent(
    @Json(name = "temperature_2m")
    val temperatureCelsius: Float?,
    @Json(name = "apparent_temperature")
    val apparentTemperatureCelsius: Float?,
    @Json(name = "relative_humidity_2m")
    val relativeHumidityPercent: Int?
)

data class OutdoorWeatherSnapshot(
    val temperatureCelsius: Float,
    val apparentTemperatureCelsius: Float,
    val relativeHumidityPercent: Int
)

interface OpenMeteoApi {
    @GET("v1/forecast")
    suspend fun getCurrentWeather(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") currentFields: String = "temperature_2m,apparent_temperature,relative_humidity_2m",
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoResponse
}

object OpenMeteoRepository {
    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
    }

    private val api: OpenMeteoApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenMeteoApi::class.java)
    }

    suspend fun fetchOutdoorWeather(latitude: Double, longitude: Double): Result<OutdoorWeatherSnapshot> {
        return runCatching {
            val response = api.getCurrentWeather(latitude = latitude, longitude = longitude)
            val temp = response.current?.temperatureCelsius
                ?: error("气象数据缺少温度字段")
            val apparentTemp = response.current.apparentTemperatureCelsius ?: temp
            val humidity = response.current.relativeHumidityPercent ?: 0
            OutdoorWeatherSnapshot(
                temperatureCelsius = temp,
                apparentTemperatureCelsius = apparentTemp,
                relativeHumidityPercent = humidity
            )
        }
    }
}
