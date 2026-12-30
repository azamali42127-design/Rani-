package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "collective_memories",
    indices = [
        Index(value = ["layer", "status"]),
        Index(value = ["memoryKey", "status"]),
        Index(value = ["contentHash"]),
        Index(value = ["sessionScope", "updatedAt"])
    ]
)
data class CollectiveMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val layer: String, // LONG_TERM | CONVERSATIONAL | CONTEXTUAL | REFLECTION
    val assistantId: String, // big_rani | chhoti_rani | shared
    val sessionScope: String,
    val memoryKey: String,
    val category: String,
    val content: String,
    val contentHash: String,
    val status: String = "ACTIVE", // ACTIVE | PENDING_APPROVAL | SUPERSEDED | CONFLICTED
    val approvedByOwner: Boolean = false,
    val supersedesId: Long? = null,
    val version: Int = 1,
    val priorityScore: Int = 2, // 1..5
    val confidence: Float = 0.85f,
    val language: String = "English",
    val tone: String = "professional",
    val referencedId: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "memory_conflicts",
    indices = [Index(value = ["memoryKey", "resolutionStatus"])]
)
data class MemoryConflictEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memoryKey: String,
    val existingMemoryId: Long,
    val existingContent: String,
    val proposedMemoryId: Long,
    val proposedContent: String,
    val resolutionStatus: String = "OPEN", // OPEN | ACCEPTED_NEW | KEPT_EXISTING
    val createdAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long = 0L
)

