package com.mentra.core.sgcs.g1

import android.annotation.SuppressLint
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothStatusCodes
import android.os.Build
import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.function.BooleanSupplier
import java.util.zip.CRC32

/**
 * Serialized BLE transport for the two G1 lenses (review bugs 1-3).
 *
 * Android allows one outstanding GATT operation per connection. The old code wrote BMP chunks
 * from a thread pool while the command queue wrote to the same characteristic, ignored the
 * `writeCharacteristic()` return value and treated "enqueued" as "delivered". Here:
 *
 *  - each lens has exactly one writer thread; every write (including no-response BMP chunks)
 *    waits for `onCharacteristicWrite` before the next one, and a refused (busy) write is
 *    retried after a short backoff instead of being dropped;
 *  - [request] correlates a command with the lens's reply (keyed by side + command byte), so
 *    callers can check the firmware's C9 (ok) / CA (fail) status;
 *  - [sendBmp] reports success only when both lenses acknowledged the 0x20 end packet and the
 *    0x16 CRC with C9, and runs the firmware reset sequence (20 0D 0E, then 16 + dummy CRC)
 *    after any failure, because the firmware's chunk counter and file offset only reset on
 *    those packets (firmware facts F3/F4).
 *
 * Protocol reference: EvenDemoApp lib/controllers/bmp_update_manager.dart (vendored in this
 * repo) and firmware ble_process_put_req.c / storage_commit_thread.c.
 */
class G1Transport(private val link: Link) {

    enum class Side(val label: String) { LEFT("L"), RIGHT("R") }

    /** What the transport needs from the G1 connection manager. */
    interface Link {
        fun gatt(side: Side): BluetoothGatt?
        fun txChar(side: Side): BluetoothGattCharacteristic?
        fun isConnected(side: Side): Boolean
        /** Blocks until both lenses finished service setup (descriptor writes). */
        @Throws(InterruptedException::class)
        fun awaitServicesReady()
        fun lastConnectionTimestamp(): Long
        fun isKilled(): Boolean
    }

    private class Op(val data: ByteArray, val noResponse: Boolean, val postDelayMs: Long)

    private class Batch(val ops: List<Op>, val abortOnFailure: Boolean) {
        val done = CompletableFuture<Boolean>()
    }

    companion object {
        private const val TAG = "G1Transport"

        private const val WRITE_CALLBACK_TIMEOUT_MS = 1500L
        private const val MAX_BUSY_RETRIES = 25
        private const val BUSY_BACKOFF_MS = 6L
        private const val INITIAL_CONNECTION_DELAY_MS = 350L

        const val BMP_CHUNK_SIZE = 194
        /** Pause between BMP chunks; the official app uses 5 ms on Android. */
        private const val BMP_CHUNK_DELAY_MS = 5L
        private val BMP_ADDRESS = byteArrayOf(0x00, 0x1C, 0x00, 0x00)
        private val BMP_END = byteArrayOf(0x20, 0x0D, 0x0E)
        private const val ACK_OK = 0xC9
        private const val BMP_ACK_TIMEOUT_MS = 3000L
        /**
         * When to send the 0x16 CRC, counted from SENDING the 20 0D 0E end packet. The glasses
         * have two limits (FIRMWARE_FACTS.md §3a, measured 2026-12-17/18, frames that change all
         * three 4 KB sectors):
         *  - too early (< ~2.0 s): their storage thread is still writing, the CRC of what is
         *    committed differs, reply CA, image not shown;
         *  - too late (> ~3.4 s): reply C9 but the image is NOT displayed (gap 3375 ms showed,
         *    3383 ms and above did not; 2.5-2.6 s showed 9/10).
         * 2600 ms sits in the middle of that window.
         */
        const val BMP_CRC_WAIT_MS = 2600L
        /** transferOnce() result when the caller no longer wants the frame (no CRC sent). */
        private const val CANCELLED = "cancelled"
        /** After a failure, poll the busy probe at this interval until both lenses are idle. */
        private const val BMP_IDLE_POLL_MS = 400L
        private const val BMP_IDLE_TIMEOUT_MS = 6000L

        @JvmStatic
        fun buildBmpChunks(image: ByteArray): List<ByteArray> {
            val chunks = ArrayList<ByteArray>((image.size + BMP_CHUNK_SIZE - 1) / BMP_CHUNK_SIZE)
            var index = 0
            var offset = 0
            while (offset < image.size) {
                val end = minOf(offset + BMP_CHUNK_SIZE, image.size)
                val payloadLen = end - offset
                val header = if (index == 0) 6 else 2
                val chunk = ByteArray(header + payloadLen)
                chunk[0] = 0x15
                chunk[1] = (index and 0xFF).toByte()
                if (index == 0) System.arraycopy(BMP_ADDRESS, 0, chunk, 2, 4)
                System.arraycopy(image, offset, chunk, header, payloadLen)
                chunks.add(chunk)
                index++
                offset = end
            }
            return chunks
        }

        /** 0x16 packet: CRC-32 (same parameters as CRC-32/XZ) over address + image, big-endian. */
        @JvmStatic
        fun buildCrcPacket(image: ByteArray): ByteArray {
            val crc = CRC32()
            crc.update(BMP_ADDRESS)
            crc.update(image)
            val v = crc.value
            return byteArrayOf(
                0x16,
                ((v shr 24) and 0xFF).toByte(),
                ((v shr 16) and 0xFF).toByte(),
                ((v shr 8) and 0xFF).toByte(),
                (v and 0xFF).toByte()
            )
        }
    }

