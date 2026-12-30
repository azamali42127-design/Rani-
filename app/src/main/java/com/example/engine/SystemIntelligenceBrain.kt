package com.example.engine

import com.example.network.RaniFlyBackendClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class ManagedServerStatus(val label: String) {
    ONLINE("ONLINE"),
    OFFLINE("OFFLINE"),
    NOT_CHECKED("NOT CHECKED"),
    NOT_CONFIGURED("NOT CONFIGURED"),
    AUTH_ERROR("AUTH ERROR"),
    DEGRADED("DEGRADED")
}

enum class CommanderTaskState(val wire: String) {
    COMPLETED("COMPLETED"),
    RUNNING("RUNNING"),
    WAITING_FOR_SERVER("WAITING_FOR_SERVER"),
    WAITING_FOR_PERMISSION("WAITING_FOR_PERMISSION"),
    WAITING_FOR_CONFIGURATION("WAITING_FOR_CONFIGURATION"),
    FAILED("FAILED"),
    RECOVERING("RECOVERING")
}

data class ManagedServerNode(
    val id: String,
    val displayName: String,
    val roleLabel: String,
    val url: String,
    val isHttpEndpoint: Boolean = true,
    val status: ManagedServerStatus = if (url.isBlank()) ManagedServerStatus.NOT_CONFIGURED else ManagedServerStatus.NOT_CHECKED,
    val lastHttpCode: Int = 0,
    val lastLatencyMs: Long = 0L,
    val lastCheckedAtMs: Long = 0L,
    val lastError: String = "",
    val remoteEngineCount: Int = 0
)

