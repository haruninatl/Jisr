package org.jisr.app.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RewindTest {

    // Ten sentences of 130 letters each: about 10 seconds apiece at normal speed.
    private val sentence = "a".repeat(129) + "."
    private val text = (1..10).joinToString(" ") { sentence }
    private val chunks = Chunker.chunk(text)

    @Test
    fun sentencesAreAboutTenSecondsEach() {
        val s = Rewind.estimateSeconds(sentence, 1f)
        assertTrue(s > 9f && s < 11f)
    }

    @Test
    fun fifteenSecondsBackFromTheMiddleGoesTwoSentences() {
        assertEquals(3, Rewind.targetIndex(chunks, text, 5, 15, 1f, 1f))
    }

    @Test
    fun tenSecondsBackGoesOneSentence() {
        assertEquals(4, Rewind.targetIndex(chunks, text, 5, 10, 1f, 1f))
    }

    @Test
    fun neverGoesBeforeTheStart() {
        assertEquals(0, Rewind.targetIndex(chunks, text, 1, 30, 1f, 1f))
        assertEquals(0, Rewind.targetIndex(chunks, text, 0, 15, 1f, 1f))
    }

    @Test
    fun fasterSpeechMeansGoingBackFurther() {
        // At double speed a sentence takes about 5 seconds, so 15 seconds is three sentences.
        assertEquals(2, Rewind.targetIndex(chunks, text, 5, 15, 2f, 2f))
    }
}
