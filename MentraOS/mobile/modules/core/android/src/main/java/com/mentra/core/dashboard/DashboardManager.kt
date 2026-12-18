package com.mentra.core.dashboard

import android.content.Context
import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import com.mentra.core.display.DisplayArbiter
import com.mentra.core.display.DisplayArbiter.Owner
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The BMP dashboard shown on head-up.
 *
 * Phase 2 rules (review bugs 4 and 5):
 *  - It is the lowest-priority display owner. The arbiter grants it the screen on head-up when
 *    nobody else owns it, and takes it away on head-down or double tap.
 *  - The periodic refresh and widget auto-cycle only draw while the dashboard owns the screen
 *    with the head up. Idle with head down = zero BMP (flash) writes.
 *  - Network data (weather, stocks, news, health) is fetched on its own thread into caches;
 *    rendering only reads the caches, so head-up shows within one BMP transfer.
 */
class DashboardManager private constructor() : DisplayArbiter.Client {

    companion object {
        private const val TAG = "DashboardMgr"
        private const val DEFAULT_REFRESH_SECONDS = 30L
        private const val DEFAULT_CYCLE_SECONDS = 15L
        private const val NEWS_CYCLE_SECONDS = 30L
        private const val REMOTE_FETCH_MINUTES = 5L
        private const val PREVIEW_MS = 6000L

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
    @Volatile private var dataProvider: DashboardDataProvider? = null
    private val scheduler: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "DashRender") }
    private val fetcher = Executors.newSingleThreadExecutor { r -> Thread(r, "DashFetch") }
    private val fetchInFlight = AtomicBoolean(false)
    private var refreshTask: ScheduledFuture<*>? = null
    private var autoCycleTask: ScheduledFuture<*>? = null
    private var fetchTask: ScheduledFuture<*>? = null
    private var previewRelease: ScheduledFuture<*>? = null
    @Volatile private var isActive = false
    private var cycleCounter = 0

    val isFeatureActive: Boolean get() = isActive

    /** True while the dashboard owns the glasses display. */
    val isCurrentlyDisplaying: Boolean
        get() = isActive && DisplayArbiter.isTop(Owner.DASHBOARD)

    fun activate(context: Context) {
        if (isActive) return
        isActive = true
        val wasDisabled = (GlassesStore.get("core", "screen_disabled") as? Boolean) ?: false
        if (wasDisabled) {
            GlassesStore.apply("core", "screen_disabled", false)
            Bridge.log("$TAG: Cleared stale screen_disabled flag")
        }
        dataProvider = DashboardDataProvider(context)
        DisplayArbiter.setDashboardClient(this)
        startPeriodicRefresh()
        startAutoCycle()
        fetchTask = scheduler.scheduleAtFixedRate({ fetchAsync(redraw = true) }, 0, REMOTE_FETCH_MINUTES, TimeUnit.MINUTES)
        setFirmwareHeadUpAction(2) // our dashboard owns head-up: firmware dashboard off
        Bridge.log("$TAG: Dashboard activated")
    }

    /** 2 = firmware does nothing on head-up (ours shows), 0 = firmware dashboard. See G1.sendHeadUpActionCommand. */
    private fun setFirmwareHeadUpAction(action: Int) {
        try {
            (com.mentra.core.CoreManager.getInstance().sgc as? com.mentra.core.sgcs.G1)?.sendHeadUpActionCommand(action)
        } catch (e: Exception) {
            Bridge.log("$TAG: could not set head-up action: ${e.message}")
        }
    }

    fun deactivate() {
        if (!isActive) return
        isActive = false
        stopPeriodicRefresh()
        stopAutoCycle()
        fetchTask?.cancel(false)
        fetchTask = null
        DisplayArbiter.setDashboardClient(null)
        setFirmwareHeadUpAction(0) // give head-up back to the firmware dashboard
        Bridge.log("$TAG: Dashboard deactivated")
    }

    // ------------------------------------------------------------------ arbiter client

    override fun onGranted() {
        render()
        fetchAsync(redraw = true)
    }

    override fun onInput(input: DisplayArbiter.Input): Boolean {
        if (!isActive) return false
        val provider = dataProvider ?: return false
        return when (input) {
            DisplayArbiter.Input.TAP_RIGHT -> {
                provider.cycleWidgetForward()
                restartAutoCycle()
                render()
                true
            }
            DisplayArbiter.Input.TAP_LEFT -> {
                if (provider.getActiveWidgetType() == WidgetType.NEWS) provider.cycleNewsItem()
                else provider.cycleWidgetBackward()
                restartAutoCycle()
                render()
                true
            }
            DisplayArbiter.Input.DOUBLE_TAP -> {
                DisplayArbiter.release(Owner.DASHBOARD)
                true
            }
            DisplayArbiter.Input.HEAD_UP -> {
                render()
                true
            }
            DisplayArbiter.Input.HEAD_DOWN -> false
        }
    }

    // ------------------------------------------------------------------ public API (CoreManager / JS)

    fun onHeadUp() = DisplayArbiter.onHeadUp()
    fun onHeadDown() = DisplayArbiter.onHeadDown()
    fun onRightTap() = DisplayArbiter.onInput(DisplayArbiter.Input.TAP_RIGHT)
    fun onLeftTap() = DisplayArbiter.onInput(DisplayArbiter.Input.TAP_LEFT)
    fun onDoubleTap() = DisplayArbiter.onInput(DisplayArbiter.Input.DOUBLE_TAP)

    fun refreshNow() = refreshAndDisplay()

    /**
     * Explicit refresh (phone button, settings change). Redraws if the dashboard owns the screen;
     * if nobody owns it, shows a short preview so setting changes are visible on the glasses.
     */
    fun refreshAndDisplay() {
        if (!isActive) return
        when (DisplayArbiter.currentOwner()) {
            Owner.DASHBOARD -> render()
            null -> preview()
            else -> Unit // another feature owns the screen; it will be visible after it releases
        }
    }

    /** Show the dashboard for a few seconds even with the head down (settings preview). */
    fun preview(durationMs: Long = PREVIEW_MS) {
        if (!isActive) return
        DisplayArbiter.claim(Owner.DASHBOARD, this)
        render()
        previewRelease?.cancel(false)
        previewRelease = scheduler.schedule({
            if (!DisplayArbiter.headUp) DisplayArbiter.release(Owner.DASHBOARD)
        }, durationMs, TimeUnit.MILLISECONDS)
    }

    private fun render() {
        if (!isActive) return
        scheduler.execute {
            try {
                if (!DisplayArbiter.isTop(Owner.DASHBOARD)) return@execute
                val data = dataProvider?.collect() ?: return@execute
                val bmp = renderer.render(data) ?: return@execute
                DisplayArbiter.submitBitmap(Owner.DASHBOARD, bmp, "dashboard")
            } catch (e: Exception) {
                Bridge.log("$TAG: render error: ${e.message}")
            }
        }
    }

    private fun fetchAsync(redraw: Boolean) {
        if (!isActive || !fetchInFlight.compareAndSet(false, true)) return
        fetcher.execute {
            try {
                dataProvider?.fetchRemote()
                if (redraw && DisplayArbiter.isTop(Owner.DASHBOARD)) render() // dedup skips if unchanged
            } catch (e: Exception) {
                Bridge.log("$TAG: fetch error: ${e.message}")
            } finally {
                fetchInFlight.set(false)
            }
        }
    }

    // ------------------------------------------------------------------ settings passthrough

    fun setAutoCycle(enabled: Boolean) {
        GlassesStore.apply("core", "dashboard_auto_cycle", enabled)
        if (enabled) startAutoCycle() else stopAutoCycle()
        Bridge.log("$TAG: Auto-cycle set to $enabled")
    }

    fun configureWidgets(widgets: List<String>) {
        GlassesStore.apply("core", "dashboard_widgets", widgets)
    }

    fun configureStockTickers(tickers: List<String>) {
        GlassesStore.apply("core", "dashboard_stock_tickers", tickers)
        fetchAsync(redraw = true)
    }

    fun configureWeather(lat: Double, lon: Double, cityName: String) {
        GlassesStore.apply("core", "dashboard_weather_lat", lat)
        GlassesStore.apply("core", "dashboard_weather_lon", lon)
        GlassesStore.apply("core", "dashboard_weather_city", cityName)
        fetchAsync(redraw = true)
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

    // ------------------------------------------------------------------ timers

    private fun ownsScreenWithHeadUp(): Boolean =
        isActive && DisplayArbiter.headUp && DisplayArbiter.isTop(Owner.DASHBOARD)

    private fun startPeriodicRefresh() {
        val interval = getRefreshInterval()
        refreshTask = scheduler.scheduleAtFixedRate(
            { if (ownsScreenWithHeadUp()) render() },
            interval, interval, TimeUnit.SECONDS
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
                if (ownsScreenWithHeadUp()) {
                    val provider = dataProvider ?: return@scheduleAtFixedRate
                    if (provider.getActiveWidgetType() == WidgetType.NEWS) {
                        cycleCounter++
                        if (cycleCounter >= (NEWS_CYCLE_SECONDS / intervalSec).toInt()) {
                            cycleCounter = 0
                            provider.cycleWidgetForward()
                        } else {
                            provider.cycleNewsItem()
                        }
                    } else {
                        cycleCounter = 0
                        provider.cycleWidgetForward()
                    }
                    render()
                }
            } catch (e: Exception) {
                Bridge.log("$TAG: Auto-cycle error: ${e.message}")
            }
        }, intervalSec, intervalSec, TimeUnit.SECONDS)
    }

    private fun restartAutoCycle() {
        cycleCounter = 0
        val enabled = (GlassesStore.get("core", "dashboard_auto_cycle") as? Boolean) ?: true
        if (enabled) startAutoCycle()
    }

    private fun stopAutoCycle() {
        autoCycleTask?.cancel(false)
        autoCycleTask = null
    }

    private fun getRefreshInterval(): Long {
        val stored = (GlassesStore.get("core", "dashboard_refresh_seconds") as? Number)?.toLong()
        return (stored ?: DEFAULT_REFRESH_SECONDS).coerceAtLeast(10L)
    }
}
