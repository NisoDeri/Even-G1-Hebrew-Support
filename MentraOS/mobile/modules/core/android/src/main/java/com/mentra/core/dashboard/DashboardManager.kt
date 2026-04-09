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

class DashboardManager private constructor() {

    companion object {
        private const val TAG = "DashboardMgr"
        private const val DEFAULT_REFRESH_SECONDS = 30L
        private const val DEFAULT_CYCLE_SECONDS = 15L
        private const val NEWS_CYCLE_SECONDS = 30L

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
    private var autoCycleTask: ScheduledFuture<*>? = null
    private var isActive = false
    var isCurrentlyDisplaying = false
        private set

    val isFeatureActive: Boolean get() = isActive

    fun activate(context: Context) {
        if (isActive) return
        isActive = true
        val wasDisabled = (GlassesStore.get("core", "screen_disabled") as? Boolean) ?: false
        if (wasDisabled) {
            GlassesStore.apply("core", "screen_disabled", false)
            Bridge.log("$TAG: Cleared stale screen_disabled flag")
        }
        dataProvider = DashboardDataProvider(context)
        startPeriodicRefresh()
        startAutoCycle()
        refreshAndDisplay()
        Bridge.log("$TAG: Dashboard activated")
    }

    fun deactivate() {
        if (!isActive) return
        isActive = false
        stopPeriodicRefresh()
        stopAutoCycle()
        isCurrentlyDisplaying = false
        Bridge.log("$TAG: Dashboard deactivated")
    }

    fun onHeadUp() {
        if (!isActive) return
        refreshAndDisplay()
    }

    fun onHeadDown() {
        if (isCurrentlyDisplaying) {
            val sgc = CoreManager.getInstance().sgc
            if (sgc is G1) sgc.clearBmpDisplay() else sgc?.clearDisplay()
        }
        isCurrentlyDisplaying = false
    }

    fun onRightTap() {
        if (!isActive || !isCurrentlyDisplaying) return
        dataProvider?.cycleWidgetForward()
        restartAutoCycle()
        refreshAndDisplay()
    }

    fun onLeftTap() {
        if (!isActive || !isCurrentlyDisplaying) return
        val currentType = dataProvider?.getActiveWidgetType()
        if (currentType == WidgetType.NEWS) {
            dataProvider?.cycleNewsItem()
        } else {
            dataProvider?.cycleWidgetBackward()
        }
        restartAutoCycle()
        refreshAndDisplay()
    }

    fun onDoubleTap() {
        if (isCurrentlyDisplaying) {
            val sgc = CoreManager.getInstance().sgc
            if (sgc is G1) sgc.clearBmpDisplay() else sgc?.clearDisplay()
        }
        isCurrentlyDisplaying = false
    }

    fun refreshNow() {
        refreshAndDisplay()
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
                Bridge.log("$TAG: Error: ${e.message}")
            }
        }
    }

    fun setAutoCycle(enabled: Boolean) {
        GlassesStore.apply("core", "dashboard_auto_cycle", enabled)
        if (enabled) {
            startAutoCycle()
        } else {
            stopAutoCycle()
        }
        Bridge.log("$TAG: Auto-cycle set to $enabled")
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

    private fun startAutoCycle() {
        stopAutoCycle()
        val enabled = (GlassesStore.get("core", "dashboard_auto_cycle") as? Boolean) ?: true
        if (!enabled) return
        val intervalSec = DEFAULT_CYCLE_SECONDS
        autoCycleTask = scheduler.scheduleAtFixedRate({
            try {
                if (isActive && isCurrentlyDisplaying) {
                    val currentType = dataProvider?.getActiveWidgetType()
                    if (currentType == WidgetType.NEWS) {
                        cycleCounter++
                        if (cycleCounter >= (NEWS_CYCLE_SECONDS / intervalSec).toInt()) {
                            cycleCounter = 0
                            dataProvider?.cycleWidgetForward()
                        } else {
                            // Cycle news items within the widget
                            dataProvider?.cycleNewsItem()
                        }
                    } else {
                        cycleCounter = 0
                        dataProvider?.cycleWidgetForward()
                    }
                    refreshAndDisplay()
                }
            } catch (e: Exception) {
                Bridge.log("$TAG: Auto-cycle error: ${e.message}")
            }
        }, intervalSec, intervalSec, TimeUnit.SECONDS)
    }

    private var cycleCounter = 0

    private fun restartAutoCycle() {
        cycleCounter = 0
        val enabled = (GlassesStore.get("core", "dashboard_auto_cycle") as? Boolean) ?: true
        if (enabled) {
            startAutoCycle()
        }
    }

    private fun stopAutoCycle() {
        autoCycleTask?.cancel(false)
        autoCycleTask = null
    }

    private fun getRefreshInterval(): Long {
        val stored = (GlassesStore.get("core", "dashboard_refresh_seconds") as? Number)?.toLong()
        return stored ?: DEFAULT_REFRESH_SECONDS
    }

    private fun sendToG1(bmpData: ByteArray) {
        val sgc = CoreManager.getInstance().sgc
        if (sgc is G1) {
            sgc.displayBitmapImage(bmpData)
            Bridge.emitBitmapToMirror(bmpData, "dashboard")
        } else {
            Bridge.log("$TAG: SGC is not G1")
        }
    }
}
