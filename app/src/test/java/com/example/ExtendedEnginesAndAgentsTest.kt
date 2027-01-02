package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.AgentManagerEngine
import com.example.engine.DailyReportEngine
import com.example.engine.EngineTeamTalkBus
import com.example.engine.ExtendedEnginesRegistry
import com.example.engine.IntegrationManagerEngine
import com.example.engine.ModelSelectionEngine
import com.example.engine.ModelTaskTier
import com.example.engine.MonitorSummaryState
import com.example.engine.PermissionManagerEngine
import com.example.engine.RaniNotificationManagerEngine
import com.example.engine.RegistryItemKind
import com.example.engine.ThreeServerState
import com.example.engine.VerifiedModuleStatus
import com.example.engine.WebsiteChangeWatcherEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExtendedEnginesAndAgentsTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun catalogHasExact11EnginesAnd14AgentsWithoutServerOnlyTools() {
        val catalog = ExtendedEnginesRegistry.initialCatalog()
        val engines = catalog.filter { it.kind == RegistryItemKind.ENGINE }
        val agents = catalog.filter { it.kind == RegistryItemKind.AGENT }

        assertEquals(11, engines.size)
        assertEquals(6, engines.count { !it.isReused })
        assertEquals(5, engines.count { it.isReused })
        assertEquals(14, agents.size)

        // Browser Use, Playwright, and Skyvern must NEVER be added as Android engine/agent modules
        catalog.forEach { entry ->
            val nameRef = "${entry.name} ${entry.implementationRef}".lowercase()
            assertFalse("Playwright must not be in Android impl: $nameRef", nameRef.contains("playwright"))
            assertFalse("Skyvern must not be in Android impl: $nameRef", nameRef.contains("skyvern"))
            assertFalse("Browser Use must not be in Android impl: $nameRef", nameRef.contains("browser use"))
            assertFalse("No entry may claim PASSED_TEST before real check", entry.status == VerifiedModuleStatus.PASSED_TEST)
        }
    }

    @Test
    fun agentManagerPreservesOriginal12AndAddsMissingProfiles() {
        val ids = AgentManagerEngine.defaultManagedAgents().map { it.id }.toSet()
        val expectedExisting = listOf(
            "creator_researcher", "creator_competitor", "creator_video_maker",
            "creator_video_editor", "creator_approval", "creator_auto_upload",
            "agent_automation", "agent_monitor", "agent_memory",
            "agent_voice_intel", "agent_mobile", "agent_driving"
        )
        expectedExisting.forEach { assertTrue("Missing existing agent $it", it in ids) }

        val expectedNew = listOf(
            "agent_writing", "agent_document", "agent_image",
            "agent_reminder", "agent_email", "agent_seeing", "agent_doing"
        )
        expectedNew.forEach { assertTrue("Missing new/bridge agent $it", it in ids) }
        assertEquals(19, ids.size)
    }

    @Test
    fun nonMonitorEnginesSleepInitiallyAndReturnToSleepAfterWork() {
        val perm = PermissionManagerEngine(context)
        assertEquals(VerifiedModuleStatus.SLEEPING, perm.state.value.runState)
        val permAfter = perm.checkAllPermissions()
        assertEquals(VerifiedModuleStatus.SLEEPING, permAfter.runState)
        assertTrue(permAfter.items.isNotEmpty())

        val notif = RaniNotificationManagerEngine(context)
        assertEquals(VerifiedModuleStatus.SLEEPING, notif.state.value.runState)
        val notifAfter = notif.checkAndEnsureChannel()
        assertEquals(VerifiedModuleStatus.SLEEPING, notifAfter.runState)

        val integ = IntegrationManagerEngine(context)
        assertEquals(VerifiedModuleStatus.SLEEPING, integ.state.value.runState)
        val integAfter = integ.checkAllIntegrations(ThreeServerState())
        assertEquals(VerifiedModuleStatus.SLEEPING, integAfter.runState)
    }

    @Test
    fun modelSelectionPicksTierFallbackAndAvoidsExhaustedModels() {
        val engine = ModelSelectionEngine(
            textModelsProvider = { listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen", "gemini-3.8-flash") },
            liveModelsProvider = { listOf("gemini-3.1-flash-live-preview", "gemini-2.5-flash-native-audio-preview-12-2025") }
        )
        val coding = engine.selectModelForPrompt("Fix this Kotlin compile bug in gradle")
        assertEquals(ModelTaskTier.CODING, coding.tier)
        assertNotEquals(coding.primaryModel, coding.fallbackModel)
        assertEquals(VerifiedModuleStatus.SLEEPING, engine.state.value.runState)

        val avoided = engine.selectModelForPrompt(
            prompt = "Explain and analyze architecture",
            exhaustedModels = setOf(coding.primaryModel)
        )
        assertNotEquals(coding.primaryModel, avoided.primaryModel)

        val live = engine.selectModelForPrompt("Hello", isLiveAudio = true)
        assertEquals(ModelTaskTier.LIVE_AUDIO, live.tier)
        assertTrue(live.primaryModel.contains("live"))
    }

    @Test
    fun websiteWatcherRejectsHttpDetectsChangesAndReportsFailuresHonestly() = runBlocking {
        var responseBody = "<html>v1</html>"
        var responseCode = 200
        var detected = 0

        val watcher = WebsiteChangeWatcherEngine(
            fetcher = { Triple(responseCode, responseBody, if (responseCode in 200..299) "" else "HTTP $responseCode") },
            onChangeDetected = { _, _ -> detected += 1 }
        )

        val (badOk, _) = watcher.addUrl("http://insecure.example.com")
        assertFalse(badOk)

        val (goodOk, _) = watcher.addUrl("https://example.com")
        assertTrue(goodOk)

        val first = watcher.checkAllNow()
        assertEquals(VerifiedModuleStatus.PASSED_TEST, first.targets.first().status)
        assertEquals(0, first.targets.first().changeCount)

        responseBody = "<html>v2-changed</html>"
        val second = watcher.checkAllNow()
        assertEquals(1, second.targets.first().changeCount)
        assertEquals(1, detected)

        responseCode = 503
        val third = watcher.checkAllNow()
        assertEquals(VerifiedModuleStatus.FAILED, third.targets.first().status)
        assertTrue(third.targets.first().lastError.contains("503"))
        watcher.release()
    }

    @Test
    fun autoRouterAndBigActionGateWorkWithoutAskingWhichEngine() = runBlocking {
        val registry = ExtendedEnginesRegistry()
        val big = registry.autoRouteTask("Please shut down server now")
        assertTrue(big.requiredApproval)
        assertEquals("master_approval", big.targetId)
        EngineTeamTalkBus.resolvePendingApproval(approved = false)

        val email = registry.autoRouteTask("Draft an email to my client")
        assertFalse(email.requiredApproval)
        assertEquals("agt_email", email.targetId)

        val model = registry.autoRouteTask(
            command = "Choose best gemini model for research",
            modelSelection = ModelSelectionEngine(
                textModelsProvider = { listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen") },
                liveModelsProvider = { listOf("gemini-3.1-flash-live-preview") }
            )
        )
        assertEquals("eng_model_select", model.targetId)
    }

    @Test
    fun verificationSweepAndDailyReportAreTruthful() = runBlocking {
        val registry = ExtendedEnginesRegistry()
        val watcher = WebsiteChangeWatcherEngine()
        val daily = DailyReportEngine(context)

        val sweep = registry.runRealVerificationSweep(
            permissionManager = PermissionManagerEngine(context),
            notificationManager = RaniNotificationManagerEngine(context),
            integrationManager = IntegrationManagerEngine(context),
            modelSelection = ModelSelectionEngine(
                textModelsProvider = { listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen") },
                liveModelsProvider = { listOf("gemini-3.1-flash-live-preview") }
            ),
            websiteWatcher = watcher,
            dailyReportBuilder = {
                daily.generateRealDailyReport(
                    serverOnlineCount = 1,
                    serverTotalCount = 3,
                    openIncidentsCount = 2,
                    runningTasksCount = 1,
                    completedTasksCount = 4,
                    failedTasksCount = 0,
                    memoryLtmCount = 7,
                    memoryTurnsCount = 12,
                    watcherSummary = watcher.state.value.lastSummary,
                    missingPermissionsCount = 5
                )
            },
            threeServerState = ThreeServerState(),
            monitorSummary = MonitorSummaryState(),
            hasProactiveEngineActive = true,
            hasPersonalizationEnabled = false,
            hasSearchConfigured = false,
            isLiveVoiceAvailable = true
        )

        val byId = sweep.entries.associateBy { it.id }
        assertEquals(VerifiedModuleStatus.NO_TARGETS, byId["eng_web_watcher"]?.status)
        assertEquals(VerifiedModuleStatus.NEEDS_API_KEY, byId["eng_web_search"]?.status)
        assertEquals(VerifiedModuleStatus.NOT_TESTED, byId["eng_failover_bridge"]?.status)
        assertEquals(VerifiedModuleStatus.PASSED_TEST, byId["eng_daily_report"]?.status)
        assertEquals(VerifiedModuleStatus.ALWAYS_ON_MONITOR, byId["eng_server_ram_monitor"]?.status)

        val reportText = daily.state.value.reportText
        assertTrue(reportText.contains("v1.31 (32)"))
        assertTrue(reportText.contains("1 / 3"))
        assertTrue(reportText.contains("7 approved LTM"))
        watcher.release()
    }

    @Test
    fun notificationManagerProtectsLiveCallUnlessCritical() {
        val notif = RaniNotificationManagerEngine(context)
        notif.checkAndEnsureChannel()
        // When system notifications are disabled or enabled, verify live call policy never throws
        val nonCriticalDuringCall = notif.canPostAlert(
            critical = false,
            isLiveCallActive = true,
            quietHours = false
        )
        assertFalse(nonCriticalDuringCall)
    }
}
