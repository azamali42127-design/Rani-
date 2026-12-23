package com.example

import com.example.ui.components.ErrorProblemReport
import com.example.ui.components.MessageSegment
import com.example.ui.components.buildFullErrorReportText
import com.example.ui.components.parseMessageCodeSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeSegmentParserTest {

    @Test
    fun parsesMixedTextAndMultipleCodeBlocks() {
        val input = """
            Here is your Kotlin helper:
            ```kotlin
            fun greet(name: String) = "Hello, ${'$'}name"
            ```
            And the JSON config:
            ```json
            {"model": "models/gemini-3.5-flash-lite"}
            ```
            Done!
        """.trimIndent()

        val segments = parseMessageCodeSegments(input)
        assertEquals(5, segments.size)
        assertEquals(MessageSegment.TextBlock("Here is your Kotlin helper:"), segments[0])
        assertEquals(
            MessageSegment.CodeBlock("kotlin", "fun greet(name: String) = \"Hello, \$name\""),
            segments[1]
        )
        assertEquals(MessageSegment.TextBlock("And the JSON config:"), segments[2])
        assertEquals(
            MessageSegment.CodeBlock("json", "{\"model\": \"models/gemini-3.5-flash-lite\"}"),
            segments[3]
        )
        assertEquals(MessageSegment.TextBlock("Done!"), segments[4])
    }

    @Test
    fun handlesUnclosedFenceAndPlainText() {
        val plain = parseMessageCodeSegments("Just a normal reply.")
        assertEquals(listOf(MessageSegment.TextBlock("Just a normal reply.")), plain)

        val unclosed = parseMessageCodeSegments("Preview:\n```python\nprint('hi')")
        assertEquals(2, unclosed.size)
        assertEquals(MessageSegment.CodeBlock("python", "print('hi')"), unclosed[1])
    }

    @Test
    fun formatsDetailedErrorReportForCopy() {
        val report = buildFullErrorReportText(
            listOf(
                ErrorProblemReport(
                    id = "e1",
                    title = "API Model Error",
                    source = "Gemini",
                    stage = "RESPONSE",
                    detail = "404 model models/gemini-3.5-flash-lite not found",
                    timestampMs = 1_700_000_000_000L
                )
            )
        )
        assertTrue(report.contains("API Model Error"))
        assertTrue(report.contains("Gemini"))
        assertTrue(report.contains("RESPONSE"))
        assertTrue(report.contains("404 model models/gemini-3.5-flash-lite not found"))
    }
}
