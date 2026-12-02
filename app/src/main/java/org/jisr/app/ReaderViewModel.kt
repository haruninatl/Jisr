package org.jisr.app

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jisr.app.data.JisrDatabase
import org.jisr.app.data.PronunciationEntry
import org.jisr.app.speech.AndroidSpeechEngine
import org.jisr.app.speech.Chunk
import org.jisr.app.speech.Chunker
import org.jisr.app.speech.Lang
import org.jisr.app.speech.Pronunciation
import org.jisr.app.speech.Rewind
import org.jisr.app.speech.SpeechEngine
import org.jisr.app.speech.VoiceOption
import org.jisr.app.tashkeel.Diacritizer

/** Which version of the text is on screen. */
enum class TextVersion { ORIGINAL, SUGGESTED }

/**
 * Holds the reading session. It lives as long as the app, so playback carries on
 * across screen rotation.
 *
 * Playback is a queue of chunks spoken one after another. Pause stops the engine and
 * remembers the chunk; resuming restarts that chunk from its beginning.
 */
class ReaderViewModel(app: Application) : AndroidViewModel(app), SpeechEngine.Listener {

    private val dao = JisrDatabase.get(app).textDao()
    private val store = SettingsStore(app)
    private val handler = Handler(Looper.getMainLooper())
    private var engine: SpeechEngine = AndroidSpeechEngine(app, store.load().engine) { ok -> onEngineReady(ok) }

    var settings by mutableStateOf(store.load())
        private set
    var engineReady by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var engineLabel by mutableStateOf("")
        private set
    /** Name of the voice that is speaking now, shown so it is clear which voice is in use. */
    var voiceInUse by mutableStateOf<String?>(null)
        private set
    /** Speech engines installed on the tablet (refreshed when the settings open). */
    var engines by mutableStateOf(AndroidSpeechEngine.installedEngines(app))
        private set
    var arVoices by mutableStateOf<List<VoiceOption>>(emptyList())
        private set
    var enVoices by mutableStateOf<List<VoiceOption>>(emptyList())
        private set

    var pronunciations by mutableStateOf<List<PronunciationEntry>>(emptyList())
        private set

    var loadedId by mutableStateOf<Long?>(null)
        private set
    var title by mutableStateOf("")
        private set
    var displayText by mutableStateOf("")
        private set
    var chunks by mutableStateOf<List<Chunk>>(emptyList())
        private set
    var currentChunk by mutableStateOf(0)
        private set
    var isPlaying by mutableStateOf(false)
        private set

    var version by mutableStateOf(TextVersion.ORIGINAL)
        private set
    var hasSuggestion by mutableStateOf(false)
        private set
    var tashkeelBusy by mutableStateOf(false)
        private set
    var tashkeelStatus by mutableStateOf<String?>(null)
        private set

    private var baseText = ""
    private var suggestion: String? = null
    private var loadedStamp = 0L
    private var session = 0
    private var errorStreak = 0
    private var problem: String? = null
    private var languageNotice: String? = null

    init {
        engine.listener = this
        PlaybackControl.onPause = { pause() }
        PlaybackControl.onPlay = { play() }
        PlaybackControl.onRewind = { rewind() }
        PlaybackControl.rewindSeconds = settings.rewindSeconds
        viewModelScope.launch { dao.observePronunciations().collect { pronunciations = it } }
    }

    // ---------------------------------------------------------------- loading

    /** Loads a text for reading. Returns false if it no longer exists. */
    suspend fun open(id: Long): Boolean {
        val entity = dao.get(id) ?: return false
        // Same text, unchanged: keep going (this is what keeps playback alive across rotation).
        if (loadedId == id && loadedStamp == entity.updatedAt) return true
        haltAudio()
        isPlaying = false
        PlaybackService.stop(getApplication())
        loadedStamp = entity.updatedAt
        title = entity.title.ifBlank { "Untitled" }
        baseText = entity.corrected ?: entity.original
        suggestion = entity.autoVocalized
        hasSuggestion = suggestion != null
        version = TextVersion.ORIGINAL
        tashkeelStatus = null
        displayText = baseText
        chunks = Chunker.chunk(displayText, settings.mode)
        currentChunk = Chunker.chunkIndexAt(chunks, entity.readPosition)
        loadedId = id
        refreshLanguageNotice()
        return true
    }

    private fun onEngineReady(ok: Boolean) {
        engineReady = ok
        if (ok) {
            engineLabel = engine.engineLabel
            arVoices = engine.voices(Lang.AR)
            enVoices = engine.voices(Lang.EN)
            problem = null
        } else {
            problem = "The tablet's speech engine could not start. " +
                "Choose another engine under Voice & speed, or check Android Settings → " +
                "General management → Text-to-speech."
        }
        refreshLanguageNotice()
    }

