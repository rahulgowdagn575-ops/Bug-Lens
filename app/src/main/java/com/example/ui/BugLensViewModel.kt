package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CodeAnalyzerService
import com.example.ai.ExplanationTranslator
import com.example.audio.ReportSpeechPlayer
import com.example.audio.SpeechResult
import com.example.data.CodeSamples
import com.example.model.AnalysisUiState
import com.example.model.AppTab
import com.example.model.CodeAnalysisReport
import com.example.model.CodeLanguage
import com.example.model.ExplanationLanguage
import com.example.model.NarrationSection
import com.example.model.SampleSnippet
import com.example.model.SpeechScript
import com.example.model.SpeechUiState
import com.example.model.buildEnglishSpeechScript
import com.example.util.decodeScaledBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "BugLensViewModel"

data class BugLensUiState(
    val activeTab: AppTab = AppTab.ANALYZE,
    val isDarkTheme: Boolean = true,
    val editorCode: String = CodeSamples.all.first().code,
    val selectedLanguage: CodeLanguage = CodeLanguage.PYTHON,
    val attachedImageUri: Uri? = null,
    val attachedBitmap: Bitmap? = null,
    val analysisState: AnalysisUiState = AnalysisUiState.Idle,
    val currentReport: CodeAnalysisReport? = null,
    val sessionHistory: List<CodeAnalysisReport> = emptyList(),
    val transientNotice: String? = null,
    val speechState: SpeechUiState = SpeechUiState(),
)

