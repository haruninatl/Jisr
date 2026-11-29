package org.jisr.app.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChunkerTest {

    private fun List<Chunk>.joined(text: String) = joinToString("") { text.substring(it.start, it.end) }

    @Test
    fun englishOnly_twoSentences() {
        val chunks = Chunker.chunk("Hello world. How are you?")
        assertEquals(2, chunks.size)
        assertTrue(chunks.all { it.lang == Lang.EN })
        assertEquals(listOf(0, 1), chunks.map { it.sentence })
    }

    @Test
    fun arabicWithTashkeel_twoSentences() {
        val text = "السَّلَامُ عَلَيْكُمْ. كَيْفَ حَالُكَ؟"
        val chunks = Chunker.chunk(text)
        assertEquals(2, chunks.size)
        assertTrue(chunks.all { it.lang == Lang.AR })
    }

    @Test
    fun arabicWordInsideEnglishSentence_switchesVoiceTwice() {
        val word = "تَقْوَى"
        val text = "The word $word means piety."
        val chunks = Chunker.chunk(text)
        assertEquals(listOf(Lang.EN, Lang.AR, Lang.EN), chunks.map { it.lang })
        assertEquals(word, text.substring(chunks[1].start, chunks[1].end).trim())
        // Nothing lost, nothing repeated.
        assertEquals(text, chunks.joined(text))
        // All three belong to the same sentence.
        assertEquals(listOf(0, 0, 0), chunks.map { it.sentence })
    }

    @Test
    fun decimalPointIsNotASentenceEnd() {
        assertEquals(1, Chunker.splitSentences("Version 3.5 is out.").size)
    }

    @Test
    fun newlineEndsASentence() {
        val sentences = Chunker.splitSentences("Line one\nLine two")
        assertEquals(listOf(0 to 8, 9 to 17), sentences)
    }

    @Test
    fun longTextWithoutPunctuationIsSplit() {
        val text = "word ".repeat(300)
        val chunks = Chunker.chunk(text)
        assertTrue(chunks.size >= 3)
        assertTrue(chunks.all { it.end - it.start <= Chunker.MAX_CHUNK })
        assertEquals(text.trimEnd(), chunks.joined(text))
    }

    @Test
    fun chunkIndexAtFindsTheChunkContainingAnOffset() {
        val text = "The word تَقْوَى means piety."
        val chunks = Chunker.chunk(text)
        assertEquals(0, Chunker.chunkIndexAt(chunks, 0))
        assertEquals(1, Chunker.chunkIndexAt(chunks, text.indexOf("ت") + 1))
        assertEquals(2, Chunker.chunkIndexAt(chunks, text.length - 1))
    }

    @Test
    fun sentenceRangeCoversAllChunksOfTheSentence() {
        val text = "The word تَقْوَى means piety. Next one."
        val chunks = Chunker.chunk(text)
        val (start, end) = Chunker.sentenceRange(chunks, 1)
        assertEquals(0, start)
        assertEquals(text.indexOf("piety.") + "piety.".length, end)
    }

    @Test
    fun arabicOnlyMode_usesOneArabicChunk() {
        val chunks = Chunker.chunk("The word تَقْوَى means piety.", SwitchMode.ARABIC_ONLY)
        assertEquals(1, chunks.size)
        assertEquals(Lang.AR, chunks[0].lang)
    }

    @Test
    fun sentenceMode_picksEachSentencesMainLanguage() {
        // Two sentences in ONE paragraph: the Arabic one must not be handed to the English voice.
        val text = "The word تَقْوَى means piety. السَّلَامُ عَلَيْكُمْ وَرَحْمَةُ اللَّهِ"
        val chunks = Chunker.chunk(text, SwitchMode.SENTENCE)
        assertEquals(listOf(Lang.EN, Lang.AR), chunks.map { it.lang })
    }

    @Test
    fun sentenceMode_neverSplitsInsideASentence() {
        val chunks = Chunker.chunk("The word تَقْوَى means piety.", SwitchMode.SENTENCE)
        assertEquals(1, chunks.size)
        assertEquals(Lang.EN, chunks[0].lang)
    }

    @Test
    fun arabicCharacterRangesAreRecognised() {
        val ba = 0x0628.toChar() // Arabic letter ba
        val fatha = 0x064E.toChar() // vowel mark
        assertTrue(Chunker.isArabicChar(ba))
        assertTrue(Chunker.isTashkeel(fatha))
        assertTrue(!Chunker.isArabicChar('b'))
        assertTrue(!Chunker.isTashkeel(ba))
    }

    @Test
    fun digitsAndPunctuationStayInTheSurroundingVoice() {
        val chunks = Chunker.chunk("In 2024, we met.")
        assertEquals(1, chunks.size)
        assertEquals(Lang.EN, chunks[0].lang)
    }

    @Test
    fun stripTashkeelRemovesOnlyTheMarks() {
        assertEquals("السلام", Chunker.stripTashkeel("السَّلَامُ"))
        assertEquals("Hello", Chunker.stripTashkeel("Hello"))
    }
}
