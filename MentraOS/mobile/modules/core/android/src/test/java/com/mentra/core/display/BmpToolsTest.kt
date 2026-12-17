package com.mentra.core.display

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BmpToolsTest {

    /** Minimal 1-bit BMP (BitmapJavaUtils layout): 62-byte header, rows padded to 4 bytes. */
    private fun bmp(width: Int, height: Int, setPixels: List<Pair<Int, Int>>): ByteArray {
        val rowBytes = ((width + 31) / 32) * 4
        val out = ByteArray(62 + rowBytes * height)
        out[0] = 'B'.code.toByte(); out[1] = 'M'.code.toByte()
        fun putInt(off: Int, v: Int) { for (i in 0..3) out[off + i] = ((v shr (8 * i)) and 0xFF).toByte() }
        putInt(18, width)
        putInt(22, height)
        for ((x, row) in setPixels) {
            val i = 62 + row * rowBytes + x / 8
            out[i] = (out[i].toInt() or (1 shl (7 - x % 8))).toByte()
        }
        return out
    }

    private fun pixel(b: ByteArray, width: Int, x: Int, row: Int): Int {
        val rowBytes = ((width + 31) / 32) * 4
        return (b[62 + row * rowBytes + x / 8].toInt() shr (7 - x % 8)) and 1
    }

    @Test
    fun shiftRightMovesPixels() {
        val src = bmp(40, 2, listOf(5 to 0, 10 to 1))
        val out = BmpTools.shiftHorizontally(src, 3)
        assertEquals(1, pixel(out, 40, 8, 0))
        assertEquals(0, pixel(out, 40, 5, 0))
        assertEquals(1, pixel(out, 40, 13, 1))
        assertArrayEquals(src.copyOfRange(0, 62), out.copyOfRange(0, 62))
    }

    @Test
    fun shiftLeftAndOutOfBounds() {
        val src = bmp(40, 1, listOf(1 to 0, 39 to 0))
        val out = BmpTools.shiftHorizontally(src, -2)
        assertEquals(0, pixel(out, 40, 1, 0))  // shifted off the left edge
        assertEquals(1, pixel(out, 40, 37, 0))
        assertEquals(0, pixel(out, 40, 39, 0))
    }

    @Test
    fun zeroShiftIsIdentity() {
        val src = bmp(576, 136, listOf(0 to 0, 575 to 135))
        assertArrayEquals(src, BmpTools.shiftHorizontally(src, 0))
    }
}