    private fun refreshLanguageNotice() {
        languageNotice = if (!engineReady) {
            null
        } else {
            val missing = chunks.map { it.lang }.toSet().filter { !engine.isLanguageAvailable(it) }
            if (missing.isEmpty()) {
                null
            } else {
                val names = missing.joinToString(" and ") { if (it == Lang.AR) "Arabic" else "English" }
                "No $names voice is installed in this tablet's speech engine, so those passages " +
                    "will be skipped. Install one in Android's text-to-speech settings, " +
                    "then close and reopen Jisr."
            }
        }
        updateNotice()
    }

    private fun updateNotice() {
        notice = listOfNotNull(problem, languageNotice).joinToString("\n\n").ifEmpty { null }
    }

    // --------------------------------------------------------------- settings

    fun updateSettings(change: (ReaderSettings) -> ReaderSettings) {
        val old = settings
        val updated = change(old)
        settings = updated
        store.save(updated)
        PlaybackControl.rewindSeconds = updated.rewindSeconds
        if (updated.mode != old.mode && chunks.isNotEmpty()) rechunk()
    }

    fun refreshEngines() {
        engines = AndroidSpeechEngine.installedEngines(getApplication())
    }

    /** Switches to another speech engine (null = the tablet's default). Voice choices are per engine, so they reset. */
    fun chooseEngine(pkg: String?) {
        if (pkg == settings.engine) return
        haltAudio()
        isPlaying = false
        PlaybackService.stop(getApplication())
        engine.shutdown()
        engineReady = false
        engineLabel = ""
        arVoices = emptyList()
        enVoices = emptyList()
        voiceInUse = null
        problem = null
        updateSettings { it.copy(engine = pkg, arVoice = null, enVoice = null) }
        engine = AndroidSpeechEngine(getApplication(), pkg) { ok -> onEngineReady(ok) }
        engine.listener = this
        refreshLanguageNotice()
    }

    private fun rechunk() {
        val position = chunks.getOrNull(currentChunk)?.start ?: 0
        val wasPlaying = isPlaying
        haltAudio()
        chunks = Chunker.chunk(displayText, settings.mode)
        currentChunk = Chunker.chunkIndexAt(chunks, position)
        refreshLanguageNotice()
        if (wasPlaying) speakChunk(currentChunk, session)
    }

    fun addPronunciation(lang: Lang, written: String, spoken: String) {
        if (written.isBlank() || spoken.isBlank()) return
        viewModelScope.launch {
            dao.addPronunciation(PronunciationEntry(language = lang.code, written = written.trim(), spoken = spoken.trim()))
        }
    }

    fun deletePronunciation(id: Long) {
        viewModelScope.launch { dao.deletePronunciation(id) }
    }

    // ------------------------------------------------------- تَشْكِيل suggestion

    /** Switches between the text as written and the unchecked automatic suggestion. */
    fun showVersion(v: TextVersion) {
        if (v == version || (v == TextVersion.SUGGESTED && suggestion == null)) return
        pause()
        val position = chunks.getOrNull(currentChunk)?.start ?: 0
        val oldLength = displayText.length
        displayText = if (v == TextVersion.SUGGESTED) suggestion ?: baseText else baseText
        version = v
        chunks = Chunker.chunk(displayText, settings.mode)
        // The two versions differ only by vowel marks, so the same relative place is close enough.
        val mapped = if (oldLength > 0) (position.toLong() * displayText.length / oldLength).toInt() else 0
        currentChunk = Chunker.chunkIndexAt(chunks, mapped)
        refreshLanguageNotice()
    }

