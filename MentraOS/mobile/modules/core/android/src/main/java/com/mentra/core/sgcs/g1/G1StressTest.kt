package com.mentra.core.sgcs.g1

import com.mentra.core.Bridge
import com.mentra.core.display.DisplayArbiter
import com.mentra.core.display.DisplayArbiter.Owner
import com.mentra.core.hebrew.HebrewTextRenderer

/**
 * Phase 1 gate (review): N consecutive full-screen BMPs at a fixed interval, counting
 * transfers that the glasses acknowledged (C9 on 0x20 and 0x16, both lenses) vs failed.
 * Keeps running through a disconnect so "walk away mid-transfer, come back" can be measured.
 *
 * Frames go through the DisplayArbiter as owner SYSTEM (above navigation and dashboard), and
 * every frame differs (counter), so none are deduplicated. Each frame is one flash write:
 * 200 frames = 200 writes, acceptable once as a gate test.
 */
object G1StressTest {

    private const val TAG = "G1Stress"

    @Volatile private var thread: Thread? = null
    @Volatile var running = false; private set
    @Volatile private var total = 0
    @Volatile private var sent = 0
    @Volatile private var ok = 0
    @Volatile private var failed = 0
    @Volatile private var timeouts = 0
    @Volatile private var recoveriesAtStart = 0L
    @Volatile private var maxMs = 0L
    @Volatile private var sumMs = 0L
    @Volatile private var startedAt = 0L
    @Volatile private var lastError = ""

    fun start(count: Int, intervalMs: Long) {
        stop()
        total = count.coerceIn(1, 1000)
        sent = 0; ok = 0; failed = 0; timeouts = 0; maxMs = 0; sumMs = 0; lastError = ""
        recoveriesAtStart = G1Debug.bmpRecoveries
        startedAt = System.currentTimeMillis()
        running = true
        val interval = intervalMs.coerceAtLeast(300)
        thread = Thread({ run(interval) }, "G1StressTest").also { it.start() }
        Bridge.log("$TAG: started $total frames every ${interval}ms")
    }

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
    }

    private fun run(intervalMs: Long) {
        val renderer = HebrewTextRenderer()
        try {
            for (i in 1..total) {
                if (!running) break
                val tickStart = System.currentTimeMillis()
                val before = G1Debug.bmpOk + G1Debug.bmpFailed
                val okBefore = G1Debug.bmpOk
                val bmp = renderer.renderPlainText("BMP stress test  $i / $total\nבדיקת עומס  $i", 28f)
                if (bmp == null) { failed++; continue }
                DisplayArbiter.submitBitmap(Owner.SYSTEM, bmp, "main")
                sent++

                // Wait for this transfer's result (G1Transport counts every attempt).
                val deadline = tickStart + 15_000
                while (running && G1Debug.bmpOk + G1Debug.bmpFailed == before && System.currentTimeMillis() < deadline) {
                    Thread.sleep(20)
                }
                val elapsed = System.currentTimeMillis() - tickStart
                when {
                    G1Debug.bmpOk > okBefore -> {
                        ok++
                        sumMs += elapsed
                        if (elapsed > maxMs) maxMs = elapsed
                    }
                    G1Debug.bmpOk + G1Debug.bmpFailed > before -> {
                        failed++
                        lastError = G1Debug.lastBmpError
                    }
                    else -> {
                        timeouts++
                        lastError = "no result within 15 s"
                    }
                }
                val sleep = intervalMs - (System.currentTimeMillis() - tickStart)
                if (sleep > 0) Thread.sleep(sleep)
            }
        } catch (_: InterruptedException) {
        } finally {
            running = false
            DisplayArbiter.release(Owner.SYSTEM)
            Bridge.log("$TAG: done ${status()}")
        }
    }

    fun status(): Map<String, Any> = mapOf(
        "running" to running,
        "total" to total,
        "sent" to sent,
        "ok" to ok,
        "failed" to failed,
        "timeouts" to timeouts,
        "recoveries" to (G1Debug.bmpRecoveries - recoveriesAtStart),
        "avgMs" to (if (ok > 0) sumMs / ok else 0L),
        "maxMs" to maxMs,
        "elapsedS" to (if (startedAt > 0) (System.currentTimeMillis() - startedAt) / 1000 else 0L),
        "lastError" to lastError,
    )
}
