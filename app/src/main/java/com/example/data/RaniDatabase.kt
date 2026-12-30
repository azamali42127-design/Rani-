package com.example.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "voice_messages")
data class VoiceMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val isUser: Boolean,
    val text: String,
    val actionBadge: String? = null,
    val imagePath: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "personal_memories")
data class PersonalMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "Personal",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes_checklists")
data class NoteChecklistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val isChecklist: Boolean = false,
    val isCompleted: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "smart_home_devices")
data class SmartHomeDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val room: String = "Living Room",
    val deviceType: String = "Light",
    val isOn: Boolean = false,
    val levelPercent: Int = 100,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "viral_topics")
data class ViralTopicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val niche: String,
    val title: String,
    val hook: String,
    val viralScore: Int,
    val audience: String,
    val whyViral: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "competitors")
data class CompetitorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val platform: String,
    val latestInsight: String = "",
    val contentGap: String = "",
    val counterMove: String = "",
    val lastCheckedAt: Long = 0L
)

enum class VideoStage {
    SCRIPTED,
    EDITED,
    AWAITING_APPROVAL,
    APPROVED,
    UPLOADED
}

@Entity(tableName = "video_projects")
data class VideoProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val topicTitle: String,
    val avatarStyle: String,
    val scriptJson: String,
    val fullHindiScript: String,
    val editMusicMood: String = "",
    val editSfxPlan: String = "",
    val editCaptionsSrt: String = "",
    val seoTitle: String = "",
    val seoCaption: String = "",
    val seoHashtags: String = "",
    val bestPostTime: String = "",
    val stageName: String = VideoStage.SCRIPTED.name,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "automation_tasks")
data class AutomationTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val goalPrompt: String,
    val status: String = "PENDING",
    val scheduleIntervalMinutes: Long = 0L,
    val nextRunAtEpochMs: Long = 0L,
    val lastRunAtEpochMs: Long = 0L,
    val currentStepIndex: Int = 0,
    val totalSteps: Int = 0,
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val reportSummary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "automation_steps")
data class AutomationStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val stepIndex: Int,
    val title: String,
    val targetEngine: String,
    val actionPayload: String,
    val status: String = "PENDING",
    val attemptCount: Int = 0,
    val resultOutput: String = "",
    val errorMessage: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "monitor_incidents")
data class MonitorIncidentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val engineName: String,
    val severity: String,
    val title: String,
    val details: String,
    val resolved: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "driving_trips")
data class DrivingTripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startedAtMs: Long = System.currentTimeMillis(),
    val endedAtMs: Long = 0L,
    val durationSeconds: Long = 0L,
    val distanceKm: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val fuelEconomyKmPerL: Double = 14.0,
    val fuelPricePerL: Double = 265.0,
    val estimatedFuelLiters: Double = 0.0,
    val estimatedFuelCost: Double = 0.0,
    val routeSummary: String = "",
    val isActive: Boolean = true
)

@Entity(tableName = "driving_expenses")
data class DrivingExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long? = null,
    val category: String,
    val amount: Double,
    val fuelLiters: Double = 0.0,
    val odometerKm: Double = 0.0,
    val notes: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

@Dao
interface VoiceMessageDao {
    @Query("SELECT * FROM voice_messages ORDER BY timestamp DESC, id DESC LIMIT 40")
    fun observeRecentMessages(): Flow<List<VoiceMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: VoiceMessageEntity)

    @Query("DELETE FROM voice_messages")
    suspend fun clearAll()
}

@Dao
interface PersonalMemoryDao {
    @Query("SELECT * FROM personal_memories ORDER BY updatedAt DESC")
    fun observeMemories(): Flow<List<PersonalMemoryEntity>>

