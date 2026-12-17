package com.mentra.core.featurelib.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class IntentParserTest {

    private val parser = IntentParser()

    private data class Case(val text: String, val action: String?, val params: Map<String, Any?> = emptyMap())

    private fun c(text: String, action: String?, vararg p: Pair<String, Any?>) = Case(text, action, mapOf(*p))

    private val hebrew = listOf(
        c("טיימר 10 דקות", ActionIds.START_TIMER, "minutes" to 10.0),
        c("טיימר עשר דקות", ActionIds.START_TIMER, "minutes" to 10.0),
        c("תפעיל טיימר לחמש עשרה דקות", ActionIds.START_TIMER, "minutes" to 15.0),
        c("טיימר פסטה 8 דקות", ActionIds.START_TIMER, "minutes" to 8.0, "name" to "פסטה"),
        c("טיימר של עשרים וחמש דקות לעוגה", ActionIds.START_TIMER, "minutes" to 25.0, "name" to "עוגה"),
        c("טיימר לחצי שעה", ActionIds.START_TIMER, "minutes" to 30.0),
        c("טיימר רבע שעה", ActionIds.START_TIMER, "minutes" to 15.0),
        c("טיימר שעה וחצי", ActionIds.START_TIMER, "minutes" to 90.0),
        c("טיימר שעתיים", ActionIds.START_TIMER, "minutes" to 120.0),
        c("טיימר שלוש דקות ביצים", ActionIds.START_TIMER, "minutes" to 3.0, "name" to "ביצים"),
        c("תשים טיימר של 90 שניות", ActionIds.START_TIMER, "minutes" to 1.5),
        c("טיימר שתי דקות", ActionIds.START_TIMER, "minutes" to 2.0),
        c("תעצור את הטיימר", ActionIds.STOP_TIMER),
        c("בטל טיימר פסטה", ActionIds.STOP_TIMER, "name" to "פסטה"),
        c("תבטל את כל הטיימרים", ActionIds.STOP_TIMER, "all" to true),
        c("תשהה את הטיימר", ActionIds.PAUSE_TIMER),
        c("תמשיך טיימר", ActionIds.RESUME_TIMER),
        c("תתחיל פומודורו", ActionIds.START_POMODORO),
        c("פומודורו של חמישים דקות", ActionIds.START_POMODORO, "work_minutes" to 50.0),
        c("תעצור פומודורו", ActionIds.STOP_TIMER, "name" to "pomodoro"),
        c("תראה קוד של גיטהאב", ActionIds.SHOW_CODE, "account" to "גיטהאב"),
        c("מה הקוד של גוגל", ActionIds.SHOW_CODE, "account" to "גוגל"),
        c("קוד אימות לאמזון", ActionIds.SHOW_CODE, "account" to "לאמזון"),
        c("אילו קודים יש לי", ActionIds.LIST_ACCOUNTS),
        c("רשימת חשבונות", ActionIds.LIST_ACCOUNTS),
        c("תוסיף לרשימה חלב", ActionIds.ADD_TO_LIST, "item" to "חלב"),
        c("תוסיף חלב לרשימת קניות", ActionIds.ADD_TO_LIST, "item" to "חלב", "list" to "קניות"),
        c("הוסף לרשימת הקניות שתי כיכרות לחם", ActionIds.ADD_TO_LIST, "item" to "שתי כיכרות לחם", "list" to "קניות"),
        c("מתי שבת", ActionIds.WHEN_IS_SHABBAT),
        c("מתי כניסת שבת?", ActionIds.WHEN_IS_SHABBAT),
        c("מה זמני השבת השבוע", ActionIds.WHEN_IS_SHABBAT),
        c("מתי הדלקת נרות", ActionIds.WHEN_IS_SHABBAT),
        c("תענה לו שאני מגיע בעוד 10 דקות", ActionIds.REPLY_TO_LAST, "text" to "אני מגיע בעוד 10 דקות"),
        c("תענה: שלום, אני בדרך", ActionIds.REPLY_TO_LAST, "text" to "שלום, אני בדרך"),
        c("מה השעה", null),
        c("ספר לי בדיחה", null),
    )

    private val english = listOf(
        c("timer for 10 minutes", ActionIds.START_TIMER, "minutes" to 10.0),
        c("set a timer for ten minutes", ActionIds.START_TIMER, "minutes" to 10.0),
        c("Set a timer for twenty five minutes", ActionIds.START_TIMER, "minutes" to 25.0),
        c("pasta timer 8 minutes", ActionIds.START_TIMER, "minutes" to 8.0, "name" to "pasta"),
        c("start a 15 minute timer for tea", ActionIds.START_TIMER, "minutes" to 15.0, "name" to "tea"),
        c("timer for half an hour", ActionIds.START_TIMER, "minutes" to 30.0),
        c("timer for an hour and a half", ActionIds.START_TIMER, "minutes" to 90.0),
        c("timer 1 hour 10 minutes", ActionIds.START_TIMER, "minutes" to 70.0),
        c("timer for 45 seconds", ActionIds.START_TIMER, "minutes" to 0.75),
        c("stop the timer", ActionIds.STOP_TIMER),
        c("cancel the pasta timer", ActionIds.STOP_TIMER, "name" to "pasta"),
        c("cancel all timers", ActionIds.STOP_TIMER, "all" to true),
        c("pause timer", ActionIds.PAUSE_TIMER),
        c("resume the timer", ActionIds.RESUME_TIMER),
        c("start pomodoro", ActionIds.START_POMODORO),
        c("start a pomodoro of 50 minutes", ActionIds.START_POMODORO, "work_minutes" to 50.0),
        c("show code for GitHub", ActionIds.SHOW_CODE, "account" to "github"),
        c("what's the 2FA code for google", ActionIds.SHOW_CODE, "account" to "google"),
        c("show me my microsoft code", ActionIds.SHOW_CODE, "account" to "microsoft"),
        c("list accounts", ActionIds.LIST_ACCOUNTS),
        c("which codes do I have", ActionIds.LIST_ACCOUNTS),
        c("add milk to the shopping list", ActionIds.ADD_TO_LIST, "item" to "milk", "list" to "shopping"),
        c("add eggs to my list", ActionIds.ADD_TO_LIST, "item" to "eggs"),
        c("when is shabbat", ActionIds.WHEN_IS_SHABBAT),
        c("candle lighting time", ActionIds.WHEN_IS_SHABBAT),
        c("when does shabbat end", ActionIds.WHEN_IS_SHABBAT),
        c("reply I'm on my way", ActionIds.REPLY_TO_LAST, "text" to "I'm on my way"),
        c("reply to the last message: see you at 8", ActionIds.REPLY_TO_LAST, "text" to "see you at 8"),
        c("tell him that I'll call later", ActionIds.REPLY_TO_LAST, "text" to "I'll call later"),
        c("what's the weather", null),
    )

    @Test fun atLeastFortyUtterancesHalfHebrew() {
        val total = hebrew.size + english.size
        assert(total >= 40) { "only $total cases" }
        assert(hebrew.size * 2 >= total) { "Hebrew cases ${hebrew.size} of $total" }
    }

    @Test fun hebrewUtterances() = check(hebrew)

    @Test fun englishUtterances() = check(english)

    private fun check(cases: List<Case>) {
        val failures = ArrayList<String>()
        for (case in cases) {
            val got = parser.parse(case.text)
            if (case.action == null) {
                if (got != null) failures += "'${case.text}': expected no intent, got $got"
                continue
            }
            if (got == null) { failures += "'${case.text}': no intent"; continue }
            if (got.actionId != case.action) { failures += "'${case.text}': action ${got.actionId} != ${case.action}"; continue }
            for ((k, v) in case.params) {
                if (got.params[k] != v) failures += "'${case.text}': param $k = ${got.params[k]} != $v (all: ${got.params})"
            }
            val extra = got.params.keys - case.params.keys
            if (extra.isNotEmpty()) failures += "'${case.text}': unexpected params ${extra.associateWith { got.params[it] }}"
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    @Test fun languageIsDetected() {
        assertEquals("he", parser.parse("טיימר 5 דקות")!!.language)
        assertEquals("en", parser.parse("timer 5 minutes")!!.language)
    }

    @Test fun emptyInputGivesNothing() {
        assertNull(parser.parse(""))
        assertNull(parser.parse("  ?! "))
    }

    @Test fun extraRulesCanBeAdded() {
        val p = parser.withRules(listOf(IntentRule { u ->
            if (u.containsWord(setOf("ping"))) ParsedIntent("ping", confidence = 0.99) else null
        }))
        assertEquals("ping", p.parse("ping")!!.actionId)
    }
}