class BugLensViewModel(
    private val analyzerService: CodeAnalyzerService = CodeAnalyzerService(),
    private val explanationTranslator: ExplanationTranslator = ExplanationTranslator(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(BugLensUiState())
    val uiState: StateFlow<BugLensUiState> = _uiState.asStateFlow()

    private val scriptCache = mutableMapOf<Pair<String, ExplanationLanguage>, SpeechScript>()
    private var speechPlayer: ReportSpeechPlayer? = null
    private var speechJob: Job? = null

    private fun getOrCreateSpeechPlayer(context: Context): ReportSpeechPlayer {
        val existing = speechPlayer
        if (existing != null) return existing
        val created = ReportSpeechPlayer(
            context = context,
            onSpeakingChanged = { speaking ->
                _uiState.update { state ->
                    state.copy(
                        speechState = state.speechState.copy(
                            isSpeaking = speaking,
                            activeSection = if (speaking) state.speechState.activeSection else null,
                        )
                    )
                }
            },
            onPlaybackError = { message ->
                _uiState.update { state ->
                    state.copy(
                        speechState = state.speechState.copy(
                            isSpeaking = false,
                            activeSection = null,
                            voiceStatusMessage = message,
                        )
                    )
                }
            }
        )
        speechPlayer = created
        return created
    }

    fun setTab(tab: AppTab) {
        if (tab != AppTab.REPORT && _uiState.value.speechState.isSpeaking) {
            stopSpeaking()
        }
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun updateCode(newCode: String) {
        _uiState.update {
            it.copy(
                editorCode = newCode,
                analysisState = if (it.analysisState is AnalysisUiState.Error) {
                    AnalysisUiState.Idle
                } else {
                    it.analysisState
                }
            )
        }
    }

    fun selectLanguage(language: CodeLanguage) {
        _uiState.update { it.copy(selectedLanguage = language) }
    }

    fun clearEditor() {
        _uiState.update {
            it.copy(
                editorCode = "",
                attachedImageUri = null,
                attachedBitmap = null,
                analysisState = AnalysisUiState.Idle
            )
        }
    }

    fun removeAttachedImage() {
        _uiState.update {
            it.copy(attachedImageUri = null, attachedBitmap = null)
        }
    }

    fun attachImage(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                decodeScaledBitmap(appContext, uri)
            }
            if (decoded != null) {
                _uiState.update {
                    it.copy(
                        attachedImageUri = uri,
                        attachedBitmap = decoded,
                        analysisState = if (it.analysisState is AnalysisUiState.Error) {
                            AnalysisUiState.Idle
                        } else {
                            it.analysisState
                        }
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Error(
                            "Could not read the selected image. Try another photo."
                        )
                    )
                }
            }
        }
    }

    fun loadSample(sample: SampleSnippet, switchToAnalyze: Boolean = true) {
        stopSpeaking()
        _uiState.update {
            it.copy(
                editorCode = sample.code,
                selectedLanguage = sample.language,
                attachedImageUri = null,
                attachedBitmap = null,
                activeTab = if (switchToAnalyze) AppTab.ANALYZE else it.activeTab,
                analysisState = AnalysisUiState.Idle,
                transientNotice = "Sample loaded into editor"
            )
        }
    }

    fun openHistoryReport(report: CodeAnalysisReport) {
        stopSpeaking()
        val cached = scriptCache[report.id to _uiState.value.speechState.selectedLanguage]
        _uiState.update {
            it.copy(
                currentReport = report,
                analysisState = AnalysisUiState.Success(report),
                activeTab = AppTab.REPORT,
                speechState = it.speechState.copy(
                    activeScript = cached,
                    voiceStatusMessage = null,
                )
            )
        }
    }

    fun deleteHistoryItem(reportId: String) {
        scriptCache.keys.removeAll { it.first == reportId }
        _uiState.update { state ->
            val updated = state.sessionHistory.filterNot { it.id == reportId }
            val deletingCurrent = state.currentReport?.id == reportId
            if (deletingCurrent) stopSpeaking()
            state.copy(
                sessionHistory = updated,
                currentReport = if (deletingCurrent) updated.firstOrNull() else state.currentReport,
                speechState = if (deletingCurrent) {
                    state.speechState.copy(activeScript = null, voiceStatusMessage = null)
                } else {
                    state.speechState
                }
            )
        }
    }

    fun applyCorrectedToEditor(report: CodeAnalysisReport) {
        stopSpeaking()
        _uiState.update {
            it.copy(
                editorCode = report.correctedCode,
                selectedLanguage = CodeLanguage.fromLabel(report.detectedLanguage),
                attachedImageUri = null,
                attachedBitmap = null,
                activeTab = AppTab.ANALYZE,
                analysisState = AnalysisUiState.Idle,
                transientNotice = "Corrected code loaded into editor"
            )
        }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(transientNotice = null) }
    }

    fun dismissError() {
        _uiState.update {
            it.copy(
                analysisState = if (it.currentReport != null) {
                    AnalysisUiState.Success(it.currentReport)
                } else {
                    AnalysisUiState.Idle
                }
            )
        }
    }

    fun selectExplanationLanguage(language: ExplanationLanguage) {
        stopSpeaking()
        val report = _uiState.value.currentReport
        val cached = if (report != null) {
            if (language == ExplanationLanguage.ENGLISH) {
                buildEnglishSpeechScript(report)
            } else {
                scriptCache[report.id to language]
            }
        } else {
            null
        }
        _uiState.update {
            it.copy(
                speechState = it.speechState.copy(
                    selectedLanguage = language,
                    activeScript = cached,
                    voiceStatusMessage = null,
                    showTranslatedScript = if (language != ExplanationLanguage.ENGLISH && cached != null) true else it.speechState.showTranslatedScript,
                )
            )
        }
    }

    fun cycleSpeechRate() {
        _uiState.update { state ->
            val nextRate = when (state.speechState.speechRate) {
                0.85f -> 1.0f
                1.0f -> 1.2f
                else -> 0.85f
            }
            state.copy(
                speechState = state.speechState.copy(speechRate = nextRate)
            )
        }
    }

    fun toggleShowTranslatedScript() {
        _uiState.update { state ->
            state.copy(
                speechState = state.speechState.copy(
                    showTranslatedScript = !state.speechState.showTranslatedScript
                )
            )
        }
    }

    fun stopSpeaking() {
        speechJob?.cancel()
        speechJob = null
        speechPlayer?.stop()
        _uiState.update { state ->
            state.copy(
                speechState = state.speechState.copy(
                    isTranslating = false,
                    isSpeaking = false,
                    activeSection = null,
                )
            )
        }
    }

    fun speakSection(context: Context, section: NarrationSection) {
        val currentState = _uiState.value
        val report = currentState.currentReport ?: return
        val speechState = currentState.speechState

        // Tapping the currently active section stops playback immediately.
        if ((speechState.isSpeaking || speechState.isTranslating) && speechState.activeSection == section) {
            stopSpeaking()
            return
        }

        stopSpeaking()
        val language = speechState.selectedLanguage
        val rate = speechState.speechRate
        val player = getOrCreateSpeechPlayer(context)

        speechJob = viewModelScope.launch {
            try {
                val script = resolveSpeechScript(report, language)
                val spokenText = script.textFor(section)
                _uiState.update { state ->
                    state.copy(
                        speechState = state.speechState.copy(
                            isTranslating = false,
                            activeScript = script,
                            activeSection = section,
                            voiceStatusMessage = null,
                            showTranslatedScript = if (language != ExplanationLanguage.ENGLISH) true else state.speechState.showTranslatedScript,
                        )
                    )
                }

                when (val result = player.speak(spokenText, language, rate)) {
                    SpeechResult.Started -> {
                        _uiState.update { state ->
                            state.copy(
                                speechState = state.speechState.copy(
                                    isSpeaking = true,
                                    activeSection = section,
                                )
                            )
                        }
                    }
                    is SpeechResult.VoiceMissing -> {
                        _uiState.update { state ->
                            state.copy(
                                speechState = state.speechState.copy(
                                    isSpeaking = false,
                                    activeSection = null,
                                    voiceStatusMessage = result.message,
                                    showTranslatedScript = true,
                                )
                            )
                        }
                    }
                    is SpeechResult.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                speechState = state.speechState.copy(
                                    isSpeaking = false,
                                    activeSection = null,
                                    voiceStatusMessage = result.message,
                                )
                            )
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Translation timed out for ${language.englishName}", e)
                _uiState.update { state ->
                    state.copy(
                        speechState = state.speechState.copy(
                            isTranslating = false,
                            isSpeaking = false,
                            activeSection = null,
                            voiceStatusMessage = "Translation timed out for ${language.englishName}. Please try again.",
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to prepare regional narration", e)
                _uiState.update { state ->
                    state.copy(
                        speechState = state.speechState.copy(
                            isTranslating = false,
                            isSpeaking = false,
                            activeSection = null,
                            voiceStatusMessage = e.localizedMessage ?: "Could not translate explanation.",
                        )
                    )
                }
            }
        }
    }

    private suspend fun resolveSpeechScript(
        report: CodeAnalysisReport,
        language: ExplanationLanguage,
    ): SpeechScript {
        val englishKey = report.id to ExplanationLanguage.ENGLISH
        val englishScript = scriptCache.getOrPut(englishKey) {
            buildEnglishSpeechScript(report)
        }
        if (language == ExplanationLanguage.ENGLISH) {
            return englishScript
        }
        val targetKey = report.id to language
        scriptCache[targetKey]?.let { return it }

        _uiState.update { state ->
            state.copy(
                speechState = state.speechState.copy(
                    isTranslating = true,
                    voiceStatusMessage = null,
                )
            )
        }
        val translated = explanationTranslator.translateScript(englishScript, language)
        scriptCache[targetKey] = translated
        return translated
    }

    fun analyzeCode() {
        val current = _uiState.value
        val code = current.editorCode.trim()
        val image = current.attachedBitmap
        if (code.isBlank() && image == null) {
            _uiState.update {
                it.copy(
                    analysisState = AnalysisUiState.Error(
                        "Paste some code or attach a code screenshot to analyze."
                    )
                )
            }
            return
        }

        stopSpeaking()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    analysisState = AnalysisUiState.Loading("Inspecting code structure…")
                )
            }
            try {
                val report = analyzerService.analyze(
                    code = code,
                    selectedLanguage = current.selectedLanguage,
                    imageBitmap = image,
                    onStageChange = { stage ->
                        _uiState.update { state ->
                            if (state.analysisState is AnalysisUiState.Loading) {
                                state.copy(analysisState = AnalysisUiState.Loading(stage))
                            } else {
                                state
                            }
                        }
                    }
                )
                val englishScript = buildEnglishSpeechScript(report)
                scriptCache[report.id to ExplanationLanguage.ENGLISH] = englishScript
                _uiState.update { state ->
                    state.copy(
                        currentReport = report,
                        sessionHistory = (listOf(report) + state.sessionHistory).take(25),
                        analysisState = AnalysisUiState.Success(report),
                        activeTab = AppTab.REPORT,
                        speechState = state.speechState.copy(
                            activeScript = if (state.speechState.selectedLanguage == ExplanationLanguage.ENGLISH) {
                                englishScript
                            } else {
                                null
                            },
                            voiceStatusMessage = null,
                            showTranslatedScript = false,
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Code analysis timed out after fallback attempt", e)
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Error(
                            "Analysis timed out. Please try again with a shorter snippet."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Code analysis failed", e)
                val rawMessage = e.localizedMessage.orEmpty()
                val displayMessage = if ("Default FirebaseApp is not initialized" in rawMessage) {
                    "Firebase is not configured in this APK build (app/google-services.json was missing during build). Rebuild the APK with google-services.json included."
                } else {
                    rawMessage.ifBlank { "Failed to analyze code. Please try again." }
                }
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Error(displayMessage)
                    )
                }
            }
        }
    }

    override fun onCleared() {
        speechJob?.cancel()
        speechPlayer?.release()
        speechPlayer = null
        super.onCleared()
    }
}
