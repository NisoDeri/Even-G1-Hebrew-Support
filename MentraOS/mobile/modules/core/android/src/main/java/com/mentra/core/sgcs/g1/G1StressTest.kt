package com.mentra.core.sgcs.g1

import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import com.mentra.core.display.DisplayArbiter
import com.mentra.core.display.DisplayArbiter.Owner
import com.mentra.core.hebrew.HebrewTextRenderer

/**
 * Phase 1 gate (review): N consecutive full-screen BMPs at a fixed interval, counting
 * transfers that the glasses acknowledged (C9 on 0x20 and 0x16, both lenses) vs failed.
 * Keeps running through a disconnect so "walk away mid-transfer, come back" can be measured.
 *
 * Frames go through the DisplayArbiter as owner SYSTEM (above navigation and dashboard; claimed
 * for the whole run), and every frame differs (counter), so none are deduplicated. Each frame is
 * one flash write: 200 frames = 200 writes, acceptable once as a gate test.
 *
 * Worst case on purpose: besides the counter, each frame flips a dash pattern on three rows that
 * fall in the three 4 KB flash sectors the image occupies, so every frame rewrites all sectors.
 * The glasses' write time grows with the number of changed sectors (FIRMWARE_FACTS.md section 3).
 */
object G1StressTest {

    private const val TAG = "G1Stress"
    private const val BMP_HEADER = 62
    private const val ROW_BYTES = 72 // 576 px / 8
    private const val ROWS = 136
    /** One row in each sector: file bytes 0-4095 hold the bottom rows (BMP is bottom-up). */
    private val SECTOR_ROWS = intArrayOf(8, 50, 120)

    @Volatile private var thread: Thread? = null
    /** Bumped on every start/stop so an old run's cleanup can't end a newer run. */
    @Volatile private var generation = 0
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

    @Synchronized
    fun start(count: Int, intervalMs: Long) {
        stop()
        val gen = ++generation
        total = count.coerceIn(1, 1000)
        sent = 0; ok = 0; failed = 0; timeouts = 0; maxMs = 0; sumMs = 0; lastError = ""
        recoveriesAtStart = G1Debug.bmpRecoveries
        startedAt = System.currentTimeMillis()
        running = true
        val interval = intervalMs.coerceAtLeast(300)
        DisplayArbiter.claim(Owner.SYSTEM)
        thread = Thread({ run(interval, gen) }, "G1StressTest").also { it.start() }
        Bridge.log("$TAG: started $total frames every ${interval}ms, sectors ${GlassesStore.get("core", "g1_stress_sectors") ?: "all"}")
    }

    @Synchronized
    fun stop() {
        val wasRunning = running
        generation++
        running = false
        thread?.interrupt()
        thread = null
        // The stopped run skips its own cleanup (generation changed), so release here.
        if (wasRunning) DisplayArbiter.release(Owner.SYSTEM)
    }

    /**
     * Which sectors each frame rewrites, from the `g1_stress_sectors` setting (G1 Debug):
     * "all" (default, worst case), "top" (rows 0-22 = last, partial 4 KB block), "middle",
     * "bottom", or "text" (only the counter text changes). Used to model write time per sector.
     */
    private fun sectorRows(): IntArray = when (GlassesStore.get("core", "g1_stress_sectors") as? String) {
        "top" -> intArrayOf(SECTOR_ROWS[0])
        "middle" -> intArrayOf(SECTOR_ROWS[1])
        "bottom" -> intArrayOf(SECTOR_ROWS[2])
        "text" -> intArrayOf()
        else -> SECTOR_ROWS
    }

    /** XOR a dash pattern into one row of each chosen sector; the phase flips every frame. */
    private fun touchAllSectors(bmp: ByteArray, frame: Int) {
        val pattern = if (frame % 2 == 0) 0xF0 else 0x0F
        for (row in sectorRows()) {
            val offset = BMP_HEADER + (ROWS - 1 - row) * ROW_BYTES
            if (offset + ROW_BYTES > bmp.size) continue
            for (b in 0 until ROW_BYTES) {
                bmp[offset + b] = (bmp[offset + b].toInt() xor pattern).toByte()
            }
        }
    }

    private fun run(intervalMs: Long, gen: Int) {
        val renderer = HebrewTextRenderer()
        fun current() = running && gen == generation
        try {
            for (i in 1..total) {
                if (!current()) break
                val tickStart = System.currentTimeMillis()
                val before = G1Debug.bmpOk + G1Debug.bmpFailed
                val okBefore = G1Debug.bmpOk
                val bmp = renderer.renderPlainText("BMP stress test  $i / $total\nבדיקת עומס  $i", 28f)
                if (bmp == null) { failed++; continue }
                touchAllSectors(bmp, i)
                DisplayArbiter.submitBitmap(Owner.SYSTEM, bmp, "main")
                sent++

                // Wait for this transfer's result (G1Transport counts every attempt).
                val deadline = tickStart + 15_000
                while (current() && G1Debug.bmpOk + G1Debug.bmpFailed == before && System.currentTimeMillis() < deadline) {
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
            // A newer run may have started meanwhile: only the current run cleans up.
            if (gen == generation) {
                running = false
                DisplayArbiter.release(Owner.SYSTEM)
            }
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
