package com.example

import com.example.data.CodeSamples
import com.example.model.CodeLanguage
import com.example.model.IssueSeverity
import com.example.util.DiffType
import com.example.util.computeLineDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeLogicUnitTest {

    @Test
    fun computeLineDiff_identicalCode_allUnchanged() {
        val code = "def f():\n    return 1"
        val diff = computeLineDiff(code, code)
        assertEquals(2, diff.size)
        assertTrue(diff.all { it.type == DiffType.UNCHANGED })
        assertEquals(1, diff[0].oldLineNumber)
        assertEquals(1, diff[0].newLineNumber)
        assertEquals(2, diff[1].oldLineNumber)
        assertEquals(2, diff[1].newLineNumber)
    }

    @Test
    fun computeLineDiff_detectsRemovedAndAddedLines() {
        val original = "x = 1\ny = x / 0\nprint(y)"
        val corrected = "x = 1\nif x != 0:\n    y = 10 / x\nprint(y)"
        val diff = computeLineDiff(original, corrected)

        assertTrue(diff.any { it.type == DiffType.REMOVED && it.content == "y = x / 0" })
        assertTrue(diff.any { it.type == DiffType.ADDED && it.content == "if x != 0:" })
        assertTrue(diff.any { it.type == DiffType.UNCHANGED && it.content == "x = 1" })
        assertTrue(diff.any { it.type == DiffType.UNCHANGED && it.content == "print(y)" })
    }

    @Test
    fun computeLineDiff_handlesEmptyInputs() {
        assertTrue(computeLineDiff("", "").isEmpty())
        val addedOnly = computeLineDiff("", "line1\nline2")
        assertEquals(2, addedOnly.size)
        assertTrue(addedOnly.all { it.type == DiffType.ADDED })
        val removedOnly = computeLineDiff("line1", "")
        assertEquals(1, removedOnly.size)
        assertEquals(DiffType.REMOVED, removedOnly.first().type)
    }

    @Test
    fun codeLanguage_fromLabel_matchesAliases() {
        assertEquals(CodeLanguage.PYTHON, CodeLanguage.fromLabel("py"))
        assertEquals(CodeLanguage.PYTHON, CodeLanguage.fromLabel("Python 3"))
        assertEquals(CodeLanguage.KOTLIN, CodeLanguage.fromLabel("Kotlin"))
        assertEquals(CodeLanguage.TYPESCRIPT, CodeLanguage.fromLabel("ts"))
        assertEquals(CodeLanguage.JAVASCRIPT, CodeLanguage.fromLabel("JavaScript"))
        assertEquals(CodeLanguage.CPP, CodeLanguage.fromLabel("c++"))
        assertEquals(CodeLanguage.GO, CodeLanguage.fromLabel("golang"))
        assertEquals(CodeLanguage.SQL, CodeLanguage.fromLabel("PostgreSQL"))
        assertEquals(CodeLanguage.AUTO, CodeLanguage.fromLabel("unknown-lang"))
    }

    @Test
    fun issueSeverity_fromRaw_mapsSafely() {
        assertEquals(IssueSeverity.CRITICAL, IssueSeverity.fromRaw("critical"))
        assertEquals(IssueSeverity.CRITICAL, IssueSeverity.fromRaw("FATAL"))
        assertEquals(IssueSeverity.HIGH, IssueSeverity.fromRaw("bug"))
        assertEquals(IssueSeverity.WARNING, IssueSeverity.fromRaw("MEDIUM"))
        assertEquals(IssueSeverity.STYLE, IssueSeverity.fromRaw("info"))
    }

    @Test
    fun codeSamples_areCuratedAndValid() {
        val samples = CodeSamples.all
        assertTrue(samples.size >= 6)
        assertEquals(samples.size, samples.map { it.id }.toSet().size)
        samples.forEach { sample ->
            assertTrue("Sample ${sample.id} title blank", sample.title.isNotBlank())
            assertTrue("Sample ${sample.id} code blank", sample.code.isNotBlank())
            assertTrue("Sample ${sample.id} has no bug hint count", sample.bugHintCount > 0)
        }
    }
}
