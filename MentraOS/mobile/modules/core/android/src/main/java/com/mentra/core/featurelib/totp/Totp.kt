package com.mentra.core.featurelib.totp

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class TotpAlgorithm(val macName: String) {
    SHA1("HmacSHA1"), SHA256("HmacSHA256"), SHA512("HmacSHA512");

    companion object {
        fun parse(s: String?): TotpAlgorithm = when (s?.uppercase()?.replace("-", "")) {
            null, "", "SHA1" -> SHA1
            "SHA256" -> SHA256
            "SHA512" -> SHA512
            else -> throw IllegalArgumentException("unsupported algorithm: $s")
        }
    }
}

/** HOTP (RFC 4226) and TOTP (RFC 6238). */
object Totp {

    private val POW10 = longArrayOf(1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000, 100_000_000, 1_000_000_000, 10_000_000_000)

    fun hotp(secret: ByteArray, counter: Long, digits: Int = 6, algorithm: TotpAlgorithm = TotpAlgorithm.SHA1): String {
        require(digits in 6..10) { "digits must be 6..10" }
        val mac = Mac.getInstance(algorithm.macName)
        mac.init(SecretKeySpec(secret, "RAW"))
        val msg = ByteArray(8)
        var c = counter
        for (i in 7 downTo 0) { msg[i] = (c and 0xFF).toByte(); c = c ushr 8 }
        val h = mac.doFinal(msg)
        val off = h[h.size - 1].toInt() and 0x0F
        val bin = ((h[off].toInt() and 0x7F) shl 24) or
            ((h[off + 1].toInt() and 0xFF) shl 16) or
            ((h[off + 2].toInt() and 0xFF) shl 8) or
            (h[off + 3].toInt() and 0xFF)
        val code = bin.toLong() % POW10[digits]
        return code.toString().padStart(digits, '0')
    }

    fun counterAt(timeMillis: Long, period: Int = 30, t0Seconds: Long = 0): Long =
        Math.floorDiv(timeMillis / 1000 - t0Seconds, period.toLong())

    fun totp(
        secret: ByteArray,
        timeMillis: Long,
        digits: Int = 6,
        period: Int = 30,
        algorithm: TotpAlgorithm = TotpAlgorithm.SHA1,
    ): String = hotp(secret, counterAt(timeMillis, period), digits, algorithm)

    /** Seconds until the current code expires (1..period). */
    fun secondsLeft(timeMillis: Long, period: Int = 30): Int =
        (period - Math.floorMod(timeMillis / 1000, period.toLong())).toInt()
}

/** RFC 4648 Base32 (the otpauth secret encoding). Case-insensitive; spaces, dashes and padding ignored. */
object Base32 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun decode(input: String): ByteArray {
        val clean = input.uppercase().filter { it != '=' && it != ' ' && it != '-' }
        val out = java.io.ByteArrayOutputStream(clean.length * 5 / 8)
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            val v = ALPHABET.indexOf(ch)
            require(v >= 0) { "invalid base32 character: '$ch'" }
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                out.write((buffer shr (bits - 8)) and 0xFF)
                bits -= 8
            }
        }
        return out.toByteArray()
    }

    fun encode(data: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                sb.append(ALPHABET[(buffer shr (bits - 5)) and 31])
                bits -= 5
            }
        }
        if (bits > 0) sb.append(ALPHABET[(buffer shl (5 - bits)) and 31])
        return sb.toString()
    }
}