    /** Makes (or remakes) the suggestion from the text as written. Never changes the original. */
    fun makeSuggestion() {
        val id = loadedId ?: return
        if (tashkeelBusy) return
        pause()
        val source = baseText
        tashkeelBusy = true
        tashkeelStatus = "Loading the model…"
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    Diacritizer.get(getApplication()).diacritize(source) { done, total ->
                        tashkeelStatus = "Working… $done of $total passages"
                    }
                }
                dao.setAutoVocalized(id, result)
                if (loadedId == id) {
                    suggestion = result
                    hasSuggestion = true
                }
                tashkeelStatus = "Suggestion ready."
            } catch (e: Throwable) {
                tashkeelStatus = "Could not make the suggestion: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                tashkeelBusy = false
            }
        }
    }

    // --------------------------------------------------------------- controls

    fun play() {
        if (!engineReady || chunks.isEmpty()) return
        haltAudio()
        isPlaying = true
        errorStreak = 0
        PlaybackControl.title = title
        PlaybackControl.playing = true
        PlaybackService.refresh(getApplication())
        speakChunk(currentChunk, session)
    }

    /** Stops the sound but keeps the position. */
    fun pause() {
        haltAudio()
        isPlaying = false
        // Leave the notification up in its paused form, so Play and Back still work from it.
        PlaybackControl.playing = false
        PlaybackService.refresh(getApplication())
        savePosition()
    }

    /** Stops and goes back to the beginning. */
    fun stop() {
        pause()
        PlaybackService.stop(getApplication())
        currentChunk = 0
        savePosition()
    }

    fun seekTo(index: Int) {
        if (chunks.isEmpty()) return
        val wasPlaying = isPlaying
        haltAudio()
        currentChunk = index.coerceIn(0, chunks.size - 1)
        savePosition()
        if (wasPlaying) speakChunk(currentChunk, session)
    }

    /** Goes back about [ReaderSettings.rewindSeconds] seconds, to the start of a sentence part. */
    fun rewind() {
        if (chunks.isEmpty()) return
        seekTo(
            Rewind.targetIndex(
                chunks, displayText, currentChunk, settings.rewindSeconds, settings.arRate, settings.enRate,
            )
        )
    }

    fun seekToOffset(offset: Int) = seekTo(Chunker.chunkIndexAt(chunks, offset))

    fun nextSentence() {
        val current = chunks.getOrNull(currentChunk) ?: return
        val next = chunks.indexOfFirst { it.sentence > current.sentence }
        if (next >= 0) seekTo(next)
    }

    fun previousSentence() {
        val current = chunks.getOrNull(currentChunk) ?: return
        val firstOfCurrent = chunks.indexOfFirst { it.sentence == current.sentence }
        if (currentChunk > firstOfCurrent) {
            seekTo(firstOfCurrent)
        } else if (firstOfCurrent > 0) {
            val previous = chunks[firstOfCurrent - 1].sentence
            seekTo(chunks.indexOfFirst { it.sentence == previous })
        }
    }

    // --------------------------------------------------------------- playback

    /** Invalidates anything still in flight (late callbacks carry an old session number). */
    private fun haltAudio() {
        session++
        handler.removeCallbacksAndMessages(null)
        engine.stop()
    }

    private fun speakChunk(index: Int, sess: Int) {
        if (sess != session || !isPlaying) return
        if (index >= chunks.size) {
            finished()
            return
        }
        currentChunk = index
        savePosition()
        val chunk = chunks[index]

        var spoken = displayText.substring(chunk.start, chunk.end)
        // Every entry is tried on every passage, by its own script. A Latin-letter word can sit
        // inside a passage the app treats as Arabic (By sentence / Arabic only modes).
        for (l in Lang.values()) {
            val mine = pronunciations.filter { it.language == l.code }.map { it.written to it.spoken }
            if (mine.isNotEmpty()) spoken = Pronunciation.apply(spoken, l, mine)
        }
        if (settings.stripTashkeel) spoken = Chunker.stripTashkeel(spoken)
        // Nothing to say (only punctuation): move on.
        if (spoken.none { it.isLetterOrDigit() }) {
            handler.post { speakChunk(index + 1, sess) }
            return
        }

        val arabic = chunk.lang == Lang.AR
        val started = engine.speak(
            text = spoken,
            lang = chunk.lang,
            voiceName = if (arabic) settings.arVoice else settings.enVoice,
            rate = if (arabic) settings.arRate else settings.enRate,
            id = "$sess:$index",
        )
        if (started) {
            voiceInUse = engine.lastVoiceLabel
        } else {
            // This language has no voice: skip the passage (the notice already says so).
            handler.post { speakChunk(index + 1, sess) }
        }
    }

    override fun onDone(id: String) = advance(id, failed = false)

    override fun onError(id: String) = advance(id, failed = true)

    private fun advance(id: String, failed: Boolean) {
        val parts = id.split(":")
        val sess = parts.getOrNull(0)?.toIntOrNull() ?: return
        val index = parts.getOrNull(1)?.toIntOrNull() ?: return
        if (sess != session || !isPlaying) return

        if (failed) {
            errorStreak++
            if (errorStreak >= 3) {
                pause()
                problem = "The speech engine reported repeated errors, so playback stopped."
                updateNotice()
                return
            }
        } else {
            errorStreak = 0
        }

        val next = index + 1
        val switching = next < chunks.size && chunks[next].lang != chunks[index].lang
        val delayMs = if (switching) settings.switchPauseMs.toLong() else 0L
        if (delayMs > 0) {
            handler.postDelayed({ speakChunk(next, sess) }, delayMs)
        } else {
            speakChunk(next, sess)
        }
    }

    private fun finished() {
        isPlaying = false
        PlaybackService.stop(getApplication())
        currentChunk = 0
        savePosition()
    }

    private fun savePosition() {
        val id = loadedId ?: return
        // The saved place belongs to the text as written; the suggestion has different offsets.
        if (version != TextVersion.ORIGINAL) return
        val position = chunks.getOrNull(currentChunk)?.start ?: 0
        viewModelScope.launch { dao.setReadPosition(id, position) }
    }

    override fun onCleared() {
        PlaybackControl.onPause = null
        PlaybackService.stop(getApplication())
        handler.removeCallbacksAndMessages(null)
        engine.shutdown()
    }
}
