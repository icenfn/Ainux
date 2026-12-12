package com.ainux.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Wraps the platform TextToSpeech engine for automatic reading of AI replies. */
class TtsManager(context: Context) {

    private var ready = false
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) runCatching { tts.setLanguage(Locale.getDefault()) }
        }
    }

    fun speak(text: String) {
        if (!ready || text.isBlank()) return
        tts.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "ainux")
    }

    fun stop() {
        if (ready) tts.stop()
    }

    fun shutdown() {
        runCatching { tts.shutdown() }
        ready = false
    }
}