    private val writers = mapOf(Side.LEFT to SideWriter(Side.LEFT), Side.RIGHT to SideWriter(Side.RIGHT))
    private val pending = ConcurrentHashMap<String, CompletableFuture<ByteArray>>()
    private val bmpLock = Any()
    @Volatile private var bmpNeedsReset = true
    @Volatile private var stopped = false

    init {
        writers.values.forEach { it.start() }
    }

    // ---------------------------------------------------------------- plain sends

    /** Fire-and-forget write of one packet to the chosen lenses. */
    fun send(data: ByteArray, left: Boolean, right: Boolean, postDelayMs: Long = 0) {
        val op = listOf(Op(data, false, postDelayMs))
        if (right) writers.getValue(Side.RIGHT).submit(Batch(op, false))
        if (left) writers.getValue(Side.LEFT).submit(Batch(op, false))
    }

    /** Fire-and-forget write of several packets; each lens gets them back to back. */
    fun sendBatch(packets: List<ByteArray>, left: Boolean, right: Boolean, postDelayMs: Long = 0) {
        if (packets.isEmpty()) return
        val ops = packets.map { Op(it, false, postDelayMs) }
        if (right) writers.getValue(Side.RIGHT).submit(Batch(ops, false))
        if (left) writers.getValue(Side.LEFT).submit(Batch(ops, false))
    }

    /**
     * Write [data] to one lens and wait for the reply whose first byte equals data[0].
     * Returns the reply, or null on write failure / timeout.
     */
    fun request(side: Side, data: ByteArray, timeoutMs: Long): ByteArray? {
        val f = registerPending(side, data[0])
        val batch = Batch(listOf(Op(data, false, 0)), false)
        writers.getValue(side).submit(batch)
        return awaitReply(side, data[0], f, batch, timeoutMs)
    }

    /** [request] on both lenses in parallel. Result map is keyed by side; value null = no reply. */
    fun requestBoth(data: ByteArray, timeoutMs: Long): Map<Side, ByteArray?> {
        val futures = Side.values().associateWith { registerPending(it, data[0]) }
        val batches = Side.values().associateWith { Batch(listOf(Op(data, false, 0)), false) }
        Side.values().forEach { writers.getValue(it).submit(batches.getValue(it)) }
        return Side.values().associateWith {
            awaitReply(it, data[0], futures.getValue(it), batches.getValue(it), timeoutMs)
        }
    }

    private fun registerPending(side: Side, cmd: Byte): CompletableFuture<ByteArray> {
        val f = CompletableFuture<ByteArray>()
        pending.put(key(side, cmd), f)?.cancel(false)
        return f
    }

