package com.mentra.core.features

import com.mentra.core.Bridge
import com.mentra.core.CoreManager
import com.mentra.core.hebrew.HebrewTextRenderer
import com.mentra.core.sgcs.G1
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Improved teleprompter using the Hebrew BMP pipeline.
 *
 * Improvements over MentraOS built-in teleprompter:
 * - Renders text via HebrewTextRenderer for full Hebrew support
 * - Proper pagination with page-based scrolling (not line-by-line)
 * - Configurable scroll speed
 * - TouchBar controls: right tap = next page, left tap = prev page, double tap = exit
 * - Auto-scroll mode with configurable speed
 * - Immediate display (no startup delay)
 */
class TeleprompterManager private constructor() {

    companion object {
        private const val TAG = "TeleprompterMgr"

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
    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    private var isActive = false
    private var currentText = ""
    private var totalPages = 0
    private var currentPage = 0
    private var autoScrollTask: ScheduledFuture<*>? = null
    private var autoScrollEnabled = false
    private var scrollIntervalSeconds = 5L

    val isFeatureActive: Boolean get() = isActive

    fun start(text: String, autoScroll: Boolean = false, scrollSpeedSeconds: Long = 5) {
        currentText = text
        autoScrollEnabled = autoScroll
        scrollIntervalSeconds = scrollSpeedSeconds
        currentPage = 0
        totalPages = renderer.calculatePageCount("", text)
        isActive = true

        Bridge.log("$TAG: Teleprompter started, $totalPages pages")
        displayCurrentPage()

        if (autoScroll) {
            startAutoScroll()
        }
    }

    fun stop() {
        isActive = false
        stopAutoScroll()
        currentText = ""
        totalPages = 0
        currentPage = 0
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
        scrollIntervalSeconds = seconds
        if (autoScrollEnabled) {
            stopAutoScroll()
            startAutoScroll()
        }
    }

    private fun displayCurrentPage() {
        scheduler.execute {
            val bmpData = renderer.renderNotification(
                appName = "Teleprompter",
                title = "Page ${currentPage + 1}/$totalPages",
                body = currentText,
                pageIndex = currentPage,
                totalPages = totalPages
            ) ?: return@execute

            val sgc = CoreManager.getInstance().sgc
            if (sgc is G1) {
                sgc.displayBitmapImage(bmpData)
            }
        }
    }

    private fun startAutoScroll() {
        stopAutoScroll()
        autoScrollTask = scheduler.scheduleAtFixedRate({
            if (isActive && currentPage < totalPages - 1) {
                currentPage++
                displayCurrentPage()
            } else if (isActive) {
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
