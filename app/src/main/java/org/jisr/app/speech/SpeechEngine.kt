package org.jisr.app.speech

data class VoiceOption(val name: String, val label: String)

/**
 * Anything that can speak one chunk at a time. Today that is Android's built-in
 * text-to-speech; a better voice (for example pre-made audio) can be added later by
 * writing another implementation, without touching the player.
 */
interface SpeechEngine {

    interface Listener {
        fun onDone(id: String)
        fun onError(id: String)
    }

    var listener: Listener?

    /** Human-readable name of the engine in use, for the settings screen. */
    val engineLabel: String

    /** Name of the voice that spoke (or is speaking) the most recent chunk. */
    val lastVoiceName: String?

    /** Short, readable description of that voice (language and online/offline), no file-style names. */
    val lastVoiceLabel: String?

    fun isLanguageAvailable(lang: Lang): Boolean

    fun voices(lang: Lang): List<VoiceOption>

    /** Starts speaking, replacing anything already playing. Returns false if it could not start. */
    fun speak(text: String, lang: Lang, voiceName: String?, rate: Float, id: String): Boolean

    fun stop()

    fun shutdown()
}
