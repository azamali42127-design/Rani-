package com.example

import com.example.ai.QuotaErrorParser
import com.example.data.RaniLanguage
import com.example.engine.EngineErrorAdvisor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineErrorDiagnosticsTest {

    @Test
    fun http400WithModelsSlashReturnsUrduFixAndRawError() {
        val raw = "HTTP 400 INVALID_ARGUMENT: models/gemini-4-live is not supported for bidiGenerateContent"
        val diag = EngineErrorAdvisor.diagnose(
            engineId = "gemini_live",
            rawError = raw,
            language = RaniLanguage.URDU
        )

        assertEquals("HTTP 400", diag.errorCodeBadge)
        assertFalse(diag.isQuotaError)
        assertEquals(raw, diag.rawError)
        assertTrue(diag.problemSummary.isNotBlank())
        assertTrue(diag.whyItHappened.contains("models/"))
        assertTrue(diag.easySolution.contains("یوں نہیں"))

        val chat = EngineErrorAdvisor.formatForChat(diag, RaniLanguage.URDU)
        assertTrue(chat.contains("کیا مسئلہ ہے"))
        assertTrue(chat.contains("کیوں ہوا"))
        assertTrue(chat.contains("حل کیا ہے"))
        assertTrue(chat.contains(raw))
    }

    @Test
    fun quota429ExtractsExactResetClockTimeForScreenChatAndVoice() {
        val fixedNow = 1_700_000_000_000L
        val expectedClock = QuotaErrorParser.formatClockTime(fixedNow + 90_000L)
        val raw = "HTTP 429 RESOURCE_EXHAUSTED: Quota exceeded. Please retry in 1m 30s."

        val diag = EngineErrorAdvisor.diagnose(
            engineId = "image_studio",
            rawError = raw,
            language = RaniLanguage.URDU,
            nowEpochMs = fixedNow
        )

        assertTrue(diag.isQuotaError)
        assertEquals("QUOTA 429", diag.errorCodeBadge)
        assertEquals(expectedClock, diag.quotaResumeTimeText)
        assertEquals(90L, diag.quotaRemainingSeconds)
        assertTrue(diag.problemSummary.contains(expectedClock))
        assertTrue(diag.easySolution.contains("یوں نہیں"))

        val chat = EngineErrorAdvisor.formatForChat(diag, RaniLanguage.URDU)
        val voice = EngineErrorAdvisor.formatForVoice(diag, RaniLanguage.URDU)
        assertTrue(chat.contains(expectedClock))
        assertTrue(chat.contains(raw))
        assertTrue(voice.contains(expectedClock))
    }

    @Test
    fun authNetwork404And5xxErrorsProduceThreeDiagnosticSections() {
        val samples = listOf(
            "403 App Check token rejected" to "AUTH 403",
            "404 model not found: foo-model" to "HTTP 404",
            "SocketTimeoutException: timed out connecting" to "NETWORK",
            "HTTP 503 Service Unavailable" to "SERVER 5XX"
        )
        samples.forEach { (raw, expectedBadge) ->
            val d = EngineErrorAdvisor.diagnose("server_manager", raw, RaniLanguage.URDU)
            assertEquals(expectedBadge, d.errorCodeBadge)
            assertTrue(d.problemSummary.isNotBlank())
            assertTrue(d.whyItHappened.isNotBlank())
            assertTrue(d.easySolution.isNotBlank())
            assertEquals(raw, d.rawError)
        }
    }

    @Test
    fun everyEngineTabMapsToItsDiagnosticReport() {
        val allTabs = 0..21
        allTabs.forEach { tab ->
            assertTrue("Tab $tab must map to at least one engine ID", EngineErrorAdvisor.mapTabIndexToEngineIds(tab).isNotEmpty())
        }
        val serverDiag = EngineErrorAdvisor.diagnose("server_manager", "502 Bad Gateway", RaniLanguage.ENGLISH)
        val found = EngineErrorAdvisor.findDiagnosticForTab(8, mapOf("server_manager" to serverDiag))
        assertNotNull(found)
        assertEquals("502 Bad Gateway", found?.rawError)
    }
}
