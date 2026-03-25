package com.mentra.core.dashboard

import android.content.Context
import com.mentra.core.Bridge
import com.mentra.core.CoreManager
import com.mentra.core.GlassesStore
import com.mentra.core.sgcs.G1
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Orchestrates the rich dashboard display on the G1 glasses.
 *
 * Responsibilities:
 * - Periodic refresh (default 30s) via ScheduledExecutorService
 * - Head-up gesture triggers immediate refresh
 * - TouchBar left/right cycles the right-column widget
 * - Sends rendered BMP to both G1 lenses via displayBitmapImage()
 */
class DashboardManager private constructor() {

    companion object {
        private const val TAG = "DashboardMgr"
        private const val DEFAULT_REFRESH_SECONDS = 30L

        @Volatile
        private var instance: DashboardManager? = null

        @JvmStatic
        fun getInstance(): DashboardManager {
            return instance ?: synchronized(this) {
                instance ?: DashboardManager().also { instance = it }
            }
        }
    }

    private val renderer = DashboardRenderer()
    private var dataProvider: DashboardDataProvider? = null
    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    private var refreshTask: ScheduledFuture<*>? = null
    private var isActive = false
    private var isCurrentlyDisplaying = false

    val isFeatureActive: Boolean get() = isActive

    fun activate(context: Context) {
        if (isActive) return
        isActive = true
        dataProvider = DashboardDataProvider(context)
        startPeriodicRefresh()
        refreshAndDisplay()
        Bridge.log("$TAG: Dashboard activated")
    }

    fun deactivate() {
        if (!isActive) return
        isActive = false
        stopPeriodicRefresh()
        isCurrentlyDisplaying = false
        Bridge.log("$TAG: Dashboard deactivated")
    }

    fun onHeadUp() {
        if (!isActive) return
        refreshAndDisplay()
    }

    fun onHeadDown() {
        isCurrentlyDisplaying = false
    }

    fun onRightTap() {
        if (!isActive || !isCurrentlyDisplaying) return
        dataProvider?.cycleWidgetForward()
        refreshAndDisplay()
    }

    fun onLeftTap() {
        if (!isActive || !isCurrentlyDisplaying) return
        dataProvider?.cycleWidgetBackward()
        refreshAndDisplay()
    }

    fun onDoubleTap() {
        isCurrentlyDisplaying = false
    }

    fun refreshAndDisplay() {
        if (!isActive) return
        scheduler.execute {
            try {
                val data = dataProvider?.collectData() ?: return@execute
                val bmpData = renderer.render(data) ?: return@execute
                sendToG1(bmpData)
                isCurrentlyDisplaying = true
            } catch (e: Exception) {
                Bridge.log("$TAG: Error refreshing dashboard: ${e.message}")
            }
        }
    }

    fun configureWidgets(widgets: List<String>) {
        GlassesStore.apply("core", "dashboard_widgets", widgets)
    }

    fun configureStockTickers(tickers: List<String>) {
        GlassesStore.apply("core", "dashboard_stock_tickers", tickers)
    }

    fun configureWeather(lat: Double, lon: Double, cityName: String) {
        GlassesStore.apply("core", "dashboard_weather_lat", lat)
        GlassesStore.apply("core", "dashboard_weather_lon", lon)
        GlassesStore.apply("core", "dashboard_weather_city", cityName)
    }

    fun setFinnhubApiKey(key: String) {
        GlassesStore.apply("core", "dashboard_finnhub_key", key)
    }

    fun configureRssFeeds(feeds: List<String>) {
        GlassesStore.apply("core", "dashboard_rss_feeds", feeds)
    }

    fun setRefreshInterval(seconds: Long) {
        GlassesStore.apply("core", "dashboard_refresh_seconds", seconds)
        if (isActive) {
            stopPeriodicRefresh()
            startPeriodicRefresh()
        }
    }

    private fun startPeriodicRefresh() {
        val interval = getRefreshInterval()
        refreshTask = scheduler.scheduleAtFixedRate(
            { if (isActive) refreshAndDisplay() },
            interval,
            interval,
            TimeUnit.SECONDS
        )
    }

    private fun stopPeriodicRefresh() {
        refreshTask?.cancel(false)
        refreshTask = null
    }

    private fun getRefreshInterval(): Long {
        val stored = (GlassesStore.get("core", "dashboard_refresh_seconds") as? Number)?.toLong()
        return stored ?: DEFAULT_REFRESH_SECONDS
    }

    private fun sendToG1(bmpData: ByteArray) {
        val sgc = CoreManager.getInstance().sgc
        if (sgc is G1) {
            sgc.displayBitmapImage(bmpData)
        } else {
            Bridge.log("$TAG: SGC is not G1, cannot display dashboard")
        }
    }
}
