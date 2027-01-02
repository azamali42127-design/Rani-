package com.example

import com.example.network.LiveModelDiagnostics
import com.example.network.LiveModelResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveModelResolverTest {

    @Test
    fun parseBidiLiveModels_filtersOnlyAudioCapableLiveModels() {
        val sampleJson = """
            {
              "models": [
                {
                  "name": "models/gemini-3.5-flash-lite",
                  "supportedGenerationMethods": ["generateContent", "countTokens"]
                },
                {
                  "name": "models/gemini-3.8-live",
                  "supportedGenerationMethods": ["bidiGenerateContent"]
                },
                {
                  "name": "models/gemini-4-live",
                  "supportedGenerationMethods": ["bidiGenerateContent"]
                },
                {
                  "name": "models/gemini-3.1-flash-tts-preview",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-4.5-live",
                  "supportedGenerationMethods": ["bidiGenerateContent"]
                },
                {
                  "name": "models/imagen-3.0-generate",
                  "supportedGenerationMethods": ["predict"]
                }
              ]
            }
        """.trimIndent()

        val parsed = LiveModelResolver.parseBidiLiveModelsFromJson(sampleJson)
        assertTrue(parsed.contains("gemini-4.5-live"))
        assertTrue(parsed.contains("gemini-4-live"))
        assertTrue(parsed.contains("gemini-3.8-live"))
        assertFalse(parsed.contains("gemini-3.5-flash-lite"))
        assertFalse(parsed.contains("gemini-3.1-flash-tts-preview"))
        assertFalse(parsed.contains("imagen-3.0-generate"))
    }

    @Test
    fun buildRankedCandidates_prefersNewestVersionAndRemembersWorkingModel() {
        val (backup, candidates) = LiveModelResolver.buildRankedCandidates(
            discoveredFromGoogle = listOf("gemini-3.8-live", "gemini-4-live", "gemini-5-live"),
            configuredPrimary = "",
            configuredBackup = "",
            lastWorkingModel = ""
        )
        assertEquals("gemini-5-live", candidates.first())
        assertEquals("gemini-4-live", backup)

        val (backupWithWorking, listWithWorking) = LiveModelResolver.buildRankedCandidates(
            discoveredFromGoogle = listOf("gemini-3.8-live", "gemini-4-live", "gemini-5-live"),
            configuredPrimary = "",
            configuredBackup = "",
            lastWorkingModel = "gemini-3.8-live"
        )
        assertEquals("gemini-3.8-live", listWithWorking.first())
        assertEquals("gemini-5-live", backupWithWorking)
    }

    @Test
    fun buildRankedCandidates_honorsUserPrimaryAndBackupOverrides() {
        val (backup, candidates) = LiveModelResolver.buildRankedCandidates(
            discoveredFromGoogle = listOf("gemini-4-live", "gemini-3.8-live"),
            configuredPrimary = "gemini-3.8-live",
            configuredBackup = "gemini-3.1-flash-live-preview",
            lastWorkingModel = "gemini-4-live"
        )
        assertEquals("gemini-3.8-live", candidates.first())
        assertEquals("gemini-3.1-flash-live-preview", backup)
    }

    @Test
    fun isServicePermissionDenied_detects1008PermissionDenied() {
        assertTrue(LiveModelResolver.isServicePermissionDenied(1008, "Permission denied on the service."))
        assertTrue(LiveModelResolver.isServicePermissionDenied(null, "ACCESS_DENIED firebasevertexai.googleapis.com"))
        assertFalse(LiveModelResolver.isServicePermissionDenied(1007, "Invalid voice name"))
    }

    @Test
    fun redactSecret_stripsApiKeyFromLogsAndQueryParams() {
        val secret = "AIzaSyFAKEKEY1234567890"
        val raw = "GET wss://host/path?key=$secret failed for $secret"
        val redacted = LiveModelResolver.redactSecret(raw, secret)
        assertFalse(redacted.contains(secret))
        assertTrue(redacted.contains("[REDACTED"))
    }

    @Test
    fun diagnosticsClipboard_containsPrimaryBackupKeySourceAndCloseCode() {
        val diag = LiveModelDiagnostics(
            primaryModel = "gemini-4-live",
            backupModel = "gemini-3.8-live",
            activeModel = "gemini-4-live",
            lastWorkingModel = "",
            firebaseProject = "secret-quest-jv85f",
            discoveryStatus = "Google ListModels HTTP 403",
            lastCloseCode = 1008,
            lastCloseReason = "Permission denied on the service."
        )
        val text = diag.formatForClipboard()
        assertTrue(text.contains("Primary Model: gemini-4-live"))
        assertTrue(text.contains("Backup Model: gemini-3.8-live"))
        assertTrue(text.contains("Firebase AI Logic"))
        assertTrue(text.contains("secret-quest-jv85f"))
        assertTrue(text.contains("code=1008"))
        assertTrue(text.contains("Permission denied on the service."))
    }

    @Test
    fun defaultFallbackSeeds_prefersGemini31FlashLivePreview() {
        val (backup, candidates) = LiveModelResolver.buildRankedCandidates(
            discoveredFromGoogle = emptyList(),
            configuredPrimary = "",
            configuredBackup = "",
            lastWorkingModel = ""
        )
        assertEquals("gemini-3.1-flash-live-preview", candidates.first())
        assertEquals("gemini-4-live", backup)
        assertTrue(candidates.contains("gemini-3.8-live"))
    }
}
