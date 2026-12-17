package com.mentra.core.hebrew

import com.mentra.core.Bridge
import com.mentra.core.display.DisplayArbiter
import com.mentra.core.display.DisplayArbiter.Owner
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Entry point for "render this (Hebrew) text and show it" requests.
 *
 * Everything goes through [DisplayArbiter] with an explicit owner, so a caption or AI frame
 * can no longer draw over a notification or navigation (review bug 4). Transient content
 * (QuickNote confirmations, translations, test text) releases the screen after a timeout.
 */
object HebrewDisplayPipeline {

    private const val TAG = "HebrewPipeline"

    private val renderer = HebrewTextRenderer()
    private val scheduler = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "HebrewPipeline") }
    private val releaseTasks = ConcurrentHashMap<Owner, ScheduledFuture<*>>()

    /** Render [text] and submit it for [owner]. Returns false if a higher-priority owner holds the screen. */
    @JvmStatic
    @JvmOverloads
    fun displayText(text: String, fontSize: Float = 20f, owner: Owner = Owner.SYSTEM): Boolean {
        val bmpData = renderer.renderPlainText(text, fontSize) ?: return false
        return DisplayArbiter.submitBitmap(owner, bmpData)
    }

    /** Show [text] for [durationMs], then release the screen (a newer call restarts the timer). */
    @JvmStatic
    @JvmOverloads
    fun showTransient(owner: Owner, text: String, fontSize: Float = 20f, durationMs: Long = 8000L) {
        scheduler.execute {
            try {
                displayText(text, fontSize, owner)
                scheduleRelease(owner, durationMs)
            } catch (e: Exception) {
                Bridge.log("$TAG: showTransient error: ${e.message}")
            }
        }
    }

    /** Release [owner]'s claim after [delayMs] unless rescheduled or cancelled. */
    @JvmStatic
    fun scheduleRelease(owner: Owner, delayMs: Long) {
        releaseTasks.remove(owner)?.cancel(false)
        releaseTasks[owner] = scheduler.schedule({
            releaseTasks.remove(owner)
            DisplayArbiter.release(owner)
        }, delayMs, TimeUnit.MILLISECONDS)
    }

    @JvmStatic
    fun cancelRelease(owner: Owner) {
        releaseTasks.remove(owner)?.cancel(false)
    }

    /** Display a structured notification-style card (app name, title, body) for [owner]. */
    @JvmStatic
    @JvmOverloads
    fun displayNotification(
        appName: String,
        title: String,
        body: String,
        page: Int = 0,
        totalPages: Int = 1,
        owner: Owner = Owner.SYSTEM
    ): Boolean {
        val bmpData = renderer.renderNotification(appName, title, body, page, totalPages) ?: return false
        return DisplayArbiter.submitBitmap(owner, bmpData)
    }

    /**
     * Live transcription. The arbiter throttles CAPTIONS to one frame per 2 s (latest wins),
     * and the screen is released 10 s after the last caption.
     */
    @JvmStatic
    fun displayTranscription(text: String, isFinal: Boolean) {
        val prefix = if (isFinal) "" else "... "
        displayText("$prefix$text", 18f, Owner.CAPTIONS)
        scheduleRelease(Owner.CAPTIONS, 10_000L)
    }

    @JvmStatic
    @JvmOverloads
    fun displayAIResponse(response: String, pageIndex: Int = 0, totalPages: Int = 1) {
        displayNotification("AI", "Response", response, pageIndex, totalPages, Owner.AI)
    }
}
