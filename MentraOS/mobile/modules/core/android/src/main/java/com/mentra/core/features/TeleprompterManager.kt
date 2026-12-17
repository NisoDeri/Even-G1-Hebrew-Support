package com.mentra.core.features

import com.mentra.core.Bridge
import com.mentra.core.display.DisplayArbiter
import com.mentra.core.display.DisplayArbiter.Owner
import com.mentra.core.hebrew.HebrewTextRenderer
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Teleprompter rendered through the Hebrew BMP pipeline, one page per frame.
 *
 * Owns the screen (DisplayArbiter.Owner.TELEPROMPTER) while running:
 * right tap = next page, left tap = previous page, double tap = stop.
 * Auto-scroll is clamped to >= 3 s per page; each page is one flash write.
 */
class TeleprompterManager private constructor() : DisplayArbiter.Client {

    companion object {
        private const val TAG = "TeleprompterMgr"
        private const val MIN_SCROLL_SECONDS = 3L

        @Volatile
        private var instance: TeleprompterManager? = null

        @JvmStatic
        fun getInstance(): TeleprompterManager {
            return instance ?: synchronized(this) {
                instance ?: TeleprompterManager().also { instance = it }
            }
        }
    }

    private val renderer = HebrewTextRenderer()
    private val scheduler: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "Teleprompter") }

    @Volatile private var isActive = false
    @Volatile private var currentText = ""
    @Volatile private var totalPages = 0
    @Volatile private var currentPage = 0
    private var autoScrollTask: ScheduledFuture<*>? = null
    @Volatile private var autoScrollEnabled = false
    @Volatile private var scrollIntervalSeconds = 5L

    val isFeatureActive: Boolean get() = isActive

    fun start(text: String, autoScroll: Boolean = false, scrollSpeedSeconds: Long = 5) {
        currentText = text
        autoScrollEnabled = autoScroll
        scrollIntervalSeconds = scrollSpeedSeconds.coerceAtLeast(MIN_SCROLL_SECONDS)
        currentPage = 0
        totalPages = renderer.calculatePageCount("", text).coerceAtLeast(1)
        isActive = true
        DisplayArbiter.claim(Owner.TELEPROMPTER, this)

        Bridge.log("$TAG: Teleprompter started, $totalPages pages")
        displayCurrentPage()
        if (autoScroll) startAutoScroll()
    }

    fun stop() {
        if (!isActive) return
        isActive = false
        stopAutoScroll()
        currentText = ""
        totalPages = 0
        currentPage = 0
        DisplayArbiter.release(Owner.TELEPROMPTER)
        Bridge.log("$TAG: Teleprompter stopped")
    }

    fun nextPage() {
        if (!isActive) return
        if (currentPage < totalPages - 1) {
            currentPage++
            displayCurrentPage()
        }
    }

    fun previousPage() {
        if (!isActive) return
        if (currentPage > 0) {
            currentPage--
            displayCurrentPage()
        }
    }

    fun toggleAutoScroll() {
        if (autoScrollEnabled) {
            stopAutoScroll()
            autoScrollEnabled = false
        } else {
            autoScrollEnabled = true
            startAutoScroll()
        }
    }

    fun setScrollSpeed(seconds: Long) {
        scrollIntervalSeconds = seconds.coerceAtLeast(MIN_SCROLL_SECONDS)
        if (autoScrollEnabled) {
            stopAutoScroll()
            startAutoScroll()
        }
    }

    fun status(): Map<String, Any> = mapOf(
        "active" to isActive,
        "page" to currentPage,
        "totalPages" to totalPages,
        "autoScroll" to autoScrollEnabled,
    )

    // ------------------------------------------------------------------ arbiter client

    override fun onGranted() {
        if (isActive) displayCurrentPage()
    }

    override fun onInput(input: DisplayArbiter.Input): Boolean {
        if (!isActive) return false
        when (input) {
            DisplayArbiter.Input.TAP_RIGHT -> nextPage()
            DisplayArbiter.Input.TAP_LEFT -> previousPage()
            DisplayArbiter.Input.DOUBLE_TAP -> stop()
            DisplayArbiter.Input.HEAD_UP, DisplayArbiter.Input.HEAD_DOWN -> Unit
        }
        return true
    }

    private fun displayCurrentPage() {
        val page = currentPage
        val pages = totalPages
        val text = currentText
        scheduler.execute {
            if (!isActive) return@execute
            val bmpData = renderer.renderNotification(
                appName = "Teleprompter",
                title = "${page + 1}/$pages",
                body = text,
                pageIndex = page,
                totalPages = pages
            ) ?: return@execute
            DisplayArbiter.submitBitmap(Owner.TELEPROMPTER, bmpData)
            Bridge.sendTypedMessage("teleprompter_status", HashMap(status()))
        }
    }

    private fun startAutoScroll() {
        stopAutoScroll()
        autoScrollTask = scheduler.scheduleAtFixedRate({
            if (!isActive) return@scheduleAtFixedRate
            // Do not advance while something more important (notification) is on screen.
            if (!DisplayArbiter.isTop(Owner.TELEPROMPTER)) return@scheduleAtFixedRate
            if (currentPage < totalPages - 1) {
                currentPage++
                displayCurrentPage()
            } else {
                stopAutoScroll()
                autoScrollEnabled = false
            }
        }, scrollIntervalSeconds, scrollIntervalSeconds, TimeUnit.SECONDS)
    }

    private fun stopAutoScroll() {
        autoScrollTask?.cancel(false)
        autoScrollTask = null
    }
}
