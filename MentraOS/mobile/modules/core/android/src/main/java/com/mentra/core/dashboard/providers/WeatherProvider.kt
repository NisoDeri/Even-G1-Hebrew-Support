package com.mentra.core.dashboard.providers

import com.mentra.core.Bridge
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

/**
 * Fetches weather data from the Open-Meteo API.
 * Completely free, no API key required.
 * https://open-meteo.com/
 *
 * Caches results for 30 minutes to avoid excessive requests.
 */
class WeatherProvider {

    data class WeatherData(
        val temperatureCelsius: Double,
        val weatherCode: Int,
        val description: String,
        val isDay: Boolean
    )

    private val cached = AtomicReference<Pair<Long, WeatherData>?>(null)
    private val CACHE_DURATION_MS = 30 * 60 * 1000L

    fun getWeather(latitude: Double, longitude: Double): WeatherData? {
        val now = System.currentTimeMillis()
        val cache = cached.get()
        if (cache != null && (now - cache.first) < CACHE_DURATION_MS) {
            return cache.second
        }

        return try {
            val data = fetchWeather(latitude, longitude)
            if (data != null) {
                cached.set(Pair(now, data))
            }
            data
        } catch (e: Exception) {
            Bridge.log("WeatherProvider: Error fetching weather: ${e.message}")
            cache?.second
        }
    }

    fun formatForDisplay(data: WeatherData, cityName: String): List<String> {
        val tempStr = "${data.temperatureCelsius.toInt()}\u00B0C"
        return listOf(
            "$cityName $tempStr",
            data.description
        )
    }

    private fun fetchWeather(lat: Double, lon: Double): WeatherData? {
        val urlStr = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,is_day" +
            "&timezone=auto"

        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 10000
        conn.readTimeout = 10000

        return try {
            if (conn.responseCode != 200) {
                Bridge.log("WeatherProvider: HTTP ${conn.responseCode}")
                return null
            }

            val reader = BufferedReader(InputStreamReader(conn.inputStream))
            val response = reader.readText()
            reader.close()

            val json = JSONObject(response)
            val current = json.getJSONObject("current")
            val temp = current.getDouble("temperature_2m")
            val code = current.getInt("weather_code")
            val isDay = current.getInt("is_day") == 1

            WeatherData(
                temperatureCelsius = temp,
                weatherCode = code,
                description = weatherCodeToDescription(code),
                isDay = isDay
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun weatherCodeToDescription(code: Int): String {
        return when (code) {
            0 -> "Clear sky"
            1 -> "Mainly clear"
            2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Fog"
            51, 53, 55 -> "Drizzle"
            61, 63, 65 -> "Rain"
            66, 67 -> "Freezing rain"
            71, 73, 75 -> "Snow"
            77 -> "Snow grains"
            80, 81, 82 -> "Rain showers"
            85, 86 -> "Snow showers"
            95 -> "Thunderstorm"
            96, 99 -> "Thunderstorm + hail"
            else -> "Unknown"
        }
    }
}
