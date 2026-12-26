package com.cybermate.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cybermate.app.BuildConfig
import com.cybermate.app.CyberMateApp
import com.cybermate.app.data.PermissionHelper
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.ui.components.CyberPetAvatar
import com.cybermate.app.ui.screens.AutomationScreen
import com.cybermate.app.ui.screens.ChatScreen
import com.cybermate.app.ui.screens.PermissionsScreen
import com.cybermate.app.ui.screens.ProfileScreen
import com.cybermate.app.ui.screens.SettingsScreen
import com.cybermate.app.ui.theme.ChatBg
import com.cybermate.app.ui.theme.ChatBorder
import com.cybermate.app.ui.theme.ChatSurface
import com.cybermate.app.ui.theme.ChatSurfaceElevated
import com.cybermate.app.ui.theme.ChatTextPrimary
import com.cybermate.app.ui.theme.ChatTextSecondary
import com.cybermate.app.ui.theme.CyberAmber
import com.cybermate.app.ui.theme.CyberCyan
import com.cybermate.app.update.ReleaseInfo
import com.cybermate.app.widget.CyberMateWidgetProvider
import kotlinx.coroutines.launch
import java.util.UUID

private data class DrawerNavItem(
    val index: Int,
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(app: CyberMateApp) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showPetPanel by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val petState by app.petRepository.petState.collectAsState()
    val messages by app.chatRepository.messages.collectAsState()
    val rules by app.automationRepository.rules.collectAsState()
    val logs by app.automationRepository.logs.collectAsState()
    val notifications by app.notificationRepository.notifications.collectAsState()
    val profile by app.memoryRepository.profile.collectAsState()
    val memories by app.memoryRepository.memories.collectAsState()
    val config by app.settingsRepository.configFlow.collectAsState(initial = ApiConfig())

    var isSending by remember { mutableStateOf(false) }
    var chatError by remember { mutableStateOf<String?>(null) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var missingPermCount by remember {
        mutableIntStateOf(PermissionHelper.checkAll(context).count { !it.isGranted })
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                missingPermCount = PermissionHelper.checkAll(context).count { !it.isGranted }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val deviceSnapshot = remember(petState.lastActiveAt) { app.deviceHelper.getSnapshot() }

    val navItems = listOf(
        DrawerNavItem(0, "对话", Icons.Default.Home),
        DrawerNavItem(1, "自动化规则", Icons.Default.Star),
        DrawerNavItem(2, "画像与记忆", Icons.Default.Person),
        DrawerNavItem(3, "权限中心", Icons.Default.Lock),
        DrawerNavItem(4, "设置与更新", Icons.Default.Settings)
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = ChatSurface,
                drawerContentColor = ChatTextPrimary,
                modifier = Modifier.width(290.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    // 抽屉顶部搭子摘要卡片
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        CyberPetAvatar(
                            mood = petState.mood,
                            preset = petState.presetStyle,
                            customAvatarUri = petState.customAvatarUri,
                            size = 44.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = petState.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ChatTextPrimary
                            )
                            Text(
                                text = "Lv.${petState.level} · ${petState.mood.label} · ${deviceSnapshot.batteryPct}%",
                                fontSize = 12.sp,
                                color = ChatTextSecondary
                            )
                        }
                    }

                    HorizontalDivider(color = ChatBorder, modifier = Modifier.padding(vertical = 10.dp))

                    navItems.forEach { item ->
                        NavigationDrawerItem(
                            selected = selectedTab == item.index,
                            onClick = {
                                selectedTab = item.index
                                scope.launch { drawerState.close() }
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.label, fontSize = 14.sp)
                                    if (item.index == 3 && missingPermCount > 0) {
                                        Surface(
                                            color = CyberAmber.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "$missingPermCount 待开启",
                                                fontSize = 11.sp,
                                                color = CyberAmber,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = ChatSurfaceElevated,
                                unselectedContainerColor = Color.Transparent,
                                selectedIconColor = ChatTextPrimary,
                                unselectedIconColor = ChatTextSecondary,
                                selectedTextColor = ChatTextPrimary,
                                unselectedTextColor = ChatTextSecondary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    Spacer(Modifier.weight(1f))
                    HorizontalDivider(color = ChatBorder, modifier = Modifier.padding(vertical = 10.dp))
                    Text(
                        text = "CyberMate v${BuildConfig.VERSION_NAME}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ChatTextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                    Text(
                        text = "模型：${config.modelName}",
                        fontSize = 11.sp,
                        color = ChatTextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor = ChatBg,
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = ChatBg,
                        titleContentColor = ChatTextPrimary,
                        navigationIconContentColor = ChatTextPrimary,
                        actionIconContentColor = ChatTextPrimary
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "打开菜单")
                        }
                    },
                    title = {
                        when (selectedTab) {
                            0 -> Surface(
                                color = ChatSurface,
                                border = BorderStroke(1.dp, ChatBorder),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clickable { showPetPanel = !showPetPanel }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "${petState.mood.emoji} ${petState.name}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ChatTextPrimary
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (showPetPanel) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = "切换搭子面板",
                                        tint = ChatTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            1 -> Text("自动化规则", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            2 -> Text("画像与记忆", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            3 -> Text("权限中心", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            else -> Text("设置与更新", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                    },
                    actions = {
                        if (selectedTab == 0) {
                            IconButton(onClick = { app.chatRepository.clear() }) {
                                Icon(Icons.Default.Add, contentDescription = "新对话")
                            }
                        }
                    }
                )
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
                        showPetPanel = showPetPanel,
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
                        onStop = {
                            app.agentEngine.requestEmergencyStop()
                        }
                    )
                    1 -> AutomationScreen(
                        rules = rules,
                        logs = logs,
                        notifications = notifications,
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
                        },
                        onClearNotifications = { app.notificationRepository.clear() }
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
                    3 -> PermissionsScreen()
                    else -> SettingsScreen(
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
    }

    availableRelease?.let { release ->
        AlertDialog(
            containerColor = ChatSurface,
            onDismissRequest = { if (downloadProgress == null) availableRelease = null },
            title = { Text("发现新版本 v${release.versionName}", color = ChatTextPrimary) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(release.changelog, color = ChatTextSecondary, fontSize = 13.sp)
                    downloadProgress?.let { prog ->
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { prog },
                            modifier = Modifier.fillMaxWidth(),
                            color = CyberCyan
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("正在下载安装包 ${(prog * 100).toInt()}%...", color = ChatTextPrimary, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ChatTextPrimary, contentColor = ChatBg),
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
                ) { Text("稍后再说", color = ChatTextSecondary) }
            }
        )
    }
}
