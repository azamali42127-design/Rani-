package com.example

import com.example.data.CollectiveMemoryDao
import com.example.data.CollectiveMemoryEntity
import com.example.data.CollectiveOrchestrationLogEntity
import com.example.data.MemoryConflictEntity
import com.example.engine.CollectiveMemoryEngine
import com.example.engine.DiagnosticHealthState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectiveMemoryTest {

    private class InMemoryCollectiveDao : CollectiveMemoryDao {
        private var nextMemId = 1L
        private var nextConflictId = 1L
        private var nextLogId = 1L
        val memories = mutableListOf<CollectiveMemoryEntity>()
        val conflicts = MutableStateFlow<List<MemoryConflictEntity>>(emptyList())
        val logs = mutableListOf<CollectiveOrchestrationLogEntity>()

        override suspend fun getByLayer(layer: String, limit: Int) =
            memories.filter { it.layer == layer && it.status != "SUPERSEDED" }
                .sortedWith(compareByDescending<CollectiveMemoryEntity> { it.priorityScore }.thenByDescending { it.updatedAt })
                .take(limit)

        override suspend fun getApprovedLongTerm(limit: Int) =
            memories.filter { it.layer == "LONG_TERM" && it.status == "ACTIVE" && it.approvedByOwner }
                .sortedWith(compareByDescending<CollectiveMemoryEntity> { it.priorityScore }.thenByDescending { it.updatedAt })
                .take(limit)

        override suspend fun findActiveLongTermByKey(memoryKey: String) =
            memories.filter { it.layer == "LONG_TERM" && it.memoryKey == memoryKey && it.status == "ACTIVE" }
                .maxByOrNull { it.updatedAt }

        override suspend fun findByHash(hash: String) =
            memories.firstOrNull { it.contentHash == hash && it.status != "SUPERSEDED" }

        override suspend fun getRecentTurns(sessionScope: String, limit: Int) =
            memories.filter { it.layer == "CONVERSATIONAL" && it.sessionScope == sessionScope }
                .sortedByDescending { it.updatedAt }
                .take(limit)

        override suspend fun getContextForSession(sessionScope: String) =
            memories.filter { it.layer == "CONTEXTUAL" && it.sessionScope == sessionScope && it.status == "ACTIVE" }
                .maxByOrNull { it.updatedAt }

        override suspend fun getRecentReflections(limit: Int) =
            memories.filter { it.layer == "REFLECTION" && it.status != "SUPERSEDED" }
                .sortedByDescending { it.updatedAt }
                .take(limit)

        override suspend fun countByLayer(layer: String) =
            memories.count { it.layer == layer && it.status != "SUPERSEDED" }

        override suspend fun countApprovedLongTerm() =
            memories.count { it.layer == "LONG_TERM" && it.status == "ACTIVE" && it.approvedByOwner }

        override suspend fun countPendingLongTerm() =
            memories.count { it.layer == "LONG_TERM" && it.status == "PENDING_APPROVAL" }

        override suspend fun insertMemory(entity: CollectiveMemoryEntity): Long {
            val id = if (entity.id > 0L) entity.id else nextMemId++
            memories.removeAll { it.id == id }
            memories.add(entity.copy(id = id))
            return id
        }

        override suspend fun updateMemoryStatus(id: Long, status: String, approved: Boolean, updatedAt: Long) {
            val idx = memories.indexOfFirst { it.id == id }
            if (idx >= 0) {
                memories[idx] = memories[idx].copy(status = status, approvedByOwner = approved, updatedAt = updatedAt)
            }
        }

        override suspend fun supersedeContextsForSession(sessionScope: String, updatedAt: Long) {
            memories.forEachIndexed { idx, m ->
                if (m.layer == "CONTEXTUAL" && m.sessionScope == sessionScope && m.status == "ACTIVE") {
                    memories[idx] = m.copy(status = "SUPERSEDED", updatedAt = updatedAt)
                }
            }
        }

        override suspend fun deleteSuperseded(): Int {
            val before = memories.size
            memories.removeAll { it.status == "SUPERSEDED" }
            return before - memories.size
        }

        override suspend fun deleteMemoryById(id: Long) {
            memories.removeAll { it.id == id }
        }

        override suspend fun pruneOldConversationalTurns(): Int {
            val conv = memories.filter { it.layer == "CONVERSATIONAL" }.sortedByDescending { it.updatedAt }
            val toDrop = conv.drop(200).map { it.id }.toSet()
            memories.removeAll { it.id in toDrop }
            return toDrop.size
        }

        override suspend fun insertConflict(conflict: MemoryConflictEntity): Long {
            val id = if (conflict.id > 0L) conflict.id else nextConflictId++
            conflicts.value = conflicts.value + conflict.copy(id = id)
            return id
        }

        override suspend fun getOpenConflicts() =
            conflicts.value.filter { it.resolutionStatus == "OPEN" }.sortedByDescending { it.createdAt }

        override fun observeOpenConflicts(): Flow<List<MemoryConflictEntity>> =
            conflicts.map { list -> list.filter { it.resolutionStatus == "OPEN" } }

        override suspend fun getConflictById(id: Long) = conflicts.value.firstOrNull { it.id == id }

        override suspend fun resolveConflict(id: Long, resolution: String, resolvedAt: Long) {
            conflicts.value = conflicts.value.map {
                if (it.id == id) it.copy(resolutionStatus = resolution, resolvedAt = resolvedAt) else it
            }
        }

        override suspend fun insertLog(log: CollectiveOrchestrationLogEntity): Long {
            val id = if (log.id > 0L) log.id else nextLogId++
            logs.add(log.copy(id = id))
            return id
        }

        override suspend fun getRecentLogs() = logs.sortedByDescending { it.createdAt }.take(20)
        override suspend fun countLogs() = logs.size
    }

    @Test
    fun allFiveSystemsCooperateInRealConversationWithDeduplicationAndSecretGuard() = runTest {
        val dao = InMemoryCollectiveDao()
        val engine = CollectiveMemoryEngine(dao)

        // 1. Secret blocking
        val blocked = engine.saveLongTermMemory(
            memoryKey = "secret_key",
            content = "Bearer superSecretToken999999999",
            approved = true
        )
        assertFalse(blocked.ok)
        assertTrue(blocked.blockedSecret)

        // 2. Approved LTM + exact deduplication
        val m1 = engine.saveLongTermMemory(
            assistantId = "shared",
            memoryKey = "railway_server",
            category = "infra",
            content = "Big Rani runs on Railway server with SQLite memory",
            approved = true,
            priority = 5
        )
        assertTrue(m1.ok)
        assertFalse(m1.deduplicated)

        val dup = engine.saveLongTermMemory(
            assistantId = "shared",
            memoryKey = "railway_server",
            category = "infra",
            content = "Big Rani runs on Railway server with SQLite memory",
            approved = true
        )
        assertTrue(dup.ok)
        assertTrue(dup.deduplicated)

        // 3. Turn 1 in Roman Urdu retrieves approved LTM
        val t1 = engine.runCollectivePipeline(
            assistantId = "chhoti_rani",
            sessionId = "conv1",
            prompt = "Salam Rani, mera Railway server check karo"
        )
        assertEquals("Roman Urdu", t1.language)
        assertTrue(t1.matchedLongTermMemories.isNotEmpty())
        assertEquals(10, t1.steps.size)

        // 4. Turn 2 references previous turn + detects HTTP 404 problem + saves verified lesson
        val t2 = engine.runCollectivePipeline(
            assistantId = "chhoti_rani",
            sessionId = "conv1",
            prompt = "Us Railway server par HTTP 404 aa raha hai, usko diagnose karo",
            saveLessonToLtm = true,
            approveMemory = true,
            verifiedOutcome = true
        )
        assertTrue(t2.referencedPreviousTurn)
        assertEquals("diagnostics_specialist", t2.selectedAgent)
        assertEquals("MEDIUM", t2.severity)
        assertTrue(t2.verified)
        assertNotNull(t2.savedLessonId)

        val diag = engine.refreshDiagnostics()
        assertEquals(DiagnosticHealthState.WORKING, diag.overall)
        assertEquals(5, diag.layers.size)
        assertTrue(diag.ltmActiveCount >= 2)
        assertEquals(2, diag.conversationalCount)
        assertEquals(2, diag.reflectionCount)
        assertEquals(2, diag.orchestrationCount)
    }

    @Test
    fun conflictDetectionResolutionAndConsolidationWorkSafely() = runTest {
        val dao = InMemoryCollectiveDao()
        val engine = CollectiveMemoryEngine(dao)

        engine.saveLongTermMemory(
            memoryKey = "tone_pref",
            content = "Keep responses concise and professional",
            approved = true
        )
        val conflict = engine.saveLongTermMemory(
            memoryKey = "tone_pref",
            content = "Keep responses casual and playful",
            approved = true
        )
        assertTrue(conflict.conflictDetected)
        assertNotNull(conflict.conflictId)

        assertEquals(DiagnosticHealthState.DEGRADED, engine.refreshDiagnostics().overall)

        val resolved = engine.resolveConflict(conflict.conflictId!!, acceptNew = true)
        assertTrue(resolved)
        assertEquals(DiagnosticHealthState.WORKING, engine.refreshDiagnostics().overall)

        val note = engine.consolidate()
        assertTrue(note.contains("removed 1 superseded"))
    }
}