data class IntelligenceRepairRecord(
    val id: String,
    val errorCode: String,
    val component: String,
    val rawError: String,
    val rootCause: String,
    val repairAction: String,
    val verificationResult: String,
    val verifiedSuccess: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ProactiveRecommendation(
    val id: String,
    val priority: Int,
    val title: String,
    val whatIsNeeded: String,
    val whyNeeded: String,
    val howItWorks: String,
    val affectedTarget: String,
    val permissionNeeded: String,
    val expectedBenefit: String,
    val implementationSteps: String,
    val testPlan: String,
    val needsApkRebuild: Boolean
)

data class SystemIntelligenceAlert(
    val id: String,
    val severity: String,
    val title: String,
    val component: String,
    val why: String,
    val actionTaken: String,
    val remainingStep: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class SystemIntelligenceState(
    val overallStatus: String = "NOT_CHECKED",
    val isProbing: Boolean = false,
    val appVersionLabel: String = "v1.22 (23)",
    val servers: List<ManagedServerNode> = SystemIntelligenceBrain.defaultSixServers(),
    val smallRaniAiEnginesCount: Int = 23,
    val creatorEnginesCount: Int = 6,
    val remoteSharedEnginesCount: Int = 0,
    val rdiStatus: String = "NOT_INSTALLED",
    val rFilterStatus: String = "NOT_INSTALLED",
    val masterMind138Status: String = "SPEC_MISSING",
    val roomAdminConnectorStatus: String = "PLACEHOLDER",
    val voiceBiometricModelStatus: String = "NOT_BUNDLED",
    val bigRaniStatus: String = "NOT_CHECKED",
    val smallRaniWorkerStatus: String = "NOT_CHECKED",
    val lastTaskState: CommanderTaskState? = null,
    val lastTaskSummary: String = "",
    val recentDiagnoses: List<EngineErrorAdvisor.HttpErrorDiagnosis> = emptyList(),
    val repairHistory: List<IntelligenceRepairRecord> = emptyList(),
    val recommendations: List<ProactiveRecommendation> = emptyList(),
    val updateProposals: List<String> = emptyList(),
    val lastProbeAtMs: Long = 0L,
    val lastBorrowNote: String = "No cross-server borrow executed yet."
)

/**
 * Central All-to-All Intelligence Brain coordinator.
 * Connects existing engines, 6-server registry, safe self-repair, error/repair memory,
 * truthful RDI/R-Filter status, proactive advisor, and smart update guidance.
 * Never fabricates green statuses or stores credentials/secrets.
 */
class SystemIntelligenceBrain(
    private val appVersionLabel: String = "v1.22 (23)",
    private val healthChecker: suspend (String) -> RaniFlyBackendClient.BackendApiResult<RaniFlyBackendClient.BackendHealthResponse> = { url ->
        RaniFlyBackendClient.checkHealth(url, RaniFlyBackendClient.DEFAULT_FAILOVER_TIMEOUT_MS)
    },
    private val registryFetcher: suspend (String) -> RaniFlyBackendClient.BackendApiResult<RaniFlyBackendClient.BackendRegistrySnapshot> = { url ->
        RaniFlyBackendClient.fetchEngineRegistry(url, RaniFlyBackendClient.DEFAULT_FAILOVER_TIMEOUT_MS)
    },
    private val borrowRunner: suspend (List<String>, String, String, String) -> RaniFlyBackendClient.BackendApiResult<RaniFlyBackendClient.BackendEngineRunResponse> = { urls, engine, prompt, taskId ->
        RaniFlyBackendClient.borrowRemoteEngineWithFailover(urls, engine, prompt, taskId)
    },
    private val onAlert: (SystemIntelligenceAlert) -> Unit = {}
) {
    private val _state = MutableStateFlow(
        SystemIntelligenceState(
            appVersionLabel = appVersionLabel,
            recommendations = buildInitialRecommendations(defaultSixServers())
        )
    )
    val state: StateFlow<SystemIntelligenceState> = _state.asStateFlow()

    private val completedTaskIds = linkedMapOf<String, String>()

    fun configureSixthServerUrl(rawUrl: String): Boolean {
        val valid = RaniFlyBackendClient.validateHttpsBaseUrl(rawUrl) ?: return false
        _state.update { cur ->
            val updated = cur.servers.map { node ->
                if (node.id == "server_slot_6") {
                    node.copy(url = valid, status = ManagedServerStatus.NOT_CHECKED, lastError = "")
                } else node
            }
            cur.copy(servers = updated, recommendations = buildInitialRecommendations(updated))
        }
        return true
    }

    suspend fun probeAllServers(): SystemIntelligenceState {
        if (_state.value.isProbing) return _state.value
        val previousStatuses = _state.value.servers.associate { it.id to it.status }
        _state.update { it.copy(isProbing = true) }

        val updatedNodes = mutableListOf<ManagedServerNode>()
        val diagnoses = mutableListOf<EngineErrorAdvisor.HttpErrorDiagnosis>()
        var remoteEnginesMax = 0
        var rdiReal = "NOT_INSTALLED"
        var rFilterReal = "NOT_INSTALLED"

        for (node in _state.value.servers) {
            if (!node.isHttpEndpoint) {
                // Firebase Auth/Firestore availability is handled by Google Sign-In state, not HTTP /api/health
                updatedNodes.add(node)
                continue
            }
            if (node.url.isBlank()) {
                updatedNodes.add(node.copy(status = ManagedServerStatus.NOT_CONFIGURED, lastError = "No URL configured"))
                continue
            }
            when (val res = healthChecker(node.url)) {
                is RaniFlyBackendClient.BackendApiResult.Success -> {
                    val h = res.data
                    val st = if (h.healthy) ManagedServerStatus.ONLINE else ManagedServerStatus.DEGRADED
                    var engineCount = node.remoteEngineCount
                    if (h.healthy) {
                        val reg = registryFetcher(node.url)
                        if (reg is RaniFlyBackendClient.BackendApiResult.Success) {
                            engineCount = reg.data.ecosystemTotalCount
                            remoteEnginesMax = maxOf(remoteEnginesMax, engineCount)
                            rdiReal = reg.data.rdiStatus
                            rFilterReal = reg.data.rFilterStatus
                        }
                    }
                    updatedNodes.add(
                        node.copy(
                            status = st,
                            lastHttpCode = res.httpCode,
                            lastLatencyMs = res.latencyMs,
                            lastCheckedAtMs = System.currentTimeMillis(),
                            lastError = if (h.healthy) "" else h.status,
                            remoteEngineCount = engineCount
                        )
                    )
                    if (previousStatuses[node.id] == ManagedServerStatus.OFFLINE && st == ManagedServerStatus.ONLINE) {
                        emitAlert(
                            severity = "INFO",
                            title = "${node.displayName} reconnected",
                            component = node.displayName,
                            why = "Health endpoint responded HTTP ${res.httpCode} (${res.latencyMs}ms).",
                            actionTaken = "Restored server to active routing pool.",
                            remainingStep = "No action needed."
                        )
                        appendRepairRecord(
                            errorCode = "RECONNECT",
                            component = node.displayName,
                            rawError = "Previously offline",
                            rootCause = "Temporary outage or cold start",
                            repairAction = "Re-probed /api/health and restored routing",
                            verificationResult = "Verified HTTP ${res.httpCode} ONLINE",
                            verifiedSuccess = true
                        )
                    }
                }
                is RaniFlyBackendClient.BackendApiResult.Failure -> {
                    val diag = EngineErrorAdvisor.diagnoseHttpFailure(res.httpCode, node.displayName, res.message)
                    diagnoses.add(diag)
                    val newStatus = if (res.httpCode == 401 || res.httpCode == 403) {
                        ManagedServerStatus.AUTH_ERROR
                    } else {
                        ManagedServerStatus.OFFLINE
                    }
                    updatedNodes.add(
                        node.copy(
                            status = newStatus,
                            lastHttpCode = res.httpCode,
                            lastLatencyMs = res.latencyMs,
                            lastCheckedAtMs = System.currentTimeMillis(),
                            lastError = "${diag.errorCode}: ${diag.actualErrorMessage}"
                        )
                    )
                    if (previousStatuses[node.id] != newStatus) {
                        emitAlert(
                            severity = if (res.httpCode in listOf(400, 401, 403, 500)) "HIGH" else "WARN",
                            title = "${node.displayName}: ${diag.errorCode}",
                            component = node.displayName,
                            why = diag.rootCause,
                            actionTaken = diag.repairAction,
                            remainingStep = diag.recommendedSolution
                        )
                    }
                }
            }
        }

        val onlineHttp = updatedNodes.count { it.isHttpEndpoint && it.status == ManagedServerStatus.ONLINE }
        val configuredHttp = updatedNodes.count { it.isHttpEndpoint && it.url.isNotBlank() }
        val bigStatus = updatedNodes.firstOrNull { it.id == "railway_big_rani" }?.status?.label ?: "NOT_CHECKED"
        val workerStatus = updatedNodes.firstOrNull { it.id == "cloudflare_worker_backup" }?.status?.label ?: "NOT_CHECKED"
        val overall = when {
            onlineHttp == 0 -> "OFFLINE"
            onlineHttp < configuredHttp -> "DEGRADED ($onlineHttp/$configuredHttp ONLINE)"
            else -> "HEALTHY ($onlineHttp/$configuredHttp ONLINE)"
        }
        val recs = buildInitialRecommendations(updatedNodes)
        val updates = buildUpdateProposals(updatedNodes, rdiReal, rFilterReal)

        val next = _state.value.copy(
            overallStatus = overall,
            isProbing = false,
            servers = updatedNodes,
            remoteSharedEnginesCount = remoteEnginesMax,
            rdiStatus = rdiReal,
            rFilterStatus = rFilterReal,
            bigRaniStatus = bigStatus,
            smallRaniWorkerStatus = workerStatus,
            recentDiagnoses = (diagnoses + _state.value.recentDiagnoses).take(20),
            recommendations = recs,
            updateProposals = updates,
            lastProbeAtMs = System.currentTimeMillis()
        )
        _state.value = next
        return next
    }

    /**
     * Executes an idempotent remote engine borrow across healthy compatible HTTP servers.
     * Prevents duplicate execution via taskId and never claims success without a real 2xx reply.
     */
    suspend fun borrowEngineSafely(
        engineId: String,
        prompt: String,
        taskId: String = "task_${UUID.randomUUID().toString().take(8)}"
    ): Pair<CommanderTaskState, String> {
        completedTaskIds[taskId]?.let { cached ->
            return CommanderTaskState.COMPLETED to "[Duplicate prevented for $taskId] $cached"
        }
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return CommanderTaskState.FAILED to "Task prompt cannot be empty."
        }
        _state.update { it.copy(lastTaskState = CommanderTaskState.RUNNING, lastTaskSummary = "Checking servers for $engineId...") }

        val candidateUrls = _state.value.servers
            .filter { it.isHttpEndpoint && it.url.isNotBlank() && it.status != ManagedServerStatus.AUTH_ERROR }
            .sortedBy { if (it.status == ManagedServerStatus.ONLINE) 0 else 1 }
            .map { it.url }

        if (candidateUrls.isEmpty()) {
            _state.update {
                it.copy(
                    lastTaskState = CommanderTaskState.WAITING_FOR_CONFIGURATION,
                    lastTaskSummary = "No configured HTTPS servers available for $engineId."
                )
            }
            return CommanderTaskState.WAITING_FOR_CONFIGURATION to "No configured HTTPS server available for borrowing."
        }

        return when (val res = borrowRunner(candidateUrls, engineId, cleanPrompt, taskId)) {
            is RaniFlyBackendClient.BackendApiResult.Success -> {
                val data = res.data
                if (data.requiresApproval) {
                    val msg = "Approval required before running big action: ${data.approvalReason}"
                    emitAlert("HIGH", "Owner Permission Required", engineId, data.approvalReason, "Paused task safely", "Confirm or cancel in Rani.")
                    _state.update { it.copy(lastTaskState = CommanderTaskState.WAITING_FOR_PERMISSION, lastTaskSummary = msg, lastBorrowNote = msg) }
                    CommanderTaskState.WAITING_FOR_PERMISSION to msg
                } else {
                    val failoverText = if (data.usedFailover) " via backup failover" else ""
                    val msg = "[${data.servedByBaseUrl}$failoverText] ${data.answerText}"
                    completedTaskIds[taskId] = msg
                    if (data.usedFailover) {
                        appendRepairRecord(
                            errorCode = "FAILOVER",
                            component = engineId,
                            rawError = "Primary server unavailable",
                            rootCause = "Primary unreachable or unhealthy",
                            repairAction = "Automatically borrowed $engineId from ${data.servedByBaseUrl}",
                            verificationResult = "Verified HTTP ${res.httpCode}",
                            verifiedSuccess = true
                        )
                        emitAlert("WARN", "Automatic Failover Active", engineId, "Primary did not respond.", "Executed via ${data.servedByBaseUrl}", "Check primary server logs.")
                    }
                    _state.update { it.copy(lastTaskState = CommanderTaskState.COMPLETED, lastTaskSummary = msg, lastBorrowNote = msg) }
                    CommanderTaskState.COMPLETED to msg
                }
            }
            is RaniFlyBackendClient.BackendApiResult.Failure -> {
                val diag = EngineErrorAdvisor.diagnoseHttpFailure(res.httpCode, engineId, res.message)
                val priorFix = findPreviousRepairFor(diag.errorCode, engineId)
                val hint = priorFix?.let { " | Past verified fix: ${it.repairAction}" }.orEmpty()
                val msg = "${diag.errorCode}: ${diag.actualErrorMessage} — ${diag.recommendedSolution}$hint"
                appendRepairRecord(
                    errorCode = diag.errorCode,
                    component = diag.affectedComponent,
                    rawError = diag.actualErrorMessage,
                    rootCause = diag.rootCause,
                    repairAction = diag.repairAction,
                    verificationResult = "FAILED (no server succeeded)",
                    verifiedSuccess = false
                )
                emitAlert("HIGH", "${diag.errorCode} on $engineId", engineId, diag.rootCause, diag.repairAction, diag.recommendedSolution)
                val taskState = if (res.isNetworkOrTimeout) CommanderTaskState.WAITING_FOR_SERVER else CommanderTaskState.FAILED
                _state.update {
                    it.copy(
                        lastTaskState = taskState,
                        lastTaskSummary = msg,
                        lastBorrowNote = msg,
                        recentDiagnoses = (listOf(diag) + it.recentDiagnoses).take(20)
                    )
                }
                taskState to msg
            }
        }
    }

    fun findPreviousRepairFor(errorCode: String, component: String): IntelligenceRepairRecord? {
        return _state.value.repairHistory.firstOrNull {
            it.verifiedSuccess &&
                (it.errorCode.equals(errorCode, ignoreCase = true) ||
                    it.component.equals(component, ignoreCase = true))
        }
    }

    fun updateFirebaseAuthStatus(isSignedIn: Boolean, email: String?) {
        _state.update { cur ->
            val updated = cur.servers.map { node ->
                if (node.id == "firebase_cloud") {
                    node.copy(
                        status = if (isSignedIn) ManagedServerStatus.ONLINE else ManagedServerStatus.AUTH_ERROR,
                        lastError = if (isSignedIn) "" else "Google Sign-In required for Firestore rani_tasks",
                        lastCheckedAtMs = System.currentTimeMillis()
                    )
                } else node
            }
            cur.copy(servers = updated)
        }
    }

    fun buildUpdateSummaryReport(): String {
        val st = _state.value
        return buildString {
            appendLine("Rani Siyani Smart Update Report (${st.appVersionLabel}):")
            st.updateProposals.forEachIndexed { idx, line ->
                appendLine("${idx + 1}. $line")
            }
            appendLine("Note: Proposed updates are NOT deployed automatically. Approve before modifying code or rebuilding APK.")
        }.trim()
    }

    private fun appendRepairRecord(
        errorCode: String,
        component: String,
        rawError: String,
        rootCause: String,
        repairAction: String,
        verificationResult: String,
        verifiedSuccess: Boolean
    ) {
        val rec = IntelligenceRepairRecord(
            id = "rep_${UUID.randomUUID().toString().take(8)}",
            errorCode = errorCode,
            component = component,
            rawError = rawError.replace(Regex("Bearer\\s+\\S+", RegexOption.IGNORE_CASE), "Bearer [REDACTED]").take(240),
            rootCause = rootCause,
            repairAction = repairAction,
            verificationResult = verificationResult,
            verifiedSuccess = verifiedSuccess
        )
        _state.update { it.copy(repairHistory = (listOf(rec) + it.repairHistory).take(30)) }
    }

    private fun emitAlert(
        severity: String,
        title: String,
        component: String,
        why: String,
        actionTaken: String,
        remainingStep: String
    ) {
        onAlert(
            SystemIntelligenceAlert(
                id = "ialert_${UUID.randomUUID().toString().take(8)}",
                severity = severity,
                title = title,
                component = component,
                why = why,
                actionTaken = actionTaken,
                remainingStep = remainingStep
            )
        )
    }

    companion object {
        fun defaultSixServers(): List<ManagedServerNode> = listOf(
            ManagedServerNode(
                id = "railway_big_rani",
                displayName = "1. Railway (Big Rani)",
                roleLabel = "Primary Node.js Server",
                url = RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL
            ),
            ManagedServerNode(
                id = "cloudflare_worker_backup",
                displayName = "2. Cloudflare Worker",
                roleLabel = "Chhoti Rani Backup",
                url = RaniFlyBackendClient.DEFAULT_SECONDARY_BACKEND_BASE_URL
            ),
            ManagedServerNode(
                id = "fly_io_legacy",
                displayName = "3. Fly.io",
                roleLabel = "Secondary Legacy Server",
                url = RaniFlyBackendClient.LEGACY_FLY_BACKEND_BASE_URL
            ),
            ManagedServerNode(
                id = "render_backup",
                displayName = "4. Render Blueprint",
                roleLabel = "Backup Web Service",
                url = RaniFlyBackendClient.RENDER_BACKUP_BACKEND_BASE_URL
            ),
            ManagedServerNode(
                id = "firebase_cloud",
                displayName = "5. Firebase Cloud",
                roleLabel = "Auth / Firestore rani_tasks",
                url = "firebase://rani_tasks",
                isHttpEndpoint = false,
                status = ManagedServerStatus.NOT_CHECKED
            ),
            ManagedServerNode(
                id = "server_slot_6",
                displayName = "6. Extra Server Slot",
                roleLabel = "Not Configured Yet",
                url = "",
                status = ManagedServerStatus.NOT_CONFIGURED
            )
        )

        private fun buildInitialRecommendations(servers: List<ManagedServerNode>): List<ProactiveRecommendation> {
            val list = mutableListOf<ProactiveRecommendation>()
            list.add(
                ProactiveRecommendation(
                    id = "rec_master_mind_138",
                    priority = 1,
                    title = "Upload Big Rani Master Mind 138 Spec",
                    whatIsNeeded = "The original 138-capability list from Big Rani.",
                    whyNeeded = "No 138-item spec file exists in this workspace, so gaps cannot be audited honestly yet.",
                    howItWorks = "Map every item against the 23 Small Rani engines, 6 Creators, and backend routes.",
                    affectedTarget = "Project documentation / Master Mind audit",
                    permissionNeeded = "Owner provides the spec file/text",
                    expectedBenefit = "Accurate zero-duplication integration roadmap.",
                    implementationSteps = "Share the 138 list -> classify into 8 statuses -> wire only missing modules.",
                    testPlan = "Checklist verification of all 138 entries.",
                    needsApkRebuild = false
                )
            )
            if (servers.any { it.id == "cloudflare_worker_backup" && it.status != ManagedServerStatus.ONLINE }) {
                list.add(
                    ProactiveRecommendation(
                        id = "rec_cf_deploy",
                        priority = 2,
                        title = "Deploy Cloudflare Worker + Secrets",
                        whatIsNeeded = "Paste server/worker.js and configure 5 Variables/Secrets on Cloudflare.",
                        whyNeeded = "Cloudflare Worker serves as Chhoti Rani backup when Railway is down or sleeping.",
                        howItWorks = "GET / checks Railway live; /api/chat and /api/borrow/run fall back to Gemini.",
                        affectedTarget = "server/worker.js (rainazam.azamali42127.workers.dev)",
                        permissionNeeded = "Owner Cloudflare dashboard access",
                        expectedBenefit = "Verified dual-server failover without losing requests.",
                        implementationSteps = "Deploy worker.js -> set SECONDARY_BACKEND_URL, SECONDARY_BACKEND_TOKEN, GEMINI_API_KEY, JWT_SECRET, OTP_PEPPER.",
                        testPlan = "Open worker URL and verify HEALTHY + Big Rani ONLINE.",
                        needsApkRebuild = false
                    )
                )
            }
            list.add(
                ProactiveRecommendation(
                    id = "rec_rdi_rfilter",
                    priority = 3,
                    title = "Add Real RDI & R-Filter Specifications",
                    whatIsNeeded = "Source code or exact rules for RDI and R-Filter.",
                    whyNeeded = "Neither module exists in this repo; dashboard honestly marks both NOT_INSTALLED.",
                    howItWorks = "Once supplied, plug into SystemIntelligenceBrain & EngineErrorDiagnostics.",
                    affectedTarget = "SystemIntelligenceBrain.kt & server registry",
                    permissionNeeded = "Owner approval & spec",
                    expectedBenefit = "Complete ecosystem visibility with zero fake statuses.",
                    implementationSteps = "Inspect real specs -> implement modules -> run unit & integration tests.",
                    testPlan = "Verify dashboard flips from NOT_INSTALLED to verified health.",
                    needsApkRebuild = true
                )
            )
            if (servers.any { it.id == "server_slot_6" && it.url.isBlank() }) {
                list.add(
                    ProactiveRecommendation(
                        id = "rec_slot_6",
                        priority = 4,
                        title = "Configure 6th Server URL (Optional)",
                        whatIsNeeded = "Public HTTPS URL of your 6th server.",
                        whyNeeded = "Only 4 HTTP server URLs + Firebase are present in this repository.",
                        howItWorks = "Add it to the registry slot so health monitoring & borrowing include all 6 servers.",
                        affectedTarget = "SystemIntelligenceBrain.configureSixthServerUrl()",
                        permissionNeeded = "Owner provides HTTPS URL",
                        expectedBenefit = "Full 6-server live visibility.",
                        implementationSteps = "Enter HTTPS URL -> tap Check All 6 Servers.",
                        testPlan = "Confirm real HTTP status code and latency appear.",
                        needsApkRebuild = false
                    )
                )
            }
            return list
        }

        private fun buildUpdateProposals(
            servers: List<ManagedServerNode>,
            rdiStatus: String,
            rFilterStatus: String
        ): List<String> = buildList {
            add("Install server/node_modules on Node host so @google/adk and @langchain/langgraph tests pass (no APK rebuild needed).")
            add("Deploy updated server/server.js (adds /api/chat, /api/registry, /api/borrow/run, /api/diagnostics/summary) to Railway (no APK rebuild needed).")
            add("Deploy updated server/worker.js (28-engine registry + /api/borrow/run) to Cloudflare Workers (no APK rebuild needed).")
            if (rdiStatus == "NOT_INSTALLED" || rFilterStatus == "NOT_INSTALLED") {
                add("Supply real RDI & R-Filter specs before integrating them (APK rebuild required after implementation).")
            }
            if (servers.any { it.id == "server_slot_6" && it.url.isBlank() }) {
                add("Add 6th server HTTPS URL in dashboard when available (no APK rebuild needed).")
            }
        }
    }
}
