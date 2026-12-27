package com.cybermate.app

import android.app.Application
import com.cybermate.app.accessibility.FloatingStopOverlay
import com.cybermate.app.agent.AgentEngine
import com.cybermate.app.agent.OpenAiClient
import com.cybermate.app.agent.ToolRegistry
import com.cybermate.app.automation.AutomationScheduler
import com.cybermate.app.data.AutomationRepository
import com.cybermate.app.data.ChatRepository
import com.cybermate.app.data.DeviceStatusHelper
import com.cybermate.app.data.EvolutionRepository
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.NotificationRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.data.PlanRepository
import com.cybermate.app.data.SettingsRepository
import com.cybermate.app.data.SkillRepository
import com.cybermate.app.data.UsageRepository
import com.cybermate.app.update.UpdateManager

class CyberMateApp : Application() {
    lateinit var settingsRepository: SettingsRepository
    lateinit var memoryRepository: MemoryRepository
    lateinit var petRepository: PetRepository
    lateinit var automationRepository: AutomationRepository
    lateinit var notificationRepository: NotificationRepository
    lateinit var chatRepository: ChatRepository
    lateinit var skillRepository: SkillRepository
    lateinit var evolutionRepository: EvolutionRepository
    lateinit var planRepository: PlanRepository
    lateinit var usageRepository: UsageRepository
    lateinit var deviceHelper: DeviceStatusHelper
    lateinit var openAiClient: OpenAiClient
    lateinit var scheduler: AutomationScheduler
    lateinit var floatingStopOverlay: FloatingStopOverlay
    lateinit var toolRegistry: ToolRegistry
    lateinit var agentEngine: AgentEngine
    lateinit var updateManager: UpdateManager

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        memoryRepository = MemoryRepository(this)
        petRepository = PetRepository(this)
        automationRepository = AutomationRepository(this)
        notificationRepository = NotificationRepository(this)
        chatRepository = ChatRepository(this)
        skillRepository = SkillRepository(this)
        evolutionRepository = EvolutionRepository(this)
        planRepository = PlanRepository(this)
        usageRepository = UsageRepository(this)
        deviceHelper = DeviceStatusHelper(this)
        openAiClient = OpenAiClient()
        scheduler = AutomationScheduler(this)
        floatingStopOverlay = FloatingStopOverlay(this)
        toolRegistry = ToolRegistry(
            context = this,
            deviceHelper = deviceHelper,
            settingsRepository = settingsRepository,
            memoryRepository = memoryRepository,
            petRepository = petRepository,
            automationRepository = automationRepository,
            notificationRepository = notificationRepository,
            chatRepository = chatRepository,
            skillRepository = skillRepository,
            evolutionRepository = evolutionRepository,
            planRepository = planRepository,
            usageRepository = usageRepository,
            scheduler = scheduler,
            openAiClient = openAiClient
        )
        agentEngine = AgentEngine(
            context = this,
            settingsRepository = settingsRepository,
            memoryRepository = memoryRepository,
            petRepository = petRepository,
            chatRepository = chatRepository,
            automationRepository = automationRepository,
            skillRepository = skillRepository,
            evolutionRepository = evolutionRepository,
            planRepository = planRepository,
            usageRepository = usageRepository,
            deviceHelper = deviceHelper,
            openAiClient = openAiClient,
            toolRegistry = toolRegistry,
            floatingStopOverlay = floatingStopOverlay
        )
        updateManager = UpdateManager()

        val snap = deviceHelper.getSnapshot()
        petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
        automationRepository.onRulesChanged = { currentRules ->
            memoryRepository.reconcileWithActiveRules(currentRules)
        }
        val expiredIds = scheduler.rescheduleAllEnabled(automationRepository.rules.value)
        expiredIds.forEach { expiredId ->
            val ruleName = automationRepository.getRule(expiredId)?.name.orEmpty()
            automationRepository.markExpiredIfPast(expiredId)
            memoryRepository.expireMemoriesForRule(expiredId, ruleName)
        }
        memoryRepository.reconcileWithActiveRules(automationRepository.rules.value)
    }

    fun clearAllLocalData() {
        chatRepository.clearAllSessions()
        memoryRepository.clearAll()
        notificationRepository.clear()
        skillRepository.resetToDefaults()
        evolutionRepository.clearAll()
        planRepository.clearAll()
    }
}
