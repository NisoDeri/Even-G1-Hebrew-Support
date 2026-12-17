package com.mentra.core.featurelib.totp

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mentra.core.featurelib.text.DisplaySpec
import com.mentra.core.featurelib.text.TextFit
import com.mentra.core.featurelib.voice.Action
import com.mentra.core.featurelib.voice.ActionIds
import com.mentra.core.featurelib.voice.ActionParams
import com.mentra.core.featurelib.voice.ActionResult
import com.mentra.core.featurelib.voice.ParamSpec
import com.mentra.core.featurelib.voice.ParamType
import java.util.UUID

/**
 * Where TOTP secrets live. The account list (names, digits, ...) is not secret; only the key bytes are.
 * On the phone use `device.KeystoreSecretStore` (AES-GCM key in the Android Keystore).
 */
interface SecretStore {
    fun put(id: String, secret: ByteArray)
    fun get(id: String): ByteArray?
    fun remove(id: String)
    fun ids(): Set<String>
}

/** For tests and previews. */
class InMemorySecretStore : SecretStore {
    private val map = HashMap<String, ByteArray>()
    @Synchronized override fun put(id: String, secret: ByteArray) { map[id] = secret.copyOf() }
    @Synchronized override fun get(id: String) = map[id]?.copyOf()
    @Synchronized override fun remove(id: String) { map.remove(id) }
    @Synchronized override fun ids() = map.keys.toSet()
}

/** Account metadata (no secret). */
data class TotpAccount(
    val id: String,
    val issuer: String,
    val accountName: String,
    val algorithm: TotpAlgorithm = TotpAlgorithm.SHA1,
    val digits: Int = 6,
    val period: Int = 30,
    /** Extra spoken names, e.g. "עבודה" for a work Google account. */
    val aliases: List<String> = emptyList(),
) {
    val displayName: String get() = issuer.ifEmpty { accountName }
}

data class TotpCode(val account: TotpAccount, val code: String, val secondsLeft: Int) {
    /** "123 456" / "1234 5678": grouped for reading at a glance. */
    val grouped: String get() = if (code.length >= 6) code.substring(0, code.length / 2) + " " + code.substring(code.length / 2) else code
}

/**
 * The 2FA feature: accounts, code generation with an injected clock, spoken-name lookup and the
 * show_code / list_accounts actions.
 */
class TotpService(
    private val store: SecretStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val spec: DisplaySpec = DisplaySpec.DEFAULT,
) {
    private val accounts = LinkedHashMap<String, TotpAccount>()

    @Synchronized
    fun add(entry: OtpAuthEntry, aliases: List<String> = emptyList(), id: String = UUID.randomUUID().toString()): TotpAccount {
        val acc = TotpAccount(id, entry.issuer, entry.accountName, entry.algorithm, entry.digits, entry.period, aliases)
        store.put(id, entry.secret)
        accounts[id] = acc
        return acc
    }

    fun addUri(uri: String, aliases: List<String> = emptyList()): TotpAccount = add(OtpAuthUri.parse(uri), aliases)

    @Synchronized
    fun remove(id: String) { accounts.remove(id); store.remove(id) }

    @Synchronized
    fun accounts(): List<TotpAccount> = accounts.values.toList()

    fun code(account: TotpAccount): TotpCode? {
        val secret = store.get(account.id) ?: return null
        val now = clock()
        return TotpCode(
            account,
            Totp.totp(secret, now, account.digits, account.period, account.algorithm),
            Totp.secondsLeft(now, account.period),
        )
    }

    /** Best account for a spoken or typed name, or null. */
    fun find(spoken: String): TotpAccount? = AccountMatcher.best(spoken, accounts())

    /**
     * Lines for one code, e.g. ["GitHub", "123 456", "עוד 18 שניות"].
     * The code changes every period, so the caller redraws only when [TotpCode.code] changes
     * (and hides the screen after a short time), never every second.
     */
    fun lines(code: TotpCode): List<String> {
        val w = spec.maxCharsPerLine
        val out = mutableListOf(TextFit.truncate(code.account.displayName, w), code.grouped)
        if (spec.maxLines >= 3) out += "עוד ${code.secondsLeft} שניות"
        return out.take(spec.maxLines)
    }

    fun listLines(): List<String> {
        val names = accounts().map { it.displayName }
        if (names.isEmpty()) return listOf("אין חשבונות 2FA")
        return TextFit.wrapClamped(names.joinToString(", "), spec.maxCharsPerLine, spec.maxLines)
    }

    // ---- persistence of the (non-secret) account list ----

    fun exportAccountsJson(): String = Gson().toJson(accounts())

    @Synchronized
    fun importAccountsJson(json: String) {
        val type = object : TypeToken<List<TotpAccount>>() {}.type
        val list: List<TotpAccount> = Gson().fromJson(json, type) ?: emptyList()
        accounts.clear()
        for (a in list) accounts[a.id] = a.copy(aliases = a.aliases ?: emptyList()) // gson may leave null
    }

    // ---- actions ----

    fun actions(): List<Action> = listOf(showCodeAction(), listAccountsAction())

    private fun showCodeAction() = object : Action {
        override val id = ActionIds.SHOW_CODE
        override val descriptionEn = "Show the current 2FA code for an account"
        override val descriptionHe = "הצגת קוד אימות דו-שלבי לחשבון"
        override val params = listOf(ParamSpec("account", ParamType.STRING, "Account or service name", "שם החשבון או השירות"))
        override fun execute(params: ActionParams): ActionResult {
            val spoken = params.string("account")
            val acc = find(spoken) ?: return ActionResult(false, listOf(TextFit.truncate("לא נמצא: $spoken", spec.maxCharsPerLine)))
            val c = code(acc) ?: return ActionResult.fail("אין מפתח ל-${acc.displayName}")
            return ActionResult.ok(lines(c))
        }
    }

    private fun listAccountsAction() = object : Action {
        override val id = ActionIds.LIST_ACCOUNTS
        override val descriptionEn = "List the 2FA accounts"
        override val descriptionHe = "רשימת חשבונות האימות"
        override fun execute(params: ActionParams) = ActionResult.ok(listLines())
    }
}

