package org.jisr.app.speech

enum class Lang(val code: String) { AR("ar"), EN("en") }

/** How the voice changes while reading. */
enum class SwitchMode {
    /** Switch voice whenever the script changes, even inside a sentence. */
    AUTO,

    /** One voice per sentence (its main language). Never switches inside a sentence. */
    SENTENCE,

    /** Arabic voice for everything. */
    ARABIC_ONLY,

    /** English voice for everything. */
    ENGLISH_ONLY,
}

/**
 * A piece of text spoken in one voice. [start] and [end] are offsets into the displayed
 * text (end exclusive), so highlighting never needs a separate copy of the text.
 */
data class Chunk(val start: Int, val end: Int, val lang: Lang, val sentence: Int)

/**
 * Splits text into sentences, then into single-language chunks. Plain Kotlin, no Android.
 * Character classes use numeric code points, so the source stays readable and safe.
 */
object Chunker {
    const val MAX_CHUNK = 500

    private data class Run(val start: Int, val end: Int, val lang: Lang)

    fun isArabicChar(c: Char): Boolean {
        val n = c.code
        return n in 0x0600..0x06FF ||
            n in 0x0750..0x077F ||
            n in 0x08A0..0x08FF ||
            n in 0xFB50..0xFDFF ||
            n in 0xFE70..0xFEFF
    }

    /** Sentence enders: . ! ? the Arabic question mark (U+061F) and the ellipsis (U+2026). */
    private fun isTerminator(c: Char): Boolean =
        c == '.' || c == '!' || c == '?' || c.code == 0x061F || c.code == 0x2026

    /** Closing quotes and brackets that may follow a sentence ender. */
    private fun isCloser(c: Char): Boolean =
        c == '"' || c == '\'' || c == ')' || c == ']' ||
            c.code == 0x201D || c.code == 0x2019 || c.code == 0x00BB

    /** Arabic or English for letters; null for digits, spaces, punctuation and vowel marks. */
    private fun strongLang(c: Char): Lang? =
        if (!c.isLetter()) null else if (isArabicChar(c)) Lang.AR else Lang.EN

    fun chunk(text: String, mode: SwitchMode = SwitchMode.AUTO): List<Chunk> {
        val out = ArrayList<Chunk>()
        for ((index, sentence) in splitSentences(text).withIndex()) {
            val s = sentence.first
            val e = sentence.second
            when (mode) {
                SwitchMode.AUTO ->
                    for (run in splitRuns(text, s, e)) addPieces(out, text, run.start, run.end, run.lang, index)

                SwitchMode.SENTENCE -> addPieces(out, text, s, e, dominantLang(text, s, e), index)

                SwitchMode.ARABIC_ONLY -> addPieces(out, text, s, e, Lang.AR, index)

                SwitchMode.ENGLISH_ONLY -> addPieces(out, text, s, e, Lang.EN, index)
            }
        }
        return out
    }

    /** Sentence ranges as (start, end) with end exclusive. A newline always ends a sentence. */
    fun splitSentences(text: String): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        val n = text.length
        var start = -1
        var i = 0
        while (i < n) {
            val c = text[i]
            if (c == '\n') {
                if (start >= 0) {
                    addTrimmed(out, text, start, i)
                    start = -1
                }
                i++
                continue
            }
            if (start < 0) {
                if (c.isWhitespace()) {
                    i++
                    continue
                }
                start = i
            }
            if (isTerminator(c)) {
                var j = i + 1
                while (j < n && (isTerminator(text[j]) || isCloser(text[j]))) j++
                // Only a real sentence end if followed by whitespace or the end ("3.5" is not an end).
                if (j >= n || text[j].isWhitespace()) {
                    addTrimmed(out, text, start, j)
                    start = -1
                }
                i = j
                continue
            }
            i++
        }
        if (start >= 0) addTrimmed(out, text, start, n)
        return out
    }

    private fun addTrimmed(out: MutableList<Pair<Int, Int>>, text: String, s: Int, e0: Int) {
        var e = e0
        while (e > s && text[e - 1].isWhitespace()) e--
        if (e > s) out.add(s to e)
    }

    /** Cuts a sentence wherever the script changes. Digits and punctuation stay with their neighbours. */
    private fun splitRuns(text: String, s: Int, e: Int): List<Run> {
        val runs = ArrayList<Run>()
        var current: Lang? = null
        var runStart = s
        for (k in s until e) {
            val l = strongLang(text[k]) ?: continue
            if (current == null) {
                current = l
            } else if (l != current) {
                runs.add(Run(runStart, k, current))
                runStart = k
                current = l
            }
        }
        runs.add(Run(runStart, e, current ?: neutralLang(text, s, e)))
        return runs
    }

    private fun neutralLang(text: String, s: Int, e: Int): Lang =
        if ((s until e).any { isArabicChar(text[it]) }) Lang.AR else Lang.EN

    private fun dominantLang(text: String, s: Int, e: Int): Lang {
        var ar = 0
        var en = 0
        for (k in s until e) {
            when (strongLang(text[k])) {
                Lang.AR -> ar++
                Lang.EN -> en++
                null -> Unit
            }
        }
        return when {
            ar == 0 && en == 0 -> neutralLang(text, s, e)
            ar >= en -> Lang.AR
            else -> Lang.EN
        }
    }

    /** Adds [s, e) as one chunk, or several if it is longer than [MAX_CHUNK]. */
    private fun addPieces(out: MutableList<Chunk>, text: String, s: Int, e: Int, lang: Lang, sentence: Int) {
        var start = s
        while (e - start > MAX_CHUNK) {
            var cut = start + MAX_CHUNK
            val space = text.lastIndexOf(' ', cut)
            if (space > start + MAX_CHUNK / 2) {
                cut = space + 1
            } else if (Character.isHighSurrogate(text[cut - 1])) {
                cut -= 1
            }
            out.add(Chunk(start, cut, lang, sentence))
            start = cut
        }
        if (e > start) out.add(Chunk(start, e, lang, sentence))
    }

    /** Index of the chunk that contains [offset], or the next one if it falls in a gap. */
    fun chunkIndexAt(chunks: List<Chunk>, offset: Int): Int {
        if (chunks.isEmpty()) return 0
        val i = chunks.indexOfFirst { it.end > offset }
        return if (i < 0) chunks.size - 1 else i
    }

    /** Start and end offsets of the whole sentence that chunk [index] belongs to. */
    fun sentenceRange(chunks: List<Chunk>, index: Int): Pair<Int, Int> {
        val sentence = chunks[index].sentence
        var a = index
        while (a > 0 && chunks[a - 1].sentence == sentence) a--
        var b = index
        while (b < chunks.size - 1 && chunks[b + 1].sentence == sentence) b++
        return chunks[a].start to chunks[b].end
    }

    /** Arabic vowel marks (tashkeel) and the Quranic annotation marks. */
    fun isTashkeel(c: Char): Boolean {
        val n = c.code
        return n in 0x064B..0x065F ||
            n == 0x0670 ||
            n in 0x06D6..0x06DC ||
            n in 0x06DF..0x06E4 ||
            n == 0x06E7 ||
            n == 0x06E8 ||
            n in 0x06EA..0x06ED
    }

    /** Removes the vowel marks only; the stored and displayed text is never changed. */
    fun stripTashkeel(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) if (!isTashkeel(c)) sb.append(c)
        return sb.toString()
    }
}
