package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.theme.BugLensSyntaxColors
import kotlin.math.max

enum class DiffType {
    UNCHANGED,
    REMOVED,
    ADDED
}

data class DiffLine(
    val type: DiffType,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val content: String,
)

/**
 * Computes a clean LCS-based line diff between original and corrected code.
 */
fun computeLineDiff(original: String, corrected: String): List<DiffLine> {
    val a = if (original.isEmpty()) emptyList() else original.lines()
    val b = if (corrected.isEmpty()) emptyList() else corrected.lines()

    val n = a.size
    val m = b.size

    // Guard against unusually huge snippets to keep UI instantaneous.
    if (n * m > 200_000) {
        return buildList {
            a.forEachIndexed { idx, line -> add(DiffLine(DiffType.REMOVED, idx + 1, null, line)) }
            b.forEachIndexed { idx, line -> add(DiffLine(DiffType.ADDED, null, idx + 1, line)) }
        }
    }

    val dp = Array(n + 1) { IntArray(m + 1) }
    for (i in n - 1 downTo 0) {
        for (j in m - 1 downTo 0) {
            dp[i][j] = if (a[i] == b[j]) {
                dp[i + 1][j + 1] + 1
            } else {
                max(dp[i + 1][j], dp[i][j + 1])
            }
        }
    }

    val result = mutableListOf<DiffLine>()
    var i = 0
    var j = 0
    while (i < n && j < m) {
        when {
            a[i] == b[j] -> {
                result.add(DiffLine(DiffType.UNCHANGED, i + 1, j + 1, a[i]))
                i++
                j++
            }
            dp[i + 1][j] >= dp[i][j + 1] -> {
                result.add(DiffLine(DiffType.REMOVED, i + 1, null, a[i]))
                i++
            }
            else -> {
                result.add(DiffLine(DiffType.ADDED, null, j + 1, b[j]))
                j++
            }
        }
    }
    while (i < n) {
        result.add(DiffLine(DiffType.REMOVED, i + 1, null, a[i]))
        i++
    }
    while (j < m) {
        result.add(DiffLine(DiffType.ADDED, null, j + 1, b[j]))
        j++
    }
    return result
}

private val KEYWORD_SET = setOf(
    "def", "return", "if", "elif", "else", "for", "while", "in", "range", "import", "from",
    "class", "try", "except", "finally", "with", "as", "and", "or", "not", "None", "True", "False",
    "fun", "val", "var", "data", "object", "sealed", "interface", "override", "when", "null", "true", "false",
    "catch", "throw", "throws", "new", "public", "private", "protected", "static", "void", "int", "double",
    "float", "boolean", "bool", "char", "String", "const", "let", "function", "async", "await", "export",
    "SELECT", "FROM", "WHERE", "AND", "OR", "GROUP", "BY", "ORDER", "DESC", "ASC", "JOIN", "ON", "IS",
    "NULL", "NOT", "INSERT", "UPDATE", "DELETE", "LIMIT", "AS", "COUNT", "SUM", "AVG", "MAX", "MIN",
    "select", "from", "where", "group", "by", "order", "desc", "asc", "join", "is", "limit",
    "fn", "mut", "pub", "struct", "impl", "match", "package", "func", "include", "std", "cout", "endl"
)

private val COMMENT_REGEX = Regex("""(//.*$|#.*$|--.*$)""", RegexOption.MULTILINE)
private val STRING_REGEX = Regex(""""([^"\\]|\\.)*"|'([^'\\]|\\.)*'|`([^`\\]|\\.)*`""")
private val NUMBER_REGEX = Regex("""\b\d+(\.\d+)?\b""")
private val WORD_REGEX = Regex("""\b[A-Za-z_][A-Za-z0-9_]*\b""")

fun highlightCodeLine(
    line: String,
    syntaxColors: BugLensSyntaxColors,
    baseTextColor: Color,
): AnnotatedString = buildAnnotatedString {
    append(line)
    addStyle(SpanStyle(color = baseTextColor), 0, line.length)

    // Numbers first (lowest priority)
    NUMBER_REGEX.findAll(line).forEach { match ->
        addStyle(
            SpanStyle(color = syntaxColors.number),
            match.range.first,
            match.range.last + 1
        )
    }

    // Keywords
    WORD_REGEX.findAll(line).forEach { match ->
        if (match.value in KEYWORD_SET) {
            addStyle(
                SpanStyle(color = syntaxColors.keyword, fontWeight = FontWeight.Medium),
                match.range.first,
                match.range.last + 1
            )
        }
    }

    // Strings override keywords/numbers
    STRING_REGEX.findAll(line).forEach { match ->
        addStyle(
            SpanStyle(color = syntaxColors.stringLiteral),
            match.range.first,
            match.range.last + 1
        )
    }

    // Comments override everything after marker
    COMMENT_REGEX.find(line)?.let { match ->
        addStyle(
            SpanStyle(color = syntaxColors.comment),
            match.range.first,
            match.range.last + 1
        )
    }
}

/**
 * Safely decodes and downscales a picked code screenshot so inline Gemini payloads remain well under 20MB.
 */
fun decodeScaledBitmap(context: Context, uri: Uri, maxDimensionPx: Int = 1600): Bitmap? {
    return try {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val origW = boundsOptions.outWidth
        val origH = boundsOptions.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        while (origW / sampleSize > maxDimensionPx || origH / sampleSize > maxDimensionPx) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    } catch (_: Exception) {
        null
    }
}
