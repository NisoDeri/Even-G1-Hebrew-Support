package com.mentra.core.featurelib.voice

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionRegistryTest {

    private val echo = SimpleAction(
        id = "start_timer",
        descriptionEn = "Start a timer",
        descriptionHe = "הפעלת טיימר",
        params = listOf(
            ParamSpec("minutes", ParamType.NUMBER, "Length in minutes", "אורך בדקות"),
            ParamSpec("name", ParamType.STRING, "Optional name", "שם", required = false),
        ),
    ) { p -> ActionResult.ok("${p.stringOrNull("name") ?: "טיימר"} ${p.number("minutes")}") }

    @Test fun executesWithParams() {
        val r = ActionRegistry().register(echo)
        val res = r.execute("start_timer", mapOf("minutes" to 10.0, "name" to "פסטה"))
        assertTrue(res.ok)
        assertEquals(listOf("פסטה 10.0"), res.lines)
    }

    @Test fun missingRequiredParamFails() {
        val r = ActionRegistry().register(echo)
        assertFalse(r.execute("start_timer", emptyMap()).ok)
        assertFalse(r.execute("nope", emptyMap()).ok)
    }

    @Test fun stringNumbersAreAccepted() {
        val r = ActionRegistry().register(echo)
        assertTrue(r.execute("start_timer", mapOf("minutes" to "5")).ok)
        assertFalse(r.execute("start_timer", mapOf("minutes" to "five")).ok)
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateIdsRejected() { ActionRegistry().register(echo).register(echo) }

    @Test(expected = IllegalArgumentException::class)
    fun badIdRejected() { ActionRegistry().register(SimpleAction("Bad-Id", "", "") { ActionResult.ok() }) }

    @Test fun exportsJsonSchema() {
        val r = ActionRegistry().register(echo)
            .register(SimpleAction("list_accounts", "List 2FA accounts", "רשימת חשבונות") { ActionResult.ok() })
        val json = r.toJsonSchema()
        assertTrue(json.contains("הפעלת טיימר")) // Hebrew not escaped
        val arr = JsonParser.parseString(json).asJsonArray
        assertEquals(2, arr.size())
        val fn = arr[0].asJsonObject
        assertEquals("start_timer", fn["name"].asString)
        val params = fn["parameters"].asJsonObject
        assertEquals("object", params["type"].asString)
        assertEquals("number", params["properties"].asJsonObject["minutes"].asJsonObject["type"].asString)
        assertEquals(listOf("minutes"), params["required"].asJsonArray.map { it.asString })
        assertEquals(0, arr[1].asJsonObject["parameters"].asJsonObject["required"].asJsonArray.size())
    }

    @Test fun parsedIntentRunsThroughRegistry() {
        val r = ActionRegistry().register(echo)
        val intent = IntentParser().parse("טיימר פסטה 8 דקות")!!
        assertEquals(listOf("פסטה 8.0"), r.execute(intent).lines)
    }
}
