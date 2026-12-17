package com.mentra.core.sgcs.g1

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class G1TransportTest {

    /** Full-screen 576x136 1-bit BMP: 62-byte header + 72 bytes/row * 136 rows. */
    private fun fullScreenImage(): ByteArray = ByteArray(62 + 72 * 136) { (it * 31 + 7).toByte() }

    @Test
    fun chunksFollowOfficialLayout() {
        val image = fullScreenImage()
        val chunks = G1Transport.buildBmpChunks(image)

        assertEquals(51, chunks.size) // 9854 / 194 rounded up

        // First chunk: 15 00 | 00 1C 00 00 (address) | 194 bytes
        val first = chunks[0]
        assertEquals(0x15, first[0].toInt() and 0xFF)
        assertEquals(0x00, first[1].toInt() and 0xFF)
        assertArrayEquals(byteArrayOf(0x00, 0x1C, 0x00, 0x00), first.copyOfRange(2, 6))
        assertEquals(6 + 194, first.size)

        // Other chunks: 15 <index> | payload
        for (i in 1 until chunks.size) {
            assertEquals(0x15, chunks[i][0].toInt() and 0xFF)
            assertEquals(i, chunks[i][1].toInt() and 0xFF)
        }

        // Payload reassembles to the image exactly
        val payload = chunks.mapIndexed { i, c -> c.copyOfRange(if (i == 0) 6 else 2, c.size) }
            .fold(ByteArray(0)) { acc, b -> acc + b }
        assertArrayEquals(image, payload)
        // Every packet fits the 251-byte MTU (248 byte payload)
        chunks.forEach { assert(it.size <= 248) }
    }

    @Test
    fun chunkIndexWrapsAt256() {
        val chunks = G1Transport.buildBmpChunks(ByteArray(194 * 300))
        assertEquals(300, chunks.size)
        assertEquals(0, chunks[256][1].toInt() and 0xFF)
        assertEquals(43, chunks[299][1].toInt() and 0xFF)
    }

    /** Independent bit-by-bit CRC-32/XZ (reflected 0xEDB88320, init/xorout 0xFFFFFFFF). */
    private fun crc32xz(data: ByteArray): Long {
        var crc = 0xFFFFFFFFL
        for (b in data) {
            crc = crc xor (b.toLong() and 0xFF)
            repeat(8) {
                crc = if (crc and 1L != 0L) (crc ushr 1) xor 0xEDB88320L else crc ushr 1
            }
        }
        return crc xor 0xFFFFFFFFL
    }

    @Test
    fun referenceCrcIsCrc32Xz() {
        // Standard check value of CRC-32/XZ
        assertEquals(0xCBF43926L, crc32xz("123456789".toByteArray()))
    }

    @Test
    fun crcPacketIsBigEndianCrcOfAddressPlusImage() {
        val image = fullScreenImage()
        val pkt = G1Transport.buildCrcPacket(image)
        val expected = crc32xz(byteArrayOf(0x00, 0x1C, 0x00, 0x00) + image)

        assertEquals(5, pkt.size)
        assertEquals(0x16, pkt[0].toInt() and 0xFF)
        val got = ((pkt[1].toLong() and 0xFF) shl 24) or ((pkt[2].toLong() and 0xFF) shl 16) or
            ((pkt[3].toLong() and 0xFF) shl 8) or (pkt[4].toLong() and 0xFF)
        assertEquals(expected, got)
    }

    @Test
    fun hexRoundTrip() {
        val bytes = G1Debug.parseHex("0x25, 06 00 0A")!!
        assertArrayEquals(byteArrayOf(0x25, 0x06, 0x00, 0x0A), bytes)
        assertEquals("25 06 00 0A", G1Debug.hex(bytes))
        assertEquals(null, G1Debug.parseHex("123"))
    }
}
