package org.jisr.app

import android.content.Context
import org.jisr.app.speech.SwitchMode

data class ReaderSettings(
    val mode: SwitchMode = SwitchMode.AUTO,
    /** Name of the chosen Arabic voice, or null for the engine's default. */
    val arVoice: String? = null,
    val enVoice: String? = null,
    val arRate: Float = 1.0f,
    val enRate: Float = 1.0f,
    /** Small deliberate pause (milliseconds) when the voice changes language. */
    val switchPauseMs: Int = 100,
    /** Remove the vowel marks before sending text to the voice (the screen keeps them). */
    val stripTashkeel: Boolean = false,
    /** Package name of the chosen speech engine, or null for the tablet's default. */
    val engine: String? = null,
    /** How far the rewind button goes back, in seconds (estimated). */
    val rewindSeconds: Int = 15,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("jisr_settings", Context.MODE_PRIVATE)

    fun load(): ReaderSettings = ReaderSettings(
        mode = try {
            SwitchMode.valueOf(prefs.getString("mode", null) ?: SwitchMode.AUTO.name)
        } catch (e: IllegalArgumentException) {
            SwitchMode.AUTO
        },
        arVoice = prefs.getString("arVoice", null),
        enVoice = prefs.getString("enVoice", null),
        arRate = prefs.getFloat("arRate", 1.0f),
        enRate = prefs.getFloat("enRate", 1.0f),
        switchPauseMs = prefs.getInt("switchPauseMs", 100),
        stripTashkeel = prefs.getBoolean("stripTashkeel", false),
        engine = prefs.getString("engine", null),
        rewindSeconds = prefs.getInt("rewindSeconds", 15),
    )

    fun save(s: ReaderSettings) {
        prefs.edit()
            .putString("mode", s.mode.name)
            .putString("arVoice", s.arVoice)
            .putString("enVoice", s.enVoice)
            .putFloat("arRate", s.arRate)
            .putFloat("enRate", s.enRate)
            .putInt("switchPauseMs", s.switchPauseMs)
            .putBoolean("stripTashkeel", s.stripTashkeel)
            .putString("engine", s.engine)
            .putInt("rewindSeconds", s.rewindSeconds)
            .apply()
    }
}
