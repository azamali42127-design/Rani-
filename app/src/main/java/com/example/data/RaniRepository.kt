package com.example.data

import kotlinx.coroutines.flow.Flow

class RaniRepository(
    private val db: RaniDatabase,
    private val preferences: RaniPreferences
) {
    val settings: Flow<RaniSettings> = preferences.settingsFlow
    val recentMessages: Flow<List<VoiceMessageEntity>> = db.voiceMessageDao().observeRecentMessages()
    val memories: Flow<List<PersonalMemoryEntity>> = db.personalMemoryDao().observeMemories()
    val notesChecklists: Flow<List<NoteChecklistEntity>> = db.noteChecklistDao().observeNotes()
    val smartHomeDevices: Flow<List<SmartHomeDeviceEntity>> = db.smartHomeDeviceDao().observeDevices()
    val viralTopics: Flow<List<ViralTopicEntity>> = db.viralTopicDao().observeAllTopics()
    val competitors: Flow<List<CompetitorEntity>> = db.competitorDao().observeCompetitors()
    val videoProjects: Flow<List<VideoProjectEntity>> = db.videoProjectDao().observeAllProjects()
    val automationTasks: Flow<List<AutomationTaskEntity>> = db.automationTaskDao().observeAllTasks()
    val automationSteps: Flow<List<AutomationStepEntity>> = db.automationStepDao().observeAllSteps()
    val monitorIncidents: Flow<List<MonitorIncidentEntity>> = db.monitorIncidentDao().observeIncidents()
    val drivingTrips: Flow<List<DrivingTripEntity>> = db.drivingTripDao().observeAllTrips()
    val drivingExpenses: Flow<List<DrivingExpenseEntity>> = db.drivingExpenseDao().observeAllExpenses()

    suspend fun addVoiceMessage(
        isUser: Boolean,
        text: String,
        actionBadge: String? = null,
        imagePath: String? = null
    ) {
        db.voiceMessageDao().insert(
            VoiceMessageEntity(
                isUser = isUser,
                text = text,
                actionBadge = actionBadge,
                imagePath = imagePath
            )
        )
    }

    suspend fun clearVoiceHistory() = db.voiceMessageDao().clearAll()

    suspend fun savePersonalMemory(title: String, content: String, category: String = "Personal"): Long {
        return db.personalMemoryDao().insert(
            PersonalMemoryEntity(
                title = title.trim().ifBlank { "Memory" },
                content = content.trim(),
                category = category.trim().ifBlank { "Personal" }
            )
        )
    }

    suspend fun searchMemories(query: String): List<PersonalMemoryEntity> {
        return db.personalMemoryDao().searchMemories(query.trim())
    }

    suspend fun deleteMemory(id: Long) = db.personalMemoryDao().deleteById(id)

    suspend fun addNoteOrChecklist(title: String, body: String, isChecklist: Boolean): Long {
        return db.noteChecklistDao().insert(
            NoteChecklistEntity(
                title = title.trim().ifBlank { if (isChecklist) "Checklist Item" else "Quick Note" },
                body = body.trim(),
                isChecklist = isChecklist,
                isCompleted = false
            )
        )
    }

    suspend fun toggleNoteCompleted(note: NoteChecklistEntity) {
        db.noteChecklistDao().update(
            note.copy(
                isCompleted = !note.isCompleted,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteNote(id: Long) = db.noteChecklistDao().deleteById(id)

    suspend fun upsertSmartHomeDevice(device: SmartHomeDeviceEntity): Long {
        return db.smartHomeDeviceDao().insert(device.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateSmartHomeDevice(device: SmartHomeDeviceEntity) {
        db.smartHomeDeviceDao().update(device.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSmartHomeDevice(id: Long) = db.smartHomeDeviceDao().deleteById(id)

    suspend fun replaceViralTopics(niche: String, topics: List<ViralTopicEntity>) {
        db.viralTopicDao().clearAll()
        db.viralTopicDao().insertAll(topics.map { it.copy(niche = niche) })
    }

    suspend fun addCompetitor(name: String, platform: String): Long {
        return db.competitorDao().insert(
            CompetitorEntity(name = name, platform = platform)
        )
    }

    suspend fun updateCompetitor(competitor: CompetitorEntity) {
        db.competitorDao().update(competitor)
    }

    suspend fun deleteCompetitor(id: Long) {
        db.competitorDao().deleteById(id)
    }

    suspend fun insertVideoProject(project: VideoProjectEntity): Long {
        return db.videoProjectDao().insert(project)
    }

    suspend fun updateVideoProject(project: VideoProjectEntity) {
        db.videoProjectDao().update(project.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun getVideoProject(id: Long): VideoProjectEntity? {
        return db.videoProjectDao().getById(id)
    }

    suspend fun deleteVideoProject(id: Long) {
        db.videoProjectDao().deleteById(id)
    }

    suspend fun setNiche(niche: String) = preferences.setNiche(niche)
    suspend fun setDriveMode(enabled: Boolean) = preferences.setDriveMode(enabled)
    suspend fun setAutoListenInDriveMode(enabled: Boolean) = preferences.setAutoListenInDriveMode(enabled)
    suspend fun markPermissionsPromptShown() = preferences.markPermissionsPromptShown()
    suspend fun setOnboardingBypassFlags(
        onboardingComplete: Boolean = true,
        skipExtraScreens: Boolean = true
    ) = preferences.setOnboardingBypassFlags(onboardingComplete, skipExtraScreens)
    suspend fun setLastCompetitorCheckDay(dayKey: String) = preferences.setLastCompetitorCheckDay(dayKey)
    suspend fun setLanguage(language: RaniLanguage) = preferences.setLanguage(language)
    suspend fun setAutoLanguageSwitch(enabled: Boolean) = preferences.setAutoLanguageSwitch(enabled)
    suspend fun setAlwaysListening(enabled: Boolean) = preferences.setAlwaysListening(enabled)
    suspend fun setWakeWordEnabled(enabled: Boolean) = preferences.setWakeWordEnabled(enabled)
    suspend fun setLiveTranslate(
        enabled: Boolean,
        targetLanguage: String? = null,
        sourceLanguage: String? = null
    ) = preferences.setLiveTranslate(enabled, targetLanguage, sourceLanguage)
    suspend fun setConfiguredLiveModels(primaryModel: String, backupModel: String) =
        preferences.setConfiguredLiveModels(primaryModel, backupModel)
    suspend fun recordWorkingLiveModel(modelName: String) =
        preferences.recordWorkingLiveModel(modelName)
    suspend fun saveLiveDiscovery(modelsCsv: String, status: String) =
        preferences.saveLiveDiscovery(modelsCsv, status)
    suspend fun recordLiveCloseDiagnostic(code: Int?, reason: String) =
        preferences.recordLiveCloseDiagnostic(code, reason)

    suspend fun insertAutomationTask(task: AutomationTaskEntity): Long =
        db.automationTaskDao().insert(task)

    suspend fun updateAutomationTask(task: AutomationTaskEntity) =
        db.automationTaskDao().update(task.copy(updatedAt = System.currentTimeMillis()))

    suspend fun getAutomationTask(id: Long): AutomationTaskEntity? =
        db.automationTaskDao().getById(id)

    suspend fun getDueScheduledAutomationTasks(nowMs: Long = System.currentTimeMillis()): List<AutomationTaskEntity> =
        db.automationTaskDao().getDueScheduledTasks(nowMs)

    suspend fun deleteAutomationTask(id: Long) {
        db.automationStepDao().deleteByTaskId(id)
        db.automationTaskDao().deleteById(id)
    }

    suspend fun insertAutomationSteps(steps: List<AutomationStepEntity>) =
        db.automationStepDao().insertAll(steps)

    suspend fun getStepsForAutomationTask(taskId: Long): List<AutomationStepEntity> =
        db.automationStepDao().getStepsForTask(taskId)

    suspend fun updateAutomationStep(step: AutomationStepEntity) =
        db.automationStepDao().update(step.copy(updatedAt = System.currentTimeMillis()))

    suspend fun recordMonitorIncident(
        engineName: String,
        severity: String,
        title: String,
        details: String
    ): Long = db.monitorIncidentDao().insert(
        MonitorIncidentEntity(
            engineName = engineName,
            severity = severity,
            title = title,
            details = details
        )
    )

    suspend fun resolveIncidentsForEngine(engineName: String) =
        db.monitorIncidentDao().resolveByEngine(engineName)

    suspend fun clearMonitorIncidents() = db.monitorIncidentDao().clearAll()

    suspend fun setDrivingFuelConfig(kmPerLiter: Double, fuelPricePerLiter: Double) =
        preferences.setDrivingFuelConfig(kmPerLiter, fuelPricePerLiter)

    suspend fun insertDrivingTrip(trip: DrivingTripEntity): Long =
        db.drivingTripDao().insert(trip)

    suspend fun updateDrivingTrip(trip: DrivingTripEntity) =
        db.drivingTripDao().update(trip)

    suspend fun deleteDrivingTrip(id: Long) =
        db.drivingTripDao().deleteById(id)

    suspend fun setProactiveQuietHours(startHour: Int, endHour: Int) =
        preferences.setProactiveQuietHours(startHour, endHour)

    suspend fun setProactiveMaxPerHour(maxPerHour: Int) =
        preferences.setProactiveMaxPerHour(maxPerHour)

    suspend fun insertDrivingExpense(expense: DrivingExpenseEntity): Long =
        db.drivingExpenseDao().insert(expense)

    suspend fun deleteDrivingExpense(id: Long) =
        db.drivingExpenseDao().deleteById(id)
}
