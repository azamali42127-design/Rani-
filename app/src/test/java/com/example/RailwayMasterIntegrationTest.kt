package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.IntegrationVerdict
import com.example.engine.ModelSelectionEngine
import com.example.engine.RailwayMasterIntegrationBridge
import com.example.engine.RailwayTaskStatus
import com.example.network.RaniFlyBackendClient
import com.example.phone.DialerActionStatus
import com.example.phone.PhoneActionExecutor
import com.example.phone.WhatsAppDispatchStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RailwayMasterIntegrationTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun tokenRedactionAndHttpsValidationEnforced() {
        val raw = "Failed auth Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NSJ9.signature123 and ya29.a0AfH6SMC_secret and access_token=abcdef123456"
        val clean = RaniFlyBackendClient.redactSensitiveTokens(raw)
        assertFalse(clean.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(clean.contains("ya29.a0AfH6SMC_secret"))
        assertFalse(clean.contains("abcdef123456"))
        assertTrue(clean.contains("[REDACTED"))

        assertNull(RaniFlyBackendClient.validateHttpsBaseUrl("http://muhammad-azam-production.up.railway.app"))
        assertNull(RaniFlyBackendClient.validateHttpsBaseUrl("javascript:alert(1)"))
        assertNull(RaniFlyBackendClient.validateHttpsBaseUrl("https://127.0.0.1:8080"))
        assertNotNull(RaniFlyBackendClient.validateHttpsBaseUrl("https://muhammad-azam-production.up.railway.app/"))
    }

    @Test
    fun healthParserAcceptsLiveRailwayJsonAndRejectsHtmlOrStub() {
        val liveJson = JSONObject(
            """{"ok":true,"status":"healthy","service":"badi-rani-backend","version":"2.0.9","serverRole":"primary"}"""
        )
        val ok = RaniFlyBackendClient.parseHealthJson(liveJson, 200, 42L)
        assertTrue(ok.healthy)
        assertEquals("2.0.9", ok.version)

        val emptyJson = JSONObject("{}")
        val bad = RaniFlyBackendClient.parseHealthJson(emptyJson, 200, 12L)
        assertFalse(bad.healthy)
        assertEquals("NON_JSON_RESPONSE", bad.status)
    }

    @Test
    fun whatsappDraftNeverReportsSentAndCloudApiRequiresConfirmation() = runBlocking {
        val confirmGate = PhoneActionExecutor.prepareWhatsAppDraftVerified(
            context = context,
            recipientOrPhone = "+923001234567",
            message = "Salam Sir",
            userConfirmedOpen = false
        )
        assertEquals(WhatsAppDispatchStatus.CONFIRMATION_REQUIRED, confirmGate.status)
        assertFalse(confirmGate.actuallySentVerified)

        val notInstalled = PhoneActionExecutor.prepareWhatsAppDraftVerified(
            context = context,
            recipientOrPhone = "+923001234567",
            message = "Salam Sir",
            userConfirmedOpen = true
        )
        assertEquals(WhatsAppDispatchStatus.NOT_INSTALLED, notInstalled.status)
        assertFalse(notInstalled.actuallySentVerified)

        val blockedCloud = RaniFlyBackendClient.sendWhatsAppViaCloudApi(
            baseUrl = RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL,
            bearerToken = null,
            toPhone = "+923001234567",
            message = "Test",
            userConfirmed = false
        )
        assertTrue(blockedCloud is RaniFlyBackendClient.BackendApiResult.Failure)
    }

    @Test
    fun safeBrowserValidatorBlocksUnsafeSchemes() {
        val js = PhoneActionExecutor.openSupportedWebUrl(context, "javascript:alert(1)")
        assertFalse(js.success)
        val file = PhoneActionExecutor.openSupportedWebUrl(context, "file:///etc/passwd")
        assertFalse(file.success)
        val data = PhoneActionExecutor.openSupportedWebUrl(context, "data:text/html,<h1>x</h1>")
        assertFalse(data.success)
    }

    @Test
    fun gmailSendGuardRequiresUserAuthorizationAndValidEmail() = runBlocking {
        val noAuth = RaniFlyBackendClient.sendGmailAuthorized(
            baseUrl = RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL,
            bearerToken = null,
            toEmail = "azamali42127@gmail.com",
            subject = "Test",
            bodyText = "Hello",
            userConfirmed = false
        )
        assertTrue(noAuth is RaniFlyBackendClient.BackendApiResult.Failure)

        val badEmail = RaniFlyBackendClient.sendGmailAuthorized(
            baseUrl = RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL,
            bearerToken = null,
            toEmail = "not-an-email",
            subject = "Test",
            bodyText = "Hello",
            userConfirmed = true
        )
        assertTrue(badEmail is RaniFlyBackendClient.BackendApiResult.Failure)
    }

    @Test
    fun dialerRequestsContactsPermissionForNamedTargetWithoutCrashing() {
        val (status, result) = PhoneActionExecutor.executePhoneCallDetailed(
            context = context,
            target = "Mom",
            userConfirmedDirectCall = true
        )
        assertEquals(DialerActionStatus.CONTACT_PERMISSION_MISSING, status)
        assertFalse(result.success)
        assertTrue(result.statusHindi.contains("READ_CONTACTS"))
    }

    @Test
    fun taskTrackerRetriesTransientFailureAndNeverLeavesPendingOnTimeout() = runBlocking {
        val bridge = RailwayMasterIntegrationBridge(context)

        var calls = 0
        val recovered = bridge.executeTrackedTask(
            title = "Retry check",
            target = "railway",
            maxAttempts = 2,
            timeoutMs = 2_000L,
            retryDelayMs = 10L
        ) {
            calls += 1
            if (calls == 1) false to "Temporary 503" else true to "Recovered on attempt 2"
        }
        assertEquals(RailwayTaskStatus.COMPLETED, recovered.status)
        assertEquals(2, recovered.attempts)
        assertTrue(recovered.taskId.startsWith("tsk_"))

        val timedOut = bridge.executeTrackedTask(
            title = "Timeout check",
            target = "railway",
            maxAttempts = 1,
            timeoutMs = 500L,
            retryDelayMs = 10L
        ) {
            delay(2_000L)
            true to "Too late"
        }
        assertEquals(RailwayTaskStatus.FAILED, timedOut.status)
        assertTrue(timedOut.detail.contains("Timed out"))
    }

    @Test
    fun memorySyncHandles401And200Truthfully() = runBlocking {
        val authBridge = RailwayMasterIntegrationBridge(
            context = context,
            memoryStatusChecker = { _, _ ->
                RaniFlyBackendClient.BackendApiResult.Failure("SESSION_EXPIRED", httpCode = 401)
            },
            memoryLtmChecker = { _, _ ->
                RaniFlyBackendClient.BackendApiResult.Failure("SESSION_EXPIRED", httpCode = 401)
            }
        )
        val needAuth = authBridge.syncSharedMemoryWithRailway()
        assertEquals(IntegrationVerdict.NEEDS_AUTH, needAuth.verdict)

        val okBridge = RailwayMasterIntegrationBridge(
            context = context,
            memoryStatusChecker = { _, _ ->
                RaniFlyBackendClient.BackendApiResult.Failure("HTTP 404", httpCode = 404)
            },
            memoryLtmChecker = { _, _ ->
                val payload = JSONObject().put("memories", JSONArray().put(JSONObject().put("content", "Sir prefers Urdu")))
                RaniFlyBackendClient.BackendApiResult.Success(payload, 200, 35L)
            }
        )
        val synced = okBridge.syncSharedMemoryWithRailway()
        assertEquals(IntegrationVerdict.PASS, synced.verdict)
        assertEquals(1, okBridge.state.value.remoteLtmCount)
    }

    @Test
    fun full14EngineDiagnosticReturnsAll14EnginesWithHonestVerdicts() = runBlocking {
        val bridge = RailwayMasterIntegrationBridge(
            context = context,
            healthChecker = { _ ->
                RaniFlyBackendClient.BackendApiResult.Success(
                    RaniFlyBackendClient.BackendHealthResponse(
                        healthy = true,
                        status = "healthy",
                        version = "2.0.9",
                        serverTime = "2027-01-01T00:00:00Z",
                        httpCode = 200,
                        latencyMs = 80L
                    ),
                    httpCode = 200,
                    latencyMs = 80L
                )
            },
            authMeChecker = { _, _ -> RaniFlyBackendClient.BackendApiResult.Failure("Auth required", httpCode = 401) },
            memoryStatusChecker = { _, _ -> RaniFlyBackendClient.BackendApiResult.Failure("Auth required", httpCode = 401) },
            memoryLtmChecker = { _, _ -> RaniFlyBackendClient.BackendApiResult.Failure("Auth required", httpCode = 401) },
            gmailStatusChecker = { _, _ -> RaniFlyBackendClient.BackendApiResult.Failure("Not found", httpCode = 404) },
            whatsappCloudChecker = { _, _ -> RaniFlyBackendClient.BackendApiResult.Failure("Not found", httpCode = 404) }
        )
        val ui = bridge.runAll14EngineDiagnostics(
            modelSelectionEngine = ModelSelectionEngine(
                textModelsProvider = { listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen") },
                liveModelsProvider = { listOf("gemini-3.1-flash-live-preview") }
            ),
            toolCount = 30,
            agentCount = 19
        )
        assertEquals(14, ui.engines.size)
        val byIdx = ui.engines.associateBy { it.index }
        assertEquals(IntegrationVerdict.PASS, byIdx[1]?.verdict)
        assertEquals(IntegrationVerdict.NEEDS_AUTH, byIdx[2]?.verdict)
        assertEquals(IntegrationVerdict.PASS, byIdx[3]?.verdict)
        assertEquals(IntegrationVerdict.NEEDS_BACKEND_ROUTE, byIdx[7]?.verdict)
        assertEquals(IntegrationVerdict.NEEDS_AUTH, byIdx[10]?.verdict)
        assertEquals(IntegrationVerdict.PASS, byIdx[11]?.verdict)
        assertEquals(IntegrationVerdict.PASS, byIdx[13]?.verdict)
        assertEquals(IntegrationVerdict.PASS, byIdx[14]?.verdict)
    }

    @Test
    fun liveV209ResponseShapesAreHandledTruthfully() = runBlocking {
        val bridge = RailwayMasterIntegrationBridge(
            context = context,
            healthChecker = { _ ->
                RaniFlyBackendClient.BackendApiResult.Success(
                    RaniFlyBackendClient.BackendHealthResponse(
                        healthy = true,
                        status = "healthy",
                        version = "2.0.9",
                        serverTime = "2027-01-01T00:00:00Z",
                        httpCode = 200,
                        latencyMs = 55L
                    ),
                    httpCode = 200,
                    latencyMs = 55L
                )
            },
            authMeChecker = { _, _ ->
                RaniFlyBackendClient.BackendApiResult.Success(
                    JSONObject("""{"user":{"id":"gst_test","isGuest":true}}"""),
                    httpCode = 200,
                    latencyMs = 40L
                )
            },
            memoryStatusChecker = { _, _ ->
                RaniFlyBackendClient.BackendApiResult.Failure("HTTP 404", httpCode = 404)
            },
            memoryLtmChecker = { _, _ ->
                RaniFlyBackendClient.BackendApiResult.Success(
                    JSONObject("""{"enabled":true,"memories":[{"id":"m1"}]}"""),
                    httpCode = 200,
                    latencyMs = 45L
                )
            },
            gmailStatusChecker = { _, _ ->
                RaniFlyBackendClient.BackendApiResult.Failure(
                    "Please sign in with Google to read your Gmail inbox.",
                    httpCode = 401
                )
            },
            whatsappCloudChecker = { _, _ ->
                RaniFlyBackendClient.BackendApiResult.Success(
                    JSONObject("""{"logs":[]}"""),
                    httpCode = 200,
                    latencyMs = 30L
                )
            }
        )
        val ui = bridge.runAll14EngineDiagnostics(
            modelSelectionEngine = ModelSelectionEngine(
                textModelsProvider = { listOf("gemini-3.5-flash-lite") },
                liveModelsProvider = { listOf("gemini-3.1-flash-live-preview") }
            ),
            toolCount = 30,
            agentCount = 19
        )
        val byIdx = ui.engines.associateBy { it.index }
        assertEquals(IntegrationVerdict.PASS, byIdx[1]?.verdict)
        assertEquals(IntegrationVerdict.PASS, byIdx[2]?.verdict)
        assertEquals(IntegrationVerdict.NEEDS_BACKEND_ROUTE, byIdx[5]?.verdict)
        assertTrue(byIdx[5]?.detail?.contains("/api/whatsapp/logs") == true)
        assertEquals(IntegrationVerdict.NEEDS_AUTH, byIdx[7]?.verdict)
        assertTrue(byIdx[7]?.detail?.contains("Google sign-in", ignoreCase = true) == true)
        assertEquals(IntegrationVerdict.PASS, byIdx[10]?.verdict)
        assertEquals(1, ui.remoteLtmCount)
    }

    @Test
    fun firebaseAuthExchangeParsesSessionTokenAndRejectsBlankOrHttp() = runBlocking {
        val blank = RaniFlyBackendClient.exchangeFirebaseIdToken(
            baseUrl = RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL,
            firebaseIdToken = "   "
        )
        assertTrue(blank is RaniFlyBackendClient.BackendApiResult.Failure)

        val httpBlocked = RaniFlyBackendClient.exchangeFirebaseIdToken(
            baseUrl = "http://muhammad-azam-production.up.railway.app",
            firebaseIdToken = "dummy_token"
        )
        assertTrue(httpBlocked is RaniFlyBackendClient.BackendApiResult.Failure)

        val parsed = RaniFlyBackendClient.parseAuthTokenResponse(
            JSONObject("""{"sessionToken":"sess_abc123","user":{"id":"u1","email":"azamali42127@gmail.com","name":"Azam Sir"}}"""),
            fallbackIdentifier = "azamali42127@gmail.com",
            fallbackProvider = "firebase_google"
        )
        assertNotNull(parsed)
        assertEquals("sess_abc123", parsed?.jwtToken)
        assertEquals("u1", parsed?.uid)
        assertEquals("azamali42127@gmail.com", parsed?.identifier)

        val parsedSnake = RaniFlyBackendClient.parseAuthTokenResponse(
            JSONObject("""{"data":{"session_token":"sess_xyz789"}}"""),
            fallbackIdentifier = "azamali42127@gmail.com",
            fallbackProvider = "firebase_google"
        )
        assertEquals("sess_xyz789", parsedSnake?.jwtToken)

        assertEquals("secret-quest-jv85f", com.example.auth.RaniAuthManager.TARGET_FIREBASE_PROJECT_ID)
        assertEquals(
            "https://secret-quest-jv85f.firebaseapp.com/auth",
            com.example.auth.RaniAuthManager.resolveFirebaseActionCodeUrl("secret-quest-jv85f")
        )
        assertEquals(
            "https://secret-quest-jv85f.firebaseapp.com/auth",
            com.example.auth.RaniAuthManager.resolveFirebaseActionCodeUrl("")
        )
    }

    @Test
    fun liveV209CollectiveMemoryEnginesAndCommandCentreParsersMatchProductionJson() {
        val collectiveJson = """
            {
              "checkedAt":"2027-01-02T05:31:32.454Z",
              "status":"done",
              "storage":{"mainDbFile":".data/rani_db.json","backupReady":true,"cloudFirestoreConnected":false},
              "pipeline":{"runsCount":8,"synchronized":true},
              "layers":[
                {"id":"long_term","metrics":{"totalMemories":5,"approvedMemories":3,"unresolvedConflicts":1}},
                {"id":"conversational","metrics":{"totalTurns":12}},
                {"id":"contextual","metrics":{"constraintsCount":3}},
                {"id":"reasoning_reflection","metrics":{"verifiedLessons":4,"totalLessons":6}}
              ]
            }
        """.trimIndent()
        val mem = RaniFlyBackendClient.parseRemoteMemorySnapshotJson(collectiveJson)
        assertNotNull(mem)
        assertEquals("HEALTHY", mem?.overall)
        assertEquals("server_local_json", mem?.storageDriver)
        assertTrue(mem?.persistent == true)
        assertEquals(3, mem?.ltmActive)
        assertEquals(2, mem?.ltmPending)
        assertEquals(1, mem?.openConflicts)
        assertEquals(12, mem?.turns)
        assertEquals(3, mem?.contexts)
        assertEquals(4, mem?.reflections)
        assertEquals(8, mem?.orchestrations)
        assertEquals("2027-01-02T05:31:32.454Z", mem?.timestamp)

        val registryJson = """
            {
              "counts":{"total":36,"active":4,"idle":0,"sleeping":32},
              "engines":[
                {"id":"security","name":"Security Manager","state":"active","lastStatus":"done","lastError":null,"wakeCount":2},
                {"id":"voice","name":"Voice Engine","state":"sleeping","lastStatus":"done","lastError":"timeout_err","wakeCount":5}
              ]
            }
        """.trimIndent()
        val reg = RaniFlyBackendClient.parseRemoteEnginesSnapshotJson(registryJson)
        assertNotNull(reg)
        assertEquals(2, reg?.totalEngines)
        assertEquals(listOf("security"), reg?.activeEngines)
        assertEquals(listOf("voice"), reg?.sleepingEngines)
        assertEquals(2, reg?.engines?.first { it.id == "security" }?.runs)
        assertEquals("done", reg?.engines?.first { it.id == "security" }?.lastSummary)
        assertEquals("timeout_err", reg?.engines?.first { it.id == "voice" }?.lastSummary)

        val commandCentreJson = """
            {
              "checkedAt":"2027-01-02T05:31:22.901Z",
              "version":"2.0.9",
              "fiveCoreTeam":[
                {"id":"listening","roleLabel":"Heard","state":"sleeping","lastMessage":null,"updatedAt":null},
                {"id":"command","roleLabel":"Working","state":"active","lastMessage":"Checking server","updatedAt":"2027-01-02T05:31:20.000Z"}
              ]
            }
        """.trimIndent()
        val team = RaniFlyBackendClient.parseRemoteTeamTalkSnapshotJson(commandCentreJson)
        assertNotNull(team)
        assertEquals("1 of 2 running", team?.countBadge)
        assertEquals(1, team?.runningCount)
        assertEquals(2, team?.totalCount)
        assertEquals(0, team?.failedCount)
        assertEquals(1, team?.messages?.size)
        assertEquals("command", team?.messages?.first()?.fromId)
        assertEquals("WORKING", team?.messages?.first()?.kind)
        assertEquals("Checking server", team?.messages?.first()?.text)
    }

    @Test
    fun appCheckDiagnosticsSummaryIncludesModeProjectWithoutLeakingSecrets() {
        val original = com.example.auth.AppCheckDiagnostics.status
        try {
            com.example.auth.AppCheckDiagnostics.status = com.example.auth.AppCheckInitStatus(
                mode = "DEBUG",
                projectId = "secret-quest-jv85f",
                hasIntentDebugSecret = false,
                initError = null
            )
            val summary = com.example.auth.AppCheckDiagnostics.formatSummary()
            assertEquals(
                "project=secret-quest-jv85f, appCheckMode=DEBUG, intentDebugSecret=false",
                summary
            )
            com.example.auth.AppCheckDiagnostics.status = com.example.auth.AppCheckInitStatus(
                mode = "MISSING_SITE_KEY",
                projectId = "",
                hasIntentDebugSecret = false,
                initError = "recaptcha_site_key is blank"
            )
            assertEquals(
                "project=unknown, appCheckMode=MISSING_SITE_KEY, intentDebugSecret=false, initError=recaptcha_site_key is blank",
                com.example.auth.AppCheckDiagnostics.formatSummary()
            )
        } finally {
            com.example.auth.AppCheckDiagnostics.status = original
        }
    }
}


