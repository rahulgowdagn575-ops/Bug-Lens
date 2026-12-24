package com.example.ai

import android.util.Log
import com.example.model.ExplanationLanguage
import com.example.model.SpeechScript
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ExplanationTranslator"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val TRANSLATOR_SYSTEM_PROMPT = """
You are a patient coding mentor translating a code diagnostic report into clear, natural spoken narration for a regional language speaker.
Write purely in the target language's native script (for example Devanagari for Hindi, Kannada script for Kannada, Tamil script for Tamil, etc.), while keeping programming keywords, variable names, line numbers, and error class names recognizable.
Keep sentences crisp, warm, and easy to understand when read aloud by Text-to-Speech. Do NOT use markdown symbols, bullets, asterisks, or emojis.
"""

class ExplanationTranslator {

    private val scriptSchema = Schema.obj(
        properties = mapOf(
            "faultyText" to Schema.string(description = "Natural spoken explanation of section 1 (Faulty Code Detected)"),
            "summaryText" to Schema.string(description = "Natural spoken explanation of section 2 (Error Summary & health score)"),
            "improvementsText" to Schema.string(description = "Natural spoken explanation of section 3 (Programmer Improvements Needed)"),
            "changesText" to Schema.string(description = "Natural spoken explanation of section 4 (Corrected Code key changes)"),
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = scriptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildConfig(level),
            systemInstruction = content { text(TRANSLATOR_SYSTEM_PROMPT) }
        )

    private val primaryModel by lazy {
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary translator timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary translator hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun translateScript(
        englishScript: SpeechScript,
        targetLanguage: ExplanationLanguage,
    ): SpeechScript {
        if (targetLanguage == ExplanationLanguage.ENGLISH) return englishScript

        val prompt = """
Translate and adapt these 4 spoken explanation sections into ${targetLanguage.englishName} (${targetLanguage.nativeName}) so a programmer can listen to them easily:

Section 1 (Faulty Code):
${englishScript.faultyText}

Section 2 (Error Summary):
${englishScript.summaryText}

Section 3 (Programmer Improvements):
${englishScript.improvementsText}

Section 4 (Corrected Code Changes):
${englishScript.changesText}
        """.trimIndent()

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Translation returned an empty response.")
        }

        return parseSpeechScriptJson(
            jsonText = jsonText,
            reportId = englishScript.reportId,
            targetLanguage = targetLanguage,
            fallback = englishScript,
        )
    }
}

internal fun parseSpeechScriptJson(
    jsonText: String,
    reportId: String,
    targetLanguage: ExplanationLanguage,
    fallback: SpeechScript,
): SpeechScript {
    val root = JSONObject(jsonText)
    return SpeechScript(
        reportId = reportId,
        language = targetLanguage,
        faultyText = root.optString("faultyText", fallback.faultyText).trim().ifBlank { fallback.faultyText },
        summaryText = root.optString("summaryText", fallback.summaryText).trim().ifBlank { fallback.summaryText },
        improvementsText = root.optString("improvementsText", fallback.improvementsText).trim().ifBlank { fallback.improvementsText },
        changesText = root.optString("changesText", fallback.changesText).trim().ifBlank { fallback.changesText },
    )
}
