package com.cybermate.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermate.app.BuildConfig
import com.cybermate.app.data.UsageRepository
import com.cybermate.app.data.UsageStats
import com.cybermate.app.model.API_PRESET_TEMPLATES
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.PersonaPreset
import com.cybermate.app.model.ThemeMode
import com.cybermate.app.model.ThemeSkin
import com.cybermate.app.model.UpdateSource
import com.cybermate.app.model.VISION_PRESET_TEMPLATES
import com.cybermate.app.security.QuietHoursGuard
import com.cybermate.app.ui.theme.AppTheme
import com.cybermate.app.ui.theme.resolvePalette
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    config: ApiConfig,
    usageStats: UsageStats = UsageStats(),
    testStatus: String?,
    updateStatus: String?,
    backupStatus: String? = null,
    onThemeChange: (ThemeMode, ThemeSkin) -> Unit,
    onSaveConfig: (ApiConfig) -> Unit,
    onTestConnection: (ApiConfig) -> Unit,
    onPickAvatarUri: (String?) -> Unit,
    onResetUsage: () -> Unit = {},
    onClearAllData: () -> Unit = {},
    onExportBackup: (Uri) -> Unit = {},
    onImportBackup: (Uri) -> Unit = {},
    onCheckUpdate: (UpdateSource, String) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    var baseUrl by remember(config) { mutableStateOf(config.baseUrl) }
    var apiKey by remember(config) { mutableStateOf(config.apiKey) }
    var modelName by remember(config) { mutableStateOf(config.modelName) }
    var visionBaseUrl by remember(config) { mutableStateOf(config.visionBaseUrl) }
    var visionApiKey by remember(config) { mutableStateOf(config.visionApiKey) }
    var visionModelName by remember(config) { mutableStateOf(config.visionModelName) }
    var companionName by remember(config) { mutableStateOf(config.companionName) }
    var persona by remember(config) { mutableStateOf(config.personaPreset) }
    var customPrompt by remember(config) { mutableStateOf(config.customSystemPrompt) }
    var updateSource by remember(config) { mutableStateOf(config.updateSource) }
    var updateRepo by remember(config) { mutableStateOf(config.updateRepo) }
    var autoSelfEvolve by remember(config) { mutableStateOf(config.autoSelfEvolve) }
    var privacyMaskEnabled by remember(config) { mutableStateOf(config.privacyMaskEnabled) }
    var exemptUserImageOtpMask by remember(config) { mutableStateOf(config.exemptUserImageOtpMask) }
    var sttModelName by remember(config) { mutableStateOf(config.sttModelName) }
    var allowAgentReadScreen by remember(config) { mutableStateOf(config.allowAgentReadScreen) }
    var allowAgentReadClipboard by remember(config) { mutableStateOf(config.allowAgentReadClipboard) }
    var allowAgentReadNotifications by remember(config) { mutableStateOf(config.allowAgentReadNotifications) }
    var ttsAutoSpeak by remember(config) { mutableStateOf(config.ttsAutoSpeak) }
    var dailyBudgetInput by remember(config) { mutableStateOf(config.dailyBudgetCny.toString()) }
    var autoLiteModeOnBudget by remember(config) { mutableStateOf(config.autoLiteModeOnBudget) }
    var forceLiteMode by remember(config) { mutableStateOf(config.forceLiteMode) }
    var hardBudgetFuseEnabled by remember(config) { mutableStateOf(config.hardBudgetFuseEnabled) }
    var showClearConfirm by remember { mutableStateOf(false) }

    fun currentEditedConfig(): ApiConfig = config.copy(
        baseUrl = baseUrl,
        apiKey = apiKey,
        modelName = modelName,
        companionName = companionName,
        personaPreset = persona,
        customSystemPrompt = customPrompt,
        updateSource = updateSource,
        updateRepo = updateRepo,
        autoSelfEvolve = autoSelfEvolve,
        privacyMaskEnabled = privacyMaskEnabled,
        exemptUserImageOtpMask = exemptUserImageOtpMask,
        sttModelName = sttModelName,
        allowAgentReadScreen = allowAgentReadScreen,
        allowAgentReadClipboard = allowAgentReadClipboard,
        allowAgentReadNotifications = allowAgentReadNotifications,
        ttsAutoSpeak = ttsAutoSpeak,
        visionBaseUrl = visionBaseUrl,
        visionApiKey = visionApiKey,
        visionModelName = visionModelName,
        dailyBudgetCny = dailyBudgetInput.toDoubleOrNull()?.coerceIn(0.1, 100.0) ?: config.dailyBudgetCny,
        autoLiteModeOnBudget = autoLiteModeOnBudget,
        forceLiteMode = forceLiteMode,
        hardBudgetFuseEnabled = hardBudgetFuseEnabled
    )

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val savedPath = runCatching {
                val dest = File(context.filesDir, "custom_avatar.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                dest.absolutePath
            }.getOrNull()
            onPickAvatarUri(savedPath ?: uri.toString())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("外观与日夜间皮肤", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("显示模式", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.themeMode == mode,
                            onClick = { onThemeChange(mode, config.themeSkin) },
                            label = { Text(mode.label, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text("界面皮肤", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeSkin.entries.forEach { skin ->
                        val selected = config.themeSkin == skin
                        val preview = resolvePalette(skin, colors.isDark)
                        Surface(
                            color = if (selected) colors.surfaceElevated else colors.bg,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) colors.cyan else colors.border),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onThemeChange(config.themeMode, skin) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(preview.bg)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(preview.surfaceElevated)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(preview.accent)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = skin.label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) colors.cyan else colors.textPrimary
                                    )
                                    Text(
                                        text = skin.subtitle,
                                        fontSize = 11.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Text("模型与 API", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            API_PRESET_TEMPLATES.forEach { tpl ->
                AssistChip(
                    onClick = {
                        baseUrl = tpl.baseUrl
                        modelName = tpl.defaultModel
                    },
                    label = { Text(tpl.name, fontSize = 12.sp, color = colors.textPrimary) }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL (OpenAI 兼容)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("模型名称 (Model)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        shape = RoundedCornerShape(12.dp),
                        onClick = { onSaveConfig(currentEditedConfig()) },
                        modifier = Modifier.weight(1f)
                    ) { Text("保存配置") }

                    OutlinedButton(
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            val current = currentEditedConfig()
                            onSaveConfig(current)
                            onTestConnection(current)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("测试连接", color = colors.textPrimary) }
                }

                if (!testStatus.isNullOrBlank()) {
                    Text(testStatus, fontSize = 12.sp, color = colors.cyan)
                }
            }
        }

        Text("视觉识图模型（可选 · 主模型如 DeepSeek 不支持识图时）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VISION_PRESET_TEMPLATES.forEach { tpl ->
                AssistChip(
                    onClick = {
                        visionBaseUrl = tpl.baseUrl
                        visionModelName = tpl.defaultModel
                    },
                    label = { Text(tpl.name, fontSize = 12.sp, color = colors.textPrimary) }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "应用已内置免费本地离线中文 OCR 与二维码识别，不配置也能读取截图文字与二维码；若需要理解纯照片/UI 画面细节，可选填辅助视觉模型（与主模型同一平台时 Key 可留空）。",
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    lineHeight = 16.sp
                )
                OutlinedTextField(
                    value = visionBaseUrl,
                    onValueChange = { visionBaseUrl = it },
                    label = { Text("视觉模型 Base URL（留空则复用主 URL）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = visionApiKey,
                    onValueChange = { visionApiKey = it },
                    label = { Text("视觉模型 API Key（留空则复用主 Key）") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = visionModelName,
                    onValueChange = { visionModelName = it },
                    label = { Text("视觉模型名（如 glm-4v-flash / qwen-vl-max-latest）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        shape = RoundedCornerShape(12.dp),
                        onClick = { onSaveConfig(currentEditedConfig()) },
                        modifier = Modifier.weight(1f)
                    ) { Text("保存视觉配置") }
                    OutlinedButton(
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            visionBaseUrl = ""
                            visionApiKey = ""
                            visionModelName = ""
                            onSaveConfig(currentEditedConfig().copy(visionBaseUrl = "", visionApiKey = "", visionModelName = ""))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("清空还原", color = colors.textSecondary) }
                }
            }
        }

        Text("搭子形象与人设", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = companionName,
                    onValueChange = { companionName = it },
                    label = { Text("搭子昵称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PersonaPreset.entries.forEach { p ->
                        AssistChip(
                            onClick = { persona = p },
                            label = {
                                Text(
                                    p.label,
                                    color = if (persona == p) colors.cyan else colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = customPrompt,
                    onValueChange = { customPrompt = it },
                    label = { Text("额外自定义人设要求（可选）") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("任务后自动复盘进化", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text("复杂操作完成后自动总结新经验写入进化库", fontSize = 11.sp, color = colors.textSecondary)
                    }
                    Switch(
                        checked = autoSelfEvolve,
                        onCheckedChange = { checked ->
                            autoSelfEvolve = checked
                            onSaveConfig(currentEditedConfig().copy(autoSelfEvolve = checked))
                        }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("从相册换头像", color = colors.textPrimary) }
                    OutlinedButton(
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(12.dp),
                        onClick = { onPickAvatarUri(null) },
                        modifier = Modifier.weight(1f)
                    ) { Text("恢复默认立绘", color = colors.textPrimary) }
                }
            }
        }

        Text("隐私安全与语音偏好", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "所有数据仅存储在本地（API Key 已启用硬件 Keystore 加密，已关闭系统云备份）。",
                    fontSize = 11.sp,
                    color = colors.textSecondary
                )
                SettingsSwitchRow(
                    title = "出站敏感信息自动脱敏",
                    subtitle = "上传前自动打码手机号、身份证、银行卡与短信验证码",
                    checked = privacyMaskEnabled,
                    onCheckedChange = {
                        privacyMaskEnabled = it
                        onSaveConfig(currentEditedConfig().copy(privacyMaskEnabled = it))
                    }
                )
                SettingsSwitchRow(
                    title = "主动发图识字保留验证码与取件码",
                    subtitle = "用户主动发截图时保留验证码与手机号便于读码（身份证/银行卡仍强制打码）",
                    checked = exemptUserImageOtpMask,
                    onCheckedChange = {
                        exemptUserImageOtpMask = it
                        onSaveConfig(currentEditedConfig().copy(exemptUserImageOtpMask = it))
                    }
                )
                SettingsSwitchRow(
                    title = "允许 Agent 读取与操作屏幕",
                    subtitle = "关闭后将拦截无障碍读屏与模拟点击（敏感银行 App 始终屏蔽）",
                    checked = allowAgentReadScreen,
                    onCheckedChange = {
                        allowAgentReadScreen = it
                        onSaveConfig(currentEditedConfig().copy(allowAgentReadScreen = it))
                    }
                )
                SettingsSwitchRow(
                    title = "允许 Agent 读取剪贴板",
                    subtitle = "关闭后模型无法调用 get_clipboard 获取粘贴板内容",
                    checked = allowAgentReadClipboard,
                    onCheckedChange = {
                        allowAgentReadClipboard = it
                        onSaveConfig(currentEditedConfig().copy(allowAgentReadClipboard = it))
                    }
                )
                SettingsSwitchRow(
                    title = "允许 Agent 读取系统通知摘要",
                    subtitle = "关闭后模型无法查询取件码、账单与通知历史",
                    checked = allowAgentReadNotifications,
                    onCheckedChange = {
                        allowAgentReadNotifications = it
                        onSaveConfig(currentEditedConfig().copy(allowAgentReadNotifications = it))
                    }
                )
                SettingsSwitchRow(
                    title = "回复后语音朗读（TTS）",
                    subtitle = "使用系统原生语音引擎按需朗读回复，零常驻后台耗电",
                    checked = ttsAutoSpeak,
                    onCheckedChange = {
                        ttsAutoSpeak = it
                        onSaveConfig(currentEditedConfig().copy(ttsAutoSpeak = it))
                    }
                )
                OutlinedTextField(
                    value = sttModelName,
                    onValueChange = { sttModelName = it },
                    label = { Text("语音转写兜底模型（可选，无系统语音时）") },
                    placeholder = { Text("默认 whisper-1 / 硅基 FunAudioLLM/SenseVoiceSmall") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                SettingsSwitchRow(
                    title = "夜间免打扰 (${QuietHoursGuard.formatQuietRange(config.quietStartHour, config.quietEndHour)})",
                    subtitle = "免打扰时段内抑制常规主动通知，详细时段可在「权限中心 -> 隐私分项授权」调整",
                    checked = config.quietHoursEnabled,
                    onCheckedChange = {
                        onSaveConfig(currentEditedConfig().copy(quietHoursEnabled = it))
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            val dateStr = SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA).format(Date())
                            backupExportLauncher.launch("cybermate_backup_$dateStr.json")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("导出整包备份", color = colors.cyan, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            backupImportLauncher.launch(arrayOf("application/json", "text/plain"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("从备份恢复", color = colors.textPrimary, fontSize = 12.sp)
                    }
                }
                if (!backupStatus.isNullOrBlank()) {
                    Text(backupStatus, fontSize = 12.sp, color = colors.cyan)
                }
                OutlinedButton(
                    border = BorderStroke(1.dp, colors.red.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("一键清空本地隐私数据", color = colors.red, fontSize = 13.sp)
                }
            }
        }

        Text("API 用量与估算成本", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val todayStats = UsageRepository.snapshotForToday(usageStats)
                val todayCost = UsageRepository.estimateCostCny(
                    config.modelName,
                    todayStats.todayPromptTokens,
                    todayStats.todayCompletionTokens
                )
                val totalCost = UsageRepository.estimateCostCny(
                    config.modelName,
                    usageStats.totalPromptTokens,
                    usageStats.totalCompletionTokens
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "模型：${config.modelName}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    TextButton(onClick = onResetUsage) {
                        Text("清零统计", fontSize = 12.sp, color = colors.cyan)
                    }
                }
                Text(
                    text = "今日调用 ${todayStats.todayRequests} 次 · Token ${todayStats.todayTotalTokens}（输入 ${todayStats.todayPromptTokens} / 输出 ${todayStats.todayCompletionTokens}）· 约 ¥${UsageRepository.formatCny(todayCost)}",
                    fontSize = 12.sp,
                    color = colors.textPrimary
                )
                Text(
                    text = "累计调用 ${usageStats.totalRequests} 次 · Token ${usageStats.totalTokens} · 约 ¥${UsageRepository.formatCny(totalCost)}",
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = dailyBudgetInput,
                        onValueChange = { dailyBudgetInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("每日预算提醒阈值 (¥)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        shape = RoundedCornerShape(10.dp),
                        onClick = { onSaveConfig(currentEditedConfig()) }
                    ) { Text("应用", fontSize = 12.sp) }
                }
                SettingsSwitchRow(
                    title = "超预算自动进入精简省流模式",
                    subtitle = "达到每日预算后自动削减工具定义、历史长度与输出上限",
                    checked = autoLiteModeOnBudget,
                    onCheckedChange = {
                        autoLiteModeOnBudget = it
                        onSaveConfig(currentEditedConfig().copy(autoLiteModeOnBudget = it))
                    }
                )
                SettingsSwitchRow(
                    title = "始终开启精简省流模式",
                    subtitle = "手动强制压缩每轮上下文与回复长度，日常极致省钱",
                    checked = forceLiteMode,
                    onCheckedChange = {
                        forceLiteMode = it
                        onSaveConfig(currentEditedConfig().copy(forceLiteMode = it))
                    }
                )
                SettingsSwitchRow(
                    title = "超预算硬熔断（停止自动与对话调用）",
                    subtitle = "开启后一旦达到每日预算，立即阻断后续模型调用直至调高预算或关闭",
                    checked = hardBudgetFuseEnabled,
                    onCheckedChange = {
                        hardBudgetFuseEnabled = it
                        onSaveConfig(currentEditedConfig().copy(hardBudgetFuseEnabled = it))
                    }
                )
                Text(
                    text = "说明：费用按主流公开单价粗估，实际账单以模型服务商控制台为准。",
                    fontSize = 11.sp,
                    color = colors.textSecondary
                )
            }
        }

        Text("版本与在线更新", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("当前版本 v${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UpdateSource.entries.forEach { src ->
                        AssistChip(
                            onClick = {
                                val oldDefault = updateSource.defaultRepo
                                updateSource = src
                                if (updateRepo.isBlank() || updateRepo == oldDefault) {
                                    updateRepo = src.defaultRepo
                                }
                            },
                            label = {
                                Text(
                                    src.label,
                                    color = if (updateSource == src) colors.cyan else colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = updateRepo,
                    onValueChange = { updateRepo = it },
                    label = { Text("更新仓库 (owner/repo)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        val current = currentEditedConfig()
                        onSaveConfig(current)
                        onCheckUpdate(updateSource, updateRepo)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("检查更新并覆盖安装") }
                if (!updateStatus.isNullOrBlank()) {
                    Text(updateStatus, fontSize = 12.sp, color = colors.cyan)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showClearConfirm) {
        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { showClearConfirm = false },
            title = { Text("确认清空本地数据？", color = colors.textPrimary) },
            text = {
                Text(
                    "将删除所有聊天记录、用户画像、长期记忆、通知记录与自我进化经验（保留 API 连接配置与内置示范技能），不可恢复。",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.red, contentColor = colors.onAccent),
                    onClick = {
                        onClearAllData()
                        showClearConfirm = false
                    }
                ) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("取消", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text(subtitle, fontSize = 11.sp, color = colors.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
