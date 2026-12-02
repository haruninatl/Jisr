package org.jisr.app.speech

/**
 * "Go back about N seconds" for a voice that reads text live. There is no recording to skip back
 * through, so the time is estimated from how long the text takes to speak.
 */
object Rewind {
    /** Rough speaking speed at normal rate, in letters (not vowel marks) per second. */
    const val LETTERS_PER_SECOND = 13f

    fun estimateSeconds(text: String, rate: Float): Float {
        val letters = text.count { it.isLetterOrDigit() && !Chunker.isTashkeel(it) }
        return letters / (LETTERS_PER_SECOND * rate.coerceAtLeast(0.1f))
    }

    /**
     * The chunk to restart from: the start of the chunk at least [seconds] before the beginning of
     * [current] (counting from the chunk before it), or the first chunk.
     */
    fun targetIndex(
        chunks: List<Chunk>,
        text: String,
        current: Int,
        seconds: Int,
        arRate: Float,
        enRate: Float,
    ): Int {
        if (chunks.isEmpty()) return 0
        var i = current.coerceIn(0, chunks.size - 1)
        var gathered = 0f
        while (i > 0 && gathered < seconds) {
            i--
            val c = chunks[i]
            val rate = if (c.lang == Lang.AR) arRate else enRate
            gathered += estimateSeconds(text.substring(c.start, c.end), rate)
        }
        return i
    }
}
