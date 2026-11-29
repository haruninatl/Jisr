package org.jisr.app.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class PronunciationTest {

    @Test
    fun englishWordIsReplacedWholeWordOnly() {
        val out = Pronunciation.apply("Jisr and jisrs", Lang.EN, listOf("Jisr" to "Jiss-er"))
        assertEquals("Jiss-er and jisrs", out)
    }

    @Test
    fun arabicEntryMatchesWithAndWithoutVowelMarks() {
        val bare = "جسر"
        val marked = "جِسْر"
        val entries = listOf(bare to "X")
        assertEquals("a X b", Pronunciation.apply("a $marked b", Lang.AR, entries))
        assertEquals("a X b", Pronunciation.apply("a $bare b", Lang.AR, entries))
    }

    @Test
    fun arabicEntryDoesNotMatchInsideALongerWord() {
        val out = Pronunciation.apply("جسرين", Lang.AR, listOf("جسر" to "X"))
        assertEquals("جسرين", out)
    }

    @Test
    fun noEntriesLeavesTextAlone() {
        assertEquals("Hello", Pronunciation.apply("Hello", Lang.EN, emptyList()))
    }
}
