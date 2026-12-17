package com.mentra.core.featurelib.totp

import java.net.URLDecoder

/** A decoded `otpauth://totp/...` URI, as found in a 2FA QR code. */
data class OtpAuthEntry(
    val issuer: String,
    val accountName: String,
    val secret: ByteArray,
    val algorithm: TotpAlgorithm = TotpAlgorithm.SHA1,
    val digits: Int = 6,
    val period: Int = 30,
) {
    override fun equals(other: Any?) = other is OtpAuthEntry && issuer == other.issuer &&
        accountName == other.accountName && secret.contentEquals(other.secret) &&
        algorithm == other.algorithm && digits == other.digits && period == other.period

    override fun hashCode() = issuer.hashCode() * 31 + accountName.hashCode()

    override fun toString() = "OtpAuthEntry($issuer:$accountName, $algorithm, $digits, ${period}s, secret=***)"
}

class OtpAuthParseException(message: String) : IllegalArgumentException(message)

/**
 * Parser for the Key URI format (github.com/google/google-authenticator/wiki/Key-Uri-Format):
 * `otpauth://totp/Issuer:account?secret=BASE32&issuer=Issuer&algorithm=SHA1&digits=6&period=30`.
 * Only TOTP is accepted.
 */
object OtpAuthUri {

    fun parse(uri: String): OtpAuthEntry {
        val s = uri.trim()
        val prefix = "otpauth://"
        if (!s.regionMatches(0, prefix, 0, prefix.length, ignoreCase = true)) throw OtpAuthParseException("not an otpauth URI")
        val rest = s.substring(prefix.length)
        val slash = rest.indexOf('/')
        if (slash < 0) throw OtpAuthParseException("missing type")
        val type = rest.substring(0, slash).lowercase()
        if (type != "totp") throw OtpAuthParseException("unsupported type: $type")
        val afterType = rest.substring(slash + 1)
        val q = afterType.indexOf('?')
        val labelRaw = if (q >= 0) afterType.substring(0, q) else afterType
        val query = if (q >= 0) afterType.substring(q + 1) else ""

        val params = HashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val k = decode(if (eq >= 0) pair.substring(0, eq) else pair).lowercase()
            val v = if (eq >= 0) decode(pair.substring(eq + 1)) else ""
            params.putIfAbsent(k, v)
        }

        val label = decode(labelRaw).trim()
        val colon = label.indexOf(':')
        val labelIssuer = if (colon >= 0) label.substring(0, colon).trim() else ""
        val account = (if (colon >= 0) label.substring(colon + 1) else label).trim()
        val issuer = params["issuer"]?.trim()?.takeIf { it.isNotEmpty() } ?: labelIssuer

        val secretText = params["secret"] ?: throw OtpAuthParseException("missing secret")
        val secret = try { Base32.decode(secretText) } catch (e: IllegalArgumentException) {
            throw OtpAuthParseException("bad secret: ${e.message}")
        }
        if (secret.isEmpty()) throw OtpAuthParseException("empty secret")

        val algorithm = try { TotpAlgorithm.parse(params["algorithm"]) } catch (e: IllegalArgumentException) {
            throw OtpAuthParseException(e.message ?: "bad algorithm")
        }
        val digits = params["digits"]?.toIntOrNull() ?: if (params.containsKey("digits")) throw OtpAuthParseException("bad digits") else 6
        if (digits != 6 && digits != 7 && digits != 8) throw OtpAuthParseException("unsupported digits: $digits")
        val period = params["period"]?.toIntOrNull() ?: if (params.containsKey("period")) throw OtpAuthParseException("bad period") else 30
        if (period !in 1..300) throw OtpAuthParseException("unsupported period: $period")

        if (issuer.isEmpty() && account.isEmpty()) throw OtpAuthParseException("no issuer or account name")
        return OtpAuthEntry(issuer, account, secret, algorithm, digits, period)
    }

    /** Builds a URI (for export/backup screens). */
    fun build(e: OtpAuthEntry): String {
        fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        val label = if (e.issuer.isNotEmpty()) "${enc(e.issuer)}:${enc(e.accountName)}" else enc(e.accountName)
        return "otpauth://totp/$label?secret=${Base32.encode(e.secret)}" +
            (if (e.issuer.isNotEmpty()) "&issuer=${enc(e.issuer)}" else "") +
            "&algorithm=${e.algorithm.name}&digits=${e.digits}&period=${e.period}"
    }

    // URLDecoder turns '+' into ' ', which is what authenticator apps expect in labels.
    private fun decode(s: String): String = try { URLDecoder.decode(s, "UTF-8") } catch (e: IllegalArgumentException) {
        throw OtpAuthParseException("bad percent-encoding")
    }
}