@Entity(
    tableName = "collective_orchestration_logs",
    indices = [Index(value = ["sessionScope", "createdAt"])]
)
data class CollectiveOrchestrationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionScope: String,
    val assistantId: String,
    val language: String,
    val tone: String,
    val problemSummary: String,
    val severity: String,
    val selectedEngine: String,
    val selectedAgent: String,
    val stepsSummary: String,
    val verified: Boolean,
    val savedLessonId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface CollectiveMemoryDao {
    @Query("SELECT * FROM collective_memories WHERE layer = :layer AND status != 'SUPERSEDED' ORDER BY priorityScore DESC, updatedAt DESC LIMIT :limit")
    suspend fun getByLayer(layer: String, limit: Int = 60): List<CollectiveMemoryEntity>

    @Query("SELECT * FROM collective_memories WHERE layer = 'LONG_TERM' AND status = 'ACTIVE' AND approvedByOwner = 1 ORDER BY priorityScore DESC, updatedAt DESC LIMIT :limit")
    suspend fun getApprovedLongTerm(limit: Int = 60): List<CollectiveMemoryEntity>

    @Query("SELECT * FROM collective_memories WHERE layer = 'LONG_TERM' AND memoryKey = :memoryKey AND status = 'ACTIVE' ORDER BY updatedAt DESC LIMIT 1")
    suspend fun findActiveLongTermByKey(memoryKey: String): CollectiveMemoryEntity?

    @Query("SELECT * FROM collective_memories WHERE contentHash = :hash AND status != 'SUPERSEDED' LIMIT 1")
    suspend fun findByHash(hash: String): CollectiveMemoryEntity?

    @Query("SELECT * FROM collective_memories WHERE layer = 'CONVERSATIONAL' AND sessionScope = :sessionScope ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun getRecentTurns(sessionScope: String, limit: Int = 12): List<CollectiveMemoryEntity>

    @Query("SELECT * FROM collective_memories WHERE layer = 'CONTEXTUAL' AND sessionScope = :sessionScope AND status = 'ACTIVE' ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getContextForSession(sessionScope: String): CollectiveMemoryEntity?

    @Query("SELECT * FROM collective_memories WHERE layer = 'REFLECTION' AND status != 'SUPERSEDED' ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun getRecentReflections(limit: Int = 10): List<CollectiveMemoryEntity>

    @Query("SELECT COUNT(*) FROM collective_memories WHERE layer = :layer AND status != 'SUPERSEDED'")
    suspend fun countByLayer(layer: String): Int

    @Query("SELECT COUNT(*) FROM collective_memories WHERE layer = 'LONG_TERM' AND status = 'ACTIVE' AND approvedByOwner = 1")
    suspend fun countApprovedLongTerm(): Int

    @Query("SELECT COUNT(*) FROM collective_memories WHERE layer = 'LONG_TERM' AND status = 'PENDING_APPROVAL'")
    suspend fun countPendingLongTerm(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(entity: CollectiveMemoryEntity): Long

    @Query("UPDATE collective_memories SET status = :status, approvedByOwner = :approved, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateMemoryStatus(id: Long, status: String, approved: Boolean, updatedAt: Long)

    @Query("UPDATE collective_memories SET status = 'SUPERSEDED', updatedAt = :updatedAt WHERE layer = 'CONTEXTUAL' AND sessionScope = :sessionScope AND status = 'ACTIVE'")
    suspend fun supersedeContextsForSession(sessionScope: String, updatedAt: Long)

    @Query("DELETE FROM collective_memories WHERE status = 'SUPERSEDED'")
    suspend fun deleteSuperseded(): Int

    @Query("DELETE FROM collective_memories WHERE id = :id")
    suspend fun deleteMemoryById(id: Long)

    @Query("DELETE FROM collective_memories WHERE layer = 'CONVERSATIONAL' AND id NOT IN (SELECT id FROM collective_memories WHERE layer = 'CONVERSATIONAL' ORDER BY updatedAt DESC LIMIT 200)")
    suspend fun pruneOldConversationalTurns(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConflict(conflict: MemoryConflictEntity): Long

    @Query("SELECT * FROM memory_conflicts WHERE resolutionStatus = 'OPEN' ORDER BY createdAt DESC LIMIT 40")
    suspend fun getOpenConflicts(): List<MemoryConflictEntity>

    @Query("SELECT * FROM memory_conflicts WHERE resolutionStatus = 'OPEN' ORDER BY createdAt DESC LIMIT 40")
    fun observeOpenConflicts(): Flow<List<MemoryConflictEntity>>

    @Query("SELECT * FROM memory_conflicts WHERE id = :id LIMIT 1")
    suspend fun getConflictById(id: Long): MemoryConflictEntity?

    @Query("UPDATE memory_conflicts SET resolutionStatus = :resolution, resolvedAt = :resolvedAt WHERE id = :id")
    suspend fun resolveConflict(id: Long, resolution: String, resolvedAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: CollectiveOrchestrationLogEntity): Long

    @Query("SELECT * FROM collective_orchestration_logs ORDER BY createdAt DESC LIMIT 20")
    suspend fun getRecentLogs(): List<CollectiveOrchestrationLogEntity>

    @Query("SELECT COUNT(*) FROM collective_orchestration_logs")
    suspend fun countLogs(): Int
}

val COLLECTIVE_MEMORY_MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `collective_memories` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `layer` TEXT NOT NULL,
                `assistantId` TEXT NOT NULL,
                `sessionScope` TEXT NOT NULL,
                `memoryKey` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `contentHash` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `approvedByOwner` INTEGER NOT NULL,
                `supersedesId` INTEGER,
                `version` INTEGER NOT NULL,
                `priorityScore` INTEGER NOT NULL,
                `confidence` REAL NOT NULL,
                `language` TEXT NOT NULL,
                `tone` TEXT NOT NULL,
                `referencedId` INTEGER,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_collective_memories_layer_status` ON `collective_memories` (`layer`, `status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_collective_memories_memoryKey_status` ON `collective_memories` (`memoryKey`, `status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_collective_memories_contentHash` ON `collective_memories` (`contentHash`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_collective_memories_sessionScope_updatedAt` ON `collective_memories` (`sessionScope`, `updatedAt`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `memory_conflicts` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `memoryKey` TEXT NOT NULL,
                `existingMemoryId` INTEGER NOT NULL,
                `existingContent` TEXT NOT NULL,
                `proposedMemoryId` INTEGER NOT NULL,
                `proposedContent` TEXT NOT NULL,
                `resolutionStatus` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `resolvedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_conflicts_memoryKey_resolutionStatus` ON `memory_conflicts` (`memoryKey`, `resolutionStatus`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `collective_orchestration_logs` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `sessionScope` TEXT NOT NULL,
                `assistantId` TEXT NOT NULL,
                `language` TEXT NOT NULL,
                `tone` TEXT NOT NULL,
                `problemSummary` TEXT NOT NULL,
                `severity` TEXT NOT NULL,
                `selectedEngine` TEXT NOT NULL,
                `selectedAgent` TEXT NOT NULL,
                `stepsSummary` TEXT NOT NULL,
                `verified` INTEGER NOT NULL,
                `savedLessonId` INTEGER,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_collective_orchestration_logs_sessionScope_createdAt` ON `collective_orchestration_logs` (`sessionScope`, `createdAt`)")
    }
}
