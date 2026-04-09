package com.mentra.core.dashboard

import android.content.Context
import android.text.format.DateFormat
import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import com.mentra.core.dashboard.providers.*
import java.text.SimpleDateFormat
import java.util.*

class DashboardDataProvider(private val context: Context) {

    private val calendarProvider = CalendarDataProvider(context)
    private val nowPlayingProvider = NowPlayingProvider(context)
    private val weatherProvider = WeatherProvider()
    private val stocksProvider = StocksProvider()
    private val newsProvider = NewsProvider()
    private val healthProvider = HealthProvider(context)

    private var activeWidgetIndex = 0
    private var enabledWidgets: List<WidgetType> = listOf(WidgetType.HEALTH, WidgetType.STOCKS, WidgetType.NEWS, WidgetType.NOTES)

    private var newsItemIndex = 0

    fun collectData(): DashboardData {
        val is24h = DateFormat.is24HourFormat(context)
        val timeFormat = SimpleDateFormat(if (is24h) "HH:mm" else "h:mm a", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEE, MMM d", Locale.ENGLISH)
        val now = Date()

        val batteryPercent = getBatteryPercent()
        val nextEvent = calendarProvider.getNextEventFormatted()
        val nowPlaying = nowPlayingProvider.getNowPlaying()

        val coords = getWeatherCoords()
        val weather = weatherProvider.getWeather(coords.first, coords.second)
        val weatherCode = weather?.weatherCode ?: -1
        val weatherTemp = weather?.let { "${it.temperatureCelsius.toInt()}\u00B0" }

        refreshEnabledWidgets()
        val widget = buildActiveWidget()

        return DashboardData(
            time = timeFormat.format(now),
            date = dateFormat.format(now),
            batteryPercent = batteryPercent,
            weatherCode = weatherCode,
            weatherTemp = weatherTemp,
            nextEvent = nextEvent,
            nowPlaying = nowPlaying,
            activeWidget = widget
        )
    }

    fun cycleWidgetForward() {
        if (enabledWidgets.isEmpty()) return
        activeWidgetIndex = (activeWidgetIndex + 1) % enabledWidgets.size
        newsItemIndex = 0
    }

    fun cycleWidgetBackward() {
        if (enabledWidgets.isEmpty()) return
        activeWidgetIndex = if (activeWidgetIndex > 0) activeWidgetIndex - 1 else enabledWidgets.size - 1
        newsItemIndex = 0
    }

    fun cycleNewsItem() {
        newsItemIndex++
    }

    fun getActiveWidgetType(): WidgetType? {
        if (enabledWidgets.isEmpty()) return null
        return enabledWidgets[activeWidgetIndex % enabledWidgets.size]
    }

    private fun buildActiveWidget(): WidgetData? {
        val type = getActiveWidgetType() ?: return null
        return when (type) {
            WidgetType.STOCKS -> buildStocksWidget()
            WidgetType.NEWS -> buildNewsWidget()
            WidgetType.NOTES -> buildNotesWidget()
            WidgetType.HEALTH -> buildHealthWidget()
        }
    }

    private fun buildStocksWidget(): WidgetData {
        val tickers = getStockTickers()
        if (tickers.isEmpty()) {
            return WidgetData(WidgetType.STOCKS, "Stocks", listOf("No tickers set"))
        }
        val quotes = stocksProvider.getQuotes(tickers)
        val lines = stocksProvider.formatForDisplay(quotes)
        return WidgetData(WidgetType.STOCKS, "Stocks", lines)
    }

    private fun buildNewsWidget(): WidgetData {
        val headlines = newsProvider.getHeadlines(8)
        if (headlines.isEmpty()) {
            return WidgetData(WidgetType.NEWS, "News", listOf("Loading..."))
        }
        val safeIdx = newsItemIndex % headlines.size
        val lines = newsProvider.formatForDisplay(headlines.drop(safeIdx).take(4))
        return WidgetData(WidgetType.NEWS, "News", lines)
    }

    private fun buildNotesWidget(): WidgetData {
        return WidgetData(WidgetType.NOTES, "Notes", listOf("No notes yet"))
    }

    private fun buildHealthWidget(): WidgetData {
        val data = healthProvider.getHealthData()
        val lines = if (data != null) {
            healthProvider.formatForDisplay(data)
        } else if (!healthProvider.isHealthConnectAvailable()) {
            listOf("Health Connect", "not installed")
        } else {
            listOf("Grant health", "perms in settings")
        }
        return WidgetData(WidgetType.HEALTH, "Health", lines)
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
        enabledWidgets = listOf(WidgetType.HEALTH, WidgetType.STOCKS, WidgetType.NEWS, WidgetType.NOTES)
    }

    @Suppress("UNCHECKED_CAST")
    private fun getStockTickers(): List<String> {
        val stored = GlassesStore.get("core", "dashboard_stock_tickers")
        if (stored is List<*>) {
            val tickers = stored.filterIsInstance<String>()
            if (tickers.isNotEmpty()) return tickers
        }
        return listOf("NVDA", "GOOGL")
    }

    private fun getWeatherCoords(): Pair<Double, Double> {
        val lat = (GlassesStore.get("core", "dashboard_weather_lat") as? Number)?.toDouble() ?: 32.8093
        val lon = (GlassesStore.get("core", "dashboard_weather_lon") as? Number)?.toDouble() ?: 35.1063
        return Pair(lat, lon)
    }

    private fun getWeatherCityName(): String {
        return (GlassesStore.get("core", "dashboard_weather_city") as? String) ?: "Kiryat Ata"
    }

    private fun getBatteryPercent(): Int {
        return (GlassesStore.get("glasses", "batteryLevel") as? Number)?.toInt() ?: -1
    }
}
