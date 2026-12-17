package com.mentra.core.display

/**
 * Pure helpers on 1-bit BMP files as produced by BitmapJavaUtils.convertBitmapTo1BitBmpBytes
 * (62-byte header, bottom-up rows padded to 4 bytes, MSB = leftmost pixel, 1 = black/"off"
 * before G1 inversion). No Android dependencies so they can be unit-tested on the JVM.
 */
object BmpTools {
    const val HEADER = 62

    fun width(bmp: ByteArray): Int = readIntLE(bmp, 18)
    fun height(bmp: ByteArray): Int = readIntLE(bmp, 22)

    /**
     * Shift the image [dx] pixels to the right (negative = left). Pixels shifted in are
     * background (bit 0 = white in BitmapJavaUtils polarity, i.e. dark on the glasses).
     */
    fun shiftHorizontally(bmp: ByteArray, dx: Int): ByteArray {
        if (dx == 0 || bmp.size <= HEADER) return bmp
        val w = width(bmp)
        val h = Math.abs(height(bmp))
        val rowBytes = ((w + 31) / 32) * 4
        val out = bmp.copyOf()
        for (row in 0 until h) {
            val base = HEADER + row * rowBytes
            if (base + rowBytes > bmp.size) break
            for (x in 0 until w) {
                val srcX = x - dx
                val bit = if (srcX in 0 until w) getBit(bmp, base, srcX) else 0
                setBit(out, base, x, bit)
            }
        }
        return out
    }

    private fun getBit(b: ByteArray, base: Int, x: Int): Int =
        (b[base + x / 8].toInt() shr (7 - x % 8)) and 1

    private fun setBit(b: ByteArray, base: Int, x: Int, bit: Int) {
        val i = base + x / 8
        val mask = 1 shl (7 - x % 8)
        b[i] = if (bit == 1) (b[i].toInt() or mask).toByte() else (b[i].toInt() and mask.inv()).toByte()
    }

    private fun readIntLE(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)
}
