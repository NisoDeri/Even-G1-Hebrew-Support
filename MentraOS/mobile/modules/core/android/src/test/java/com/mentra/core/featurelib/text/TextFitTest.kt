package com.mentra.core.featurelib.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFitTest {

    @Test fun truncate() {
        assertEquals("שלום", TextFit.truncate("שלום", 10))
        assertEquals("abcd…", TextFit.truncate("abcdefgh", 5))
    }

    @Test fun wrapKeepsWordsAndWidth() {
        val lines = TextFit.wrap("אני מגיע בעוד עשר דקות לפגישה בתל אביב", 12)
        assertTrue(lines.all { it.length <= 12 })
        assertEquals("אני מגיע בעוד עשר דקות לפגישה בתל אביב", lines.joinToString(" "))
    }

    @Test fun wrapSplitsLongWords() {
        assertEquals(listOf("abcde", "fgh"), TextFit.wrap("abcdefgh", 5))
    }

    @Test fun wrapClampedAddsEllipsis() {
        val l = TextFit.wrapClamped("one two three four five six seven", 9, 2)
        assertEquals(2, l.size)
        assertTrue(l[1].endsWith(TextFit.ELLIPSIS))
        assertTrue(l.all { it.length <= 9 })
    }

    @Test fun clock() {
        assertEquals("03:12", TextFit.clock(192))
        assertEquals("1:00:05", TextFit.clock(3605))
        assertEquals("00:00", TextFit.clock(-4))
    }

    @Test fun paginate() {
        assertEquals(2, TextFit.paginate(listOf("a", "b", "c"), 2).size)
        assertEquals(listOf(emptyList<String>()), TextFit.paginate(emptyList(), 3))
    }
}
