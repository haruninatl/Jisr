package org.jisr.app.tashkeel

/**
 * Text encoding for the CATT-EO diacritization model (Abjad AI, Apache-2.0), ported from the
 * tokenizer in github.com/abjadai/catt. The model reads Arabic letters as Buckwalter symbols and
 * answers with one mark (or none) per letter. Arabic characters are written as code points.
 */
object CattTokenizer {

    // Arabic code point -> Buckwalter symbol, for the letters the model knows.
    private val letterBw: Map<Int, String> = mapOf(
        0x0621 to "'", 0x0622 to "|", 0x0623 to ">", 0x0624 to "&", 0x0625 to "<", 0x0626 to "}",
        0x0627 to "A", 0x0628 to "b", 0x0629 to "p", 0x062A to "t", 0x062B to "v", 0x062C to "j",
        0x062D to "H", 0x062E to "x", 0x062F to "d", 0x0630 to "*", 0x0631 to "r", 0x0632 to "z",
        0x0633 to "s", 0x0634 to "$", 0x0635 to "S", 0x0636 to "D", 0x0637 to "T", 0x0638 to "Z",
        0x0639 to "E", 0x063A to "g", 0x0641 to "f", 0x0642 to "q", 0x0643 to "k", 0x0644 to "l",
        0x0645 to "m", 0x0646 to "n", 0x0647 to "h", 0x0648 to "w", 0x0649 to "Y", 0x064A to "y",
        // Alef with wasla is read as a plain alef (as the original does).
        0x0671 to "A",
        // Lam-alef ligature forms are two letters.
        0xFEFB to "lA", 0xFEF7 to "l>", 0xFEF5 to "l|", 0xFEF9 to "l<",
    )

    // Buckwalter symbol -> Arabic code point (letters, then marks).
    private val bwToArabic: Map<Char, Int> = buildMap {
        for ((cp, bw) in letterBw) if (bw.length == 1 && cp != 0x0671) put(bw[0], cp)
        put('F', 0x064B); put('N', 0x064C); put('K', 0x064D)
        put('a', 0x064E); put('u', 0x064F); put('i', 0x0650)
        put('~', 0x0651); put('o', 0x0652)
    }

    private val letters = listOf("<PAD>", "<BOS>", "<EOS>") + listOf(
        " ", "$", "&", "'", "*", "<", ">", "A", "D", "E", "H", "S", "T", "Y", "Z",
        "b", "d", "f", "g", "h", "j", "k", "l", "m", "n", "p", "q", "r", "s", "t",
        "v", "w", "x", "y", "z", "|", "}",
    ) + listOf("<MASK>")

    /** The model's answers: index in the output = position in this list. */
    val tags = listOf(
        "<PAD>", "<BOS>", "<EOS>", "<NT>", "<SD>", "<SDD>", "<SF>", "<SFF>", "<SK>", "<SKK>",
        "F", "K", "N", "a", "i", "o", "u", "~",
    )

    private val tagBw = mapOf(
        "<SD>" to "~u", "<SDD>" to "~N", "<SF>" to "~a", "<SFF>" to "~F", "<SK>" to "~i", "<SKK>" to "~K",
        "F" to "F", "K" to "K", "N" to "N", "a" to "a", "i" to "i", "o" to "o", "u" to "u", "~" to "~",
    )

    private val letterIds: Map<String, Long> = letters.mapIndexed { i, s -> s to i.toLong() }.toMap()

    /** Is this one of the Arabic characters that can belong to a run of Arabic words? */
    fun isRunChar(c: Char): Boolean {
        val n = c.code
        return n in 0x0621..0x063A || n in 0x0640..0x0652 || n == 0x0670 || n == 0x0671 ||
            n == 0xFEFB || n == 0xFEF7 || n == 0xFEF5 || n == 0xFEF9
    }

    /** The letters of [run] as Buckwalter symbols (spaces kept, marks and tatweel dropped). */
    fun toBuckwalter(run: String): String {
        val sb = StringBuilder()
        for (c in run) {
            val bw = letterBw[c.code]
            when {
                bw != null -> sb.append(bw)
                c == ' ' -> if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                // Marks, tatweel and anything else are not letters: skipped.
            }
        }
        return sb.toString().trim()
    }

    fun encode(bw: String): LongArray = LongArray(bw.length) { letterIds.getValue(bw[it].toString()) }

    /** Builds Arabic text from the letters and the model's answer for each one. */
    fun decode(bw: String, predicted: IntArray): String {
        val sb = StringBuilder()
        for (i in bw.indices) {
            val letter = bw[i]
            if (letter == ' ') {
                sb.append(' ')
                continue
            }
            sb.append(bwToArabic.getValue(letter).toChar())
            val tag = tags.getOrNull(predicted.getOrNull(i) ?: 3) ?: "<NT>"
            tagBw[tag]?.forEach { sb.append(bwToArabic.getValue(it).toChar()) }
        }
        return sb.toString()
    }

    /** Finds the stretches of Arabic words inside [text] as (start, end) ranges. */
    fun findRuns(text: String): List<Pair<Int, Int>> {
        val runs = ArrayList<Pair<Int, Int>>()
        var i = 0
        while (i < text.length) {
            if (!isRunChar(text[i])) {
                i++
                continue
            }
            val start = i
            while (i < text.length &&
                (isRunChar(text[i]) || (text[i] == ' ' && i + 1 < text.length && isRunChar(text[i + 1])))
            ) i++
            runs.add(start to i)
        }
        return runs
    }
}
