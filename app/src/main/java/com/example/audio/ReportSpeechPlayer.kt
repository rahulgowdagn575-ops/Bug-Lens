package com.example.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.ExplanationLanguage
import java.util.Locale
import java.util.UUID

private const val TAG = "ReportSpeechPlayer"

sealed interface SpeechResult {
    data object Started : SpeechResult
    data class VoiceMissing(val message: String) : SpeechResult
    data class Error(val message: String) : SpeechResult
}

class ReportSpeechPlayer(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onPlaybackError: (String) -> Unit,
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var pendingUtterance: Triple<String, ExplanationLanguage, Float>? = null
    private var activeLastUtteranceId: String? = null

    init {
        try {
            tts = TextToSpeech(appContext, this)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create TextToSpeech engine", e)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post { onSpeakingChanged(true) }
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == activeLastUtteranceId) {
                        mainHandler.post { onSpeakingChanged(false) }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post {
                        onSpeakingChanged(false)
                        onPlaybackError("Audio playback failed on this device.")
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    mainHandler.post {
                        onSpeakingChanged(false)
                        onPlaybackError("Audio playback error (code $errorCode).")
                    }
                }
            })
            val pending = pendingUtterance
            pendingUtterance = null
            if (pending != null) {
                speakNow(pending.first, pending.second, pending.third)
            }
        } else {
            isInitialized = false
            Log.e(TAG, "TextToSpeech init failed with status=$status")
            mainHandler.post {
                onPlaybackError("Voice engine is unavailable on this device.")
            }
        }
    }

    fun speak(
        text: String,
        language: ExplanationLanguage,
        speechRate: Float,
    ): SpeechResult {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            return SpeechResult.Error("Nothing to read aloud.")
        }
        if (!isInitialized) {
            pendingUtterance = Triple(cleaned, language, speechRate)
            return SpeechResult.Started
        }
        return speakNow(cleaned, language, speechRate)
    }

    private fun speakNow(
        text: String,
        language: ExplanationLanguage,
        speechRate: Float,
    ): SpeechResult {
        val engine = tts ?: return SpeechResult.Error("Voice engine unavailable.")
        val targetLocale = Locale.forLanguageTag(language.code)
        val availability = engine.isLanguageAvailable(targetLocale)
        val warningMessage: String? = when (availability) {
            TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED -> {
                "Your device doesn't have the ${language.englishName} voice pack installed yet. Showing the ${language.englishName} text below so you can read it anytime."
            }
            else -> {
                engine.language = targetLocale
                null
            }
        }

        if (warningMessage != null) {
            // Try matching base language tag before falling back to notice.
            val baseLang = Locale.forLanguageTag(language.code.substringBefore("-"))
            val baseAvail = engine.isLanguageAvailable(baseLang)
            if (baseAvail == TextToSpeech.LANG_MISSING_DATA || baseAvail == TextToSpeech.LANG_NOT_SUPPORTED) {
                mainHandler.post { onSpeakingChanged(false) }
                return SpeechResult.VoiceMissing(warningMessage)
            } else {
                engine.language = baseLang
            }
        }

        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.6f))
        val chunks = splitForTts(text)
        activeLastUtteranceId = null

        chunks.forEachIndexed { idx, chunk ->
            val utteranceId = "buglens_${UUID.randomUUID()}_$idx"
            if (idx == chunks.lastIndex) {
                activeLastUtteranceId = utteranceId
            }
            val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val result = engine.speak(chunk, queueMode, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                mainHandler.post { onSpeakingChanged(false) }
                return SpeechResult.Error("Could not start voice playback.")
            }
        }
        return SpeechResult.Started
    }

    fun stop() {
        pendingUtterance = null
        activeLastUtteranceId = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        mainHandler.post { onSpeakingChanged(false) }
    }

    fun release() {
        pendingUtterance = null
        activeLastUtteranceId = null
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isInitialized = false
    }
}

internal fun splitForTts(text: String, maxChunkChars: Int = 3200): List<String> {
    if (text.length <= maxChunkChars) return listOf(text)
    val chunks = mutableListOf<String>()
    var remaining = text
    while (remaining.length > maxChunkChars) {
        val window = remaining.substring(0, maxChunkChars)
        val breakAt = maxOf(
            window.lastIndexOf(". "),
            window.lastIndexOf("\n"),
            window.lastIndexOf("। "), // Devanagari danda
            window.lastIndexOf(" "),
        ).let { if (it > maxChunkChars / 2) it + 1 else maxChunkChars }
        chunks.add(remaining.substring(0, breakAt).trim())
        remaining = remaining.substring(breakAt).trim()
    }
    if (remaining.isNotEmpty()) {
        chunks.add(remaining)
    }
    return chunks
}
