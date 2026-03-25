package com.mentra.core.dashboard

import android.content.Context
import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import com.mentra.core.dashboard.providers.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * Aggregates data from all dashboard providers into a single DashboardData object.
 * Handles which widget is currently active on the right column.
 */
class DashboardDataProvider(private val context: Context) {

    private val calendarProvider = CalendarDataProvider(context)
    private val nowPlayingProvider = NowPlayingProvider(context)
    private val weatherProvider = WeatherProvider()
    private val stocksProvider = StocksProvider()
    private val newsProvider = NewsProvider()

    private var activeWidgetIndex = 0
    private var enabledWidgets: List<WidgetType> = listOf(WidgetType.WEATHER, WidgetType.STOCKS, WidgetType.NEWS)

    fun collectData(): DashboardData {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEE MMM d", Locale.ENGLISH)
        val now = Date()

        val batteryPercent = getBatteryPercent()
        val nextEvent = calendarProvider.getNextEventFormatted()
        val nowPlaying = nowPlayingProvider.getNowPlaying()

        refreshEnabledWidgets()
        val widget = buildActiveWidget()

        return DashboardData(
            time = timeFormat.format(now),
            date = dateFormat.format(now),
            batteryPercent = batteryPercent,
            nextEvent = nextEvent,
            nowPlaying = nowPlaying,
            activeWidget = widget
        )
    }

    fun cycleWidgetForward() {
        if (enabledWidgets.isEmpty()) return
        activeWidgetIndex = (activeWidgetIndex + 1) % enabledWidgets.size
    }

    fun cycleWidgetBackward() {
        if (enabledWidgets.isEmpty()) return
        activeWidgetIndex = if (activeWidgetIndex > 0) activeWidgetIndex - 1 else enabledWidgets.size - 1
    }

    fun getActiveWidgetType(): WidgetType? {
        if (enabledWidgets.isEmpty()) return null
        return enabledWidgets[activeWidgetIndex % enabledWidgets.size]
    }

    private fun buildActiveWidget(): WidgetData? {
        val type = getActiveWidgetType() ?: return null
        return when (type) {
            WidgetType.WEATHER -> buildWeatherWidget()
            WidgetType.STOCKS -> buildStocksWidget()
            WidgetType.NEWS -> buildNewsWidget()
            WidgetType.NOTES -> buildNotesWidget()
        }
    }

    private fun buildWeatherWidget(): WidgetData {
        val coords = getWeatherCoords()
        val cityName = getWeatherCityName()
        val weather = weatherProvider.getWeather(coords.first, coords.second)
        val lines = if (weather != null) {
            weatherProvider.formatForDisplay(weather, cityName)
        } else {
            listOf("Loading...")
        }
        return WidgetData(WidgetType.WEATHER, "\u2600 Weather", lines)
    }

    private fun buildStocksWidget(): WidgetData {
        val tickers = getStockTickers()
        if (tickers.isEmpty()) {
            return WidgetData(WidgetType.STOCKS, "\uD83D\uDCC8 Stocks", listOf("No tickers configured"))
        }
        val quotes = stocksProvider.getQuotes(tickers)
        val lines = stocksProvider.formatForDisplay(quotes)
        return WidgetData(WidgetType.STOCKS, "\uD83D\uDCC8 Stocks", lines)
    }

    private fun buildNewsWidget(): WidgetData {
        val headlines = newsProvider.getHeadlines(4)
        val lines = if (headlines.isNotEmpty()) {
            newsProvider.formatForDisplay(headlines)
        } else {
            listOf("Loading headlines...")
        }
        return WidgetData(WidgetType.NEWS, "\uD83D\uDCF0 News", lines)
    }

    private fun buildNotesWidget(): WidgetData {
        return WidgetData(WidgetType.NOTES, "\uD83D\uDCDD Notes", listOf("No notes yet"))
    }

    @Suppress("UNCHECKED_CAST")
    private fun refreshEnabledWidgets() {
        val stored = GlassesStore.get("core", "dashboard_widgets")
        if (stored is List<*>) {
            val widgetNames = stored.filterIsInstance<String>()
            if (widgetNames.isNotEmpty()) {
                enabledWidgets = widgetNames.mapNotNull { name ->
                    try { WidgetType.valueOf(name.uppercase()) } catch (_: Exception) { null }
                }
                if (enabledWidgets.isNotEmpty()) return
            }
        }
        enabledWidgets = listOf(WidgetType.WEATHER, WidgetType.STOCKS, WidgetType.NEWS)
    }

    @Suppress("UNCHECKED_CAST")
    private fun getStockTickers(): List<String> {
        val stored = GlassesStore.get("core", "dashboard_stock_tickers")
        if (stored is List<*>) {
            return stored.filterIsInstance<String>()
        }
        return emptyList()
    }

    private fun getWeatherCoords(): Pair<Double, Double> {
        val lat = (GlassesStore.get("core", "dashboard_weather_lat") as? Number)?.toDouble() ?: 32.0853
        val lon = (GlassesStore.get("core", "dashboard_weather_lon") as? Number)?.toDouble() ?: 34.7818
        return Pair(lat, lon)
    }

    private fun getWeatherCityName(): String {
        return (GlassesStore.get("core", "dashboard_weather_city") as? String) ?: "Tel Aviv"
    }

    private fun getBatteryPercent(): Int {
        return (GlassesStore.get("glasses", "battery") as? Number)?.toInt() ?: 0
    }
}
