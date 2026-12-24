package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.CodeAnalysisReport
import com.example.model.CodeLanguage
import com.example.model.FaultySegment
import com.example.model.IssueSeverity
import com.example.model.ProgrammerImprovement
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
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "CodeAnalyzerService"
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

private const val SYSTEM_PROMPT = """
You are BugLens, a senior software engineer and code debugging mentor.
Analyze the provided source code (and/or screenshot of code) thoroughly for syntax errors, logic bugs, runtime crashes, security vulnerabilities, memory/resource leaks, performance issues, and poor engineering practices.

Respond strictly according to the JSON schema with clear, accurate, concise guidance:
1. faultyParts FIRST: pinpoint every faulty line or block in order of severity (CRITICAL, HIGH, WARNING, STYLE). Quote the exact faulty snippet, identify lineRange (e.g. "Line 7" or "Lines 11-14"), explain the root cause clearly, and give a concise suggestedFix. If the code has zero errors, return an empty array.
2. summary, healthScore (0-100), and verdict: give a clear high-level summary of what is wrong and why, plus an honest health score (100 = spotless, 0-40 = broken/critical, 41-70 = buggy, 71-90 = minor issues, 91-100 = clean).
3. improvements: give 2 to 5 practical, growth-focused improvements the programmer should learn and apply (e.g., defensive checks, error handling, readability, complexity, security hygiene, idiomatic patterns), including whyItMatters.
4. correctedCode & keyChanges: provide the complete, runnable, clean corrected version of the code (no markdown fences) along with concise bullet descriptions of every change applied. If input came from an image, also transcribe the detected original code cleanly into originalCodeTranscription.
"""

class CodeAnalyzerService {

    private val reportSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short 3-6 word title describing the code snippet"),
            "detectedLanguage" to Schema.string(description = "Detected programming language name, e.g. Python, Kotlin, JavaScript"),
            "healthScore" to Schema.integer(description = "Code health score from 0 to 100"),
            "verdict" to Schema.string(description = "Short verdict badge: Critical Errors, Bugs Found, Needs Polish, or Clean Code"),
            "summary" to Schema.string(description = "Clear 2-4 sentence summary of the code issues and overall impact"),
            "originalCodeTranscription" to Schema.string(description = "Exact original code if read from an image, otherwise echo the input code"),
            "faultyParts" to Schema.array(
                description = "Faulty code lines or blocks ordered from most to least severe",
                items = Schema.obj(
                    properties = mapOf(
                        "lineRange" to Schema.string(description = "Line number or range such as '7' or '12-15'"),
                        "codeSnippet" to Schema.string(description = "Exact faulty line or short block"),
                        "errorType" to Schema.string(description = "Short error label such as SyntaxError, Null Pointer, Off-by-One, SQL Injection"),
                        "severity" to Schema.enumeration(
                            values = listOf("CRITICAL", "HIGH", "WARNING", "STYLE"),
                            description = "Severity level"
                        ),
                        "explanation" to Schema.string(description = "Clear explanation of why this part fails or is risky"),
                        "suggestedFix" to Schema.string(description = "Concise one-line or short snippet showing how to fix this exact fault")
                    )
                )
            ),
            "improvements" to Schema.array(
                description = "Actionable programmer growth and engineering best-practice improvements",
                items = Schema.obj(
                    properties = mapOf(
                        "category" to Schema.string(description = "Category: Logic, Safety, Security, Performance, Readability, or Idioms"),
                        "title" to Schema.string(description = "Short actionable improvement headline"),
                        "recommendation" to Schema.string(description = "Concrete habit or refactor the programmer should adopt"),
                        "whyItMatters" to Schema.string(description = "Real-world benefit or bug class prevented"),
                        "priority" to Schema.enumeration(
                            values = listOf("High", "Medium", "Low"),
                            description = "Priority level"
                        )
                    )
                )
            ),
            "correctedCode" to Schema.string(description = "Complete clean corrected source code with zero markdown backticks"),
            "keyChanges" to Schema.array(
                items = Schema.string(),
                description = "Short bullet points summarizing every fix applied in correctedCode"
            )
        ),
        optionalProperties = listOf("originalCodeTranscription")
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = reportSchema
        // Shared between thinking tokens and structured JSON output.
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildConfig(level),
            systemInstruction = content { text(SYSTEM_PROMPT) }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low safely.
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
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
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyze(
        code: String,
        selectedLanguage: CodeLanguage,
        imageBitmap: Bitmap?,
        onStageChange: (String) -> Unit = {}
    ): CodeAnalysisReport {
        val languageHint = if (selectedLanguage == CodeLanguage.AUTO) {
            "Auto-detect the programming language."
        } else {
            "Expected language: ${selectedLanguage.displayName}."
        }

        val inputPrompt = content {
            if (imageBitmap != null) {
                image(imageBitmap)
                if (code.isNotBlank()) {
                    text("$languageHint Analyze the code visible in the attached image and also consider this code/context:\n\n$code")
                } else {
                    text("$languageHint Transcribe the exact code from the attached screenshot into originalCodeTranscription, then detect all faulty parts, summarize issues, give programmer improvement advice, and provide the corrected code.")
                }
            } else {
                val numberedCode = code.lines()
                    .mapIndexed { index, line -> "${index + 1} | $line" }
                    .joinToString("\n")
                text("$languageHint Analyze this numbered source code snippet. Keep line numbers accurate to the left-side numbers:\n\n$numberedCode")
            }
        }

        onStageChange("Scanning syntax & runtime risks…")

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            var stageUpdated = false
            model.generateContentStream(inputPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    if (!stageUpdated && buffer.length > 180) {
                        stageUpdated = true
                        onStageChange("Building fixes & improvement coaching…")
                    }
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }

        return parseAnalysisReportJson(
            jsonText = jsonText,
            fallbackOriginalCode = code,
            fromImage = imageBitmap != null
        )
    }
}

