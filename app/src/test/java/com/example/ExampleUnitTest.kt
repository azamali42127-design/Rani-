package com.example

import com.example.ai.QuotaErrorParser
import com.example.ai.RaniActionType
import com.example.ai.StudioAspectRatio
import com.example.ai.VoiceIntentResult
import com.example.data.RaniLanguage
import com.example.data.RaniSettings
import com.example.data.VideoStage
import com.example.network.LiveNetworkConfig
import com.example.service.LiveStreamState
import com.example.ui.NavDestination
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun languageCycleCoversAllThreeLanguages() {
        val start = RaniLanguage.HINDI
        val second = start.next()
        val third = second.next()
        val back = third.next()

        assertEquals(RaniLanguage.ENGLISH, second)
        assertEquals(RaniLanguage.URDU, third)
        assertEquals(RaniLanguage.HINDI, back)
    }

    @Test
    fun languageFromStoredRestoresByNameOrTagWithEnglishDefault() {
        assertEquals(RaniLanguage.URDU, RaniLanguage.fromStored("URDU"))
        assertEquals(RaniLanguage.ENGLISH, RaniLanguage.fromStored("en-US"))
        assertEquals(RaniLanguage.HINDI, RaniLanguage.fromStored("hi-IN"))
        assertEquals(RaniLanguage.ENGLISH, RaniLanguage.fromStored("unknown"))
        assertEquals(RaniLanguage.ENGLISH, RaniLanguage.fromStored(null))

        val defaults = RaniSettings()
        assertEquals(RaniLanguage.ENGLISH, defaults.language)
        assertTrue(defaults.autoLanguageSwitch)
        assertTrue(defaults.alwaysListeningEnabled)
    }

    @Test
    fun liveNetworkConfigComputesExponentialBackoffWithCeiling() {
        val cfg = LiveNetworkConfig(
            initialBackoffMs = 1000L,
            maxBackoffMs = 15000L,
            backoffMultiplier = 2.0
        )

        assertEquals(1000L, cfg.computeBackoffDelayMs(0))
        assertEquals(2000L, cfg.computeBackoffDelayMs(1))
        assertEquals(4000L, cfg.computeBackoffDelayMs(2))
        assertEquals(8000L, cfg.computeBackoffDelayMs(3))
        assertEquals(15000L, cfg.computeBackoffDelayMs(4))
        assertEquals(15000L, cfg.computeBackoffDelayMs(10))
        assertTrue(cfg.enableSessionResumption)
        assertEquals(16_000, cfg.audioInputSampleRateHz)
        assertEquals(24_000, cfg.audioOutputSampleRateHz)
        assertTrue(LiveStreamState.entries.contains(LiveStreamState.CONNECTED_STREAMING))
        assertTrue(LiveStreamState.entries.contains(LiveStreamState.RECONNECTING))
        assertTrue(LiveStreamState.entries.contains(LiveStreamState.WAITING_FOR_NETWORK))
        assertTrue(LiveStreamState.entries.contains(LiveStreamState.QUOTA_EXCEEDED))
    }

    @Test
    fun quotaErrorParserExtractsRetryTimesAndLocalizedMessages() {
        val retryInSeconds = QuotaErrorParser.parseFromText("429 Too Many Requests. Please retry in 38.423915s.")
        assertTrue(retryInSeconds.isQuotaError)
        assertTrue(retryInSeconds.hasExplicitRetryTime)
        assertEquals(39L, retryInSeconds.retryDelaySeconds)

        val retryJson = QuotaErrorParser.parseFromText("""{"error":{"code":429,"status":"RESOURCE_EXHAUSTED","details":[{"retryDelay":"45s"}]}}""")
        assertTrue(retryJson.isQuotaError)
        assertTrue(retryJson.hasExplicitRetryTime)
        assertEquals(45L, retryJson.retryDelaySeconds)

        val retryMinutesAndSeconds = QuotaErrorParser.parseFromText("Quota exceeded for metric. Please retry in 1m 20s.")
        assertTrue(retryMinutesAndSeconds.isQuotaError)
        assertTrue(retryMinutesAndSeconds.hasExplicitRetryTime)
        assertEquals(80L, retryMinutesAndSeconds.retryDelaySeconds)

        val quotaFallback = QuotaErrorParser.parseFromText("Quota exceeded for this project")
        assertTrue(quotaFallback.isQuotaError)
        assertFalse(quotaFallback.hasExplicitRetryTime)
        assertEquals(60L, quotaFallback.retryDelaySeconds)

        val causeException = RuntimeException(
            "Wrapped error",
            IllegalStateException("RESOURCE_EXHAUSTED: Please retry in 25s")
        )
        val parsedCause = QuotaErrorParser.parse(causeException)
        assertTrue(parsedCause.isQuotaError)
        assertEquals(25L, parsedCause.retryDelaySeconds)

        val nonQuota = QuotaErrorParser.parseFromText("Connection reset by peer")
        assertFalse(nonQuota.isQuotaError)

        val enMsg = QuotaErrorParser.buildCooldownMessage(45L, System.currentTimeMillis() + 45_000L, RaniLanguage.ENGLISH)
        assertTrue(enMsg.contains("45 seconds"))
    }

    @Test
    fun voiceIntentResultSupportsTranscriptAndActions() {
        val result = VoiceIntentResult(
            spokenReply = "Opening Maps now.",
            actionType = RaniActionType.NAVIGATE_MAPS,
            actionTarget = "India Gate",
            userTranscript = "Navigate to India Gate",
            detectedLanguage = RaniLanguage.ENGLISH
        )
        assertEquals(RaniActionType.NAVIGATE_MAPS, result.actionType)
        assertEquals("India Gate", result.actionTarget)
        assertEquals(RaniLanguage.ENGLISH, result.detectedLanguage)
        assertTrue(result.userTranscript.isNotBlank())
        assertEquals(5, VideoStage.entries.size)
        assertTrue(NavDestination.entries.contains(NavDestination.IMAGES))
        assertTrue(NavDestination.entries.contains(NavDestination.LIVE_CALL))
        assertTrue(NavDestination.entries.contains(NavDestination.CAMERA))
        assertTrue(RaniActionType.entries.contains(RaniActionType.GOOGLE_SEARCH))
        assertTrue(RaniActionType.entries.contains(RaniActionType.OPEN_IMAGE_STUDIO))
        assertEquals(3, StudioAspectRatio.entries.size)

        val searchResult = com.example.ai.LiveSearchResult(
            query = "Delhi weather today",
            answerText = "Sunny 28°C",
            sources = listOf(com.example.ai.SearchSource(title = "Weather", uri = "https://weather.com", domain = "weather.com")),
            webSearchQueries = listOf("Delhi weather today"),
            detectedLanguage = RaniLanguage.ENGLISH
        )
        assertEquals("Delhi weather today", searchResult.query)
        assertEquals(1, searchResult.sources.size)
    }

    @Test
    fun authInputValidatorValidatesEmailAndPhoneNumbers() {
        assertTrue(com.example.auth.AuthInputValidator.isValidEmail("user@example.com"))
        assertFalse(com.example.auth.AuthInputValidator.isValidEmail("invalid-email"))

        assertEquals("+923001234567", com.example.auth.AuthInputValidator.normalizePhoneToE164("0300 1234567", "+92"))
        assertEquals("+919876543210", com.example.auth.AuthInputValidator.normalizePhoneToE164("+91 98765-43210", "+92"))
        assertTrue(com.example.auth.AuthInputValidator.isValidE164Phone("+923001234567"))
        assertFalse(com.example.auth.AuthInputValidator.isValidE164Phone("12345"))
    }

    @Test
    fun vadAndWakeWordDetectorHandlesSilenceHangoverAndMultilingualPhrases() {
        val silence = ByteArray(320)
        assertEquals(0f, com.example.service.VadWakeDetector.computeNormalizedRms(silence, silence.size), 0.0001f)

        val loudFrame = ByteArray(320)
        var i = 0
        while (i + 1 < loudFrame.size) {
            val sample = 4000
            loudFrame[i] = (sample and 0xFF).toByte()
            loudFrame[i + 1] = ((sample ushr 8) and 0xFF).toByte()
            i += 2
        }
        val loudRms = com.example.service.VadWakeDetector.computeNormalizedRms(loudFrame, loudFrame.size)
        assertTrue(loudRms >= com.example.service.VadWakeDetector.DEFAULT_SPEECH_RMS_THRESHOLD)

        val speechStart = com.example.service.VadWakeDetector.evaluateVadFrame(
            rmsLevel = loudRms,
            nowMs = 1_000L,
            previousSpeechTimestampMs = 0L
        )
        assertTrue(speechStart.isSpeechActive)
        assertEquals(1_000L, speechStart.lastSpeechTimestampMs)

        val withinHangover = com.example.service.VadWakeDetector.evaluateVadFrame(
            rmsLevel = 0f,
            nowMs = 1_800L,
            previousSpeechTimestampMs = speechStart.lastSpeechTimestampMs
        )
        assertTrue(withinHangover.isSpeechActive)

        val afterHangover = com.example.service.VadWakeDetector.evaluateVadFrame(
            rmsLevel = 0f,
            nowMs = 2_500L,
            previousSpeechTimestampMs = speechStart.lastSpeechTimestampMs
        )
        assertFalse(afterHangover.isSpeechActive)

        assertTrue(com.example.service.VadWakeDetector.containsWakeWord("Hey Rani, check my notes"))
        assertTrue(com.example.service.VadWakeDetector.containsWakeWord("اے رانی موسم بتاؤ"))
        assertTrue(com.example.service.VadWakeDetector.containsWakeWord("Ae Rani, picture edit karo"))
        assertFalse(com.example.service.VadWakeDetector.containsWakeWord("Open calendar for tomorrow"))

        assertTrue(com.example.service.VadWakeDetector.containsStandbyCommand("Rani sleep"))
        assertTrue(com.example.service.VadWakeDetector.containsStandbyCommand("رانی سو جاؤ"))
        assertFalse(com.example.service.VadWakeDetector.containsStandbyCommand("Keep listening"))
    }

    @Test
    fun newAssistantActionsDocsModelsAndNavigationAreRegistered() {
        assertTrue(RaniActionType.entries.contains(RaniActionType.SAVE_MEMORY))
        assertTrue(RaniActionType.entries.contains(RaniActionType.RECALL_MEMORY))
        assertTrue(RaniActionType.entries.contains(RaniActionType.ADD_NOTE_CHECKLIST))
        assertTrue(RaniActionType.entries.contains(RaniActionType.DEVICE_CONTROL))
        assertTrue(RaniActionType.entries.contains(RaniActionType.SMART_HOME_CONTROL))
        assertTrue(RaniActionType.entries.contains(RaniActionType.OPEN_DOCS_COACH))
        assertTrue(NavDestination.entries.contains(NavDestination.DOCS))
        assertEquals(4, com.example.ai.DocumentAnalysisMode.entries.size)

        val docResult = com.example.ai.DocumentAnalysisResult(
            fileName = "guide.pdf",
            mode = com.example.ai.DocumentAnalysisMode.COACH,
            summaryOrAnswer = "Step-by-step setup",
            steps = listOf(
                com.example.ai.DocumentCoachStep(stepNumber = 1, title = "Inspect", instruction = "Read page 1")
            )
        )
        assertEquals("guide.pdf", docResult.fileName)
        assertEquals(1, docResult.steps.size)
        assertFalse(docResult.steps.first().isDone)
    }

    @Test
    fun liveTranslateCatalogSupportsSeventyPlusLanguagesAndFiltering() {
        val all = com.example.ai.LiveTranslateCatalog.languages
        assertTrue(all.size >= 70)
        assertTrue(all.any { it.name.equals("Urdu", ignoreCase = true) })
        assertTrue(all.any { it.name.equals("Arabic", ignoreCase = true) })
        assertTrue(all.any { it.name.equals("Japanese", ignoreCase = true) })

        val urduMatches = com.example.ai.LiveTranslateCatalog.filter("Urdu")
        assertTrue(urduMatches.any { it.code == "ur" })

        val emptyFilter = com.example.ai.LiveTranslateCatalog.filter("")
        assertEquals(all.size, emptyFilter.size)
    }

    @Test
    fun imageStudioModelsAndLayerDimensionsScaleUpTo8K() {
        assertEquals(2, com.example.ai.StudioImageModelChoice.entries.size)
        assertTrue(com.example.ai.StudioImageModelChoice.entries.contains(com.example.ai.StudioImageModelChoice.POLLINATIONS_FREE))
        assertTrue(com.example.ai.StudioImageModelChoice.entries.contains(com.example.ai.StudioImageModelChoice.AI_HORDE_FREE))
        assertEquals(7680, com.example.ai.StudioResolutionTier.RES_8K.targetLongEdgePx)
        assertEquals(5, com.example.ai.StudioEditMode.entries.size)

        val (w8k, h8k) = com.example.ai.ImageLayerCompositor.computeTargetDimensions(1024, 512, 7680)
        assertEquals(7680, w8k)
        assertEquals(3840, h8k)

        val (wPortrait, hPortrait) = com.example.ai.ImageLayerCompositor.computeTargetDimensions(540, 960, 4096)
        assertEquals(2304, wPortrait)
        assertEquals(4096, hPortrait)
    }

    @Test
    fun officeDocExtractorReadsDocxAndOdtXmlContent() {
        assertTrue(com.example.docs.OfficeDocExtractor.isOfficeOrOpenDocument(null, "report.docx"))
        assertTrue(com.example.docs.OfficeDocExtractor.isOfficeOrOpenDocument(null, "notes.odt"))
        assertTrue(com.example.docs.OfficeDocExtractor.isOfficeOrOpenDocument(null, "deck.pptx"))
        assertFalse(com.example.docs.OfficeDocExtractor.isOfficeOrOpenDocument("application/pdf", "manual.pdf"))

        val docxOut = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(docxOut).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("word/document.xml"))
            val xml = """<w:document><w:body><w:p><w:r><w:t>Hello Rani AI Word Doc</w:t></w:r></w:p></w:body></w:document>"""
            zos.write(xml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val extractedDocx = com.example.docs.OfficeDocExtractor.extractReadableText(docxOut.toByteArray(), "sample.docx")
        assertTrue(extractedDocx.contains("Hello Rani AI Word Doc"))

        val odtOut = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(odtOut).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("content.xml"))
            val xml = """<office:document-content><office:body><office:text><text:p>OpenDocument Coaching Guide</text:p></office:text></office:body></office:document-content>"""
            zos.write(xml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val extractedOdt = com.example.docs.OfficeDocExtractor.extractReadableText(odtOut.toByteArray(), "guide.odt")
        assertTrue(extractedOdt.contains("OpenDocument Coaching Guide"))
    }

    @Test
    fun orchestratorBuildsContextFromMemoryNotesAndHistoryAndLogsDelegation() {
        val orchestrator = com.example.engine.RaniOrchestratorEngine()
        val memories = listOf(
            com.example.data.PersonalMemoryEntity(id = 1L, title = "Home City", content = "Lahore"),
            com.example.data.PersonalMemoryEntity(id = 2L, title = "Role", content = "Android Developer")
        )
        val messages = listOf(
            com.example.data.VoiceMessageEntity(id = 1L, isUser = true, text = "Check tomorrow weather"),
            com.example.data.VoiceMessageEntity(id = 2L, isUser = false, text = "Sunny 24°C in Lahore")
        )
        val notes = listOf(
            com.example.data.NoteChecklistEntity(id = 1L, title = "Buy coffee", body = "", isChecklist = true, isCompleted = false)
        )

        val packet = orchestrator.buildContextPacket(memories, messages, notes)
        assertTrue(packet.contains("Home City: Lahore"))
        assertTrue(packet.contains("Check tomorrow weather"))
        assertTrue(packet.contains("Buy coffee"))
        assertEquals(2, orchestrator.lastContextStats.value.memoriesLoaded)
        assertEquals(2, orchestrator.lastContextStats.value.conversationTurnsLoaded)
        assertEquals(1, orchestrator.lastContextStats.value.activeChecklistCount)

        val rec = orchestrator.recordDelegation(
            targetEngine = com.example.engine.RaniEngineId.AUTONOMOUS_AUTOMATION,
            instruction = "Daily weather & memory sync",
            outcomeSummary = "Completed 3 steps",
            succeeded = true
        )
        assertEquals(1, orchestrator.delegationHistory.value.size)
        assertTrue(rec.succeeded)
    }

    @Test
    fun autonomousAutomationRetryBackoffAndFallbackWorkflowWork() {
        assertTrue(RaniActionType.entries.contains(RaniActionType.START_AUTOMATION))
        assertTrue(RaniActionType.entries.contains(RaniActionType.CHECK_SYSTEM_HEALTH))

        assertEquals(1_500L, com.example.engine.AutonomousAutomationEngine.computeRetryBackoffMs(1))
        assertEquals(3_000L, com.example.engine.AutonomousAutomationEngine.computeRetryBackoffMs(2))
        assertEquals(6_000L, com.example.engine.AutonomousAutomationEngine.computeRetryBackoffMs(3))
        assertEquals(12_000L, com.example.engine.AutonomousAutomationEngine.computeRetryBackoffMs(4))
        assertEquals(12_000L, com.example.engine.AutonomousAutomationEngine.computeRetryBackoffMs(9))

        val fallback = com.example.engine.AutonomousAutomationEngine.buildFallbackWorkflow("Morning brief and health check")
        assertEquals(3, fallback.steps.size)
        assertEquals(com.example.engine.RaniEngineId.GOOGLE_SEARCH, fallback.steps[0].targetEngine)
        assertEquals(com.example.engine.RaniEngineId.BACKGROUND_MONITOR, fallback.steps[1].targetEngine)
        assertEquals(com.example.engine.RaniEngineId.ORCHESTRATOR, fallback.steps[2].targetEngine)
    }

    @Test
    fun wakeWordEngineAndAllTenEngineModelsAreConfigured() {
        assertTrue(RaniActionType.entries.contains(RaniActionType.EXTRACT_MEMORIES))
        assertTrue(RaniActionType.entries.contains(RaniActionType.RUN_CREATOR_PIPELINE))
        assertTrue(RaniActionType.entries.contains(RaniActionType.RUN_MOBILE_ROUTINE))
        assertTrue(RaniActionType.entries.contains(RaniActionType.RUN_SELF_RECOVERY))

        assertTrue(com.example.engine.RaniEngineId.entries.contains(com.example.engine.RaniEngineId.WAKE_WORD))
        assertTrue(com.example.engine.RaniEngineId.entries.contains(com.example.engine.RaniEngineId.MEMORY_ENGINE))
        assertTrue(com.example.engine.RaniEngineId.entries.contains(com.example.engine.RaniEngineId.VOICE_INTELLIGENCE))
        assertTrue(com.example.engine.RaniEngineId.entries.contains(com.example.engine.RaniEngineId.AGENT_ORCHESTRATION))
        assertTrue(com.example.engine.RaniEngineId.entries.contains(com.example.engine.RaniEngineId.MOBILE_AUTOMATION))
        assertTrue(com.example.engine.RaniEngineId.entries.contains(com.example.engine.RaniEngineId.SERVER_MANAGEMENT))
        assertTrue(com.example.engine.RaniEngineId.entries.contains(com.example.engine.RaniEngineId.SELF_RECOVERY))
        assertEquals(6, com.example.engine.CreatorAgentRole.entries.size)

        var syncedSensitivity = 0f
        var syncedPhrases: List<String> = emptyList()
        var standbyState = true
        val wakeEngine = com.example.engine.WakeWordEngine(
            onSyncStreamWakeConfig = { _, sens, phrases ->
                syncedSensitivity = sens
                syncedPhrases = phrases
            },
            onSetStandby = { standby ->
                standbyState = standby
            }
        )

        wakeEngine.setSensitivity(0.09f)
        assertEquals(0.09f, syncedSensitivity, 0.0001f)

        wakeEngine.addCustomPhrase("Ya Rani")
        assertTrue(syncedPhrases.contains("Ya Rani"))
        assertTrue(com.example.service.VadWakeDetector.containsWakeWord("ya rani please check time", syncedPhrases))

        assertTrue(wakeEngine.testWakePhrase("رانی موسم بتاؤ"))
        assertEquals(1, wakeEngine.state.value.triggerCount)
        assertFalse(standbyState)

        wakeEngine.removeCustomPhrase("Ya Rani")
        assertFalse(wakeEngine.state.value.customPhrases.contains("Ya Rani"))
    }

    @Test
    fun bargeInThresholdAndTriggerRequireSustainedVoiceWhileSpeaking() {
        val base = com.example.service.VadWakeDetector.DEFAULT_SPEECH_RMS_THRESHOLD
        val bargeThresh = com.example.service.VadWakeDetector.computeBargeInThreshold(base)
        assertTrue(bargeThresh > base)

        assertFalse(
            com.example.service.VadWakeDetector.shouldTriggerBargeIn(
                rmsLevel = bargeThresh + 0.02f,
                isAssistantSpeaking = false,
                consecutiveFramesAbove = 3,
                baseThreshold = base
            )
        )
        assertFalse(
            com.example.service.VadWakeDetector.shouldTriggerBargeIn(
                rmsLevel = bargeThresh + 0.02f,
                isAssistantSpeaking = true,
                consecutiveFramesAbove = 1,
                baseThreshold = base
            )
        )
        assertTrue(
            com.example.service.VadWakeDetector.shouldTriggerBargeIn(
                rmsLevel = bargeThresh + 0.02f,
                isAssistantSpeaking = true,
                consecutiveFramesAbove = 2,
                baseThreshold = base
            )
        )
    }

    @Test
    fun drivingTelemetryCalculatesDistanceFuelAndExpenseTotals() {
        val dist = com.example.engine.DrivingTelemetryEngine.computeHaversineKm(
            31.5204, 74.3587, // Lahore
            31.5497, 74.3436
        )
        assertTrue(dist in 3.0..4.5)

        val fuelL = com.example.engine.DrivingTelemetryEngine.computeFuelUsedLiters(28.0, 14.0)
        assertEquals(2.0, fuelL, 0.001)
        assertEquals(530.0, com.example.engine.DrivingTelemetryEngine.computeFuelCost(fuelL, 265.0), 0.001)

        assertEquals(
            com.example.engine.DrivingExpenseCategory.TOLL_TAX,
            com.example.engine.DrivingExpenseCategory.fromInput("Motorway toll tax")
        )
        assertEquals(
            com.example.engine.DrivingExpenseCategory.MAINTENANCE,
            com.example.engine.DrivingExpenseCategory.fromInput("Engine oil service")
        )

        val trips = listOf(
            com.example.data.DrivingTripEntity(id = 1L, title = "Office", distanceKm = 28.0, durationSeconds = 1800L)
        )
        val expenses = listOf(
            com.example.data.DrivingExpenseEntity(id = 1L, category = "Fuel", amount = 530.0, fuelLiters = 2.0),
            com.example.data.DrivingExpenseEntity(id = 2L, category = "Toll Tax", amount = 120.0),
            com.example.data.DrivingExpenseEntity(id = 3L, category = "Maintenance", amount = 350.0)
        )
        val totals = com.example.engine.DrivingTelemetryEngine.aggregateTotals(trips, expenses, 14.0)
        assertEquals(28.0, totals.totalDistanceKm, 0.001)
        assertEquals(1000.0, totals.totalExpense, 0.001)
        assertEquals(530.0, totals.fuelCost, 0.001)
        assertEquals(120.0, totals.tollCost, 0.001)
        assertEquals(350.0, totals.maintenanceCost, 0.001)
        assertEquals(14.0, totals.calculatedMileageKmPerL, 0.01)
    }

    @Test
    fun bilingualTranscriptionEngineDetectsUrduEnglishAndCodeSwitching() {
        assertEquals(
            com.example.engine.TranscriptLanguageProfile.URDU,
            com.example.engine.BilingualTranscriptionEngine.classifyText("آج موسم بہت اچھا ہے")
        )
        assertEquals(
            com.example.engine.TranscriptLanguageProfile.ENGLISH,
            com.example.engine.BilingualTranscriptionEngine.classifyText("Start driving telemetry and log fuel")
        )
        assertEquals(
            com.example.engine.TranscriptLanguageProfile.URDU_ENGLISH_MIX,
            com.example.engine.BilingualTranscriptionEngine.classifyText("آج کا Live Match score بتاؤ")
        )
        assertEquals(
            com.example.engine.TranscriptLanguageProfile.ROMAN_URDU_ENGLISH_MIX,
            com.example.engine.BilingualTranscriptionEngine.classifyText("Mera driving mileage report check karo please")
        )
    }

    @Test
    fun agentManagerEngineManagesLifecyclePriorityAndTaskDispatch() = runBlocking {
        val agentMgr = com.example.engine.AgentManagerEngine()
        assertEquals(19, agentMgr.state.value.agents.size)
        assertEquals(19, agentMgr.state.value.activeCount)

        agentMgr.toggleAgentEnabled("creator_researcher", false)
        val blockedLog = agentMgr.dispatchTask("creator_researcher", "Find AI trends") { "ok" }
        assertFalse(blockedLog.succeeded)
        assertTrue(blockedLog.outcome.contains("paused", ignoreCase = true))

        agentMgr.toggleAgentEnabled("creator_researcher", true)
        agentMgr.setAgentPriority("creator_researcher", com.example.engine.ManagedAgentPriority.HIGH)
        val okLog = agentMgr.dispatchTask("creator_researcher", "Find AI trends") { prompt ->
            "Done: $prompt"
        }
        assertTrue(okLog.succeeded)
        assertEquals("Done: Find AI trends", okLog.outcome)
        assertEquals(1, agentMgr.state.value.totalSucceeded)

        agentMgr.pauseAllAgents("Test pause")
        assertEquals(0, agentMgr.state.value.activeCount)
        assertEquals(19, agentMgr.state.value.pausedCount)
        agentMgr.resumeAllAgents("Test resume")
        assertEquals(19, agentMgr.state.value.activeCount)
        agentMgr.release()
    }

    @Test
    fun toolCallingEngineEnforcesSafeGuardKillSwitchAndTracksMetrics() = runBlocking {
        val toolEngine = com.example.engine.ToolCallingEngine()
        assertTrue(toolEngine.state.value.tools.size >= 25)

        // Safe Guard blocks sensitive phone tool
        toolEngine.setSafeGuardEnabled(true)
        val safeBlocked = toolEngine.invokeAndTrack(
            toolName = "call_phone",
            source = "Unit Test",
            argumentsSummary = "target=Mom",
            emergencyKillSwitch = false
        ) {
            true to "Called Mom"
        }
        assertFalse(safeBlocked.succeeded)
        assertTrue(safeBlocked.blockedByGuard)
        assertEquals(1, toolEngine.state.value.totalBlocked)

        // Safe Guard allows non-sensitive search tool
        val searchOk = toolEngine.invokeAndTrack(
            toolName = "google_search_live",
            source = "Unit Test",
            argumentsSummary = "query=weather",
            emergencyKillSwitch = false
        ) {
            true to "Sunny 28C"
        }
        assertTrue(searchOk.succeeded)
        assertFalse(searchOk.blockedByGuard)

        // Emergency kill switch blocks even search tool
        val killBlocked = toolEngine.invokeAndTrack(
            toolName = "google_search_live",
            source = "Unit Test",
            argumentsSummary = "query=news",
            emergencyKillSwitch = true
        ) {
            true to "News"
        }
        assertFalse(killBlocked.succeeded)
        assertTrue(killBlocked.blockedByGuard)
        assertEquals(2, toolEngine.state.value.totalBlocked)

        // Disabling a tool blocks invocation cleanly
        toolEngine.setSafeGuardEnabled(false)
        toolEngine.toggleToolEnabled("get_driving_report", false)
        val disabledBlocked = toolEngine.invokeAndTrack(
            toolName = "get_driving_report",
            source = "Unit Test",
            argumentsSummary = "none",
            emergencyKillSwitch = false
        ) {
            true to "Report"
        }
        assertTrue(disabledBlocked.blockedByGuard)
    }

    @Test
    fun masterControllerCoordinatesModesKillSwitchAndDirectives() = runBlocking {
        val agentMgr = com.example.engine.AgentManagerEngine()
        val toolEngine = com.example.engine.ToolCallingEngine()
        val master = com.example.engine.MasterControllerEngine(
            agentManager = agentMgr,
            toolCallingEngine = toolEngine
        )

        master.setOperatingMode(com.example.engine.MasterOperatingMode.SAFE_MANUAL)
        assertTrue(toolEngine.state.value.safeGuardEnabled)
        assertEquals(2, agentMgr.state.value.maxConcurrentAgents)

        master.setOperatingMode(com.example.engine.MasterOperatingMode.PERFORMANCE_BOOST)
        assertFalse(toolEngine.state.value.safeGuardEnabled)
        assertEquals(8, agentMgr.state.value.maxConcurrentAgents)

        val drivingRec = master.executeMasterDirective("Check driving report") { decision ->
            assertEquals(com.example.engine.MasterRouteKind.INVOKE_TOOL, decision.kind)
            "28 km, 2.0 L"
        }
        assertTrue(drivingRec.succeeded)

        val geminiRec = master.executeMasterDirective("Check today weather in Lahore") { decision ->
            assertEquals(com.example.engine.MasterRouteKind.GEMINI_TOOL_ORCHESTRATE, decision.kind)
            "26C Clear"
        }
        assertTrue(geminiRec.succeeded)

        // Emergency kill-switch blocks non-resume directives
        master.setEmergencyKillSwitch(true)
        assertTrue(master.state.value.emergencyKillSwitch)
        assertEquals(0, agentMgr.state.value.activeCount)
        val blockedDirective = master.executeMasterDirective("Start automation") { "Ran" }
        assertFalse(blockedDirective.succeeded)
        assertTrue(blockedDirective.outcomeSummary.contains("Kill-Switch", ignoreCase = true))

        // Resume command unlocks system
        val resumedRec = master.executeMasterDirective("Resume system") { "OK" }
        assertTrue(resumedRec.succeeded)
        assertFalse(master.state.value.emergencyKillSwitch)
        assertEquals(19, agentMgr.state.value.activeCount)
        master.release()
        agentMgr.release()
    }

    @Test
    fun onDemandAutoSleepsIdleToolsAndWakesOnlyCalledTool() = runBlocking {
        val toolEngine = com.example.engine.ToolCallingEngine()
        toolEngine.setAutoOnDemandMode(true)
        assertTrue(toolEngine.state.value.autoOnDemandMode)

        // Non-control tools start disabled in On-Demand Auto standby
        val weatherToolIdle = toolEngine.state.value.tools.first { it.name == "google_search_live" }
        val mapsToolIdle = toolEngine.state.value.tools.first { it.name == "navigate_maps" }
        assertFalse(weatherToolIdle.enabled)
        assertFalse(mapsToolIdle.enabled)

        var activeDuringCall: String? = null
        var targetEnabledDuringCall = false
        var otherToolEnabledDuringCall = true

        val rec = toolEngine.invokeAndTrack(
            toolName = "google_search_live",
            source = "Gemini Tool Calling",
            argumentsSummary = "query=Lahore weather"
        ) {
            val snap = toolEngine.state.value
            activeDuringCall = snap.activeToolName
            targetEnabledDuringCall = snap.tools.first { it.name == "google_search_live" }.enabled
            otherToolEnabledDuringCall = snap.tools.first { it.name == "navigate_maps" }.enabled
            true to "Sunny 29C"
        }

        assertTrue(rec.succeeded)
        assertEquals("google_search_live", activeDuringCall)
        assertTrue(targetEnabledDuringCall)
        assertFalse(otherToolEnabledDuringCall)

        // Automatically sleeps again after execution finishes
        assertEquals(null, toolEngine.state.value.activeToolName)
        assertFalse(toolEngine.state.value.tools.first { it.name == "google_search_live" }.enabled)
    }

    @Test
    fun agentManagerOnDemandIsolationRunsOnlyCalledAgentThenPauses() = runBlocking {
        val agentMgr = com.example.engine.AgentManagerEngine()
        agentMgr.setAutoOnDemandIsolation(true)
        agentMgr.setMaxConcurrency(1)

        assertTrue(agentMgr.state.value.autoOnDemandIsolation)
        assertEquals(0, agentMgr.state.value.activeCount)
        assertEquals(19, agentMgr.state.value.pausedCount)

        var activeDuringDispatch = 0
        var activeIdDuringDispatch: String? = null
        val log = agentMgr.dispatchTask("agent_driving", "Bike telemetry check") {
            val snap = agentMgr.state.value
            activeDuringDispatch = snap.activeCount
            activeIdDuringDispatch = snap.activeAgentId
            "Bike ride telemetry active"
        }

        assertTrue(log.succeeded)
        assertEquals(1, activeDuringDispatch)
        assertEquals("agent_driving", activeIdDuringDispatch)
        assertEquals(0, agentMgr.state.value.activeCount)
        assertEquals(null, agentMgr.state.value.activeAgentId)
        agentMgr.release()
    }

    @Test
    fun masterControllerOnDemandAutoAndBikeRideRoutingWork() = runBlocking {
        val agentMgr = com.example.engine.AgentManagerEngine()
        val toolEngine = com.example.engine.ToolCallingEngine()
        val master = com.example.engine.MasterControllerEngine(
            agentManager = agentMgr,
            toolCallingEngine = toolEngine
        )

        master.setOperatingMode(com.example.engine.MasterOperatingMode.ON_DEMAND_AUTO)
        assertTrue(master.state.value.autoOnDemandEnabled)
        assertTrue(toolEngine.state.value.autoOnDemandMode)
        assertTrue(agentMgr.state.value.autoOnDemandIsolation)
        assertEquals(1, agentMgr.state.value.maxConcurrentAgents)
        assertEquals(0, agentMgr.state.value.activeCount)

        val bikeDecision = com.example.engine.MasterControllerEngine.routeDirective("Bike karo aur sirf GPS chalao")
        assertEquals(com.example.engine.MasterRouteKind.BIKE_RIDE_MODE, bikeDecision.kind)

        val autoDecision = com.example.engine.MasterControllerEngine.routeDirective("Jab chalaye to chale baki band rahe")
        assertEquals(com.example.engine.MasterRouteKind.SET_MODE, autoDecision.kind)
        assertEquals(com.example.engine.MasterOperatingMode.ON_DEMAND_AUTO.name, autoDecision.target)

        master.setBikeRideMode(true)
        assertTrue(master.state.value.bikeRideModeActive)
        assertTrue(master.state.value.autoOnDemandEnabled)

        master.release()
        agentMgr.release()
    }

    @Test
    fun allNewAndExistingToolsAreSyncedBetweenRegistryAndGeminiDeclarations() {
        val registryNames = com.example.engine.ToolCallingEngine.defaultToolRegistry().map { it.name }.toSet()
        val geminiNames = com.example.ai.RaniGeminiRepository.declaredGeminiToolNames()
        val declarations = com.example.ai.RaniGeminiRepository.buildAllGeminiToolDeclarations()

        assertTrue(registryNames.size >= 57)
        assertEquals(registryNames.size, declarations.size)
        assertEquals(registryNames, geminiNames)

        val expectedNewTools = listOf(
            "toggle_bike_ride_mode",
            "set_on_demand_auto_mode",
            "live_translate_text",
            "format_bilingual_transcript",
            "inspect_live_vision",
            "control_live_media",
            "control_wake_word",
            "memory_engine_manage",
            "voice_intelligence_control",
            "server_management_control",
            "toggle_background_engines",
            "read_whatsapp_and_alerts",
            "open_app_screen",
            "pipecat_pipeline_control",
            "vision_agent_inspect",
            "mastra_workflow_run",
            "feelings_engine_sense",
            "proactive_engine_pulse",
            "auto_builder_generate",
            "code_agent_execute",
            "morning_brief_run",
            "reply_draft_style",
            "followup_reminder_manage",
            "driving_mode_voice",
            "call_screening_manage",
            "live_translation_speech",
            "calendar_reminder_manage",
            "trip_log_maintenance",
            "voice_notes_accounts"
        )
        expectedNewTools.forEach { name ->
            assertTrue("Missing new tool $name in registry", registryNames.contains(name))
            assertTrue("Missing new tool $name in Gemini declarations", geminiNames.contains(name))
        }
    }

    @Test
    fun pipecatPipelineEngineTracksTelemetryProcessorsBudgetAndTrace() = runBlocking {
        val pipecat = com.example.engine.PipecatPipelineEngine()
        assertEquals(6, pipecat.state.value.processors.size)

        pipecat.setTargetLatencyBudgetMs(120L)
        assertEquals(120L, pipecat.state.value.targetPipelineLatencyMs)
        pipecat.setTargetLatencyBudgetMs(9999L)
        assertEquals(1200L, pipecat.state.value.targetPipelineLatencyMs)

        pipecat.toggleProcessor("vad_gate", false)
        assertFalse(pipecat.state.value.processors.first { it.id == "vad_gate" }.enabled)
        pipecat.toggleProcessor("vad_gate", true)

        pipecat.syncTransportTelemetry(
            streamState = LiveStreamState.CONNECTED_STREAMING,
            isStreamingAudio = true,
            vadSpeaking = true,
            assistantSpeaking = false,
            bargeInEnabled = true,
            interruptionCount = 2,
            reconnectAttempts = 1
        )
        assertTrue(pipecat.state.value.pipelineRunning)
        assertEquals(2, pipecat.state.value.interruptionCount)
        assertEquals(6L, pipecat.state.value.totalFramesRouted)

        val traceMsg = pipecat.runPipelineTrace { 42L to "Live OK" }
        assertTrue(traceMsg.contains("42ms"))
        assertTrue(traceMsg.contains("6/6 stages"))
        assertEquals(42L, pipecat.state.value.observedTurnLatencyMs)
        assertFalse(pipecat.state.value.isRunningTrace)
    }

    @Test
    fun visionAgentsEngineResolvesRolesTogglesAndHandlesMissingFramesCleanly() = runBlocking {
        val vision = com.example.engine.VisionAgentsEngine()
        assertEquals(4, vision.state.value.agents.size)

        assertEquals("vision_object_inspector", vision.resolveAgentId("Identify this product label"))
        assertEquals("vision_screen_copilot", vision.resolveAgentId("Help me with this screen UI"))
        assertEquals("vision_doc_coach", vision.resolveAgentId("Read this PDF doc"))
        assertEquals("vision_scene_watcher", vision.resolveAgentId("What is in front of me?"))

        vision.toggleVisionAgent("vision_scene_watcher", true)
        assertTrue(vision.state.value.agents.first { it.id == "vision_scene_watcher" }.enabled)

        vision.syncStreamStatus(cameraOnline = true, screenOnline = false, proactiveWatching = true)
        assertTrue(vision.state.value.cameraStreamOnline)
        assertFalse(vision.state.value.screenShareOnline)
        assertTrue(vision.state.value.proactiveWatching)

        val obs = vision.inspectFrameWithAgent(
            agentId = "vision_object_inspector",
            frame = null,
            sourceLabel = "Live Camera",
            prompt = "Check item"
        ) { _, _ -> "Should not run on null frame" }
        assertTrue(obs.insight.contains("No active Live Camera frame"))
        assertEquals(0, vision.state.value.totalInspections)
    }

    @Test
    fun mastraWorkflowEngineRunsGraphComputesEvalsAndHandlesStepErrors() = runBlocking {
        val mastra = com.example.engine.MastraWorkflowEngine()
        assertEquals(4, mastra.state.value.workflows.size)

        mastra.updateMemoryThreadStats(9)
        assertEquals(9, mastra.state.value.activeThreadMemoryCount)

        val okTrace = mastra.runWorkflow("mastra_daily_brief", "Morning weather & headlines") { step, prior, input ->
            "Step ${step.id} processed ($input | prior=${prior.take(12)}) successfully"
        }
        assertTrue(okTrace.succeeded)
        assertEquals(3, okTrace.completedSteps)
        assertEquals(100, okTrace.evalScore)
        assertEquals(1, mastra.state.value.totalRuns)

        val failTrace = mastra.runWorkflow("mastra_bike_telemetry", "Bike check") { step, _, _ ->
            if (step.id == "trip_report") throw IllegalStateException("GPS disabled")
            "Step ${step.id} ok"
        }
        assertFalse(failTrace.succeeded)
        assertEquals(1, failTrace.completedSteps)
        assertTrue(failTrace.evalScore < 100)
        assertTrue(failTrace.summary.contains("GPS disabled"))

        assertEquals(
            "pipecat_pipeline_control",
            com.example.engine.MasterControllerEngine.routeDirective("Run Pipecat frame pipeline trace").target
        )
        assertEquals(
            "vision_agent_inspect",
            com.example.engine.MasterControllerEngine.routeDirective("Use Vision Agent scene watcher now").target
        )
        assertEquals(
            "mastra_workflow_run",
            com.example.engine.MasterControllerEngine.routeDirective("Execute Mastra workflow graph").target
        )
    }

    @Test
    fun feelingsEngineSensesMoodShiftsAndTunesEmpathy() = runBlocking {
        val feelings = com.example.engine.FeelingsEngine()
        assertEquals(com.example.engine.RaniEmotionState.CARING, feelings.state.value.currentEmotion)

        val stressedLog = feelings.senseFromUserTurn("Aaj bohat pareshan hoon aur stress hai")
        assertEquals(com.example.engine.RaniEmotionState.EMPATHETIC, stressedLog.raniEmotion)
        assertTrue(feelings.state.value.empathyLevelPercent >= 95)

        val happyLog = feelings.senseFromUserTurn("Zabardast kaam kiya hai shukriya!")
        assertEquals(com.example.engine.RaniEmotionState.EXCITED, happyLog.raniEmotion)

        val deepLog = feelings.analyzeDeepMoodWithGemini("Please help focus on architecture") { _, _ ->
            com.example.engine.FeelingsEngine.DeepFeelingAnalysis(
                detectedUserMood = "Focused",
                recommendedEmotion = "FOCUSED",
                empathyCue = "Sharp clarity mode.",
                toneGuidance = "Structured steps.",
                empathyPercent = 82,
                warmthPercent = 80,
                energyPercent = 85
            )
        }
        assertEquals(com.example.engine.RaniEmotionState.FOCUSED, deepLog.raniEmotion)
        assertTrue(feelings.buildPromptAffectContext().contains("Focused"))
    }

    @Test
    fun proactiveEngineAnticipatesNeedsAndTracksExecution() {
        val proactive = com.example.engine.ProactiveEngine()
        val suggestions = proactive.evaluateContext(
            com.example.engine.ProactiveEngine.ProactiveContextSignals(
                hourOfDay = 8,
                batteryPercent = 18,
                isCharging = false,
                internetConnected = true,
                unreadWhatsAppCount = 3,
                pendingChecklistCount = 2,
                isDrivingTripActive = true,
                userEmotion = com.example.engine.RaniEmotionState.CARING,
                memoriesCount = 5
            )
        )
        assertTrue(suggestions.any { it.actionTargetTool == "set_on_demand_auto_mode" })
        assertTrue(suggestions.any { it.actionTargetTool == "read_whatsapp_and_alerts" })
        assertTrue(suggestions.any { it.actionTargetTool == "get_driving_report" })

        val first = suggestions.first()
        proactive.markSuggestionExecuted(first.id)
        assertEquals(1, proactive.state.value.totalAccepted)
        assertEquals("Executed", proactive.state.value.suggestions.first { it.id == first.id }.status)
    }

    @Test
    fun autoBuilderAndCodeAgentEnginesBuildAndRouteDirectives() = runBlocking {
        val builder = com.example.engine.AutoBuilderEngine()
        val artifact = builder.runAutoBuild(
            goal = "Voice expense summary card",
            targetKind = com.example.engine.AutoBuildTargetKind.ANDROID_FEATURE
        ) { goal, kind ->
            com.example.engine.AutoBuilderEngine.GeneratedBuildPayload(
                title = "Expense Summary Card",
                architectureSummary = "MVVM Compose card backed by StateFlow for $goal (${kind.label})",
                generatedSpecOrCode = "@Composable fun ExpenseCard() { /* full production implementation ready for Compose */ }",
                verificationChecklist = listOf("Check 48.dp touch target", "Run unit test")
            )
        }
        assertEquals(100, artifact.qualityScore)
        assertEquals(1, builder.state.value.totalBuildsCompleted)

        val codeAgent = com.example.engine.CodeAgentEngine()
        assertEquals(com.example.engine.CodeAgentMode.WRITE_TESTS, com.example.engine.CodeAgentEngine.resolveModeFromText("Write unit test for retry"))
        assertEquals(com.example.engine.CodeAgentMode.REVIEW_FIX, com.example.engine.CodeAgentEngine.resolveModeFromText("Fix bug in parser"))

        val codeRec = codeAgent.executeCodeTask(
            prompt = "Generate coroutine retry helper",
            mode = com.example.engine.CodeAgentMode.GENERATE,
            languageLabel = "Kotlin / Jetpack Compose"
        ) { _, _, _, _ ->
            com.example.engine.CodeAgentEngine.CodeExecutionResult(
                summary = "Generated exponential retry helper",
                codeOutput = "suspend fun retry() {}",
                diagnostics = listOf("Handles CancellationException cleanly")
            )
        }
        assertTrue(codeRec.succeeded)
        assertEquals(1, codeAgent.state.value.totalTasksCompleted)

        assertEquals(
            "feelings_engine_sense",
            com.example.engine.MasterControllerEngine.routeDirective("Check my mood and feelings").target
        )
        assertEquals(
            "proactive_engine_pulse",
            com.example.engine.MasterControllerEngine.routeDirective("Run proactive suggest next").target
        )
        assertEquals(
            "auto_builder_generate",
            com.example.engine.MasterControllerEngine.routeDirective("Auto builder build feature for expenses").target
        )
        assertEquals(
            "code_agent_execute",
            com.example.engine.MasterControllerEngine.routeDirective("Code agent write code for retry").target
        )
    }

    @Test
    fun corePersonaHonestHelpBigActionAndSleepDefaultsEnforced() {
        val sys = com.example.ai.RaniCorePersona.fullCoreSystemInstruction()
        assertTrue(sys.contains("Azam"))
        assertTrue(sys.contains("sir"))
        assertTrue(sys.contains(com.example.ai.RaniCorePersona.PENDING_ACK_LINE))
        assertTrue(com.example.ai.RaniCorePersona.voiceGreeting(RaniLanguage.ENGLISH).contains("Yes sir"))

        assertEquals("image_studio", com.example.ai.RaniCorePersona.pickEngineForPrompt("image banao car ki"))
        assertEquals("google_search", com.example.ai.RaniCorePersona.pickEngineForPrompt("aaj ka mausam aur news batao"))
        assertEquals("video_generator", com.example.ai.RaniCorePersona.pickEngineForPrompt("youtube reel video banao"))

        assertTrue(com.example.ai.RaniCorePersona.requiresBigActionApproval("send money 5000"))
        assertTrue(com.example.ai.RaniCorePersona.requiresBigActionApproval("server band karo"))
        assertFalse(com.example.ai.RaniCorePersona.requiresBigActionApproval("image banao sunset"))
        assertFalse(com.example.ai.RaniCorePersona.requiresBigActionApproval("server crash fix"))
        assertTrue(com.example.ai.RaniCorePersona.isServerCrashOrSecurityAuto("security lockdown"))

        val honest = com.example.ai.RaniCorePersona.formatHonestPartialOutcome(
            cannotDoAndWhy = "Cannot create billing account",
            whatICanDoNow = "Generated website & panel",
            betterSuggestion = "Use Firebase Hosting",
            manualStepsForUser = listOf("Press Create Project")
        )
        assertTrue(honest.indexOf("Failed / Pending reason") < honest.indexOf("Current status:"))
        assertTrue(honest.indexOf("Current status:") < honest.indexOf("Next option:"))
        assertTrue(honest.contains("Step 1: Press Create Project"))

        val toolReg = com.example.engine.ToolCallingEngine.defaultToolRegistry()
        assertFalse(toolReg.first { it.name == "morning_brief_run" }.enabled)
    }

    @Test
    fun feelingsSevenMoodsVoiceOnlyAndTimeMoodMemoryWork() {
        var persistedTime = ""
        var persistedMood = ""
        val feelings = com.example.engine.FeelingsEngine { time, mood ->
            persistedTime = time
            persistedMood = mood
        }
        assertFalse(feelings.state.value.enabled)

        val ignoredAi = feelings.senseFromUserTurn("Aaj bohat gussa aa raha hai", fromUserVoice = false)
        assertEquals("", persistedMood)
        assertEquals(0, feelings.state.value.moodLogCount)

        feelings.setEnabled(true)
        val hurry = feelings.senseFromUserTurn("Jaldi karo please", wordsPerMinute = 165, fromUserVoice = true)
        assertEquals(com.example.engine.UserMoodCategory.IN_A_HURRY, hurry.moodCategory)
        assertTrue(persistedTime.isNotBlank())
        assertEquals("In a Hurry", persistedMood)

        val driving = feelings.senseFromUserTurn("On the highway", isDrivingActive = true, fromUserVoice = true)
        assertEquals(com.example.engine.UserMoodCategory.DRIVING_FOCUSED, driving.moodCategory)

        val angry = feelings.senseFromUserTurn("Bohat gussa aa raha hai", fromUserVoice = true)
        assertEquals(com.example.engine.UserMoodCategory.ANGRY, angry.moodCategory)

        val tired = feelings.senseFromUserTurn("Aaj bohat tired aur sleepy hoon", fromUserVoice = true)
        assertEquals(com.example.engine.UserMoodCategory.TIRED, tired.moodCategory)

        val sad = feelings.senseFromUserTurn("Feeling very sad today", fromUserVoice = true)
        assertEquals(com.example.engine.UserMoodCategory.SAD, sad.moodCategory)
    }

    @Test
    fun proactiveQuietHoursHourlyCapAndUrgentCallsWork() {
        assertTrue(com.example.engine.ProactiveEngine.isWithinQuietHours(23, 22, 7))
        assertTrue(com.example.engine.ProactiveEngine.isWithinQuietHours(6, 22, 7))
        assertFalse(com.example.engine.ProactiveEngine.isWithinQuietHours(12, 22, 7))

        val proactive = com.example.engine.ProactiveEngine()
        assertFalse(proactive.state.value.autoProactiveEnabled)
        proactive.setAutoProactiveEnabled(true)
        proactive.updatePolicySettings(22, 7, maxPerHour = 1)

        // Quiet hours block normal speech
        val quietDispatch = proactive.evaluateAndDispatch(
            com.example.engine.ProactiveEngine.ProactiveContextSignals(
                hourOfDay = 23,
                unreadWhatsAppCount = 2
            ),
            nowMs = 10_000L
        )
        assertEquals(null, quietDispatch.normalSpokenMessage)
        assertEquals(null, quietDispatch.urgentCallToInitiate)

        // Server crash initiates urgent call even during quiet hours!
        val crashDispatch = proactive.evaluateAndDispatch(
            com.example.engine.ProactiveEngine.ProactiveContextSignals(
                hourOfDay = 23,
                serverCrashedOrUnreachable = true
            ),
            nowMs = 20_000L
        )
        assertTrue(crashDispatch.urgentCallToInitiate?.contains("urgent", ignoreCase = true) == true)
        assertTrue(proactive.state.value.urgentCallPending)
        proactive.acknowledgeUrgentCall()
        assertFalse(proactive.state.value.urgentCallPending)

        // Daytime respects 1/hr cap
        val firstDay = proactive.evaluateAndDispatch(
            com.example.engine.ProactiveEngine.ProactiveContextSignals(
                hourOfDay = 11,
                unreadWhatsAppCount = 1
            ),
            nowMs = 30_000L
        )
        assertTrue(firstDay.normalSpokenMessage != null)
        val secondDayCapped = proactive.evaluateAndDispatch(
            com.example.engine.ProactiveEngine.ProactiveContextSignals(
                hourOfDay = 11,
                unreadWhatsAppCount = 2
            ),
            nowMs = 35_000L
        )
        assertEquals(null, secondDayCapped.normalSpokenMessage)
    }

    @Test
    fun autoBuilderPortalCodeAgentBackupsAndAssistantToolsSuiteWork() {
        val builder = com.example.engine.AutoBuilderEngine()
        val plan = builder.preparePlanPreview("Make a portal and publish live servers", com.example.engine.AutoBuildTargetKind.WEBSITE_PORTAL)
        assertEquals(3, plan.size)
        assertTrue(builder.state.value.awaitingBigActionApproval)
        val honestPortal = com.example.engine.AutoBuilderEngine.computeHonestHelpNote("Make portal", com.example.engine.AutoBuildTargetKind.WEBSITE_PORTAL)
        assertTrue(honestPortal.contains("Failed / Pending reason"))
        builder.stopAutoBuild()
        assertFalse(builder.state.value.isBuilding)

        val codeAgent = com.example.engine.CodeAgentEngine()
        val found = codeAgent.scanAppHealthAndLogs(
            incidents = emptyList(),
            lastAutoBuildError = "Timeout on deploy",
            liveReconnectAttempts = 4
        )
        assertEquals(2, found.size)
        assertEquals(2, codeAgent.state.value.fixesReady.size)
        val fixId = codeAgent.state.value.fixesReady.first().id
        assertTrue(codeAgent.approveAndApplyFix(fixId))
        assertTrue(codeAgent.state.value.backups.size >= 2)
        val bakId = codeAgent.state.value.backups.last().id
        assertTrue(codeAgent.rollbackToBackup(bakId))

        val suite = com.example.engine.AssistantToolsSuiteEngine()
        val brief = suite.composeAndStoreMorningBrief("Sunny 25C", 2, "Ali: Ready", listOf("Call bank"), 1)
        assertTrue(brief.contains("Good morning sir"))
        val draft = suite.addReplyDraft("Ali", "Time kya hai?", "Ji sir 5 baje milte hain")
        assertEquals("Awaiting Approval", draft.status)
        val promise = suite.addFollowUpPromise("Bilal", "Send invoice", 3)
        assertFalse(promise.completed)
        val screened = suite.logScreenedCall("+92300111222", "Delivery rider at gate")
        assertTrue(screened.recommendation.contains("Delivery", ignoreCase = true))
        val maint = suite.addMaintenanceReminder("Honda 125", "Oil Change", 1000, currentTotalKm = 500.0)
        assertEquals(1500.0, maint.dueAtKm, 0.01)
        suite.addDailyAccountEntry("Ride income", 1500.0, isIncome = true)
        suite.addDailyAccountEntry("Fuel", 500.0, isIncome = false)
        assertTrue(suite.getDailyAccountsSummary().contains("Balance 1000"))

        assertEquals("morning_brief_run", com.example.engine.MasterControllerEngine.routeDirective("Give me morning brief").target)
        assertEquals("call_screening_manage", com.example.engine.MasterControllerEngine.routeDirective("Screen unknown call").target)
    }

    @Test
    fun gemini4LiveModelRoutingAndLiveTranslationWork() {
        val netCfg = com.example.network.LiveNetworkConfig()
        assertEquals("gemini-3.1-flash-live-preview", netCfg.primaryLiveModel)
        assertEquals("gemini-3.1-flash-live-preview", netCfg.liveTranslateModel)
        assertEquals("gemini-4-live", netCfg.fallbackLiveModel)
        assertEquals("gemini-3.8-live", netCfg.secondaryLegacyLiveModel)
        assertTrue(netCfg.primaryLiveModel != netCfg.fallbackLiveModel)

        assertEquals(
            "gemini-3.1-flash-live-preview",
            netCfg.resolveSessionModel(
                primaryOverride = netCfg.primaryLiveModel,
                fallbackOverride = netCfg.fallbackLiveModel,
                liveTranslateActive = false,
                useFallback = false
            )
        )
        assertEquals(
            "gemini-3.1-flash-live-preview",
            netCfg.resolveSessionModel(
                primaryOverride = netCfg.primaryLiveModel,
                fallbackOverride = netCfg.fallbackLiveModel,
                liveTranslateActive = true,
                useFallback = false
            )
        )
        assertEquals(
            "gemini-4-live",
            netCfg.resolveSessionModel(
                primaryOverride = netCfg.primaryLiveModel,
                fallbackOverride = netCfg.fallbackLiveModel,
                liveTranslateActive = false,
                useFallback = true
            )
        )
        assertTrue(netCfg.isModelUnavailableOrQuotaError("404 model not found", isQuotaError = false))
        assertTrue(netCfg.isModelUnavailableOrQuotaError("unknown error", isQuotaError = true))
        assertTrue(LiveNetworkConfig.isServerClosedChannelError("Channel was closed by the server."))
        assertTrue(netCfg.isModelUnavailableOrQuotaError("Channel was closed by the server.", isQuotaError = false))
        assertFalse(LiveNetworkConfig.isServerClosedChannelError("AudioRecord permission denied"))

        // Exponential backoff curve: 1s -> 2s -> 4s -> 8s -> 15s cap
        assertEquals(1_000L, netCfg.computeBackoffDelayMs(0))
        assertEquals(2_000L, netCfg.computeBackoffDelayMs(1))
        assertEquals(4_000L, netCfg.computeBackoffDelayMs(2))
        assertEquals(8_000L, netCfg.computeBackoffDelayMs(3))
        assertEquals(15_000L, netCfg.computeBackoffDelayMs(4))
        assertEquals(15_000L, netCfg.computeBackoffDelayMs(8))

        val diag = LiveNetworkConfig.buildLiveSessionDiagnostic(
            modelName = "gemini-4-live",
            attempt = 0,
            minimalMode = true,
            elapsedMs = 420L,
            outgoingAudioChunks = 0L,
            incomingAudioChunks = 0L,
            rawError = "Channel was closed by the server."
        )
        assertTrue(diag.contains("model=gemini-4-live"))
        assertTrue(diag.contains("clean audio-only"))
        assertTrue(diag.contains("outChunks=0"))
        assertTrue(diag.contains("inChunks=0"))
        assertTrue(diag.contains("App Check", ignoreCase = true))

        // Strict live audio vs text chat separation
        assertEquals(
            "gemini-3.1-flash-live-preview",
            netCfg.resolveSessionModel(
                primaryOverride = "gemini-3.5-flash-lite",
                fallbackOverride = "gemini-4-hydrogen",
                liveTranslateActive = false,
                useFallback = false
            )
        )
        assertEquals(
            "gemini-3.1-flash-live-preview",
            netCfg.resolveSessionModel(
                primaryOverride = "models/gemini-3.1-flash-live-preview",
                fallbackOverride = "gemini-3.5-flash-lite",
                liveTranslateActive = false,
                useFallback = false
            )
        )
        assertTrue(LiveNetworkConfig.isAudioCapableLiveModel("gemini-4-live"))
        assertTrue(LiveNetworkConfig.isAudioCapableLiveModel("gemini-3.8-live"))
        assertTrue(LiveNetworkConfig.isAudioCapableLiveModel("gemini-3.1-flash-live-preview"))
        assertTrue(LiveNetworkConfig.isAudioCapableLiveModel("gemini-2.5-flash-native-audio-preview-12-2025"))
        assertFalse(LiveNetworkConfig.isAudioCapableLiveModel("gemini-3.5-flash-lite"))
        assertFalse(LiveNetworkConfig.isAudioCapableLiveModel("gemini-4-hydrogen"))
        assertFalse(LiveNetworkConfig.isAudioCapableLiveModel("gemini-3.8-flash"))
        assertEquals("gemini-3.1-flash-live-preview", LiveNetworkConfig.coerceLiveAudioModel("gemini-3.5-flash-lite"))

        // Non-transient live errors must stop spinner immediately instead of looping forever
        assertTrue(LiveNetworkConfig.isNonTransientLiveFatalError("HTTP 400 Invalid argument"))
        assertTrue(LiveNetworkConfig.isNonTransientLiveFatalError("App Check token is invalid"))
        assertTrue(LiveNetworkConfig.isNonTransientLiveFatalError("404 model not found"))
        assertTrue(LiveNetworkConfig.isNonTransientLiveFatalError("403 PERMISSION_DENIED"))
        assertFalse(LiveNetworkConfig.isNonTransientLiveFatalError("Socket closed by peer"))

        val routeDecision = com.example.engine.MasterControllerEngine.routeDirective("Rani, translate this to Hindi")
        assertEquals(com.example.engine.MasterRouteKind.INVOKE_TOOL, routeDecision.kind)
        assertEquals("live_translation_speech", routeDecision.target)

        val toolEngine = com.example.engine.ToolCallingEngine()
        toolEngine.setAutoOnDemandMode(true)
        val translateToolDefault = toolEngine.state.value.tools.first { it.name == "live_translation_speech" }
        assertFalse(translateToolDefault.enabled)
        toolEngine.beginOnDemandTool("live_translation_speech")
        assertTrue(toolEngine.state.value.tools.first { it.name == "live_translation_speech" }.enabled)
        toolEngine.endOnDemandTool("live_translation_speech")
        assertFalse(toolEngine.state.value.tools.first { it.name == "live_translation_speech" }.enabled)

        val suite = com.example.engine.AssistantToolsSuiteEngine()
        suite.syncTranslationConfig(enabled = true, sourceLanguage = "Urdu", targetLanguage = "Hindi", drivingMode = true)
        assertEquals("Urdu", suite.state.value.liveTranslateSource)
        assertEquals("Hindi", suite.state.value.liveTranslateTarget)
        assertTrue(suite.state.value.liveTranslateDrivingMode)

        val (swappedSource, swappedTarget) = suite.swapTranslationLanguages()
        assertEquals("Hindi", swappedSource)
        assertEquals("Urdu", swappedTarget)

        val longText = "Yes sir, here is a very long sentence that keeps explaining details far beyond what a driver needs to hear. Second sentence stays out."
        val conciseDriving = suite.formatDrivingTranslationOutput(longText, drivingMode = true)
        assertFalse(conciseDriving.contains("Second sentence"))
    }

    @Test
    fun alwaysOnMicContinuesAcrossAllScreensAndTasks() {
        // Active live call keeps streaming even when navigating to IMAGES, DOCS, TOOLS, AGENTS, CAMERA
        assertTrue(
            com.example.ai.LiveMicContinuityPolicy.shouldKeepStreaming(
                hasMicPermission = true,
                quotaBlocked = false,
                manualStopped = false,
                isLiveCallActive = true,
                driveModeEnabled = false,
                alwaysListeningEnabled = false,
                isAppInForeground = true
            )
        )
        // Drive mode keeps streaming even in background
        assertTrue(
            com.example.ai.LiveMicContinuityPolicy.shouldKeepStreaming(
                hasMicPermission = true,
                quotaBlocked = false,
                manualStopped = false,
                isLiveCallActive = false,
                driveModeEnabled = true,
                alwaysListeningEnabled = false,
                isAppInForeground = false
            )
        )
        // Manual stop or quota pauses streaming
        assertFalse(
            com.example.ai.LiveMicContinuityPolicy.shouldKeepStreaming(
                hasMicPermission = true,
                quotaBlocked = true,
                manualStopped = false,
                isLiveCallActive = false,
                driveModeEnabled = false,
                alwaysListeningEnabled = true,
                isAppInForeground = true
            )
        )
        assertFalse(
            com.example.ai.LiveMicContinuityPolicy.shouldKeepStreaming(
                hasMicPermission = true,
                quotaBlocked = false,
                manualStopped = true,
                isLiveCallActive = false,
                driveModeEnabled = false,
                alwaysListeningEnabled = true,
                isAppInForeground = true
            )
        )

        val overlay = com.example.ai.InlineGeneratedImageOverlay(
            id = "img_1",
            prompt = "Sunset bike ride",
            isLoading = false,
            statusText = "ये लो बन गई, सर"
        )
        assertEquals("ये लो बन गई, सर", overlay.statusText)
        assertTrue(com.example.ai.RaniGeminiRepository.declaredGeminiToolNames().contains("create_document"))
        assertTrue(com.example.engine.ToolCallingEngine.defaultToolRegistry().any { it.name == "create_document" })
    }

    @Test
    fun otpExtractorAndSsoSessionBypassFlagsWorkCleanly() {
        assertEquals(
            "482910",
            com.example.auth.OtpCodeExtractor.extractSixDigitCode("<#> Your Rani AI code is 482910. Fa+9qCX9VSu")
        )
        assertEquals(
            "920314",
            com.example.auth.OtpCodeExtractor.extractSixDigitCode("آپ کا تصدیقی کوڈ 920314 ہے +92 نمبر کے لیے")
        )
        assertEquals(
            null,
            com.example.auth.OtpCodeExtractor.extractSixDigitCode("No code in this message 12345 or 1234567")
        )

        val session = com.example.auth.SsoSessionState(
            uid = "u_92",
            identifier = "+923001234567",
            displayName = "Azam",
            providerLabel = "Mobile",
            jwtToken = "jwt_sample_token",
            refreshToken = "refresh_sample_token"
        )
        assertTrue(session.isValid())
        assertTrue(session.isOnboardingComplete)
        assertTrue(session.skipExtraScreens)

        val summary = com.example.auth.RaniSsoSessionStore.buildCopyableSummaryText(session)
        assertTrue(summary.contains("isOnboardingComplete = true"))
        assertTrue(summary.contains("skipExtraScreens = true"))
        assertTrue(summary.contains("popUpTo 0"))
        assertTrue(summary.contains("+923001234567"))

        val defaultSettings = RaniSettings()
        assertFalse(defaultSettings.isOnboardingComplete)
        assertFalse(defaultSettings.skipExtraScreens)
    }

    @Test
    fun flyBackendValidationAndCodeAgentVersionPrepWorkCleanly() {
        val valid = com.example.network.RaniFlyBackendClient.validateHttpsBaseUrl("https://muhammad-azam.fly.dev/")
        assertEquals("https://muhammad-azam.fly.dev", valid)
        assertEquals(null, com.example.network.RaniFlyBackendClient.validateHttpsBaseUrl("http://muhammad-azam.fly.dev"))
        assertEquals(null, com.example.network.RaniFlyBackendClient.validateHttpsBaseUrl("https://localhost:8080"))
        assertEquals(null, com.example.network.RaniFlyBackendClient.validateHttpsBaseUrl("https://127.0.0.1"))
        assertEquals(null, com.example.network.RaniFlyBackendClient.validateHttpsBaseUrl("https://192.168.1.5"))
        assertEquals(null, com.example.network.RaniFlyBackendClient.validateHttpsBaseUrl("https://10.0.0.2"))
        assertEquals(null, com.example.network.RaniFlyBackendClient.validateHttpsBaseUrl("javascript:alert(1)"))
        assertEquals(null, com.example.network.RaniFlyBackendClient.validateHttpsBaseUrl("https://user:pass@muhammad-azam.fly.dev"))

        assertEquals(2_000, com.example.network.RaniFlyBackendClient.clampTimeoutMs(500))
        assertEquals(30_000, com.example.network.RaniFlyBackendClient.clampTimeoutMs(99_000))
        assertEquals(8_000, com.example.network.RaniFlyBackendClient.clampTimeoutMs(8_000))

        val serverDefaults = com.example.engine.ServerManagementState()
        assertEquals("https://muhammad-azam-production.up.railway.app", serverDefaults.backendBaseUrl)
        assertEquals("https://muhammad-azam.fly.dev", serverDefaults.secondaryBaseUrl)
        assertEquals(5_000, serverDefaults.requestTimeoutMs)
        assertEquals("sleeping", serverDefaults.serverMonitorState)
        assertEquals("primary", serverDefaults.activeBackendRole)

        val orderPrimaryFirst = com.example.network.RaniFlyBackendClient.buildFailoverOrder(
            primaryBaseUrl = "https://muhammad-azam-production.up.railway.app",
            secondaryBaseUrl = "https://muhammad-azam.fly.dev",
            preferSecondary = false
        )
        assertEquals(
            listOf("https://muhammad-azam-production.up.railway.app", "https://muhammad-azam.fly.dev"),
            orderPrimaryFirst
        )
        val orderSecondaryFirst = com.example.network.RaniFlyBackendClient.buildFailoverOrder(
            primaryBaseUrl = "https://muhammad-azam-production.up.railway.app",
            secondaryBaseUrl = "https://muhammad-azam.fly.dev",
            preferSecondary = true
        )
        assertEquals(
            listOf("https://muhammad-azam.fly.dev", "https://muhammad-azam-production.up.railway.app"),
            orderSecondaryFirst
        )
        val orderBlocksUnsafe = com.example.network.RaniFlyBackendClient.buildFailoverOrder(
            primaryBaseUrl = "http://insecure.example.com",
            secondaryBaseUrl = "https://localhost:8080",
            preferSecondary = false
        )
        assertTrue(orderBlocksUnsafe.isEmpty())

        assertTrue(
            com.example.network.RaniFlyBackendClient.shouldFailoverOnFailure(
                com.example.network.RaniFlyBackendClient.BackendApiResult.Failure("Not found", httpCode = 404)
            )
        )
        assertTrue(
            com.example.network.RaniFlyBackendClient.shouldFailoverOnFailure(
                com.example.network.RaniFlyBackendClient.BackendApiResult.Failure("Quota", httpCode = 429)
            )
        )
        assertTrue(
            com.example.network.RaniFlyBackendClient.shouldFailoverOnFailure(
                com.example.network.RaniFlyBackendClient.BackendApiResult.Failure("Payment", httpCode = 402)
            )
        )
        assertTrue(
            com.example.network.RaniFlyBackendClient.shouldFailoverOnFailure(
                com.example.network.RaniFlyBackendClient.BackendApiResult.Failure("Down", httpCode = 503)
            )
        )
        assertTrue(
            com.example.network.RaniFlyBackendClient.shouldFailoverOnFailure(
                com.example.network.RaniFlyBackendClient.BackendApiResult.Failure("Timeout", isNetworkOrTimeout = true)
            )
        )
        assertFalse(
            com.example.network.RaniFlyBackendClient.shouldFailoverOnFailure(
                com.example.network.RaniFlyBackendClient.BackendApiResult.Failure("Bad request", httpCode = 400)
            )
        )
        assertFalse(
            com.example.network.RaniFlyBackendClient.shouldFailoverOnFailure(
                com.example.network.RaniFlyBackendClient.BackendApiResult.Failure("Unauthorized", httpCode = 401)
            )
        )

        val codeEngine = com.example.engine.CodeAgentEngine()
        val found = codeEngine.scanAppHealthAndLogs(
            incidents = emptyList(),
            lastAutoBuildError = null,
            liveReconnectAttempts = 4,
            backendHealthNote = "Backend timed out after 8s",
            activeVersionName = "1.8",
            activeVersionCode = 9,
            componentDiagnostics = listOf("OK: HTTPS configured", "WARN: Check token refresh")
        )
        assertTrue(found.size >= 3)
        assertEquals("v1.9-prepared (code 10)", codeEngine.state.value.preparedVersionTag)
        assertTrue(codeEngine.state.value.lastCodeAuditSummary.contains("1.8"))
    }

    @Test
    fun freeNoKeyToolsRegisteredAndParsersWork() {
        val expectedFreeTools = listOf(
            "get_live_weather",
            "get_free_news_headlines",
            "search_wikipedia_free",
            "free_map_geocode_and_distance",
            "convert_currency_free",
            "get_prayer_times_free",
            "lookup_dictionary_free",
            "check_free_server_dns_uptime",
            "search_free_wikimedia_image"
        )
        val registry = com.example.engine.ToolCallingEngine().state.value.tools.associateBy { it.name }
        val declared = com.example.ai.RaniGeminiRepository.declaredGeminiToolNames()

        for (name in expectedFreeTools) {
            val tool = registry[name]
            assertTrue("Missing tool in ToolCallingEngine: $name", tool != null)
            assertFalse("Free tool must start sleeping (enabled=false): $name", tool!!.enabled)
            assertTrue("Missing tool in Gemini declarations: $name", name in declared)
        }

        val sampleRss = """
            <rss><channel>
              <title>Google News</title>
              <item><title><![CDATA[Pakistan &amp; Tech Update]]></title></item>
              <item><title>AI &quot;Free Tools&quot; Launch</title></item>
              <item><title>Third Headline</title></item>
            </channel></rss>
        """.trimIndent()
        val parsed = com.example.network.RaniFreeToolsClient.parseRssTitles(sampleRss, 2)
        assertEquals(listOf("Pakistan & Tech Update", "AI \"Free Tools\" Launch"), parsed)

        assertEquals("Clear sky", com.example.network.RaniFreeToolsClient.weatherCodeLabel(0))
        assertEquals("Rain", com.example.network.RaniFreeToolsClient.weatherCodeLabel(63))
        assertEquals("Thunderstorm", com.example.network.RaniFreeToolsClient.weatherCodeLabel(95))

        val corePrompt = com.example.ai.RaniCorePersona.fullCoreSystemInstruction()
        assertTrue(corePrompt.contains("NEVER ask sir which engine or tool to run"))
        assertTrue(corePrompt.contains("Wake only the one needed engine"))
        assertTrue(corePrompt.contains("rani_tasks"))
        assertTrue(corePrompt.contains("Kaam shuru kar diya hai, pending hai."))
        assertTrue(corePrompt.contains("NEVER make empty promises"))

        val autoToolEngine = com.example.engine.ToolCallingEngine()
        autoToolEngine.setAutoOnDemandMode(true)
        autoToolEngine.beginOnDemandTool("get_live_weather")
        assertTrue(autoToolEngine.state.value.tools.first { it.name == "get_live_weather" }.enabled)
        autoToolEngine.endOnDemandTool("get_live_weather")
        assertFalse(autoToolEngine.state.value.tools.first { it.name == "get_live_weather" }.enabled)
        assertTrue(autoToolEngine.state.value.tools.first { it.name == "check_system_health" }.enabled)
        assertTrue(autoToolEngine.state.value.tools.first { it.name == "server_management_control" }.enabled)
        assertTrue(autoToolEngine.state.value.tools.first { it.name == "check_free_server_dns_uptime" }.enabled)

        assertEquals(15_000L, com.example.service.RaniLiveStreamManager.HEARTBEAT_INTERVAL_MS)
        assertTrue(corePrompt.contains("Talk like a warm, honest friend"))
        assertTrue(corePrompt.contains("नेटवर्क में दिक्कत है"))
        assertTrue(corePrompt.contains("आपकी बात साफ़ नहीं आई, कृपया दोबारा बोलिए।"))
    }

    @Test
    fun strictTruthAndSilenceSmallTalkStartersWork() {
        val core = com.example.ai.RaniCorePersona.fullCoreSystemInstruction()
        assertTrue(core.contains("NEVER lie, guess, or pretend"))
        assertTrue(core.contains("announce it aloud automatically"))
        assertTrue(core.contains("start friendly short small talk naturally"))

        val ur0 = com.example.ai.RaniCorePersona.silenceSmallTalkLine(RaniLanguage.URDU, 0)
        val ur1 = com.example.ai.RaniCorePersona.silenceSmallTalkLine(RaniLanguage.URDU, 1)
        val en0 = com.example.ai.RaniCorePersona.silenceSmallTalkLine(RaniLanguage.ENGLISH, 0)
        val hi0 = com.example.ai.RaniCorePersona.silenceSmallTalkLine(RaniLanguage.HINDI, 0)
        assertTrue(ur0.isNotBlank() && ur0 != ur1)
        assertTrue(en0.contains("quiet", ignoreCase = true))
        assertTrue(hi0.contains("चुप"))
    }
}

