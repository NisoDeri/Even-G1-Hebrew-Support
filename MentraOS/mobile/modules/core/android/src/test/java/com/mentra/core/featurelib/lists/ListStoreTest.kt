package com.mentra.core.featurelib.lists

import com.mentra.core.featurelib.text.DisplaySpec
import com.mentra.core.featurelib.voice.ActionRegistry
import com.mentra.core.featurelib.voice.IntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListStoreTest {

    @Test fun addDedupesAndAliases() {
        val s = ListStore()
        assertTrue(s.add("חלב", "shopping"))
        assertFalse(s.add("חלב", "קניות"))
        assertEquals(listOf("חלב"), s.items("קניות"))
        assertTrue(s.remove("חלב", "קניות"))
        assertTrue(s.items("קניות").isEmpty())
    }

    @Test fun voiceToListEndToEnd() {
        val s = ListStore()
        val reg = ActionRegistry().register(s.addAction())
        val res = reg.execute(IntentParser().parse("תוסיף לרשימה חלב")!!)
        assertTrue(res.ok)
        assertEquals(listOf("חלב"), s.items())
        reg.execute(IntentParser().parse("add eggs to the shopping list")!!)
        assertEquals(listOf("eggs"), s.items("קניות"))
    }

    @Test fun linesFitTheDisplay() {
        val s = ListStore()
        repeat(5) { s.add("פריט ארוך מאוד מספר $it שלא נכנס בשורה") }
        val spec = DisplaySpec(maxCharsPerLine = 22, maxLines = 3)
        val lines = s.lines(spec = spec)
        assertEquals(3, lines.size)
        assertTrue(lines.all { it.length <= 22 })
        assertEquals("רשימה (5)", lines[0])
    }

    @Test fun snapshotRestore() {
        val s = ListStore(); s.add("a"); s.add("b", "x")
        val t = ListStore(); t.restore(s.snapshot())
        assertEquals(listOf("b"), t.items("x"))
    }
}
