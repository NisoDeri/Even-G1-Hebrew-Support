package com.mentra.core.sgcs

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class G1PacketTest {

    @Test
    fun heartbeatLengthIsLittleEndianBeforeSeq() {
        // 25 06 00 <seq> 04 <seq>: bytes 1-2 = total length 6 as u16 LE
        assertArrayEquals(byteArrayOf(0x25, 0x06, 0x00, 0x07, 0x04, 0x07), G1.buildHeartbeat(7))
        val p = G1.buildHeartbeat(300)
        assertEquals(6, (p[1].toInt() and 0xFF) or ((p[2].toInt() and 0xFF) shl 8))
        assertEquals(300 and 0xFF, p[3].toInt() and 0xFF)
        assertEquals(p.size, (p[1].toInt() and 0xFF) or ((p[2].toInt() and 0xFF) shl 8))
    }
}
