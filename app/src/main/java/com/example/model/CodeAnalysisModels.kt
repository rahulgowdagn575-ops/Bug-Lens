package com.example.model

enum class AppTab {
    ANALYZE,
    REPORT,
    LIBRARY
}

enum class CodeLanguage(val displayName: String, val badge: String) {
    AUTO("Auto Detect", "AUTO"),
    PYTHON("Python", "PY"),
    KOTLIN("Kotlin", "KT"),
    JAVASCRIPT("JavaScript", "JS"),
    TYPESCRIPT("TypeScript", "TS"),
    JAVA("Java", "JAVA"),
    CPP("C++", "C++"),
    GO("Go", "GO"),
    RUST("Rust", "RS"),
    SQL("SQL", "SQL");

    companion object {
        fun fromLabel(label: String): CodeLanguage {
            val normalized = label.trim().lowercase()
            return entries.firstOrNull {
                it.displayName.lowercase() == normalized || it.name.lowercase() == normalized
            } ?: when {
                "py" in normalized -> PYTHON
                "kotlin" in normalized || "kt" == normalized -> KOTLIN
                "typescript" in normalized || "ts" == normalized -> TYPESCRIPT
                "javascript" in normalized || "js" == normalized -> JAVASCRIPT
                "java" in normalized -> JAVA
                "c++" in normalized || "cpp" in normalized -> CPP
                "golang" in normalized || normalized == "go" -> GO
                "rust" in normalized || normalized == "rs" -> RUST
                "sql" in normalized -> SQL
                else -> AUTO
            }
        }
    }
}

enum class IssueSeverity(val label: String) {
    CRITICAL("Critical"),
    HIGH("High"),
    WARNING("Warning"),
    STYLE("Style");

    companion object {
        fun fromRaw(raw: String): IssueSeverity = when (raw.trim().uppercase()) {
            "CRITICAL", "FATAL", "SEVERE" -> CRITICAL
            "HIGH", "ERROR", "BUG" -> HIGH
            "WARNING", "WARN", "MEDIUM" -> WARNING
            else -> STYLE
        }
    }
}

data class FaultySegment(
    val lineRange: String,
    val codeSnippet: String,
    val errorType: String,
    val severity: IssueSeverity,
    val explanation: String,
    val suggestedFix: String,
)

data class ProgrammerImprovement(
    val category: String,
    val title: String,
    val recommendation: String,
    val whyItMatters: String,
    val priority: String,
)

data class CodeAnalysisReport(
    val id: String,
    val timestampMs: Long,
    val title: String,
    val detectedLanguage: String,
    val originalCode: String,
    val fromImage: Boolean,
    val healthScore: Int,
    val verdict: String,
    val summary: String,
    val faultyParts: List<FaultySegment>,
    val improvements: List<ProgrammerImprovement>,
    val correctedCode: String,
    val keyChanges: List<String>,
) {
    val criticalOrHighCount: Int
        get() = faultyParts.count {
            it.severity == IssueSeverity.CRITICAL || it.severity == IssueSeverity.HIGH
        }

    val warningOrStyleCount: Int
        get() = faultyParts.count {
            it.severity == IssueSeverity.WARNING || it.severity == IssueSeverity.STYLE
        }
}

data class SampleSnippet(
    val id: String,
    val title: String,
    val subtitle: String,
    val language: CodeLanguage,
    val difficulty: String,
    val bugHintCount: Int,
    val code: String,
)

sealed interface AnalysisUiState {
    data object Idle : AnalysisUiState
    data class Loading(val stageText: String) : AnalysisUiState
    data class Success(val report: CodeAnalysisReport) : AnalysisUiState
    data class Error(val message: String) : AnalysisUiState
}
