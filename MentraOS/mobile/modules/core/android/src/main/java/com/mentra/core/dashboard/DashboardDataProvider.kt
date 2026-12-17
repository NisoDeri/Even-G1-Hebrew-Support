package com.mentra.core.dashboard

import android.content.Context
import android.text.format.DateFormat
import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import com.mentra.core.dashboard.providers.*
import com.mentra.core.features.QuickNoteManager
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Builds [DashboardData] for the renderer.
 *
 * Split in two so a head-up never waits on the network (review bug 5):
 *  - [fetchRemote] runs on the dashboard's fetch thread and refreshes weather, stocks, news and
 *    health into caches (it may block for seconds).
 *  - [collect] runs on the render thread and only reads local data (clock, battery, calendar,
 *    now playing, notes) plus whatever the last fetch cached.
 */
class DashboardDataProvider(private val context: Context) {

    private val calendarProvider = CalendarDataProvider(context)
    private val nowPlayingProvider = NowPlayingProvider(context)
    private val weatherProvider = WeatherProvider()
    private val stocksProvider = StocksProvider()
    private val newsProvider = NewsProvider()
    private val healthProvider = HealthProvider(context)

    @Volatile private var activeWidgetIndex = 0
    @Volatile private var enabledWidgets: List<WidgetType> = DEFAULT_WIDGETS
    @Volatile private var newsItemIndex = 0

    @Volatile private var weather: WeatherProvider.WeatherData? = null
    @Volatile private var headlines: List<NewsProvider.NewsHeadline> = emptyList()
    private val remoteWidgets = ConcurrentHashMap<WidgetType, WidgetData>()

    companion object {
        private val DEFAULT_WIDGETS = listOf(WidgetType.HEALTH, WidgetType.STOCKS, WidgetType.NEWS, WidgetType.NOTES)
    }

    /** Network refresh. Call from a background thread only. */
    fun fetchRemote() {
        refreshEnabledWidgets()
        try {
            val coords = getWeatherCoords()
            weatherProvider.getWeather(coords.first, coords.second)?.let { weather = it }
        } catch (e: Exception) {
            Bridge.log("DashData: weather fetch failed: ${e.message}")
        }
        for (type in enabledWidgets) {
            try {
                when (type) {
                    WidgetType.STOCKS -> remoteWidgets[type] = buildStocksWidget()
                    WidgetType.NEWS -> headlines = newsProvider.getHeadlines(8)
                    WidgetType.HEALTH -> remoteWidgets[type] = buildHealthWidget()
                    WidgetType.NOTES -> Unit // local
                }
            } catch (e: Exception) {
                Bridge.log("DashData: $type fetch failed: ${e.message}")
            }
        }
    }

    /** Local-only snapshot; never touches the network. */
    fun collect(): DashboardData {
        refreshEnabledWidgets()
        val is24h = DateFormat.is24HourFormat(context)
        val timeFormat = SimpleDateFormat(if (is24h) "HH:mm" else "h:mm a", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEE, MMM d", Locale.ENGLISH)
        val now = Date()
        val w = weather
        return DashboardData(
            time = timeFormat.format(now),
            date = dateFormat.format(now),
            batteryPercent = getBatteryPercent(),
            weatherCode = w?.weatherCode ?: -1,
            weatherTemp = w?.let { "${it.temperatureCelsius.toInt()}°" },
            nextEvent = safe { calendarProvider.getNextEventFormatted() },
            nowPlaying = safe { nowPlayingProvider.getNowPlaying() },
            activeWidget = buildActiveWidget()
        )
    }

    /** Kept for callers that want everything in one blocking call (background thread only). */
    fun collectData(): DashboardData {
        fetchRemote()
        return collect()
    }

    fun cycleWidgetForward() {
        val n = enabledWidgets.size
        if (n == 0) return
        activeWidgetIndex = (activeWidgetIndex + 1) % n
        newsItemIndex = 0
    }

    fun cycleWidgetBackward() {
        val n = enabledWidgets.size
        if (n == 0) return
        activeWidgetIndex = if (activeWidgetIndex > 0) activeWidgetIndex - 1 else n - 1
        newsItemIndex = 0
    }

    fun cycleNewsItem() {
        newsItemIndex++
    }

    fun getActiveWidgetType(): WidgetType? {
        val list = enabledWidgets
        if (list.isEmpty()) return null
        return list[activeWidgetIndex % list.size]
    }

    private fun buildActiveWidget(): WidgetData? {
        val type = getActiveWidgetType() ?: return null
        return when (type) {
            WidgetType.NEWS -> buildNewsWidget()
            WidgetType.NOTES -> buildNotesWidget()
            WidgetType.STOCKS -> remoteWidgets[type] ?: WidgetData(type, "Stocks", listOf("Loading..."))
            WidgetType.HEALTH -> remoteWidgets[type] ?: WidgetData(type, "Health", listOf("Loading..."))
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
        val list = headlines
        if (list.isEmpty()) {
            return WidgetData(WidgetType.NEWS, "News", listOf("Loading..."))
        }
        val safeIdx = newsItemIndex % list.size
        val lines = newsProvider.formatForDisplay(list.drop(safeIdx).take(4))
        return WidgetData(WidgetType.NEWS, "News", lines)
    }

    private fun buildNotesWidget(): WidgetData {
        val notes = QuickNoteManager.getInstance().getNotesForDashboard()
        return WidgetData(WidgetType.NOTES, "Notes", if (notes.isEmpty()) listOf("No notes yet") else notes)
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

    private fun refreshEnabledWidgets() {
        val stored = GlassesStore.get("core", "dashboard_widgets")
        if (stored is List<*>) {
            val parsed = stored.filterIsInstance<String>().mapNotNull { name ->
                try { WidgetType.valueOf(name.uppercase()) } catch (_: Exception) { null }
            }
            if (parsed.isNotEmpty()) {
                enabledWidgets = parsed
                return
            }
        }
        enabledWidgets = DEFAULT_WIDGETS
    }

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

    private fun getBatteryPercent(): Int {
        return (GlassesStore.get("glasses", "batteryLevel") as? Number)?.toInt() ?: -1
    }

    private inline fun <T> safe(block: () -> T?): T? = try {
        block()
    } catch (e: Exception) {
        null
    }
}
