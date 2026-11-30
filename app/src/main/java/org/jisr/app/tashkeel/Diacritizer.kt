package org.jisr.app.tashkeel

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.LongBuffer

/**
 * Suggests تَشْكِيل with the CATT-EO model, running on the tablet. Only Arabic words are
 * changed; everything else in the text (English, numbers, punctuation, line breaks) is left alone.
 * The result is a suggestion: it can be wrong, above all in the case endings.
 */
class Diacritizer private constructor(context: Context) {

    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val bytes = context.applicationContext.assets.open(MODEL_FILE).use { it.readBytes() }
        session = env.createSession(bytes, OrtSession.SessionOptions())
    }

    /** Returns [text] with suggested تَشْكِيل on its Arabic words. [onProgress] gets (done, total). */
    fun diacritize(text: String, onProgress: (Int, Int) -> Unit): String {
        val runs = CattTokenizer.findRuns(text)
        val out = StringBuilder()
        var last = 0
        runs.forEachIndexed { index, (start, end) ->
            onProgress(index, runs.size)
            out.append(text, last, start)
            out.append(diacritizeRun(text.substring(start, end)))
            last = end
        }
        out.append(text, last, text.length)
        onProgress(runs.size, runs.size)
        return out.toString()
    }

    private fun diacritizeRun(run: String): String {
        val bw = CattTokenizer.toBuckwalter(run)
        if (bw.isEmpty()) return run
        // Long runs go in pieces of whole words, to stay well inside the model's length limit.
        val pieces = ArrayList<String>()
        var current = StringBuilder()
        for (word in bw.split(' ')) {
            if (current.isNotEmpty() && current.length + word.length + 1 > MAX_PIECE) {
                pieces.add(current.toString())
                current = StringBuilder()
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(word)
        }
        if (current.isNotEmpty()) pieces.add(current.toString())
        return pieces.joinToString(" ") { piece -> CattTokenizer.decode(piece, predict(piece)) }
    }

    private fun predict(bw: String): IntArray {
        val n = bw.length
        val ids = CattTokenizer.encode(bw)
        val mask = Array(1) { Array(1) { Array(n) { BooleanArray(n) { true } } } }
        OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, n.toLong())).use { src ->
            OnnxTensor.createTensor(env, mask).use { srcMask ->
                session.run(mapOf("src" to src, "src_mask" to srcMask)).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    val logits = result[0].value as Array<Array<FloatArray>>
                    val rows = logits[0]
                    check(rows.size == n) { "The model answered for ${rows.size} letters instead of $n." }
                    return IntArray(n) { i ->
                        var best = 0
                        for (k in rows[i].indices) if (rows[i][k] > rows[i][best]) best = k
                        best
                    }
                }
            }
        }
    }

    companion object {
        private const val MODEL_FILE = "catt_eo.int8.onnx"
        private const val MAX_PIECE = 150

        @Volatile
        private var instance: Diacritizer? = null

        fun get(context: Context): Diacritizer =
            instance ?: synchronized(this) { instance ?: Diacritizer(context).also { instance = it } }
    }
}
