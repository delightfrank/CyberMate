package com.cybermate.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import com.cybermate.app.BuildConfig
import com.cybermate.app.update.ReleaseInfo
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cybermate.app.CyberMateApp
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.ui.screens.AutomationScreen
import com.cybermate.app.ui.screens.ChatScreen
import com.cybermate.app.ui.screens.ProfileScreen
import com.cybermate.app.ui.screens.SettingsScreen
import com.cybermate.app.ui.theme.CyberBg
import com.cybermate.app.ui.theme.CyberSurface
import com.cybermate.app.widget.CyberMateWidgetProvider
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun MainScreen(app: CyberMateApp) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    val petState by app.petRepository.petState.collectAsState()
    val messages by app.chatRepository.messages.collectAsState()
    val rules by app.automationRepository.rules.collectAsState()
    val logs by app.automationRepository.logs.collectAsState()
    val profile by app.memoryRepository.profile.collectAsState()
    val memories by app.memoryRepository.memories.collectAsState()
    val config by app.settingsRepository.configFlow.collectAsState(initial = ApiConfig())

    var isSending by remember { mutableStateOf(false) }
    var chatError by remember { mutableStateOf<String?>(null) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }

    val deviceSnapshot = remember(petState.lastActiveAt) { app.deviceHelper.getSnapshot() }

    Scaffold(
        containerColor = CyberBg,
        bottomBar = {
            NavigationBar(containerColor = CyberSurface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Chat, contentDescription = "搭子") },
                    label = { Text("搭子") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "自动化") },
                    label = { Text("自动化") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Person, contentDescription = "画像") },
                    label = { Text("画像") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "设置") },
                    label = { Text("设置") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> ChatScreen(
                    petState = petState,
                    deviceSnapshot = deviceSnapshot,
                    messages = messages,
                    isSending = isSending,
                    errorText = chatError,
                    onSend = { text ->
                        chatError = null
                        isSending = true
                        scope.launch {
                            val res = app.agentEngine.sendUserMessage(text)
                            if (res.isFailure) {
                                chatError = res.exceptionOrNull()?.message ?: "发送失败"
                            }
                            isSending = false
                        }
                    },
                    onClear = { app.chatRepository.clear() }
                )
                1 -> AutomationScreen(
                    rules = rules,
                    logs = logs,
                    onToggle = { id, enabled ->
                        app.automationRepository.toggleRule(id, enabled)
                        app.automationRepository.getRule(id)?.let { app.scheduler.scheduleRule(it) }
                    },
                    onRunNow = { id -> app.scheduler.runNow(id) },
                    onDelete = { id ->
                        app.scheduler.cancelRule(id)
                        app.automationRepository.deleteRule(id)
                    },
                    onCreateRule = { name, type, value, prompt ->
                        val rule = AutomationRule(
                            id = UUID.randomUUID().toString(),
                            name = name,
                            triggerType = type,
                            triggerValue = value,
                            actionPrompt = prompt,
                            enabled = true
                        )
                        app.automationRepository.addRule(rule)
                        app.scheduler.scheduleRule(rule)
                    }
                )
                2 -> ProfileScreen(
                    profile = profile,
                    memories = memories,
                    onSaveProfile = { updated ->
                        app.memoryRepository.updateProfile { updated }
                    },
                    onAddMemory = { content, cat ->
                        app.memoryRepository.addMemory(content, cat)
                    },
                    onDeleteMemory = { id ->
                        app.memoryRepository.deleteMemory(id)
                    }
                )
                3 -> SettingsScreen(
                    config = config,
                    testStatus = testStatus,
                    updateStatus = updateStatus,
                    onSaveConfig = { newCfg ->
                        scope.launch {
                            app.settingsRepository.saveConfig(newCfg)
                            app.petRepository.updateAppearance(newCfg.companionName, newCfg.personaPreset)
                            CyberMateWidgetProvider.refreshAll(app)
                            testStatus = "配置已保存"
                        }
                    },
                    onTestConnection = { testCfg ->
                        testStatus = "正在测试连接..."
                        scope.launch {
                            val res = app.openAiClient.testConnection(testCfg)
                            testStatus = res.fold(
                                onSuccess = { "✅ 连接成功：$it" },
                                onFailure = { "❌ ${it.message}" }
                            )
                        }
                    },
                    onPickAvatarUri = { uri ->
                        app.petRepository.setCustomAvatarUri(uri)
                    },
                    onCheckUpdate = { source, repo ->
                        updateStatus = "正在从 ${source.label} 检查更新..."
                        scope.launch {
                            val res = app.updateManager.checkForUpdate(source, repo, BuildConfig.VERSION_NAME)
                            res.fold(
                                onSuccess = { result ->
                                    if (result.hasUpdate && result.latest != null) {
                                        availableRelease = result.latest
                                        updateStatus = "发现新版本 v${result.latest.versionName}"
                                    } else {
                                        updateStatus = if (result.latest == null) {
                                            "仓库暂无已发布的 Release 版本"
                                        } else {
                                            "✅ 当前已是最新版本 (v${BuildConfig.VERSION_NAME})"
                                        }
                                    }
                                },
                                onFailure = { err ->
                                    updateStatus = "❌ ${err.message}"
                                }
                            )
                        }
                    }
                )
            }
        }
    }

    availableRelease?.let { release ->
        AlertDialog(
            onDismissRequest = { if (downloadProgress == null) availableRelease = null },
            title = { Text("发现新版本 v${release.versionName}") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(release.changelog)
                    downloadProgress?.let { prog ->
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth())
                        Text("正在下载安装包 ${(prog * 100).toInt()}%...")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = downloadProgress == null,
                    onClick = {
                        downloadProgress = 0f
                        scope.launch {
                            val dl = app.updateManager.downloadApk(
                                context = app,
                                url = release.apkDownloadUrl,
                                versionName = release.versionName,
                                onProgress = { downloadProgress = it }
                            )
                            downloadProgress = null
                            dl.fold(
                                onSuccess = { file ->
                                    val hint = app.updateManager.installApk(app, file)
                                    if (hint != null) updateStatus = hint
                                    availableRelease = null
                                },
                                onFailure = { err ->
                                    updateStatus = "❌ ${err.message}"
                                    availableRelease = null
                                }
                            )
                        }
                    }
                ) { Text("立即下载并覆盖安装") }
            },
            dismissButton = {
                TextButton(
                    enabled = downloadProgress == null,
                    onClick = { availableRelease = null }
                ) { Text("稍后再说") }
            }
        )
    }
}
