package com.example

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.parseAnalysisReportJson
import com.example.ai.parseSpeechScriptJson
import com.example.audio.splitForTts
import com.example.data.CodeSamples
import com.example.model.AnalysisUiState
import com.example.model.AppTab
import com.example.model.CodeAnalysisReport
import com.example.model.CodeLanguage
import com.example.model.ExplanationLanguage
import com.example.model.FaultySegment
import com.example.model.IssueSeverity
import com.example.model.NarrationSection
import com.example.model.ProgrammerImprovement
import com.example.model.SpeechUiState
import com.example.model.buildEnglishSpeechScript
import com.example.ui.BugLensUiState
import com.example.ui.BugLensViewModel
import com.example.ui.components.ReadAloudPanel
import com.example.ui.screens.AnalyzeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReportScreen
import com.example.ui.theme.BugLensSyntaxColors
import com.example.ui.theme.BugLensTheme
import com.example.util.highlightCodeLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BugLensRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleReport() = CodeAnalysisReport(
        id = "report-1",
        timestampMs = 1_700_000_000_000L,
        title = "Average Calculator Fix",
        detectedLanguage = "Python",
        originalCode = "def avg(xs):\n    return sum(xs) / len(xs)",
        fromImage = false,
        healthScore = 48,
        verdict = "Critical Errors",
        summary = "Dividing without checking empty lists causes a runtime crash.",
        faultyParts = listOf(
            FaultySegment(
                lineRange = "2",
                codeSnippet = "return sum(xs) / len(xs)",
                errorType = "ZeroDivisionError",
                severity = IssueSeverity.CRITICAL,
                explanation = "When xs is empty, len(xs) is 0 and division raises ZeroDivisionError.",
                suggestedFix = "if not xs: return 0.0"
            ),
            FaultySegment(
                lineRange = "1",
                codeSnippet = "def avg(xs):",
                errorType = "Missing Type Hints",
                severity = IssueSeverity.STYLE,
                explanation = "Adding parameter and return annotations improves readability.",
                suggestedFix = "def avg(xs: list[float]) -> float:"
            ),
        ),
        improvements = listOf(
            ProgrammerImprovement(
                category = "Safety",
                title = "Validate empty collections",
                recommendation = "Guard division and indexing against empty inputs early.",
                whyItMatters = "Prevents production crashes on unexpected edge cases.",
                priority = "High"
            )
        ),
        correctedCode = "def avg(xs: list[float]) -> float:\n    if not xs:\n        return 0.0\n    return sum(xs) / len(xs)",
        keyChanges = listOf("Added empty-list guard", "Added Python type annotations")
    )

    @Test
    fun appName_andJsonParser_sortSeverityAndClampHealthScore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("BugLens", context.getString(R.string.app_name))

        val rawJson = """
            {
              "title": "Sample Check",
              "detectedLanguage": "Python",
              "healthScore": 140,
              "verdict": "Critical Errors",
              "summary": "Found critical bug and style nit.",
              "faultyParts": [
                {
                  "lineRange": "1",
                  "codeSnippet": "x=1",
                  "errorType": "Spacing",
                  "severity": "STYLE",
                  "explanation": "Add spaces around =",
                  "suggestedFix": "x = 1"
                },
                {
                  "lineRange": "2",
                  "codeSnippet": "1/0",
                  "errorType": "ZeroDivisionError",
                  "severity": "CRITICAL",
                  "explanation": "Cannot divide by zero.",
                  "suggestedFix": "if denom != 0: 1 / denom"
                }
              ],
              "improvements": [
                {
                  "category": "Logic",
                  "title": "Guard divisors",
                  "recommendation": "Check zero before dividing.",
                  "whyItMatters": "Avoids crashes.",
                  "priority": "High"
                }
              ],
              "correctedCode": "x = 1",
              "keyChanges": ["Added guard"]
            }
        """.trimIndent()

        val report = parseAnalysisReportJson(
            jsonText = rawJson,
            fallbackOriginalCode = "x=1\n1/0",
            fromImage = false
        )
        assertEquals(100, report.healthScore)
        assertEquals(IssueSeverity.CRITICAL, report.faultyParts.first().severity)
        assertEquals(IssueSeverity.STYLE, report.faultyParts.last().severity)
        assertEquals(1, report.criticalOrHighCount)
        assertEquals(1, report.warningOrStyleCount)
        assertEquals("x=1\n1/0", report.originalCode)
    }

    @Test
    fun jsonParser_usesTranscriptionWhenFromImage() {
        val rawJson = """
            {
              "title": "Photo Scan",
              "detectedLanguage": "Kotlin",
              "healthScore": -5,
              "verdict": "Critical Errors",
              "summary": "Null crash found.",
              "originalCodeTranscription": "val s: String? = null\nprintln(s!!.length)",
              "faultyParts": [],
              "improvements": [],
              "correctedCode": "val s: String? = null\nprintln(s?.length ?: 0)",
              "keyChanges": ["Replaced !! with safe call"]
            }
        """.trimIndent()

        val report = parseAnalysisReportJson(rawJson, fallbackOriginalCode = "", fromImage = true)
        assertEquals(0, report.healthScore)
        assertEquals("val s: String? = null\nprintln(s!!.length)", report.originalCode)
        assertTrue(report.fromImage)
    }

    @Test
    fun explanationLanguages_andSpeechScript_coverAllSections() {
        val indianLangs = ExplanationLanguage.entries.filter { it.regionTag == "India" }
        assertTrue("Expected at least 10 Indian regional languages", indianLangs.size >= 10)
        assertTrue(ExplanationLanguage.entries.contains(ExplanationLanguage.HINDI))
        assertTrue(ExplanationLanguage.entries.contains(ExplanationLanguage.KANNADA))
        assertTrue(ExplanationLanguage.entries.contains(ExplanationLanguage.TAMIL))
        assertTrue(ExplanationLanguage.entries.contains(ExplanationLanguage.TELUGU))

        val englishScript = buildEnglishSpeechScript(sampleReport())
        assertTrue(englishScript.faultyText.contains("ZeroDivisionError"))
        assertTrue(englishScript.summaryText.contains("48 out of 100"))
        assertTrue(englishScript.improvementsText.contains("Validate empty collections"))
        assertTrue(englishScript.changesText.contains("Added empty-list guard"))

        val full = englishScript.textFor(NarrationSection.ALL)
        assertTrue(full.contains("Section 1"))
        assertTrue(full.contains("Section 4"))

        val translatedJson = """
            {
              "faultyText": "लाइन 2 पर ZeroDivisionError है।",
              "summaryText": "हेल्थ स्कोर 48 है।",
              "improvementsText": "खाली लिस्ट की जांच करें।",
              "changesText": "सही किया गया कोड तैयार है।"
            }
        """.trimIndent()
        val parsed = parseSpeechScriptJson(
            jsonText = translatedJson,
            reportId = "report-1",
            targetLanguage = ExplanationLanguage.HINDI,
            fallback = englishScript,
        )
        assertEquals(ExplanationLanguage.HINDI, parsed.language)
        assertTrue(parsed.faultyText.contains("ZeroDivisionError"))
    }

    @Test
    fun splitForTts_splitsLongDevanagariTextSafely() {
        val sentence = "यह एक बहुत ही उपयोगी कोड त्रुटि स्पष्टीकरण है। "
        val longText = sentence.repeat(120)
        val chunks = splitForTts(longText, maxChunkChars = 500)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 500 && it.isNotBlank() })
    }

    @Test
    fun highlightCodeLine_stylesTokensWithoutCrashing() {
        val colors = BugLensSyntaxColors(
            codeBackground = Color.Black,
            gutterBackground = Color.Black,
            gutterText = Color.Gray,
            keyword = Color.Cyan,
            stringLiteral = Color.Green,
            comment = Color.DarkGray,
            number = Color.Yellow,
            diffAddedBg = Color.Green,
            diffAddedText = Color.White,
            diffRemovedBg = Color.Red,
            diffRemovedText = Color.White,
            infoBadgeBg = Color.Blue,
            infoBadgeText = Color.White,
            info = Color.Cyan,
        )
        val highlighted = highlightCodeLine(
            line = """def hello(): return "hi", 42 # greet""",
            syntaxColors = colors,
            baseTextColor = Color.White,
        )
        assertTrue(highlighted.spanStyles.isNotEmpty())
        assertEquals("""def hello(): return "hi", 42 # greet""", highlighted.text)
    }

    @Test
    fun viewModel_handlesEditorVoiceAndEmptyInputValidation() {
        val vm = BugLensViewModel()
        assertEquals(AppTab.ANALYZE, vm.uiState.value.activeTab)
        assertTrue(vm.uiState.value.isDarkTheme)

        vm.toggleTheme()
        assertEquals(false, vm.uiState.value.isDarkTheme)

        vm.selectExplanationLanguage(ExplanationLanguage.KANNADA)
        assertEquals(ExplanationLanguage.KANNADA, vm.uiState.value.speechState.selectedLanguage)

        assertEquals(1.0f, vm.uiState.value.speechState.speechRate, 0.01f)
        vm.cycleSpeechRate()
        assertEquals(1.2f, vm.uiState.value.speechState.speechRate, 0.01f)
        vm.cycleSpeechRate()
        assertEquals(0.85f, vm.uiState.value.speechState.speechRate, 0.01f)

        vm.clearEditor()
        assertEquals("", vm.uiState.value.editorCode)
        assertNull(vm.uiState.value.attachedImageUri)

        vm.analyzeCode()
        assertTrue(vm.uiState.value.analysisState is AnalysisUiState.Error)

        vm.dismissError()
        assertTrue(vm.uiState.value.analysisState is AnalysisUiState.Idle)

        val ktSample = CodeSamples.all.first { it.language == CodeLanguage.KOTLIN }
        vm.loadSample(ktSample, switchToAnalyze = true)
        assertEquals(ktSample.code, vm.uiState.value.editorCode)
        assertEquals(CodeLanguage.KOTLIN, vm.uiState.value.selectedLanguage)

        val report = sampleReport()
        vm.applyCorrectedToEditor(report)
        assertEquals(report.correctedCode, vm.uiState.value.editorCode)
        assertEquals(CodeLanguage.PYTHON, vm.uiState.value.selectedLanguage)
    }

    @Test
    fun analyzeScreen_displaysErrorBannerAndTriggersCallbacks() {
        var retried = false
        var dismissed = false
        var langSelected: CodeLanguage? = null

        composeRule.setContent {
            BugLensTheme(darkTheme = true) {
                AnalyzeScreen(
                    uiState = BugLensUiState(
                        editorCode = "print(1/0)",
                        analysisState = AnalysisUiState.Error("Sample error message"),
                    ),
                    onCodeChange = {},
                    onLanguageSelected = { langSelected = it },
                    onAttachImage = {},
                    onRemoveImage = {},
                    onClearEditor = {},
                    onAnalyzeClick = { retried = true },
                    onDismissError = { dismissed = true },
                    onSampleClick = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Sample error message").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lang_chip_kotlin").performScrollTo().performClick()
        composeRule.onNodeWithTag("error_retry_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("error_dismiss_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(CodeLanguage.KOTLIN, langSelected)
        assertTrue(retried)
        assertTrue(dismissed)
    }

    @Test
    fun readAloudPanel_opensLanguageSheetAndTogglesScript() {
        val script = buildEnglishSpeechScript(sampleReport())
        var chosenLanguage: ExplanationLanguage? = null
        var listenedAll = false
        var speedCycled = false
        var scriptToggled = false

        composeRule.setContent {
            BugLensTheme(darkTheme = true) {
                ReadAloudPanel(
                    speechState = SpeechUiState(
                        selectedLanguage = ExplanationLanguage.ENGLISH,
                        activeScript = script,
                        showTranslatedScript = false,
                    ),
                    onSelectLanguage = { chosenLanguage = it },
                    onListenAll = { listenedAll = true },
                    onStop = {},
                    onCycleSpeed = { speedCycled = true },
                    onToggleScript = { scriptToggled = true },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("speech_speed_button").performClick()
        composeRule.onNodeWithTag("listen_all_button").performClick()
        composeRule.onNodeWithTag("toggle_script_preview_button").performClick()
        composeRule.onNodeWithTag("select_voice_language_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("lang_option_hindi").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(speedCycled)
        assertTrue(listenedAll)
        assertTrue(scriptToggled)
        assertEquals(ExplanationLanguage.HINDI, chosenLanguage)
    }

    @Test
    fun reportScreen_rendersFourSectionsInOrderAndTogglesDiffAndCopies() {
        val report = sampleReport()
        var openedInEditor: CodeAnalysisReport? = null
        var spokenSection: NarrationSection? = null

        composeRule.setContent {
            BugLensTheme(darkTheme = true) {
                ReportScreen(
                    report = report,
                    onBackToAnalyze = {},
                    onOpenInEditor = { openedInEditor = it },
                    onSpeakSection = { spokenSection = it },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Read Me (Voice Guide)").assertIsDisplayed()
        composeRule.onNodeWithText("1. Faulty Code Detected").assertIsDisplayed()
        composeRule.onNodeWithTag("listen_section_faulty").performClick()
        composeRule.waitForIdle()
        assertEquals(NarrationSection.FAULTY, spokenSection)

        composeRule.onNodeWithText("4. Fixed").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("4. Corrected Code").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_diff_code").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toggle_fixed_code").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("copy_corrected_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Copied!").assertIsDisplayed()

        val clipboard = ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertNotNull(clipboard.primaryClip)
        assertEquals(report.correctedCode, clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        composeRule.onNodeWithTag("open_in_editor_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(report.id, openedInEditor?.id)
    }

    @Test
    fun reportScreen_emptyStateNavigatesBackToAnalyze() {
        var navigated = false
        composeRule.setContent {
            BugLensTheme(darkTheme = true) {
                ReportScreen(
                    report = null,
                    onBackToAnalyze = { navigated = true },
                    onOpenInEditor = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("empty_go_analyze_button").performClick()
        composeRule.waitForIdle()
        assertTrue(navigated)
    }

    @Test
    fun libraryScreen_opensAndDeletesHistoryItems() {
        val report = sampleReport()
        var opened: CodeAnalysisReport? = null
        var deletedId: String? = null

        composeRule.setContent {
            BugLensTheme(darkTheme = true) {
                LibraryScreen(
                    history = listOf(report),
                    onBackToAnalyze = {},
                    onOpenReport = { opened = it },
                    onDeleteHistory = { deletedId = it },
                    onLoadSample = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("history_item_${report.id}").performClick()
        composeRule.onNodeWithTag("delete_history_${report.id}").performClick()
        composeRule.waitForIdle()

        assertEquals(report.id, opened?.id)
        assertEquals(report.id, deletedId)
    }
}