    private fun awaitReply(side: Side, cmd: Byte, f: CompletableFuture<ByteArray>, batch: Batch, timeoutMs: Long): ByteArray? {
        val deadline = System.currentTimeMillis() + timeoutMs
        return try {
            val written = batch.done.get(timeoutMs, TimeUnit.MILLISECONDS)
            if (!written) {
                pending.remove(key(side, cmd), f)
                return null
            }
            val left = (deadline - System.currentTimeMillis()).coerceAtLeast(1)
            f.get(left, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            pending.remove(key(side, cmd), f)
            null
        } catch (e: Exception) {
            pending.remove(key(side, cmd), f)
            null
        }
    }

    private fun key(side: Side, cmd: Byte) = "${side.label}:${cmd.toInt() and 0xFF}"

    // ---------------------------------------------------------------- callbacks from G1

    fun onWriteComplete(side: Side, status: Int) {
        writers.getValue(side).onWriteComplete(status)
    }

    /**
     * Called with every notification (already copied out of the characteristic).
     * Completes a pending [request] for this side/command. Never consumes the packet:
     * G1 still runs its normal event handling afterwards.
     */
    fun onNotify(side: Side, data: ByteArray) {
        if (data.isEmpty()) return
        if ((data[0].toInt() and 0xFF) == 0x15) noteChunkReply(side, data)
        pending.remove(key(side, data[0]))?.complete(data)
    }

    // Replies to 0x15 chunks during the current transfer (diagnostics: a CA here means the
    // firmware rejected a chunk index, firmware fact F3).
    private val chunkReplies = ConcurrentHashMap<Side, MutableList<String>>()

    private fun noteChunkReply(side: Side, data: ByteArray) {
        val list = chunkReplies.getOrPut(side) { java.util.Collections.synchronizedList(ArrayList()) }
        if (list.size < 64) list.add(G1Debug.hex(data, 4))
    }

    private fun chunkReplySummary(): String = Side.values().joinToString(", ") { side ->
        val list = chunkReplies[side]?.toList().orEmpty()
        val bad = list.count { !it.startsWith("15 C9") }
        "${side.label} chunk replies ${list.size} (not C9: $bad${if (bad > 0) ", first " + list.first { !it.startsWith("15 C9") } else ""})"
    }

    fun onDisconnected() {
        writers.values.forEach { it.clear() }
        pending.values.forEach { it.cancel(false) }
        pending.clear()
        bmpNeedsReset = true
    }

    fun stop() {
        stopped = true
        onDisconnected()
        writers.values.forEach { it.interrupt() }
    }

    // ---------------------------------------------------------------- BMP

    /**
     * Send a full 1-bit BMP file (already in the glasses' polarity) to both lenses.
     * Blocks the calling thread (~0.5-1 s). Never call from the main thread.
     * Returns true only when both lenses acknowledged end + CRC with C9.
     */
    @JvmOverloads
    fun sendBmp(image: ByteArray, stillWanted: BooleanSupplier? = null): Boolean = sendBmp(image, image, stillWanted)

    /**
     * Per-eye variant (different image per lens, e.g. for the depth-disparity experiment).
     *
     * [stillWanted] is checked right before the 0x16 CRC, which is what makes the glasses show
     * the image. If it returns false (e.g. the head went down and the dashboard was released while
     * the ~3 s transfer was running) the CRC is never sent, the firmware state is reset, and the
     * image is never displayed. Returns false in that case.
     */
    @JvmOverloads
    fun sendBmp(left: ByteArray, right: ByteArray, stillWanted: BooleanSupplier? = null): Boolean {
        val images = mapOf(Side.LEFT to left, Side.RIGHT to right)
        synchronized(bmpLock) {
            val start = System.currentTimeMillis()
            if (!link.isConnected(Side.LEFT) || !link.isConnected(Side.RIGHT)) {
                G1Debug.bmpTransferDone(false, 0, "not connected")
                return false
            }
            if (bmpNeedsReset) {
                resetBmpState()
                bmpNeedsReset = false
            }
            var error = transferOnce(images, stillWanted)
            if (error != null && error != CANCELLED) {
                Bridge.log("$TAG: BMP transfer failed ($error) - resetting firmware state and retrying once")
                G1Debug.bmpRecovery()
                resetBmpState()
                error = if (stillWanted?.asBoolean == false) CANCELLED else transferOnce(images, stillWanted)
                if (error != null && error != CANCELLED) bmpNeedsReset = true
            }
            if (error == CANCELLED) {
                // Chunks and end packet were sent but no CRC: reset so the next transfer starts
                // clean. The reset's dummy CRC mismatches, so the image is not shown.
                resetBmpState()
                G1Debug.bmpTransferCancelled()
                Bridge.log("$TAG: BMP cancelled before the CRC (no longer wanted), not shown")
                return false
            }
            val elapsed = System.currentTimeMillis() - start
            G1Debug.bmpTransferDone(error == null, elapsed, error)
            if (error == null) {
                Bridge.log("$TAG: BMP ok in ${elapsed}ms (${left.size} bytes; $lastTiming)")
            } else {
                Bridge.log("$TAG: BMP FAILED after retry: $error")
                dumpFailedImage(images.getValue(Side.LEFT))
            }
            return error == null
        }
    }

    // Pacing experiments for the intermittent CRC rejections seen on the glasses (2026-12-17,
    // docs/FIRMWARE_FACTS.md section 3). Read per transfer from the G1 Debug screen settings.
    private fun tuning(key: String, default: Long): Long =
        ((GlassesStore.get("core", key) as? Number)?.toLong() ?: default).coerceIn(0, 10_000)

    /** Phase timing of the last transfer attempt, for the logs and the debug screen. */
    @Volatile var lastTiming: String = ""
        private set

    /**
     * Diagnostics: keep up to 20 images that failed even after the retry, named by their CRC,
     * in Android/data/com.mentra.mentra/files/g1_bmp_fail/ (pull with adb). Some images fail
     * every time from an idle lens (e.g. the welcome card), so the content matters.
     */
    private fun dumpFailedImage(image: ByteArray) {
        try {
            val dir = java.io.File(Bridge.getContext().getExternalFilesDir(null), "g1_bmp_fail")
            if (!dir.exists() && !dir.mkdirs()) return
            if ((dir.list()?.size ?: 0) >= 20) return
            val name = G1Debug.hex(buildCrcPacket(image)).replace(" ", "").substring(2) + ".bmp"
            val file = java.io.File(dir, name)
            if (!file.exists()) file.writeBytes(image)
        } catch (e: Exception) {
            Bridge.log("$TAG: could not save failed image: ${e.message}")
        }
    }

    /** One transfer attempt. Returns null on success, [CANCELLED], or an error description. */
    private fun transferOnce(images: Map<Side, ByteArray>, stillWanted: BooleanSupplier? = null): String? {
        chunkReplies.clear()
        val chunkDelay = tuning("g1_bmp_chunk_delay_ms", BMP_CHUNK_DELAY_MS)
        val crcWait = tuning("g1_bmp_crc_wait_ms", BMP_CRC_WAIT_MS)
        val chunkAck = (GlassesStore.get("core", "g1_bmp_chunk_ack") as? Boolean) ?: false
        val t0 = System.currentTimeMillis()
        val batches = Side.values().associateWith { side ->
            Batch(buildBmpChunks(images.getValue(side)).map { Op(it, !chunkAck, chunkDelay) }, true)
        }
        Side.values().forEach { writers.getValue(it).submit(batches.getValue(it)) }
        for (side in Side.values()) {
            val ok = try {
                batches.getValue(side).done.get(20, TimeUnit.SECONDS)
            } catch (e: Exception) {
                false
            }
            if (!ok) return "chunk write failed on ${side.label}"
        }
        val tChunks = System.currentTimeMillis() - t0
        lastTiming = "chunks ${tChunks}ms (delay $chunkDelay, ack $chunkAck)"

        val endSentAt = System.currentTimeMillis()
        var endReplies = requestBoth(BMP_END, BMP_ACK_TIMEOUT_MS)
        if (endReplies.values.any { it == null }) {
            // The official app retries a timed-out end packet; do it once.
            val missing = endReplies.filterValues { it == null }.keys
            val retried = missing.associateWith { request(it, BMP_END, BMP_ACK_TIMEOUT_MS) }
            endReplies = endReplies + retried
        }
        for ((side, reply) in endReplies) {
            if (reply == null) return "no reply to 0x20 on ${side.label}"
            if (reply.size < 2 || (reply[1].toInt() and 0xFF) != ACK_OK) {
                return "0x20 rejected on ${side.label}: ${G1Debug.hex(reply)}"
            }
        }

        val tEnd = System.currentTimeMillis() - t0
        // crcWait counts from sending the end packet (the display window does too), not from its reply.
        val remaining = crcWait - (System.currentTimeMillis() - endSentAt)
        if (remaining > 0) {
            try {
                Thread.sleep(remaining)
            } catch (_: InterruptedException) {
            }
        }
        if (stillWanted?.asBoolean == false) return CANCELLED
        val tCrcStart = System.currentTimeMillis() - t0
        val crcPackets = images.mapValues { buildCrcPacket(it.value) }
        val crcReplies = if (images.getValue(Side.LEFT).contentEquals(images.getValue(Side.RIGHT))) {
            requestBoth(crcPackets.getValue(Side.LEFT), BMP_ACK_TIMEOUT_MS)
        } else {
            Side.values().associateWith { request(it, crcPackets.getValue(it), BMP_ACK_TIMEOUT_MS) }
        }
        lastTiming = "chunks ${tChunks}ms, end@${tEnd}ms, crc@${tCrcStart}ms (${tCrcStart - tChunks}ms after end sent), " +
            "done@${System.currentTimeMillis() - t0}ms (delay $chunkDelay, crc at $crcWait after end, ack $chunkAck)"
        // Reply: 16 c1 c2 c3 c4 <status>. Check both lenses and report both, with what we sent.
        val bad = crcReplies.filter { (_, reply) ->
            reply == null || (reply.size > 5 && (reply[5].toInt() and 0xFF) != ACK_OK)
        }
        if (bad.isNotEmpty()) {
            val detail = Side.values().joinToString("; ") { side ->
                val reply = crcReplies[side]
                "${side.label} sent ${G1Debug.hex(crcPackets.getValue(side))} got ${reply?.let { G1Debug.hex(it, 6) } ?: "no reply"}"
            }
            val img = images.getValue(Side.LEFT)
            return "CRC rejected on ${bad.keys.joinToString("+") { it.label }}: $detail; " +
                "image ${img.size} bytes; ${chunkReplySummary()}; $lastTiming"
        }
        return null
    }

    /**
     * Firmware recovery after an aborted transfer: 20 0D 0E resets the chunk counter (F3),
     * 0x16 resets the write offset / base address / last CRC (F4).
     *
     * Then wait until both lenses are idle. A dummy `16 00 00 00 00` is answered C9 only when the
     * lens's storage thread has committed everything and its CRC state is back to 0; while it is
     * still writing a rejected image it answers CA. Seen 2026-12-18: after a burst of rejected
     * transfers the left lens stayed busy for minutes because every retry was sent before it had
     * caught up, so every retry failed too (FIRMWARE_FACTS.md 3a). Retrying only once both lenses
     * are idle breaks that cascade.
     */
    private fun resetBmpState() {
        val start = System.currentTimeMillis()
        val end = requestBoth(BMP_END, 600)
        var probes = 0
        var crc: Map<Side, ByteArray?>
        var idle: Boolean
        while (true) {
            crc = requestBoth(byteArrayOf(0x16, 0, 0, 0, 0), 600)
            probes++
            idle = crc.values.all { it != null && it.size > 5 && (it[5].toInt() and 0xFF) == ACK_OK }
            if (idle || stopped || System.currentTimeMillis() - start > BMP_IDLE_TIMEOUT_MS) break
            if (!link.isConnected(Side.LEFT) || !link.isConnected(Side.RIGHT)) break
            try {
                Thread.sleep(BMP_IDLE_POLL_MS)
            } catch (_: InterruptedException) {
                break
            }
        }
        Bridge.log("$TAG: BMP reset: ${if (idle) "idle" else "STILL BUSY"} after $probes probe(s), " +
            "${System.currentTimeMillis() - start}ms; " + Side.values().joinToString("; ") { s ->
                "${s.label} 20->${end[s]?.let { G1Debug.hex(it, 2) } ?: "none"} 16->${crc[s]?.let { G1Debug.hex(it, 6) } ?: "none"}"
            })
        try {
            Thread.sleep(100)
        } catch (_: InterruptedException) {
        }
    }

    // ---------------------------------------------------------------- writer thread

    private inner class SideWriter(private val side: Side) : Thread("G1Writer-${side.label}") {
        private val queue = LinkedBlockingQueue<Batch>()
        @Volatile private var writeLatch: CountDownLatch? = null
        @Volatile private var writeStatus = BluetoothGatt.GATT_SUCCESS

        init {
            isDaemon = true
        }

        fun submit(batch: Batch) {
            if (stopped) {
                batch.done.complete(false)
                return
            }
            queue.offer(batch)
        }

        fun clear() {
            val drained = ArrayList<Batch>()
            queue.drainTo(drained)
            drained.forEach { it.done.complete(false) }
            writeLatch?.countDown()
        }

        fun onWriteComplete(status: Int) {
            writeStatus = status
            writeLatch?.countDown()
        }

        override fun run() {
            while (!stopped && !link.isKilled()) {
                val batch = try {
                    queue.take()
                } catch (e: InterruptedException) {
                    break
                }
                try {
                    link.awaitServicesReady()
                    val since = System.currentTimeMillis() - link.lastConnectionTimestamp()
                    if (since in 0 until INITIAL_CONNECTION_DELAY_MS) sleep(INITIAL_CONNECTION_DELAY_MS - since)

                    var allOk = true
                    for (op in batch.ops) {
                        val ok = writeOne(op)
                        if (!ok) {
                            allOk = false
                            if (batch.abortOnFailure) break
                        }
                        if (op.postDelayMs > 0) sleep(op.postDelayMs)
                    }
                    batch.done.complete(allOk)
                } catch (e: InterruptedException) {
                    batch.done.complete(false)
                    if (stopped) break
                } catch (e: Exception) {
                    Bridge.log("$TAG: writer ${side.label} error: ${e.message}")
                    batch.done.complete(false)
                }
            }
        }

        private fun writeOne(op: Op): Boolean {
            var attempt = 0
            while (true) {
                val gatt = link.gatt(side)
                val ch = link.txChar(side)
                if (gatt == null || ch == null || !link.isConnected(side)) return false

                val latch = CountDownLatch(1)
                writeLatch = latch
                writeStatus = BluetoothGatt.GATT_SUCCESS
                if (startWrite(gatt, ch, op.data, op.noResponse)) {
                    G1Debug.tx(side.label, op.data)
                    if (!latch.await(WRITE_CALLBACK_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                        Bridge.log("$TAG: ${side.label} write callback timeout for ${G1Debug.hex(op.data, 4)}")
                        G1Debug.writeFailure()
                        return false
                    }
                    if (writeStatus != BluetoothGatt.GATT_SUCCESS) {
                        Bridge.log("$TAG: ${side.label} write status $writeStatus for ${G1Debug.hex(op.data, 4)}")
                        G1Debug.writeFailure()
                        return false
                    }
                    return true
                }
                // Stack refused the write (previous operation still in flight): back off, retry.
                attempt++
                G1Debug.writeRetry()
                if (attempt > MAX_BUSY_RETRIES) {
                    Bridge.log("$TAG: ${side.label} write refused $attempt times, dropping ${G1Debug.hex(op.data, 4)}")
                    G1Debug.writeFailure()
                    return false
                }
                sleep(BUSY_BACKOFF_MS * minOf(attempt, 5))
            }
        }

        @SuppressLint("MissingPermission")
        @Suppress("DEPRECATION")
        private fun startWrite(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, data: ByteArray, noResponse: Boolean): Boolean {
            val type = if (noResponse) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                       else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            return try {
                if (Build.VERSION.SDK_INT >= 33) {
                    gatt.writeCharacteristic(ch, data, type) == BluetoothStatusCodes.SUCCESS
                } else {
                    ch.writeType = type
                    ch.value = data
                    gatt.writeCharacteristic(ch)
                }
            } catch (e: Exception) {
                Bridge.log("$TAG: ${side.label} writeCharacteristic threw ${e.message}")
                false
            }
        }
    }
}