internal fun parseAnalysisReportJson(
    jsonText: String,
    fallbackOriginalCode: String,
    fromImage: Boolean
): CodeAnalysisReport {
    val root = JSONObject(jsonText)
    val faultyArray = root.optJSONArray("faultyParts") ?: JSONArray()
    val faultyParts = buildList {
        for (i in 0 until faultyArray.length()) {
            val item = faultyArray.optJSONObject(i) ?: continue
            add(
                FaultySegment(
                    lineRange = item.optString("lineRange", "?").trim(),
                    codeSnippet = item.optString("codeSnippet", "").trimEnd(),
                    errorType = item.optString("errorType", "Code Issue").trim(),
                    severity = IssueSeverity.fromRaw(item.optString("severity", "WARNING")),
                    explanation = item.optString("explanation", "").trim(),
                    suggestedFix = item.optString("suggestedFix", "").trimEnd(),
                )
            )
        }
    }.sortedBy { it.severity.ordinal }

    val improvementsArray = root.optJSONArray("improvements") ?: JSONArray()
    val improvements = buildList {
        for (i in 0 until improvementsArray.length()) {
            val item = improvementsArray.optJSONObject(i) ?: continue
            add(
                ProgrammerImprovement(
                    category = item.optString("category", "Best Practice").trim(),
                    title = item.optString("title", "Improve code quality").trim(),
                    recommendation = item.optString("recommendation", "").trim(),
                    whyItMatters = item.optString("whyItMatters", "").trim(),
                    priority = item.optString("priority", "Medium").trim(),
                )
            )
        }
    }

    val changesArray = root.optJSONArray("keyChanges") ?: JSONArray()
    val keyChanges = buildList {
        for (i in 0 until changesArray.length()) {
            val text = changesArray.optString(i, "").trim()
            if (text.isNotEmpty()) add(text)
        }
    }

    val transcription = root.optString("originalCodeTranscription", "").trimEnd()
    val original = when {
        fallbackOriginalCode.isNotBlank() && !fromImage -> fallbackOriginalCode.trimEnd()
        transcription.isNotBlank() -> transcription
        else -> fallbackOriginalCode.trimEnd()
    }

    val score = root.optInt("healthScore", if (faultyParts.isEmpty()) 95 else 55).coerceIn(0, 100)

    return CodeAnalysisReport(
        id = UUID.randomUUID().toString(),
        timestampMs = System.currentTimeMillis(),
        title = root.optString("title", "Code Diagnostic").ifBlank { "Code Diagnostic" },
        detectedLanguage = root.optString("detectedLanguage", "Code").ifBlank { "Code" },
        originalCode = original,
        fromImage = fromImage,
        healthScore = score,
        verdict = root.optString(
            "verdict",
            when {
                faultyParts.isEmpty() -> "Clean Code"
                faultyParts.any { it.severity == IssueSeverity.CRITICAL } -> "Critical Errors"
                else -> "Bugs Found"
            }
        ),
        summary = root.optString("summary", "Analysis complete.").trim(),
        faultyParts = faultyParts,
        improvements = improvements,
        correctedCode = root.optString("correctedCode", original).trimEnd(),
        keyChanges = keyChanges,
    )
}
