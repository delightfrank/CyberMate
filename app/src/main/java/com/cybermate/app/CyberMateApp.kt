package com.cybermate.app

import android.app.Application
import com.cybermate.app.agent.AgentEngine
import com.cybermate.app.agent.OpenAiClient
import com.cybermate.app.agent.ToolRegistry
import com.cybermate.app.automation.AutomationScheduler
import com.cybermate.app.data.AutomationRepository
import com.cybermate.app.data.ChatRepository
import com.cybermate.app.data.DeviceStatusHelper
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.data.SettingsRepository
import com.cybermate.app.update.UpdateManager

class CyberMateApp : Application() {
    lateinit var settingsRepository: SettingsRepository
    lateinit var memoryRepository: MemoryRepository
    lateinit var petRepository: PetRepository
    lateinit var automationRepository: AutomationRepository
    lateinit var chatRepository: ChatRepository
    lateinit var deviceHelper: DeviceStatusHelper
    lateinit var openAiClient: OpenAiClient
    lateinit var scheduler: AutomationScheduler
    lateinit var toolRegistry: ToolRegistry
    lateinit var agentEngine: AgentEngine
    lateinit var updateManager: UpdateManager

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        memoryRepository = MemoryRepository(this)
        petRepository = PetRepository(this)
        automationRepository = AutomationRepository(this)
        chatRepository = ChatRepository(this)
        deviceHelper = DeviceStatusHelper(this)
        openAiClient = OpenAiClient()
        scheduler = AutomationScheduler(this)
        toolRegistry = ToolRegistry(
            deviceHelper = deviceHelper,
            memoryRepository = memoryRepository,
            petRepository = petRepository,
            automationRepository = automationRepository,
            scheduler = scheduler
        )
        agentEngine = AgentEngine(
            context = this,
            settingsRepository = settingsRepository,
            memoryRepository = memoryRepository,
            petRepository = petRepository,
            chatRepository = chatRepository,
            deviceHelper = deviceHelper,
            openAiClient = openAiClient,
            toolRegistry = toolRegistry
        )
        updateManager = UpdateManager()

        val snap = deviceHelper.getSnapshot()
        petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
    }
}
