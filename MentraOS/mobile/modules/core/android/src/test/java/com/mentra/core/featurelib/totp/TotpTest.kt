package com.mentra.core.featurelib.totp

import com.mentra.core.featurelib.text.DisplaySpec
import com.mentra.core.featurelib.voice.ActionRegistry
import com.mentra.core.featurelib.voice.IntentParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TotpTest {

    private val seed20 = "12345678901234567890".toByteArray()
    private val seed32 = "12345678901234567890123456789012".toByteArray()
    private val seed64 = "1234567890123456789012345678901234567890123456789012345678901234".toByteArray()

    /** RFC 6238 Appendix B. */
    @Test fun rfc6238Vectors() {
        val vectors = listOf(
            Triple(59L, "94287082", listOf("46119246", "90693936")),
            Triple(1111111109L, "07081804", listOf("68084774", "25091201")),
            Triple(1111111111L, "14050471", listOf("67062674", "99943326")),
            Triple(1234567890L, "89005924", listOf("91819424", "93441116")),
            Triple(2000000000L, "69279037", listOf("90698825", "38618901")),
            Triple(20000000000L, "65353130", listOf("77737706", "47863826")),
        )
        for ((t, sha1, others) in vectors) {
            val ms = t * 1000
            assertEquals("SHA1 @$t", sha1, Totp.totp(seed20, ms, 8, 30, TotpAlgorithm.SHA1))
            assertEquals("SHA256 @$t", others[0], Totp.totp(seed32, ms, 8, 30, TotpAlgorithm.SHA256))
            assertEquals("SHA512 @$t", others[1], Totp.totp(seed64, ms, 8, 30, TotpAlgorithm.SHA512))
        }
    }

    /** RFC 4226 Appendix D. */
    @Test fun rfc4226HotpVectors() {
        val expected = listOf("755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489")
        expected.forEachIndexed { i, e -> assertEquals(e, Totp.hotp(seed20, i.toLong())) }
    }

    @Test fun sixDigitsIsTailOfEight() {
        assertEquals("287082", Totp.totp(seed20, 59_000, 6))
    }

    @Test fun secondsLeft() {
        assertEquals(30, Totp.secondsLeft(0))
        assertEquals(1, Totp.secondsLeft(59_000))
        assertEquals(18, Totp.secondsLeft(12_500))
    }

    @Test fun base32RoundTrip() {
        assertArrayEquals(seed20, Base32.decode("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"))
        assertArrayEquals(seed20, Base32.decode("gezd gnbv gy3t qojq gezd gnbv gy3t qojq"))
        assertEquals("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", Base32.encode(seed20))
        assertArrayEquals("foobar".toByteArray(), Base32.decode("MZXW6YTBOI======"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun base32RejectsBadChars() { Base32.decode("ABC1") }

    @Test fun parsesFullUri() {
        val e = OtpAuthUri.parse(
            "otpauth://totp/ACME%20Co:john.doe@email.com?secret=HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ&issuer=ACME%20Co&algorithm=SHA256&digits=8&period=60",
        )
        assertEquals("ACME Co", e.issuer)
        assertEquals("john.doe@email.com", e.accountName)
        assertEquals(TotpAlgorithm.SHA256, e.algorithm)
        assertEquals(8, e.digits)
        assertEquals(60, e.period)
        assertEquals(20, e.secret.size)
    }

    @Test fun parsesMinimalUriWithDefaults() {
        val e = OtpAuthUri.parse("otpauth://totp/GitHub:me?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ")
        assertEquals("GitHub", e.issuer)
        assertEquals("me", e.accountName)
        assertEquals(TotpAlgorithm.SHA1, e.algorithm)
        assertEquals(6, e.digits)
        assertEquals(30, e.period)
        assertEquals(e, OtpAuthUri.parse(OtpAuthUri.build(e)))
    }

    @Test fun issuerParamWinsAndLabelWithoutIssuer() {
        assertEquals("Google", OtpAuthUri.parse("otpauth://totp/me%40gmail.com?secret=GEZDGNBV&issuer=Google").issuer)
        assertEquals("me@gmail.com", OtpAuthUri.parse("otpauth://totp/me%40gmail.com?secret=GEZDGNBV&issuer=Google").accountName)
    }

    @Test fun rejectsBadUris() {
        val bad = listOf(
            "https://example.com",
            "otpauth://hotp/X:y?secret=GEZDGNBV&counter=1",
            "otpauth://totp/X:y",
            "otpauth://totp/X:y?secret=!!!",
            "otpauth://totp/X:y?secret=GEZDGNBV&algorithm=MD5",
            "otpauth://totp/X:y?secret=GEZDGNBV&digits=5",
            "otpauth://totp/X:y?secret=GEZDGNBV&period=0",
        )
        for (u in bad) {
            try { OtpAuthUri.parse(u); throw AssertionError("accepted $u") } catch (_: OtpAuthParseException) {}
        }
    }

    private fun service(timeMs: Long = 59_000): TotpService {
        val s = TotpService(InMemorySecretStore(), clock = { timeMs }, spec = DisplaySpec())
        s.addUri("otpauth://totp/GitHub:nissim?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ")
        s.addUri("otpauth://totp/Google:me%40gmail.com?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&digits=8", aliases = listOf("עבודה"))
        s.addUri("otpauth://totp/Microsoft:work?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ")
        return s
    }

    @Test fun findsAccountsBySpokenName() {
        val s = service()
        assertEquals("GitHub", s.find("github")!!.issuer)
        assertEquals("GitHub", s.find("GitHub")!!.issuer)
        assertEquals("GitHub", s.find("גיטהאב")!!.issuer)
        assertEquals("GitHub", s.find("git hub")!!.issuer)
        assertEquals("Google", s.find("לגוגל")!!.issuer)
        assertEquals("Google", s.find("עבודה")!!.issuer)
        assertEquals("Microsoft", s.find("מיקרוסופט")!!.issuer)
        assertEquals("Microsoft", s.find("microsft")!!.issuer) // typo
        assertNull(s.find("amazon"))
    }

    @Test fun linesShowGroupedCodeAndTimeLeft() {
        val s = service(59_000)
        val c = s.code(s.find("github")!!)!!
        assertEquals("287082", c.code)
        assertEquals(listOf("GitHub", "287 082", "עוד 1 שניות"), s.lines(c))
        val g = s.code(s.find("google")!!)!!
        assertEquals("9428 7082", g.grouped)
    }

    @Test fun voiceActionsEndToEnd() {
        val s = service()
        val reg = ActionRegistry().registerAll(*s.actions().toTypedArray())
        val p = IntentParser()
        val r = reg.execute(p.parse("תראה קוד של גיטהאב")!!)
        assertTrue(r.ok)
        assertEquals("287 082", r.lines[1])
        assertTrue(reg.execute(p.parse("show code for GitHub")!!).ok)
        assertTrue(reg.execute(p.parse("קוד אימות לגוגל")!!).ok)
        assertFalse(reg.execute(p.parse("show code for amazon")!!).ok)
        val list = reg.execute(p.parse("list accounts")!!)
        assertEquals(listOf("GitHub, Google,", "Microsoft"), list.lines)
    }

    @Test fun accountListPersistsWithoutSecrets() {
        val store = InMemorySecretStore()
        val s = TotpService(store, clock = { 59_000 })
        s.addUri("otpauth://totp/GitHub:me?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ")
        val json = s.exportAccountsJson()
        assertFalse(json.contains("GEZDGNBV"))
        val t = TotpService(store, clock = { 59_000 })
        t.importAccountsJson(json)
        assertEquals("287082", t.code(t.find("github")!!)!!.code)
    }

    @Test fun removeDeletesSecret() {
        val store = InMemorySecretStore()
        val s = TotpService(store)
        val a = s.addUri("otpauth://totp/GitHub:me?secret=GEZDGNBV")
        s.remove(a.id)
        assertTrue(store.ids().isEmpty())
        assertTrue(s.accounts().isEmpty())
    }
}