    @Query("SELECT * FROM personal_memories WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    suspend fun searchMemories(query: String): List<PersonalMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(memory: PersonalMemoryEntity): Long

    @Query("DELETE FROM personal_memories WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface NoteChecklistDao {
    @Query("SELECT * FROM notes_checklists ORDER BY isCompleted ASC, updatedAt DESC")
    fun observeNotes(): Flow<List<NoteChecklistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteChecklistEntity): Long

    @Update
    suspend fun update(note: NoteChecklistEntity)

    @Query("DELETE FROM notes_checklists WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SmartHomeDeviceDao {
    @Query("SELECT * FROM smart_home_devices ORDER BY room ASC, name ASC")
    fun observeDevices(): Flow<List<SmartHomeDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(device: SmartHomeDeviceEntity): Long

    @Update
    suspend fun update(device: SmartHomeDeviceEntity)

    @Query("DELETE FROM smart_home_devices WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ViralTopicDao {
    @Query("SELECT * FROM viral_topics ORDER BY createdAt DESC")
    fun observeAllTopics(): Flow<List<ViralTopicEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(topics: List<ViralTopicEntity>)

    @Query("DELETE FROM viral_topics")
    suspend fun clearAll()
}

@Dao
interface CompetitorDao {
    @Query("SELECT * FROM competitors ORDER BY id DESC")
    fun observeCompetitors(): Flow<List<CompetitorEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(competitor: CompetitorEntity): Long

    @Update
    suspend fun update(competitor: CompetitorEntity)

    @Query("DELETE FROM competitors WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface VideoProjectDao {
    @Query("SELECT * FROM video_projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<VideoProjectEntity>>

    @Query("SELECT * FROM video_projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): VideoProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: VideoProjectEntity): Long

    @Update
    suspend fun update(project: VideoProjectEntity)

    @Query("DELETE FROM video_projects WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AutomationTaskDao {
    @Query("SELECT * FROM automation_tasks ORDER BY updatedAt DESC")
    fun observeAllTasks(): Flow<List<AutomationTaskEntity>>

    @Query("SELECT * FROM automation_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AutomationTaskEntity?

    @Query("SELECT * FROM automation_tasks WHERE status = 'SCHEDULED' AND nextRunAtEpochMs > 0 AND nextRunAtEpochMs <= :nowMs")
    suspend fun getDueScheduledTasks(nowMs: Long): List<AutomationTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: AutomationTaskEntity): Long

    @Update
    suspend fun update(task: AutomationTaskEntity)

    @Query("DELETE FROM automation_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AutomationStepDao {
    @Query("SELECT * FROM automation_steps ORDER BY taskId DESC, stepIndex ASC")
    fun observeAllSteps(): Flow<List<AutomationStepEntity>>

    @Query("SELECT * FROM automation_steps WHERE taskId = :taskId ORDER BY stepIndex ASC")
    suspend fun getStepsForTask(taskId: Long): List<AutomationStepEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(steps: List<AutomationStepEntity>)

    @Update
    suspend fun update(step: AutomationStepEntity)

    @Query("DELETE FROM automation_steps WHERE taskId = :taskId")
    suspend fun deleteByTaskId(taskId: Long)
}

@Dao
interface MonitorIncidentDao {
    @Query("SELECT * FROM monitor_incidents ORDER BY timestampMs DESC LIMIT 60")
    fun observeIncidents(): Flow<List<MonitorIncidentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(incident: MonitorIncidentEntity): Long

    @Query("UPDATE monitor_incidents SET resolved = 1 WHERE engineName = :engineName AND resolved = 0")
    suspend fun resolveByEngine(engineName: String)

    @Query("DELETE FROM monitor_incidents")
    suspend fun clearAll()
}

@Dao
interface DrivingTripDao {
    @Query("SELECT * FROM driving_trips ORDER BY startedAtMs DESC")
    fun observeAllTrips(): Flow<List<DrivingTripEntity>>

    @Query("SELECT * FROM driving_trips WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DrivingTripEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(trip: DrivingTripEntity): Long

    @Update
    suspend fun update(trip: DrivingTripEntity)

    @Query("DELETE FROM driving_trips WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DrivingExpenseDao {
    @Query("SELECT * FROM driving_expenses ORDER BY timestampMs DESC")
    fun observeAllExpenses(): Flow<List<DrivingExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(expense: DrivingExpenseEntity): Long

    @Query("DELETE FROM driving_expenses WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [
        VoiceMessageEntity::class,
        PersonalMemoryEntity::class,
        NoteChecklistEntity::class,
        SmartHomeDeviceEntity::class,
        ViralTopicEntity::class,
        CompetitorEntity::class,
        VideoProjectEntity::class,
        AutomationTaskEntity::class,
        AutomationStepEntity::class,
        MonitorIncidentEntity::class,
        DrivingTripEntity::class,
        DrivingExpenseEntity::class,
        CollectiveMemoryEntity::class,
        MemoryConflictEntity::class,
        CollectiveOrchestrationLogEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class RaniDatabase : RoomDatabase() {
    abstract fun voiceMessageDao(): VoiceMessageDao
    abstract fun personalMemoryDao(): PersonalMemoryDao
    abstract fun noteChecklistDao(): NoteChecklistDao
    abstract fun smartHomeDeviceDao(): SmartHomeDeviceDao
    abstract fun viralTopicDao(): ViralTopicDao
    abstract fun competitorDao(): CompetitorDao
    abstract fun videoProjectDao(): VideoProjectDao
    abstract fun automationTaskDao(): AutomationTaskDao
    abstract fun automationStepDao(): AutomationStepDao
    abstract fun monitorIncidentDao(): MonitorIncidentDao
    abstract fun drivingTripDao(): DrivingTripDao
    abstract fun drivingExpenseDao(): DrivingExpenseDao
    abstract fun collectiveMemoryDao(): CollectiveMemoryDao
}
