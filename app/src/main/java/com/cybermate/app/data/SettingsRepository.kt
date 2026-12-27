package com.cybermate.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.PersonaPreset
import com.cybermate.app.model.ThemeMode
import com.cybermate.app.model.ThemeSkin
import com.cybermate.app.model.UpdateSource
import com.cybermate.app.security.SecretVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "cybermate_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val API_KEY = stringPreferencesKey("api_key")
        val MODEL_NAME = stringPreferencesKey("model_name")
        val COMPANION_NAME = stringPreferencesKey("companion_name")
        val PERSONA_PRESET = stringPreferencesKey("persona_preset")
        val CUSTOM_SYSTEM_PROMPT = stringPreferencesKey("custom_system_prompt")
        val UPDATE_SOURCE = stringPreferencesKey("update_source")
        val UPDATE_REPO = stringPreferencesKey("update_repo")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_SKIN = stringPreferencesKey("theme_skin")
        val AUTO_SELF_EVOLVE = booleanPreferencesKey("auto_self_evolve")
        val PRIVACY_MASK_ENABLED = booleanPreferencesKey("privacy_mask_enabled")
        val ALLOW_AGENT_READ_SCREEN = booleanPreferencesKey("allow_agent_read_screen")
        val ALLOW_AGENT_READ_CLIPBOARD = booleanPreferencesKey("allow_agent_read_clipboard")
        val ALLOW_AGENT_READ_NOTIFICATIONS = booleanPreferencesKey("allow_agent_read_notifications")
        val TTS_AUTO_SPEAK = booleanPreferencesKey("tts_auto_speak")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        val QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
        val TRUSTED_ACTION_KEYS = stringPreferencesKey("trusted_action_keys")
        val VISION_BASE_URL = stringPreferencesKey("vision_base_url")
        val VISION_API_KEY = stringPreferencesKey("vision_api_key")
        val VISION_MODEL_NAME = stringPreferencesKey("vision_model_name")
        val EXEMPT_USER_IMAGE_OTP_MASK = booleanPreferencesKey("exempt_user_image_otp_mask")
        val STT_MODEL_NAME = stringPreferencesKey("stt_model_name")
        val QUIET_BYPASS_WHEN_SCREEN_ON = booleanPreferencesKey("quiet_bypass_when_screen_on")
        val DAILY_BUDGET_CNY = doublePreferencesKey("daily_budget_cny")
        val AUTO_LITE_MODE_ON_BUDGET = booleanPreferencesKey("auto_lite_mode_on_budget")
        val FORCE_LITE_MODE = booleanPreferencesKey("force_lite_mode")
        val HARD_BUDGET_FUSE_ENABLED = booleanPreferencesKey("hard_budget_fuse_enabled")
    }

    val configFlow: Flow<ApiConfig> = context.dataStore.data.map { prefs ->
        val presetName = prefs[Keys.PERSONA_PRESET] ?: PersonaPreset.TACTICAL_BUNNY.name
        val preset = runCatching { PersonaPreset.valueOf(presetName) }.getOrDefault(PersonaPreset.TACTICAL_BUNNY)
        val sourceName = prefs[Keys.UPDATE_SOURCE] ?: UpdateSource.GITEE.name
        val updateSource = runCatching { UpdateSource.valueOf(sourceName) }.getOrDefault(UpdateSource.GITEE)
        val themeModeName = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(themeModeName) }.getOrDefault(ThemeMode.SYSTEM)
        val themeSkinName = prefs[Keys.THEME_SKIN] ?: ThemeSkin.CLASSIC_MINIMAL.name
        val themeSkin = runCatching { ThemeSkin.valueOf(themeSkinName) }.getOrDefault(ThemeSkin.CLASSIC_MINIMAL)
        val trustedRaw = prefs[Keys.TRUSTED_ACTION_KEYS].orEmpty()
        val trustedKeys = trustedRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        ApiConfig(
            baseUrl = prefs[Keys.BASE_URL] ?: "https://api.deepseek.com/v1",
            apiKey = SecretVault.decrypt(prefs[Keys.API_KEY] ?: ""),
            modelName = prefs[Keys.MODEL_NAME] ?: "deepseek-chat",
            companionName = prefs[Keys.COMPANION_NAME] ?: "阿米娅·赛博搭子",
            personaPreset = preset,
            customSystemPrompt = prefs[Keys.CUSTOM_SYSTEM_PROMPT] ?: "",
            updateSource = updateSource,
            updateRepo = prefs[Keys.UPDATE_REPO] ?: updateSource.defaultRepo,
            themeMode = themeMode,
            themeSkin = themeSkin,
            autoSelfEvolve = prefs[Keys.AUTO_SELF_EVOLVE] ?: true,
            privacyMaskEnabled = prefs[Keys.PRIVACY_MASK_ENABLED] ?: true,
            allowAgentReadScreen = prefs[Keys.ALLOW_AGENT_READ_SCREEN] ?: true,
            allowAgentReadClipboard = prefs[Keys.ALLOW_AGENT_READ_CLIPBOARD] ?: true,
            allowAgentReadNotifications = prefs[Keys.ALLOW_AGENT_READ_NOTIFICATIONS] ?: true,
            ttsAutoSpeak = prefs[Keys.TTS_AUTO_SPEAK] ?: false,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: true,
            quietStartHour = (prefs[Keys.QUIET_START_HOUR] ?: 23).coerceIn(0, 23),
            quietEndHour = (prefs[Keys.QUIET_END_HOUR] ?: 7).coerceIn(0, 23),
            trustedActionKeys = trustedKeys,
            visionBaseUrl = prefs[Keys.VISION_BASE_URL] ?: "",
            visionApiKey = SecretVault.decrypt(prefs[Keys.VISION_API_KEY] ?: ""),
            visionModelName = prefs[Keys.VISION_MODEL_NAME] ?: "",
            exemptUserImageOtpMask = prefs[Keys.EXEMPT_USER_IMAGE_OTP_MASK] ?: true,
            sttModelName = prefs[Keys.STT_MODEL_NAME] ?: "",
            quietBypassWhenScreenOn = prefs[Keys.QUIET_BYPASS_WHEN_SCREEN_ON] ?: true,
            dailyBudgetCny = (prefs[Keys.DAILY_BUDGET_CNY] ?: 2.0).coerceIn(0.1, 100.0),
            autoLiteModeOnBudget = prefs[Keys.AUTO_LITE_MODE_ON_BUDGET] ?: true,
            forceLiteMode = prefs[Keys.FORCE_LITE_MODE] ?: false,
            hardBudgetFuseEnabled = prefs[Keys.HARD_BUDGET_FUSE_ENABLED] ?: false
        )
    }

    suspend fun getConfig(): ApiConfig = configFlow.first()

    suspend fun saveConfig(config: ApiConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BASE_URL] = config.baseUrl.trim().trimEnd('/')
            prefs[Keys.API_KEY] = SecretVault.encrypt(config.apiKey.trim())
            prefs[Keys.MODEL_NAME] = config.modelName.trim()
            prefs[Keys.COMPANION_NAME] = config.companionName.trim().ifBlank { "阿米娅·赛博搭子" }
            prefs[Keys.PERSONA_PRESET] = config.personaPreset.name
            prefs[Keys.CUSTOM_SYSTEM_PROMPT] = config.customSystemPrompt
            prefs[Keys.UPDATE_SOURCE] = config.updateSource.name
            prefs[Keys.UPDATE_REPO] = config.updateRepo.trim().ifBlank { config.updateSource.defaultRepo }
            prefs[Keys.THEME_MODE] = config.themeMode.name
            prefs[Keys.THEME_SKIN] = config.themeSkin.name
            prefs[Keys.AUTO_SELF_EVOLVE] = config.autoSelfEvolve
            prefs[Keys.PRIVACY_MASK_ENABLED] = config.privacyMaskEnabled
            prefs[Keys.ALLOW_AGENT_READ_SCREEN] = config.allowAgentReadScreen
            prefs[Keys.ALLOW_AGENT_READ_CLIPBOARD] = config.allowAgentReadClipboard
            prefs[Keys.ALLOW_AGENT_READ_NOTIFICATIONS] = config.allowAgentReadNotifications
            prefs[Keys.TTS_AUTO_SPEAK] = config.ttsAutoSpeak
            prefs[Keys.QUIET_HOURS_ENABLED] = config.quietHoursEnabled
            prefs[Keys.QUIET_START_HOUR] = config.quietStartHour.coerceIn(0, 23)
            prefs[Keys.QUIET_END_HOUR] = config.quietEndHour.coerceIn(0, 23)
            prefs[Keys.TRUSTED_ACTION_KEYS] = config.trustedActionKeys.joinToString("\n")
            prefs[Keys.VISION_BASE_URL] = config.visionBaseUrl.trim().trimEnd('/')
            prefs[Keys.VISION_API_KEY] = SecretVault.encrypt(config.visionApiKey.trim())
            prefs[Keys.VISION_MODEL_NAME] = config.visionModelName.trim()
            prefs[Keys.EXEMPT_USER_IMAGE_OTP_MASK] = config.exemptUserImageOtpMask
            prefs[Keys.STT_MODEL_NAME] = config.sttModelName.trim()
            prefs[Keys.QUIET_BYPASS_WHEN_SCREEN_ON] = config.quietBypassWhenScreenOn
            prefs[Keys.DAILY_BUDGET_CNY] = config.dailyBudgetCny.coerceIn(0.1, 100.0)
            prefs[Keys.AUTO_LITE_MODE_ON_BUDGET] = config.autoLiteModeOnBudget
            prefs[Keys.FORCE_LITE_MODE] = config.forceLiteMode
            prefs[Keys.HARD_BUDGET_FUSE_ENABLED] = config.hardBudgetFuseEnabled
        }
    }

    suspend fun addTrustedActionKey(key: String) {
        val clean = key.trim()
        if (clean.isEmpty()) return
        val cur = getConfig()
        if (clean !in cur.trustedActionKeys) {
            saveConfig(cur.copy(trustedActionKeys = cur.trustedActionKeys + clean))
        }
    }

    suspend fun removeTrustedActionKey(key: String) {
        val cur = getConfig()
        if (key in cur.trustedActionKeys) {
            saveConfig(cur.copy(trustedActionKeys = cur.trustedActionKeys - key))
        }
    }
}