/** Fuzzy match of a spoken service name ("גיטהאב", "לגוגל", "git hub") to an account. */
object AccountMatcher {

    /** Hebrew spellings of common services, as speech-to-text writes them. */
    val HEBREW_NAMES: Map<String, String> = mapOf(
        "גיטהאב" to "github", "גיטהב" to "github", "גיתהאב" to "github", "גיטלאב" to "gitlab", "גיטלב" to "gitlab",
        "גוגל" to "google", "גימייל" to "gmail", "גמייל" to "gmail", "מיקרוסופט" to "microsoft", "אאוטלוק" to "outlook",
        "אמזון" to "amazon", "פייסבוק" to "facebook", "מטא" to "meta", "אינסטגרם" to "instagram", "טוויטר" to "twitter",
        "דיסקורד" to "discord", "דרופבוקס" to "dropbox", "אפל" to "apple", "פייפאל" to "paypal", "סלאק" to "slack",
        "לינקדאין" to "linkedin", "לינקדין" to "linkedin", "ביטוורדן" to "bitwarden", "קלאודפלר" to "cloudflare",
        "נושן" to "notion", "נוטיון" to "notion", "רדיט" to "reddit", "אטלסיאן" to "atlassian", "אנבידיה" to "nvidia",
        "אנווידיה" to "nvidia", "אוקטה" to "okta", "טלגרם" to "telegram", "וואטסאפ" to "whatsapp", "בינאנס" to "binance",
        "קוינבייס" to "coinbase", "פרוטון" to "proton", "אובר" to "uber", "וולט" to "wolt", "סטים" to "steam",
        "אפיק" to "epic", "יאהו" to "yahoo", "זום" to "zoom", "אדובי" to "adobe", "סיילספורס" to "salesforce",
        "ג'ירה" to "jira", "גירה" to "jira", "דוקר" to "docker", "הרוקו" to "heroku", "ורסל" to "vercel",
    )

    private fun key(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** Candidate spellings of the query: as is, transliterated, and with one Hebrew prefix letter removed. */
    fun queryForms(spoken: String): Set<String> {
        val forms = LinkedHashSet<String>()
        val base = spoken.trim().lowercase()
        val noPrefix = if (base.length > 3 && base[0] in "לבהשמ") base.substring(1) else null
        for (f in listOfNotNull(base, noPrefix)) {
            forms += key(f)
            HEBREW_NAMES[key(f)]?.let { forms += it }
            // multi-word: transliterate each word
            val words = f.split(Regex("\\s+")).map { w -> HEBREW_NAMES[key(w)] ?: key(w) }
            forms += words.joinToString("")
        }
        forms.remove("")
        return forms
    }

    private fun names(a: TotpAccount): List<String> =
        (listOf(a.issuer, a.accountName, a.issuer + a.accountName, a.accountName.substringBefore('@')) + a.aliases)
            .map { key(it) }.filter { it.isNotEmpty() }

    fun score(spoken: String, a: TotpAccount): Double {
        var best = 0.0
        for (q in queryForms(spoken)) for (n in names(a)) {
            val s = when {
                q == n -> 1.0
                n.startsWith(q) && q.length >= 3 -> 0.85
                n.contains(q) && q.length >= 4 -> 0.8
                else -> similarity(q, n)
            }
            if (s > best) best = s
        }
        return best
    }

    fun best(spoken: String, accounts: List<TotpAccount>, threshold: Double = 0.75): TotpAccount? =
        accounts.map { it to score(spoken, it) }.filter { it.second >= threshold }.maxByOrNull { it.second }?.first

    /** 1 - normalized Levenshtein distance. */
    fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val prev = IntArray(b.length + 1) { it }
        val cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            System.arraycopy(cur, 0, prev, 0, cur.size)
        }
        return 1.0 - prev[b.length].toDouble() / maxOf(a.length, b.length)
    }
}
