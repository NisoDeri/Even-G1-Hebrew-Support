package com.mentra.core.featurelib.voice

/** Action ids shared by the parser and the feature modules that implement them. */
object ActionIds {
    const val START_TIMER = "start_timer"
    const val STOP_TIMER = "stop_timer"
    const val PAUSE_TIMER = "pause_timer"
    const val RESUME_TIMER = "resume_timer"
    const val START_POMODORO = "start_pomodoro"
    const val SHOW_CODE = "show_code"
    const val LIST_ACCOUNTS = "list_accounts"
    const val ADD_TO_LIST = "add_to_list"
    const val WHEN_IS_SHABBAT = "when_is_shabbat"
    const val REPLY_TO_LAST = "reply_to_last"
}

/**
 * The built-in rules. Each rule looks for a keyword, pulls the parameters out,
 * and treats the remaining non-filler words as the free-text parameter (timer name, account, item).
 */
object DefaultIntentRules {

    // ---- vocabulary ----
    private val TIMER = setOf("טיימר", "טיימרים", "timer", "timers", "countdown")
    private val POMODORO = setOf("פומודורו", "פומדורו", "pomodoro", "pomodoros")
    private val STOP = setOf(
        "stop", "cancel", "end", "kill", "clear", "delete", "remove",
        "עצור", "תעצור", "עצרי", "תעצרי", "בטל", "תבטל", "בטלי", "תבטלי", "הפסק", "תפסיק", "תפסיקי",
        "מחק", "תמחק", "תמחקי", "כבה", "תכבה", "תכבי",
    )
    private val PAUSE = setOf("pause", "hold", "השהה", "תשהה", "תשהי", "השהי", "הקפא", "תקפיא")
    private val RESUME = setOf("resume", "continue", "unpause", "המשך", "תמשיך", "תמשיכי", "המשיכי")
    private val ALL = setOf("all", "every", "כל", "הכל", "כולם", "כולל")

    private val CODE = setOf("code", "codes", "2fa", "otp", "totp", "קוד", "קודים", "אימות")
    private val ACCOUNTS = setOf("account", "accounts", "חשבון", "חשבונות")
    private val LISTING = setOf("list", "which", "all", "what", "רשימה", "רשימת", "אילו", "איזה", "כל", "מה")

    private val ADD = setOf("add", "put", "תוסיף", "הוסף", "תוסיפי", "הוסיפי", "להוסיף", "תכניס", "תכניסי", "שים", "תשים", "תרשום", "רשום", "תרשמי")
    private val LIST = setOf("list", "רשימה", "רשימת")

    private val SHABBAT = setOf("שבת", "shabbat", "shabbos", "sabbath", "shabat")
    private val SHABBAT_Q = setOf(
        "מתי", "כניסת", "יציאת", "צאת", "נכנסת", "יוצאת", "זמני", "הדלקת", "נכנס", "יוצא",
        "when", "time", "times", "start", "starts", "end", "ends", "begin", "begins", "over",
    )

    private val TIMER_FILLERS = setOf(
        "set", "start", "a", "an", "the", "for", "called", "named", "please", "me", "of", "make",
        "create", "new", "put", "on", "up", "timer", "countdown", "my", "to",
        "תפעיל", "הפעל", "תפעילי", "הפעילי", "תשים", "שים", "תשימי", "תתחיל", "התחל", "תתחילי", "תעשה",
        "תכוון", "כוון", "תכווני", "טיימר", "הטיימר", "לטיימר", "של", "בשם", "ל", "ב", "על", "עם",
        "בבקשה", "לי", "חדש", "עוד", "בעוד", "את", "ה",
    )
    private val CODE_FILLERS = setOf(
        "show", "me", "the", "code", "codes", "for", "my", "2fa", "otp", "totp", "of", "from", "give",
        "what's", "what", "is", "get", "verification", "authenticator", "a", "please", "tell",
        "תראה", "הראה", "תראי", "הראי", "תן", "תני", "לי", "את", "קוד", "הקוד", "קודים", "של", "אימות",
        "ל", "מה", "עבור", "בשביל", "דו", "שלבי", "בבקשה", "תגיד", "תגידי",
    )
    private val LIST_FILLERS = setOf(
        "add", "put", "to", "the", "my", "a", "an", "on", "list", "please", "also", "some",
        "תוסיף", "הוסף", "תוסיפי", "הוסיפי", "להוסיף", "תכניס", "תכניסי", "שים", "תשים", "תרשום", "רשום", "תרשמי",
        "את", "גם", "לרשימה", "ברשימה", "רשימה", "בבקשה", "ל", "של",
    )

