package com.mentra.core.sgcs.g1

import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * Phase 0 instrumentation for the G1 link (see docs/REVIEW_2026-12.md).
 *
 * - Per-side TX/RX hex logging behind the `g1_raw_log` setting (off by default; it is chatty).
 * - Ring buffer of the last raw packets, readable from the phone debug screen even when the
 *   log toggle is off.
 * - Counts BMP (0x15) transfers, which the firmware writes to external NOR flash, so the
 *   debug screen can show a writes-per-hour figure (flash wear budget).
 * - Last 0xF5 event codes per side, to settle which touch events this firmware really sends.
 */
object G1Debug {
    private const val TAG = "G1RAW"
    private const val RING_SIZE = 300
    private const val F5_RING_SIZE = 40

    data class Packet(val time: Long, val side: String, val dir: String, val hex: String)

    private val ring = ArrayDeque<Packet>(RING_SIZE)
    private val f5Events = ArrayDeque<Packet>(F5_RING_SIZE)
    private val flashWrites = ArrayDeque<Long>()
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Volatile var bmpOk = 0L; private set
    @Volatile var bmpFailed = 0L; private set
    @Volatile var bmpRecoveries = 0L; private set
    @Volatile var writeRetries = 0L; private set
    @Volatile var writeFailures = 0L; private set
    @Volatile var lastBmpMs = 0L; private set
    @Volatile var lastBmpError: String = ""; private set

    /** Last 0x39 reply per side, as hex. */
    @Volatile var lastScreenStateLeft: String = ""
    @Volatile var lastScreenStateRight: String = ""

    private fun rawLogEnabled(): Boolean =
        (GlassesStore.get("core", "g1_raw_log") as? Boolean) ?: false

    @JvmStatic
    fun tx(side: String, data: ByteArray) = record(side, "TX", data)

    @JvmStatic
    fun rx(side: String, data: ByteArray) {
        // Audio frames arrive ~50/s while the mic is on; keep them out of the ring.
        if (data.isNotEmpty() && (data[0].toInt() and 0xFF) == 0xF1) return
        record(side, "RX", data)
        if (data.isNotEmpty() && (data[0].toInt() and 0xFF) == 0xF5) {
            synchronized(f5Events) {
                if (f5Events.size >= F5_RING_SIZE) f5Events.removeFirst()
                f5Events.addLast(Packet(System.currentTimeMillis(), side, "RX", hex(data, 8)))
            }
        }
    }

    private fun record(side: String, dir: String, data: ByteArray) {
        // BMP chunks are 200 bytes each and come in bursts of ~50: keep only their header.
        val isBmpChunk = data.isNotEmpty() && (data[0].toInt() and 0xFF) == 0x15
        val h = hex(data, if (isBmpChunk) 6 else 48)
        val p = Packet(System.currentTimeMillis(), side, dir, h)
        synchronized(ring) {
            if (ring.size >= RING_SIZE) ring.removeFirst()
            ring.addLast(p)
        }
        if (rawLogEnabled() && !isBmpChunk) {
            Bridge.log("$TAG: $side $dir $h")
        }
    }

    @JvmStatic
    fun bmpTransferDone(ok: Boolean, elapsedMs: Long, error: String?) {
        if (ok) {
            bmpOk++
            synchronized(flashWrites) { flashWrites.addLast(System.currentTimeMillis()) }
        } else {
            bmpFailed++
            lastBmpError = error ?: "unknown"
        }
        lastBmpMs = elapsedMs
    }

    @JvmStatic
    fun bmpRecovery() { bmpRecoveries++ }

    /** Transfers stopped before the CRC because the frame was no longer wanted (not shown). */
    @Volatile var bmpCancelled = 0L; private set

    @JvmStatic
    fun bmpTransferCancelled() { bmpCancelled++ }

    @JvmStatic
    fun writeRetry() { writeRetries++ }

    @JvmStatic
    fun writeFailure() { writeFailures++ }

    /** BMP transfers (= flash image writes) completed in the last hour. */
    fun flashWritesLastHour(): Int {
        val cutoff = System.currentTimeMillis() - 3_600_000L
        synchronized(flashWrites) {
            while (flashWrites.isNotEmpty() && flashWrites.first() < cutoff) flashWrites.removeFirst()
            return flashWrites.size
        }
    }

    fun snapshot(): Map<String, Any> {
        val packets = synchronized(ring) { ring.toList() }.takeLast(120)
        val f5 = synchronized(f5Events) { f5Events.toList() }
        return mapOf(
            "rawLogEnabled" to rawLogEnabled(),
            "bmpOk" to bmpOk,
            "bmpFailed" to bmpFailed,
            "bmpRecoveries" to bmpRecoveries,
            "bmpCancelled" to bmpCancelled,
            "writeRetries" to writeRetries,
            "writeFailures" to writeFailures,
            "lastBmpMs" to lastBmpMs,
            "lastBmpError" to lastBmpError,
            "flashWritesLastHour" to flashWritesLastHour(),
            "screenStateLeft" to lastScreenStateLeft,
            "screenStateRight" to lastScreenStateRight,
            "f5Events" to f5.map { "${timeFmt.format(Date(it.time))} ${it.side} ${it.hex}" },
            "packets" to packets.map { "${timeFmt.format(Date(it.time))} ${it.side} ${it.dir} ${it.hex}" },
        )
    }

    fun clear() {
        synchronized(ring) { ring.clear() }
        synchronized(f5Events) { f5Events.clear() }
        bmpOk = 0; bmpFailed = 0; bmpRecoveries = 0; bmpCancelled = 0; writeRetries = 0; writeFailures = 0
        lastBmpError = ""
    }

    @JvmStatic
    fun hex(data: ByteArray, max: Int = Int.MAX_VALUE): String {
        val n = minOf(data.size, max)
        val sb = StringBuilder(n * 3 + 8)
        for (i in 0 until n) {
            if (i > 0) sb.append(' ')
            sb.append(String.format("%02X", data[i].toInt() and 0xFF))
        }
        if (data.size > n) sb.append(" …(+").append(data.size - n).append(')')
        return sb.toString()
    }

    /** Parse "25 06 00 01" / "2506 0001" / "0x25,0x06" style hex into bytes. */
    @JvmStatic
    fun parseHex(text: String): ByteArray? {
        val clean = text.replace("0x", "", ignoreCase = true).replace(Regex("[^0-9A-Fa-f]"), "")
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        return ByteArray(clean.length / 2) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }
}
