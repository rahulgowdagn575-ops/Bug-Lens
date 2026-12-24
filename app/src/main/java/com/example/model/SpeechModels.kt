package com.example.model

enum class ExplanationLanguage(
    val code: String,
    val englishName: String,
    val nativeName: String,
    val regionTag: String,
) {
    ENGLISH("en-US", "English", "English", "Global"),
    HINDI("hi-IN", "Hindi", "हिन्दी", "India"),
    KANNADA("kn-IN", "Kannada", "ಕನ್ನಡ", "India"),
    TAMIL("ta-IN", "Tamil", "தமிழ்", "India"),
    TELUGU("te-IN", "Telugu", "తెలుగు", "India"),
    MALAYALAM("ml-IN", "Malayalam", "മലയാളം", "India"),
    MARATHI("mr-IN", "Marathi", "मराठी", "India"),
    BENGALI("bn-IN", "Bengali", "বাংলা", "India"),
    GUJARATI("gu-IN", "Gujarati", "ગુજરાતી", "India"),
    PUNJABI("pa-IN", "Punjabi", "ਪੰਜਾਬੀ", "India"),
    ODIA("or-IN", "Odia", "ଓଡ଼ିଆ", "India"),
    URDU("ur-IN", "Urdu", "اردو", "India"),
    SPANISH("es-ES", "Spanish", "Español", "Global"),
    FRENCH("fr-FR", "French", "Français", "Global"),
    GERMAN("de-DE", "German", "Deutsch", "Global"),
    JAPANESE("ja-JP", "Japanese", "日本語", "Global"),
    ARABIC("ar-SA", "Arabic", "العربية", "Global");

    val displayLabel: String
        get() = if (englishName == nativeName) englishName else "$nativeName ($englishName)"
}

enum class NarrationSection(val label: String) {
    ALL("Full Report"),
    FAULTY("Faulty Code"),
    SUMMARY("Summary"),
    IMPROVEMENTS("Improvements"),
    CHANGES("Key Fixes"),
}

data class SpeechScript(
    val reportId: String,
    val language: ExplanationLanguage,
    val faultyText: String,
    val summaryText: String,
    val improvementsText: String,
    val changesText: String,
) {
    fun textFor(section: NarrationSection): String = when (section) {
        NarrationSection.ALL -> listOf(
            faultyText,
            summaryText,
            improvementsText,
            changesText,
        ).filter { it.isNotBlank() }.joinToString("\n\n")
        NarrationSection.FAULTY -> faultyText
        NarrationSection.SUMMARY -> summaryText
        NarrationSection.IMPROVEMENTS -> improvementsText
        NarrationSection.CHANGES -> changesText
    }
}

data class SpeechUiState(
    val selectedLanguage: ExplanationLanguage = ExplanationLanguage.ENGLISH,
    val isTranslating: Boolean = false,
    val isSpeaking: Boolean = false,
    val activeSection: NarrationSection? = null,
    val speechRate: Float = 1.0f,
    val activeScript: SpeechScript? = null,
    val voiceStatusMessage: String? = null,
    val showTranslatedScript: Boolean = false,
)

fun buildEnglishSpeechScript(report: CodeAnalysisReport): SpeechScript {
    val faulty = if (report.faultyParts.isEmpty()) {
        "Section 1, Faulty Code. Good news: no syntax or runtime errors were detected in this snippet."
    } else {
        val details = report.faultyParts.mapIndexed { idx, fault ->
            "Issue ${idx + 1}, on line ${fault.lineRange}, severity ${fault.severity.label}, ${fault.errorType}. ${fault.explanation}." +
                if (fault.suggestedFix.isNotBlank()) " Suggested fix: ${fault.suggestedFix}." else ""
        }.joinToString(" ")
        "Section 1, Faulty Code Detected. Found ${report.faultyParts.size} issues. $details"
    }

    val summary = "Section 2, Error Summary. Verdict: ${report.verdict}. Health score is ${report.healthScore} out of 100. ${report.summary}"

    val improvements = if (report.improvements.isEmpty()) {
        "Section 3, Programmer Improvements. Your code already follows solid fundamentals."
    } else {
        val items = report.improvements.mapIndexed { idx, imp ->
            "Tip ${idx + 1}, ${imp.category}: ${imp.title}. ${imp.recommendation}." +
                if (imp.whyItMatters.isNotBlank()) " Why it matters: ${imp.whyItMatters}." else ""
        }.joinToString(" ")
        "Section 3, Programmer Improvements Needed. $items"
    }

    val changes = if (report.keyChanges.isEmpty()) {
        "Section 4, Corrected Code is ready to copy, compare in diff view, or open in the editor."
    } else {
        val listText = report.keyChanges.joinToString(". ")
        "Section 4, Corrected Code. Key changes applied: $listText. You can copy, share, or open the fixed code in the editor."
    }

    return SpeechScript(
        reportId = report.id,
        language = ExplanationLanguage.ENGLISH,
        faultyText = faulty,
        summaryText = summary,
        improvementsText = improvements,
        changesText = changes,
    )
}
