package org.jisr.app.tashkeel

import org.junit.Assert.assertEquals
import org.junit.Test

class CattTokenizerTest {

    private fun ar(vararg cps: Int) = cps.map { it.toChar() }.joinToString("")

    private val kataba = ar(0x0643, 0x062A, 0x0628)        // k t b
    private val tags = CattTokenizer.tags

    private fun tag(name: String) = tags.indexOf(name)

    @Test
    fun lettersBecomeBuckwalter_marksAreDropped() {
        // kataba with fatha on every letter in the input: marks must not reach the model.
        val withMarks = ar(0x0643, 0x064E, 0x062A, 0x064E, 0x0628, 0x064E)
        assertEquals("ktb", CattTokenizer.toBuckwalter(withMarks))
    }

    @Test
    fun spacesAreKeptOnceAndTatweelIsDropped() {
        assertEquals("ktb ktb", CattTokenizer.toBuckwalter(kataba + " " + kataba))
        assertEquals("ktb", CattTokenizer.toBuckwalter(ar(0x0643, 0x0640, 0x062A, 0x0628)))
    }

    @Test
    fun encodingUsesTheModelsLetterOrder() {
        // <PAD>,<BOS>,<EOS> come first, then ' ' = 3, '$' = 4, ...
        val ids = CattTokenizer.encode("k t")
        assertEquals(3, ids.size)
        assertEquals(3L, ids[1])
    }

    @Test
    fun decodeAddsTheAnsweredMarks() {
        val fatha = tag("a")
        val out = CattTokenizer.decode("ktb", intArrayOf(fatha, fatha, fatha))
        assertEquals(ar(0x0643, 0x064E, 0x062A, 0x064E, 0x0628, 0x064E), out)
    }

    @Test
    fun noMarkAndShaddahTags() {
        val out = CattTokenizer.decode("md", intArrayOf(tag("<SF>"), tag("<NT>")))
        // meem + shaddah + fatha, then daal with nothing.
        assertEquals(ar(0x0645, 0x0651, 0x064E, 0x062F), out)
    }

    @Test
    fun spacesNeverGetMarks() {
        val out = CattTokenizer.decode("k t", intArrayOf(tag("a"), tag("a"), tag("a")))
        assertEquals(ar(0x0643, 0x064E) + " " + ar(0x062A, 0x064E), out)
    }

    @Test
    fun runsAreOnlyTheArabicWords() {
        val text = "The word $kataba $kataba, and 3 more."
        val runs = CattTokenizer.findRuns(text)
        assertEquals(1, runs.size)
        assertEquals("$kataba $kataba", text.substring(runs[0].first, runs[0].second))
    }

    @Test
    fun englishOnlyTextHasNoRuns() {
        assertEquals(0, CattTokenizer.findRuns("Hello world.").size)
    }
}
