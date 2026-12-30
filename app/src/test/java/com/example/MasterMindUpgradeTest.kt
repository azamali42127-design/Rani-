package com.example

import androidx.compose.ui.text.style.TextDirection
import com.example.data.AutomationTaskEntity
import com.example.engine.AuditItemStatus
import com.example.engine.AutonomousAutomationEngine
import com.example.engine.MasterMindController
import com.example.engine.ThreeServerHealth
import com.example.engine.ThreeServerNode
import com.example.engine.ThreeServerRole
import com.example.engine.ThreeServerState
import com.example.phone.PhoneActionExecutor
import com.example.ui.UrduRtlUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterMindUpgradeTest {

    @Test
    fun urduRtlUtilsDetectsUrduAndSetsRtlDirection() {
        assertTrue(UrduRtlUtils.containsUrduScript("میرا سرور چیک کریں"))
        assertEquals(TextDirection.ContentOrRtl, UrduRtlUtils.resolveTextDirection("السلام علیکم سر"))
        assertFalse(UrduRtlUtils.containsUrduScript("Check server health"))
        assertEquals(TextDirection.Content, UrduRtlUtils.resolveTextDirection("Check server health"))
        assertTrue(UrduRtlUtils.isRtlLanguageName("Urdu"))
        assertFalse(UrduRtlUtils.isRtlLanguageName("English"))
    }

    @Test
    fun findStuckTasksFlagsOnlyStaleInactivePendingOrRunningTasks() {
        val now = 1_000_000L
        val old = now - (15 * 60_000L)
        val fresh = now - (1 * 60_000L)
        val tasks = listOf(
            AutomationTaskEntity(id = 1, title = "Stuck Pending", goalPrompt = "a", status = "PENDING", createdAt = old, updatedAt = old),
            AutomationTaskEntity(id = 2, title = "Active Running", goalPrompt = "b", status = "RUNNING", createdAt = old, updatedAt = old),
            AutomationTaskEntity(id = 3, title = "Fresh Pending", goalPrompt = "c", status = "PENDING", createdAt = fresh, updatedAt = fresh),
            AutomationTaskEntity(id = 4, title = "Completed Old", goalPrompt = "d", status = "COMPLETED", createdAt = old, updatedAt = old)
        )
        val stuck = AutonomousAutomationEngine.findStuckTasks(tasks, activeTaskId = 2L, nowMs = now)
        assertEquals(listOf(1L), stuck.map { it.id })
    }

    @Test
    fun emailSanitizerAcceptsValidAddressesAndBlocksInjection() {
        assertEquals("azamali42127@gmail.com", PhoneActionExecutor.sanitizeEmailRecipient("  azamali42127@gmail.com "))
        assertEquals("", PhoneActionExecutor.sanitizeEmailRecipient("bad email"))
        assertEquals("", PhoneActionExecutor.sanitizeEmailRecipient("a@b.com?bcc=evil@x.com"))
    }

    @Test
    fun masterMindDelegationFallsBackLocallyAndGatesBigActions() {
        val offlineDecision = MasterMindController.delegateToBestEngine(
            prompt = "send money 5000",
            onlineServers = emptyList()
        )
        assertEquals("FALLBACK_LOCAL", offlineDecision.routingMode)
        assertTrue(offlineDecision.requiresOwnerApproval)

        val onlineNode = ThreeServerNode(
            id = "s1",
            role = ThreeServerRole.BIG_RANI_MAIN,
            url = "https://muhammad-azam-production.up.railway.app",
            health = ThreeServerHealth.ONLINE,
            supportedCapabilities = emptySet()
        )
        val remoteDecision = MasterMindController.delegateToBestEngine(
            prompt = "Check my server status",
            onlineServers = listOf(onlineNode)
        )
        assertEquals("REMOTE_PRIMARY", remoteDecision.routingMode)
        assertFalse(remoteDecision.requiresOwnerApproval)
    }

    @Test
    fun masterMindAuditStaysHonestAboutUnconfiguredItems() {
        val audit = MasterMindController.buildAuditSnapshot(
            threeServerState = ThreeServerState(),
            stuckTasksCount = 1,
            micGranted = true,
            cameraGranted = false,
            locationGranted = true,
            notificationsGranted = true
        )
        assertTrue(audit.totalEngineEnums >= 23)
        assertEquals(6, audit.totalCreatorAgents)
        assertEquals(0, audit.onlineServersCount)
        assertEquals(1, audit.stuckTasksCount)
        assertEquals(
            AuditItemStatus.NOT_CONFIGURED,
            audit.entries.first { it.id == "webrtc_media_failover" }.status
        )
        assertEquals(
            AuditItemStatus.NEEDS_CREDENTIALS_OR_PERMISSION,
            audit.entries.first { it.id == "android_permissions" }.status
        )
    }
}
