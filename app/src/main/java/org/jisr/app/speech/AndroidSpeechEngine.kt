package org.jisr.app.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

/** Android's built-in text-to-speech. Free, no account, works offline once voices are installed. */
class AndroidSpeechEngine(
    context: Context,
    private val enginePackage: String? = null,
    private val onReady: (Boolean) -> Unit,
) : SpeechEngine {

    override var listener: SpeechEngine.Listener? = null

    override var lastVoiceName: String? = null
        private set

    override var lastVoiceLabel: String? = null
        private set

    private val appContext = context.applicationContext

    override val engineLabel: String
        get() = try {
            if (enginePackage != null) {
                installedEngines(appContext).firstOrNull { it.name == enginePackage }?.label ?: enginePackage
            } else {
                val t = tts
                val default = t?.defaultEngine
                t?.engines?.firstOrNull { it.name == default }?.label ?: default.orEmpty()
            }
        } catch (e: Exception) {
            ""
        }

    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var voiceMap: Map<String, Voice> = emptyMap()

    /**
     * The voice the engine itself picks for each language, captured once at start-up and then
     * set explicitly every time. Asking for "the Arabic locale" again after English can make an
     * engine pick a different Arabic voice (for example a male one); naming the voice does not.
     */
    private val defaultVoices = HashMap<Lang, Voice>()

    init {
        tts = TextToSpeech(appContext, { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) setup()
            onReady(ready)
        }, enginePackage)
    }

    private fun setup() {
        val t = tts ?: return
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null) main.post { listener?.onDone(utteranceId) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId != null) main.post { listener?.onError(utteranceId) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId != null) main.post { listener?.onError(utteranceId) }
            }
        })
        voiceMap = try {
            t.voices?.associateBy { it.name } ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
        captureDefaultVoices(t)
    }

    private fun captureDefaultVoices(t: TextToSpeech) {
        for (lang in listOf(Lang.AR, Lang.EN)) {
            try {
                if (t.setLanguage(Locale(lang.code)) >= TextToSpeech.LANG_AVAILABLE) {
                    val v = t.voice
                    if (v != null && v.locale.language == lang.code) defaultVoices[lang] = v
                }
            } catch (e: Exception) {
                // No default for this language; speak() falls back to asking for the language.
            }
        }
    }

    override fun isLanguageAvailable(lang: Lang): Boolean {
        val t = tts ?: return false
        if (!ready) return false
        val result = try {
            t.isLanguageAvailable(Locale(lang.code))
        } catch (e: Exception) {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
        return result >= TextToSpeech.LANG_AVAILABLE
    }

    override fun voices(lang: Lang): List<VoiceOption> =
        voiceMap.values
            .filter { it.locale.language == lang.code }
            .filter { it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true }
            .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.name })
            .map { v ->
                val online = if (v.isNetworkConnectionRequired) " · online" else ""
                VoiceOption(v.name, "${v.locale.displayName} · ${v.name}$online")
            }

    override fun speak(text: String, lang: Lang, voiceName: String?, rate: Float, id: String): Boolean {
        val t = tts ?: return false
        if (!ready) return false
        return try {
            // The user's choice, else the engine's own default for this language. Always explicit.
            val chosen = voiceName?.let { voiceMap[it] } ?: defaultVoices[lang]
            var voiceSet = false
            if (chosen != null && t.setVoice(chosen) == TextToSpeech.SUCCESS) voiceSet = true
            if (!voiceSet) {
                val result = t.setLanguage(Locale(lang.code))
                if (result < TextToSpeech.LANG_AVAILABLE) return false
            }
            val used = t.voice
            lastVoiceName = used?.name
            lastVoiceLabel = used?.let {
                val where = if (it.isNetworkConnectionRequired) "online" else "on this tablet"
                "${it.locale.displayName} ($where)"
            }
            t.setSpeechRate(rate)
            t.setPitch(1.0f)
            t.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id) == TextToSpeech.SUCCESS
        } catch (e: Exception) {
            false
        }
    }

    override fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            // Nothing to stop.
        }
    }

    override fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            // Already gone.
        }
        tts = null
    }

    companion object {
        /** Speech engines installed on the tablet: name = package, label = what the user sees. */
        fun installedEngines(context: Context): List<VoiceOption> = try {
            val pm = context.packageManager
            pm.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0)
                .map { VoiceOption(it.serviceInfo.packageName, it.loadLabel(pm).toString()) }
                .distinctBy { it.name }
                .sortedBy { it.label }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