    private fun isFiller(t: String, fillers: Set<String>) = t in fillers

    private fun leftovers(u: Utterance, skip: Set<Int>, fillers: Set<String>, keywords: Set<String> = emptySet()): List<IndexedValue<String>> =
        u.tokens.withIndex().filter { (i, t) ->
            i !in skip && !isFiller(t, fillers) && !Utterance.matchesWord(t, keywords)
        }

    // ---- timers ----

    val startTimer = IntentRule { u ->
        if (!u.containsWord(TIMER)) return@IntentRule null
        if (u.containsWord(STOP) || u.containsWord(PAUSE) || u.containsWord(RESUME) || u.containsWord(POMODORO)) return@IntentRule null
        val d = DurationParser.find(u)
        var skip = d?.tokenIndices ?: emptySet()
        var minutes = d?.minutes
        if (minutes == null) {
            // "טיימר 10" / "timer ten": a bare number means minutes
            for (i in u.tokens.indices) {
                val n = NumberWords.parseAt(u.tokens, i) ?: continue
                minutes = n.value
                skip = (i until i + n.consumed).toSet()
                break
            }
        }
        if (minutes == null || minutes <= 0.0) return@IntentRule null
        val lastDurationIdx = skip.maxOrNull() ?: -1
        val nameWords = leftovers(u, skip, TIMER_FILLERS, TIMER).map { (i, t) ->
            // "10 דקות לפסטה" -> "פסטה" (a ל prefix right after the duration means "for")
            if (i > lastDurationIdx && t.length > 2 && t[0] == 'ל') t.substring(1) else t
        }
        val params = linkedMapOf<String, Any?>("minutes" to minutes)
        if (nameWords.isNotEmpty()) params["name"] = nameWords.joinToString(" ")
        ParsedIntent(ActionIds.START_TIMER, params, 0.9)
    }

    private fun timerControl(verbs: Set<String>, actionId: String) = IntentRule { u ->
        val hasTimer = u.containsWord(TIMER)
        val hasPomodoro = u.containsWord(POMODORO)
        if (!u.containsWord(verbs) || !(hasTimer || hasPomodoro)) return@IntentRule null
        val params = linkedMapOf<String, Any?>()
        if (u.containsWord(ALL)) params["all"] = true
        else if (hasPomodoro) params["name"] = "pomodoro"
        else {
            val name = leftovers(u, emptySet(), TIMER_FILLERS + ALL, TIMER + verbs).joinToString(" ") { it.value }
            if (name.isNotEmpty()) params["name"] = name
        }
        ParsedIntent(actionId, params, 0.92)
    }

    val stopTimer = timerControl(STOP, ActionIds.STOP_TIMER)
    val pauseTimer = timerControl(PAUSE, ActionIds.PAUSE_TIMER)
    val resumeTimer = timerControl(RESUME, ActionIds.RESUME_TIMER)

    val startPomodoro = IntentRule { u ->
        if (!u.containsWord(POMODORO)) return@IntentRule null
        if (u.containsWord(STOP) || u.containsWord(PAUSE) || u.containsWord(RESUME)) return@IntentRule null
        val params = linkedMapOf<String, Any?>()
        DurationParser.find(u)?.let { params["work_minutes"] = it.minutes }
        ParsedIntent(ActionIds.START_POMODORO, params, 0.9)
    }

    // ---- 2FA ----

    val listAccounts = IntentRule { u ->
        val hasCode = u.containsWord(CODE)
        val hasAccounts = u.containsWord(ACCOUNTS)
        if (!hasCode && !hasAccounts) return@IntentRule null
        val listing = u.containsWord(LISTING) || u.containsPhrase("רשימת") || hasAccounts
        if (!listing) return@IntentRule null
        // "show code for github" contains "show"... but no listing word -> not us.
        // "what's the code for github" has "what" -> only list when nothing account-like is left.
        val rest = leftovers(u, emptySet(), CODE_FILLERS + LISTING + ACCOUNTS + ALL + setOf("i", "have", "do", "יש", "לי", "שלי", "הקודים", "החשבונות", "which"), CODE)
        if (rest.isNotEmpty() && !hasAccounts) return@IntentRule null
        ParsedIntent(ActionIds.LIST_ACCOUNTS, emptyMap(), 0.95)
    }

    val showCode = IntentRule { u ->
        if (!u.containsWord(CODE)) return@IntentRule null
        val rest = leftovers(u, emptySet(), CODE_FILLERS, CODE).map { it.value }
        if (rest.isEmpty()) return@IntentRule null
        // A prefix such as "לגיטהאב" is left for the account matcher, which also tries without it.
        val account = rest.joinToString(" ")
        ParsedIntent(ActionIds.SHOW_CODE, mapOf("account" to account), 0.9)
    }

