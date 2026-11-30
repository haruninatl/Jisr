package org.jisr.app.translate

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.tasks.Task
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.common.model.DownloadConditions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jisr.app.speech.Chunker

/** One sentence and its translation. Translations are shown only; they are never saved or spoken. */
data class TranslatedSentence(val source: String, val target: String, val toEnglish: Boolean)

/**
 * Sentence-by-sentence translation with Google's on-device ML Kit (free, works offline once the
 * language data is downloaded). Arabic sentences go to English and English sentences to Arabic.
 */
class TranslateViewModel(app: Application) : AndroidViewModel(app) {

    var items by mutableStateOf<List<TranslatedSentence>>(emptyList())
        private set
    var status by mutableStateOf<String?>(null)
        private set
    var running by mutableStateOf(false)
        private set

    private var doneKey: String? = null
    private var job: Job? = null
    private val translators = HashMap<Boolean, Translator>()

    private fun translator(toEnglish: Boolean): Translator = translators.getOrPut(toEnglish) {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(if (toEnglish) TranslateLanguage.ARABIC else TranslateLanguage.ENGLISH)
            .setTargetLanguage(if (toEnglish) TranslateLanguage.ENGLISH else TranslateLanguage.ARABIC)
            .build()
        Translation.getClient(options)
    }

    /** Translates [text]; [key] identifies the text so reopening the sheet does not start over. */
    fun translate(key: String, text: String) {
        if (key == doneKey || (running && key == runningKey)) return
        job?.cancel()
        runningKey = key
        items = emptyList()
        running = true
        status = "Getting ready… The first time, the language data (about 30 MB) is downloaded, " +
            "so the tablet needs internet."
        job = viewModelScope.launch {
            try {
                val sentences = Chunker.splitSentences(text)
                    .map { (a, b) -> text.substring(a, b) }
                    .filter { s -> s.any { it.isLetter() } }
                val directions = sentences.map { isArabic(it) }.toSet()
                for (toEnglish in directions) {
                    translator(toEnglish).downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                }
                sentences.forEachIndexed { i, s ->
                    status = "Translating ${i + 1} of ${sentences.size}…"
                    val toEnglish = isArabic(s)
                    // Vowel marks only confuse the translator, so it gets the bare letters.
                    val input = if (toEnglish) Chunker.stripTashkeel(s) else s
                    val out = translator(toEnglish).translate(input).await()
                    items = items + TranslatedSentence(s, out, toEnglish)
                }
                doneKey = key
                status = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Translation did not work: ${e.message ?: "unknown problem"}. " +
                    "If this is the first time, check that the tablet is online and try again."
            } finally {
                running = false
            }
        }
    }

    private var runningKey: String? = null

    /** A sentence counts as Arabic when it has more Arabic letters than Latin ones. */
    private fun isArabic(s: String): Boolean {
        val ar = s.count { Chunker.isArabicChar(it) }
        val en = s.count { it in 'a'..'z' || it in 'A'..'Z' }
        return ar > en
    }

    override fun onCleared() {
        translators.values.forEach { it.close() }
        translators.clear()
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}
