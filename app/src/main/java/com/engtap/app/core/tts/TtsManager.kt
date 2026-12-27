package com.engtap.app.core.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Lightweight US English Text-to-Speech wrapper with safe initialization queueing.
 */
class TtsManager(context: Context) {

    private val appContext = context.applicationContext
    @Volatile
    private var isReady = false
    @Volatile
    private var pendingText: String? = null
    @Volatile
    private var pendingRate: Float = 0.95f
    private var tts: TextToSpeech? = null

    private fun ensureInitialized() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val langResult = tts?.setLanguage(Locale.US)
                isReady = langResult != TextToSpeech.LANG_MISSING_DATA &&
                    langResult != TextToSpeech.LANG_NOT_SUPPORTED
                val queued = pendingText
                val queuedRate = pendingRate
                pendingText = null
                tts?.setSpeechRate(queuedRate.coerceIn(0.5f, 1.5f))
                if (isReady && !queued.isNullOrBlank()) {
                    tts?.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "engtap_tts_${System.currentTimeMillis()}")
                }
            }
        }
    }

    fun speak(text: String, speechRate: Float = 0.95f) {
        val cleaned = text.trim()
        if (cleaned.isBlank()) return
        val clampedRate = speechRate.coerceIn(0.5f, 1.5f)
        ensureInitialized()
        if (!isReady) {
            pendingText = cleaned
            pendingRate = clampedRate
            return
        }
        tts?.setSpeechRate(clampedRate)
        tts?.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, "engtap_tts_${System.currentTimeMillis()}")
    }

    fun stop() {
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
        pendingText = null
    }
}