    // ---- lists ----

    val addToList = IntentRule { u ->
        val addIdx = u.indexOfWord(ADD)
        if (addIdx < 0) return@IntentRule null
        val skip = HashSet<Int>()
        var listName: String? = null
        val t = u.tokens
        var listIdx = -1
        for (i in t.indices) {
            val tok = t[i]
            when {
                tok == "list" -> {
                    listIdx = i; skip += i
                    // "shopping list", "the todo list"
                    val prev = t.getOrNull(i - 1)
                    if (prev != null && prev !in setOf("the", "my", "a", "to", "on") && i - 1 != addIdx) {
                        listName = prev; skip += i - 1
                    }
                }
                Utterance.stripTo(tok, setOf("רשימת")) != null -> {
                    listIdx = i; skip += i
                    t.getOrNull(i + 1)?.let { n -> listName = n.removePrefix("ה"); skip += i + 1 }
                }
                Utterance.stripTo(tok, setOf("רשימה")) != null -> { listIdx = i; skip += i }
            }
        }
        if (listIdx < 0) return@IntentRule null
        val item = leftovers(u, skip, LIST_FILLERS).joinToString(" ") { it.value }
        if (item.isEmpty()) return@IntentRule null
        val params = linkedMapOf<String, Any?>("item" to item)
        listName?.let { params["list"] = it }
        ParsedIntent(ActionIds.ADD_TO_LIST, params, 0.9)
    }

    // ---- Shabbat ----

    val whenIsShabbat = IntentRule { u ->
        val shabbat = u.containsWord(SHABBAT)
        val candles = u.containsPhrase("הדלקת נרות") || u.containsPhrase("candle lighting") || u.containsPhrase("havdalah") ||
            u.containsWord(setOf("הבדלה"))
        if (candles) return@IntentRule ParsedIntent(ActionIds.WHEN_IS_SHABBAT, emptyMap(), 0.9)
        if (shabbat && (u.containsWord(SHABBAT_Q) || u.tokens.size <= 2)) {
            return@IntentRule ParsedIntent(ActionIds.WHEN_IS_SHABBAT, emptyMap(), 0.88)
        }
        null
    }

    // ---- notification reply ----

    private val HE_REPLY = Regex(
        "^\\s*(?:תענה|ענה|תעני|עני|תשיב|השב|תשיבי|תגיב|תגיבי|תכתוב|תכתבי)" +
            "(?:\\s+(?:לו|לה|להם|להן|להודעה(?:\\s+האחרונה)?))?\\s*[:,\\-]?\\s*(.+)$",
    )
    private val EN_REPLY = Regex(
        "^\\s*(?:reply|respond|answer|tell\\s+(?:him|her|them))" +
            "(?:\\s+to\\s+(?:the\\s+)?(?:last|latest)(?:\\s+(?:message|one))?)?" +
            "(?:\\s+(?:with|saying|that))?\\s*[:,\\-]?\\s*(.+)$",
        RegexOption.IGNORE_CASE,
    )
    /** Words that really start with ש and must not lose it when we strip the "that" prefix. */
    private val KEEP_SHIN = setOf(
        "שלום", "שבת", "שבוע", "שנה", "שמח", "שמחה", "שתי", "שני", "שלוש", "שעה", "שמונה", "שבע", "שש", "שם",
        "שמש", "שוב", "שקט", "שאלה", "שיחה", "שלי", "שלך", "שלו", "שלה", "שלנו", "שמונים", "שלושים", "שישים",
        "שבעים", "שעתיים", "שעות", "שניה", "שנייה", "שמעתי", "שולח", "שלחתי", "שיר",
    )

    val replyToLast = IntentRule { u ->
        val raw = u.raw.trim()
        val he = HE_REPLY.find(raw)
        val text: String? = if (he != null) {
            var body = he.groupValues[1].trim()
            val first = body.substringBefore(' ').trimEnd(',', '.', '!', '?', ':')
            if (first.length > 2 && first[0] == 'ש' && first !in KEEP_SHIN) body = body.substring(1)
            body
        } else {
            EN_REPLY.find(raw)?.groupValues?.get(1)?.trim()
        }
        if (text.isNullOrBlank()) return@IntentRule null
        ParsedIntent(ActionIds.REPLY_TO_LAST, mapOf("text" to text), 0.85)
    }

    val all: List<IntentRule> = listOf(
        stopTimer, pauseTimer, resumeTimer, startPomodoro, startTimer,
        listAccounts, showCode, addToList, whenIsShabbat, replyToLast,
    )
}
