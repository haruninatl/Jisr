package org.jisr.app.speech

/** Applies the personal "when you see this, say that" list to a passage just before it is spoken. */
object Pronunciation {

    // Arabic letter range and the vowel-mark ranges, as numbers (see Chunker for why).
    private val letters = "${0x0621.toChar()}-${0x064A.toChar()}"
    private val marks = "${0x064B.toChar()}-${0x065F.toChar()}${0x0670.toChar()}"

    /** [entries] are (written, spoken) pairs for the language of [text]. */
    fun apply(text: String, lang: Lang, entries: List<Pair<String, String>>): String {
        var result = text
        for ((written, spoken) in entries.sortedByDescending { it.first.length }) {
            val regex = regexFor(written.trim(), lang) ?: continue
            result = regex.replace(result) { spoken }
        }
        return result
    }

    private fun regexFor(written: String, lang: Lang): Regex? {
        if (written.isEmpty()) return null
        return if (lang == Lang.AR) {
            // Vowel marks on either side are ignored: the entry matches the word with or without them.
            val body = Chunker.stripTashkeel(written).map { Regex.escape(it.toString()) + "[$marks]*" }.joinToString("")
            if (body.isEmpty()) null else Regex("(?<![$letters])$body(?![$letters])")
        } else {
            Regex("(?<![\\p{L}\\p{N}])${Regex.escape(written)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
        }
    }
}
