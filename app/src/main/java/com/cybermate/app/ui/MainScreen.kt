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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cybermate.app.BuildConfig
import com.cybermate.app.CyberMateApp
import com.cybermate.app.agent.ConfirmationDecision
import com.cybermate.app.automation.AutomationScheduler
import com.cybermate.app.data.AttachmentHelper
import com.cybermate.app.data.AutomationDiagnostics
import com.cybermate.app.data.BackupManager
import com.cybermate.app.data.NotificationRepository
import com.cybermate.app.data.PermissionHelper
import com.cybermate.app.data.PreparedFile
import com.cybermate.app.data.PreparedImage
import com.cybermate.app.data.UsageRepository
import com.cybermate.app.data.VoiceAssistantHelper
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.ThemeMode
import com.cybermate.app.model.TriggerType
import com.cybermate.app.ui.components.CyberPetAvatar
import com.cybermate.app.ui.screens.AutomationScreen
import com.cybermate.app.ui.screens.ChatScreen
import com.cybermate.app.ui.screens.PermissionsScreen
import com.cybermate.app.ui.screens.ProfileScreen
import com.cybermate.app.ui.screens.SettingsScreen
import com.cybermate.app.ui.screens.SkillsScreen
import com.cybermate.app.ui.theme.AppTheme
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
    val sessions by app.chatRepository.sessions.collectAsState()
    val activeSessionId by app.chatRepository.activeSessionId.collectAsState()
    val messages by app.chatRepository.messages.collectAsState()
    val rules by app.automationRepository.rules.collectAsState()
    val logs by app.automationRepository.logs.collectAsState()
    val notifications by app.notificationRepository.notifications.collectAsState()
    val profile by app.memoryRepository.profile.collectAsState()
    val memories by app.memoryRepository.memories.collectAsState()
    val skills by app.skillRepository.skills.collectAsState()
    val lessons by app.evolutionRepository.lessons.collectAsState()
    val plans by app.planRepository.plans.collectAsState()
    val usageStats by app.usageRepository.stats.collectAsState()
    val pendingConfirmation by app.agentEngine.pendingConfirmation.collectAsState()
    val liveProgress by app.agentEngine.liveProgress.collectAsState()
    val streamingText by app.agentEngine.streamingText.collectAsState()
    val streamingReasoning by app.agentEngine.streamingReasoning.collectAsState()
    val evolutionNotice by app.agentEngine.latestEvolutionNotice.collectAsState()
    val config by app.settingsRepository.configFlow.collectAsState(initial = ApiConfig())
    val incomingShare by app.incomingShare.collectAsState()
    val colors = AppTheme.colors
    val voiceHelper = remember(context) { VoiceAssistantHelper(context.applicationContext) }

    LaunchedEffect(incomingShare?.id) {
        val incoming = incomingShare ?: return@LaunchedEffect
        if (incoming.openPermissionsTab) {
            selectedTab = 4
            app.consumeIncomingShare()
        } else {
            selectedTab = 0
        }
    }

    DisposableEffect(Unit) {
        onDispose { voiceHelper.release() }
    }

    var isSending by remember { mutableStateOf(false) }
    var chatError by remember { mutableStateOf<String?>(null) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var verifyStatus by remember { mutableStateOf<String?>(null) }
    var confirmDemoResult by remember { mutableStateOf<String?>(null) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }

    fun computeCriticalPermHint(): String? {
        val all = PermissionHelper.checkAll(context).associateBy { it.id }
        val missing = mutableListOf<String>()
        if (all["notification"]?.isGranted == false) missing.add("通知提醒")
        if (all["exact_alarm"]?.isGranted == false) missing.add("精准闹钟")
        if (all["accessibility"]?.isGranted == false) missing.add("无障碍服务")
        if (all["notif_listener"]?.isGranted == false) missing.add("通知使用权")
        return if (missing.isEmpty()) null else "以下权限未开启或已失效：${missing.joinToString("、")}"
    }

    var missingPermCount by remember {
        mutableIntStateOf(PermissionHelper.checkAll(context).count { !it.isGranted })
    }
    var missingCriticalPermHint by remember {
        mutableStateOf(computeCriticalPermHint())
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                missingPermCount = PermissionHelper.checkAll(context).count { !it.isGranted }
                missingCriticalPermHint = computeCriticalPermHint()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val deviceSnapshot = remember(petState.lastActiveAt) { app.deviceHelper.getSnapshot() }

    val navItems = listOf(
        DrawerNavItem(0, "对话", Icons.Default.Home),
        DrawerNavItem(1, "自动化规则", Icons.Default.Star),
        DrawerNavItem(2, "技能与进化", Icons.Default.Build),
        DrawerNavItem(3, "画像与记忆", Icons.Default.Person),
        DrawerNavItem(4, "权限中心", Icons.Default.Lock),
        DrawerNavItem(5, "设置与更新", Icons.Default.Settings)
    )

    fun dispatchChatPrompt(
        text: String,
        images: List<PreparedImage> = emptyList(),
        files: List<PreparedFile> = emptyList()
    ) {
        selectedTab = 0
        chatError = null
        isSending = true
        voiceHelper.stopSpeaking()
        scope.launch {
            val res = app.agentEngine.sendUserMessage(text, images, files)
            res.fold(
                onSuccess = { msg ->
                    if (config.ttsAutoSpeak) {
                        voiceHelper.speak(msg.content)
                    }
                },
                onFailure = { err ->
                    chatError = err.message ?: "发送失败"
                }
            )
            isSending = false
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = colors.surface,
                drawerContentColor = colors.textPrimary,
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
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Lv.${petState.level} · ${petState.mood.label} · ${deviceSnapshot.batteryPct}%",
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                        }
                    }

                    HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 10.dp))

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
                                    if (item.index == 4 && missingPermCount > 0) {
                                        Surface(
                                            color = colors.amber.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "$missingPermCount 待开启",
                                                fontSize = 11.sp,
                                                color = colors.amber,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else if (item.index == 2) {
                                        Surface(
                                            color = colors.cyan.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "${skills.size}技能",
                                                fontSize = 10.sp,
                                                color = colors.cyan,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = colors.surfaceElevated,
                                unselectedContainerColor = Color.Transparent,
                                selectedIconColor = colors.textPrimary,
                                unselectedIconColor = colors.textSecondary,
                                selectedTextColor = colors.textPrimary,
                                unselectedTextColor = colors.textSecondary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "最近对话",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        items(sessions.filter { it.messages.isNotEmpty() || it.id == activeSessionId }, key = { it.id }) { sess ->
                            val isActive = sess.id == activeSessionId && selectedTab == 0
                            Surface(
                                color = if (isActive) colors.surfaceElevated else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clickable {
                                        app.chatRepository.selectSession(sess.id)
                                        selectedTab = 0
                                        scope.launch { drawerState.close() }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                ) {
                                    Text(
                                        text = sess.title,
                                        fontSize = 13.sp,
                                        color = if (isActive) colors.textPrimary else colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (sessions.size > 1 || sess.messages.isNotEmpty()) {
                                        IconButton(
                                            onClick = { app.chatRepository.deleteSession(sess.id) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "删除会话",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 日/夜/跟随系统快捷切换胶囊
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = config.themeMode == mode
                            Surface(
                                color = if (selected) colors.surfaceElevated else Color.Transparent,
                                border = BorderStroke(1.dp, if (selected) colors.cyan else colors.border),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        scope.launch {
                                            app.settingsRepository.saveConfig(config.copy(themeMode = mode))
                                        }
                                    }
                            ) {
                                Text(
                                    text = when (mode) {
                                        ThemeMode.SYSTEM -> "系统"
                                        ThemeMode.LIGHT -> "☀️日间"
                                        ThemeMode.DARK -> "🌙夜间"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) colors.cyan else colors.textSecondary,
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        text = "CyberMate v${BuildConfig.VERSION_NAME} · ${config.themeSkin.label}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                    Text(
                        text = "模型：${config.modelName}",
                        fontSize = 11.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor = colors.bg,
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = colors.bg,
                        titleContentColor = colors.textPrimary,
                        navigationIconContentColor = colors.textPrimary,
                        actionIconContentColor = colors.textPrimary
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "打开菜单")
                        }
                    },
                    title = {
                        when (selectedTab) {
                            0 -> Surface(
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.border),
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
                                        color = colors.textPrimary
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (showPetPanel) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = "切换搭子面板",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            1 -> Text("自动化规则", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            2 -> Text("技能与进化", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            3 -> Text("画像与记忆", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            4 -> Text("权限中心", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            else -> Text("设置与更新", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                    },
                    actions = {
                        if (selectedTab == 0) {
                            IconButton(onClick = { app.chatRepository.newSession() }) {
                                Icon(Icons.Default.Add, contentDescription = "新对话")
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding)) {
                when (selectedTab) {
                    0 -> {
                        val todayStats = UsageRepository.snapshotForToday(usageStats)
                        val todayCost = UsageRepository.estimateCostCny(
                            config.modelName,
                            todayStats.todayPromptTokens,
                            todayStats.todayCompletionTokens
                        )
                        val isOverBudget = todayCost >= config.dailyBudgetCny
                        val isLiteModeActive = com.cybermate.app.agent.AgentEngine.isLiteModeActive(config, todayCost)
                        val todayUsageLabel = if (todayStats.todayRequests > 0) {
                            "今日 ¥${UsageRepository.formatCny(todayCost)} · ${todayStats.todayRequests}次"
                        } else ""
                        val recentPickups = remember(notifications) {
                            NotificationRepository.filterRecentPickupCodes(notifications, hours = 24)
                        }
                        val nextActiveRule = remember(rules) {
                            rules.firstOrNull { it.enabled && !it.archived }
                        }
                        val dailyBriefingHint = remember(recentPickups, nextActiveRule) {
                            buildList {
                                if (recentPickups.isNotEmpty()) {
                                    val codeHint = recentPickups.first().extractedCode?.takeIf { it.isNotBlank() }
                                        ?: recentPickups.first().title.take(10)
                                    add("待取快递 ${recentPickups.size} 个($codeHint)")
                                }
                                if (nextActiveRule != null) {
                                    val nextLabel = AutomationScheduler.formatNextTriggerLabel(
                                        nextActiveRule.triggerType,
                                        nextActiveRule.triggerValue
                                    )
                                    if (nextLabel.isNotBlank()) add("${nextActiveRule.name} $nextLabel")
                                }
                            }.joinToString(" · ")
                        }
                        ChatScreen(
                            petState = petState,
                            deviceSnapshot = deviceSnapshot,
                            messages = messages,
                            isSending = isSending,
                            modelName = config.modelName,
                            hasVisionModel = AttachmentHelper.resolveVisionApiConfig(config) != null,
                            skills = skills,
                            todayUsageLabel = todayUsageLabel,
                            isOverBudget = isOverBudget,
                            isLiteModeActive = isLiteModeActive,
                            onStartNewChat = { app.chatRepository.newSession() },
                            voiceHelper = voiceHelper,
                            onTranscribeAudio = { audioFile ->
                                app.openAiClient.transcribeAudio(config, audioFile)
                            },
                            incomingShare = incomingShare,
                            onConsumeIncomingShare = { app.consumeIncomingShare() },
                            dailyBriefingHint = dailyBriefingHint,
                            streamingText = streamingText,
                            streamingReasoning = streamingReasoning,
                            liveProgress = liveProgress,
                            evolutionNotice = evolutionNotice,
                            errorText = chatError,
                            showPetPanel = showPetPanel,
                            missingCriticalPermHint = missingCriticalPermHint,
                            onOpenPermissions = { selectedTab = 4 },
                            activePlan = plans.firstOrNull { it.status == "ACTIVE" || it.status == "PAUSED" },
                            onTogglePausePlan = { plan ->
                                val nextStatus = if (plan.status == "PAUSED") "ACTIVE" else "PAUSED"
                                app.planRepository.setPlanStatus(plan.id, nextStatus)
                            },
                            onResumePlanInChat = { plan ->
                                if (plan.status == "PAUSED") {
                                    app.planRepository.setPlanStatus(plan.id, "ACTIVE")
                                }
                                dispatchChatPrompt(
                                    "请继续推进任务计划「${plan.goal}」(plan_id=${plan.id}) 未完成的步骤，并在完成后调用 update_plan_step 给出客观回执。"
                                )
                            },
                            onCancelPlan = { plan ->
                                app.planRepository.setPlanStatus(plan.id, "CANCELLED")
                            },
                            pendingConfirmation = pendingConfirmation,
                            onResolveConfirmation = { decision ->
                                app.agentEngine.resolveConfirmation(decision)
                            },
                            onSend = ::dispatchChatPrompt,
                            onStop = {
                                voiceHelper.stopSpeaking()
                                app.agentEngine.requestEmergencyStop()
                            },
                            onDismissEvolutionNotice = {
                                app.agentEngine.dismissEvolutionNotice()
                            },
                            onRegenerate = {
                                if (!isSending) {
                                    chatError = null
                                    isSending = true
                                    scope.launch {
                                        val res = app.agentEngine.regenerateLastReply()
                                        if (res.isFailure) {
                                            chatError = res.exceptionOrNull()?.message ?: "重试失败"
                                        }
                                        isSending = false
                                    }
                                }
                            },
                            onSaveAsSkill = { msg ->
                                val toolsUsed = msg.toolLogs.joinToString(" -> ") { it.toolName }
                                dispatchChatPrompt(
                                    "请把刚才完成的流程（涉及工具：$toolsUsed）使用 create_skill 总结并保存为一个可复用的自定义技能，方便以后一键调用。"
                                )
                            },
                            onCopyText = { text ->
                                app.deviceHelper.setClipboardText(text)
                            },
                            onPositiveFeedback = {
                                app.petRepository.addExp(5, completedTask = false)
                            },
                            onNegativeFeedback = { cat, correction ->
                                app.evolutionRepository.addLesson(cat, correction, source = "user_feedback")
                            }
                        )
                    }
                    1 -> AutomationScreen(
                        rules = rules,
                        logs = logs,
                        notifications = notifications,
                        onToggle = { id, enabled ->
                            app.automationRepository.toggleRule(id, enabled)
                            app.automationRepository.getRule(id)?.let { rule ->
                                app.scheduler.scheduleRule(rule)
                                if (!enabled) {
                                    app.memoryRepository.expireMemoriesForRule(rule.id, rule.name)
                                }
                            }
                        },
                        onRunNow = { id ->
                            val rule = app.automationRepository.getRule(id)
                            app.scheduler.runNow(id, isTestRun = true)
                            val activeCount = app.automationRepository.rules.value.count { it.enabled }
                            val preflight = AutomationDiagnostics.runPreflight(context, config, activeCount)
                            if (rule != null) {
                                "已派发「${rule.name}」无损试跑（不消耗正式定时次数，请稍候在下方执行历史或通知栏查看结果）。\n${preflight.summaryText}"
                            } else {
                                preflight.summaryText
                            }
                        },
                        onRunPreflight = {
                            val activeCount = app.automationRepository.rules.value.count { it.enabled }
                            AutomationDiagnostics.runPreflight(context, config, activeCount)
                        },
                        detectConflicts = { candidate -> app.automationRepository.detectConflicts(candidate) },
                        onArchiveRule = { id, archived ->
                            if (archived) {
                                app.scheduler.cancelRule(id)
                                app.automationRepository.getRule(id)?.let { rule ->
                                    app.memoryRepository.expireMemoriesForRule(rule.id, rule.name)
                                }
                            }
                            app.automationRepository.archiveRule(id, archived)
                        },
                        onArchiveAllDisabled = {
                            app.automationRepository.archiveAllDisabled()
                        },
                        onDelete = { id ->
                            app.automationRepository.getRule(id)?.let { rule ->
                                app.memoryRepository.expireMemoriesForRule(rule.id, rule.name)
                            }
                            app.scheduler.cancelRule(id)
                            app.automationRepository.deleteRule(id)
                        },
                        onCreateRule = { name, type, value, prompt, maxRuns, stopOnSuccess, maxRetries ->
                            val parsed = if (type == TriggerType.ONE_SHOT_TIME) {
                                AutomationScheduler.parseOneShotTrigger(value)
                            } else null
                            val finalValue = parsed?.normalizedValue ?: value
                            val rule = AutomationRule(
                                id = UUID.randomUUID().toString(),
                                name = name,
                                triggerType = type,
                                triggerValue = finalValue,
                                scheduledTriggerAt = parsed?.triggerAtMillis,
                                actionPrompt = prompt,
                                enabled = true,
                                maxRuns = maxRuns,
                                stopOnSuccess = stopOnSuccess,
                                maxRetries = maxRetries
                            )
                            app.automationRepository.addRule(rule)
                            app.scheduler.scheduleRule(rule)
                        },
                        onClearNotifications = { app.notificationRepository.clear() }
                    )
                    2 -> SkillsScreen(
                        skills = skills,
                        lessons = lessons,
                        plans = plans,
                        verifyStatus = verifyStatus,
                        onCreateSkill = { name, desc, type, schema, content, sampleParams, expectedKw ->
                            app.skillRepository.createOrUpdateSkill(
                                name = name,
                                description = desc,
                                type = type,
                                parametersSchema = schema,
                                content = content,
                                sampleParamsJson = sampleParams,
                                expectedKeyword = expectedKw
                            )
                        },
                        onVerifySkill = { id ->
                            verifyStatus = "正在执行验证用例..."
                            scope.launch {
                                verifyStatus = app.toolRegistry.verifySkillById(id)
                            }
                        },
                        onVerifyAllSkills = {
                            verifyStatus = "正在逐项运行 ${skills.size} 个技能验证用例..."
                            scope.launch {
                                var passCnt = 0
                                var failCnt = 0
                                val failedNames = mutableListOf<String>()
                                for (s in app.skillRepository.skills.value) {
                                    val res = app.toolRegistry.verifySkillById(s.id)
                                    if (res.startsWith("✅")) passCnt += 1
                                    else {
                                        failCnt += 1
                                        failedNames.add(s.name)
                                    }
                                }
                                verifyStatus = if (failCnt == 0) {
                                    "✅ 全部 $passCnt 个技能验证通过"
                                } else {
                                    "⚠️ 验证完成：$passCnt 个通过，$failCnt 个未通过 (${failedNames.joinToString("、")})"
                                }
                            }
                        },
                        onDeleteSkill = { id -> app.skillRepository.deleteSkill(id) },
                        onRunSkillInChat = ::dispatchChatPrompt,
                        onAddLesson = { cat, content ->
                            app.evolutionRepository.addLesson(cat, content, source = "user_feedback")
                        },
                        onDeleteLesson = { id -> app.evolutionRepository.deleteLesson(id) },
                        onDeletePlan = { id -> app.planRepository.deletePlan(id) }
                    )
                    3 -> ProfileScreen(
                        profile = profile,
                        memories = memories,
                        onSaveProfile = { updated ->
                            app.memoryRepository.updateProfile { updated }
                        },
                        onUpdateField = { field, value, reason ->
                            app.memoryRepository.updateProfileField(field, value, reason)
                        },
                        onAddMemory = { content, cat ->
                            app.memoryRepository.addMemory(content, cat)
                        },
                        onDeleteMemory = { id ->
                            app.memoryRepository.deleteMemory(id)
                        },
                        onPruneExpiredMemories = {
                            app.memoryRepository.pruneExpiredMemories()
                        },
                        onDeduplicateMemories = {
                            app.memoryRepository.deduplicateAndMergeMemories()
                        },
                        onClearAllMemories = {
                            app.memoryRepository.clearMemoriesOnly()
                        },
                        onExportMemories = {
                            app.deviceHelper.setClipboardText(app.memoryRepository.exportAsMarkdown())
                        }
                    )
                    4 -> PermissionsScreen(
                        config = config,
                        onUpdateConfig = { newCfg ->
                            scope.launch { app.settingsRepository.saveConfig(newCfg) }
                        },
                        onRemoveTrustedAction = { key ->
                            scope.launch { app.settingsRepository.removeTrustedActionKey(key) }
                        },
                        onTestSafetyConfirmation = {
                            scope.launch {
                                confirmDemoResult = app.agentEngine.testConfirmationCard()
                            }
                        }
                    )
                    else -> SettingsScreen(
                        config = config,
                        usageStats = usageStats,
                        testStatus = testStatus,
                        updateStatus = updateStatus,
                        backupStatus = backupStatus,
                        onThemeChange = { mode, skin ->
                            scope.launch {
                                app.settingsRepository.saveConfig(config.copy(themeMode = mode, themeSkin = skin))
                            }
                        },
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
                        onResetUsage = {
                            app.usageRepository.reset()
                        },
                        onClearAllData = {
                            app.clearAllLocalData()
                            testStatus = "已清空全部本地对话、记忆与进化数据"
                        },
                        onExportBackup = { uri ->
                            scope.launch {
                                val jsonStr = BackupManager.exportJson(
                                    appVersion = BuildConfig.VERSION_NAME,
                                    memoryRepo = app.memoryRepository,
                                    autoRepo = app.automationRepository,
                                    skillRepo = app.skillRepository,
                                    evoRepo = app.evolutionRepository,
                                    planRepo = app.planRepository
                                )
                                backupStatus = runCatching {
                                    app.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                                        it.write(jsonStr)
                                    } ?: throw IllegalStateException("无法打开写入流")
                                }.fold(
                                    onSuccess = {
                                        "✅ 已导出完整本地备份（不含 API 密钥），含记忆 ${app.memoryRepository.memories.value.size} 条、规则 ${app.automationRepository.rules.value.size} 条、技能 ${app.skillRepository.skills.value.size} 个"
                                    },
                                    onFailure = { err -> "❌ 备份导出失败：${err.message}" }
                                )
                            }
                        },
                        onImportBackup = { uri ->
                            scope.launch {
                                val raw = runCatching {
                                    app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                                        it.readText()
                                    }.orEmpty()
                                }.getOrDefault("")
                                backupStatus = BackupManager.importJson(
                                    rawJson = raw,
                                    memoryRepo = app.memoryRepository,
                                    autoRepo = app.automationRepository,
                                    skillRepo = app.skillRepository,
                                    evoRepo = app.evolutionRepository,
                                    planRepo = app.planRepository
                                ).fold(
                                    onSuccess = { summary ->
                                        app.scheduler.rescheduleAllEnabled(app.automationRepository.rules.value)
                                        CyberMateWidgetProvider.refreshAll(app)
                                        "✅ 已恢复数据：记忆 ${summary.memoryCount} 条、规则 ${summary.ruleCount} 条、技能 ${summary.skillCount} 个、经验 ${summary.lessonCount} 条、计划 ${summary.planCount} 个"
                                    },
                                    onFailure = { err -> "❌ 恢复失败：${err.message}" }
                                )
                            }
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
            containerColor = colors.surface,
            onDismissRequest = { if (downloadProgress == null) availableRelease = null },
            title = { Text("发现新版本 v${release.versionName}", color = colors.textPrimary) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(release.changelog, color = colors.textSecondary, fontSize = 13.sp)
                    downloadProgress?.let { prog ->
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { prog },
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.cyan
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("正在下载安装包 ${(prog * 100).toInt()}%...", color = colors.textPrimary, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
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
                ) { Text("稍后再说", color = colors.textSecondary) }
            }
        )
    }

    confirmDemoResult?.let { resultText ->
        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { confirmDemoResult = null },
            title = { Text("安全确认卡片演练完成", color = colors.green, fontSize = 15.sp) },
            text = { Text(resultText, color = colors.textPrimary, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { confirmDemoResult = null }) {
                    Text("确定", color = colors.cyan)
                }
            }
        )
    }

    if (selectedTab != 0) {
        pendingConfirmation?.let { confirm ->
            AlertDialog(
                containerColor = colors.surface,
                onDismissRequest = { app.agentEngine.resolveConfirmation(ConfirmationDecision.DENY) },
                title = { Text("⚠️ ${confirm.actionTitle}", color = colors.amber, fontSize = 16.sp) },
                text = { Text(confirm.detail, color = colors.textPrimary, fontSize = 13.sp, lineHeight = 19.sp) },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { app.agentEngine.resolveConfirmation(ConfirmationDecision.ALLOW_ALWAYS) }
                        ) { Text("以后都允许", color = colors.cyan) }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = colors.amber, contentColor = colors.onAccent),
                            onClick = { app.agentEngine.resolveConfirmation(ConfirmationDecision.ALLOW_ONCE) }
                        ) { Text("这次允许") }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { app.agentEngine.resolveConfirmation(ConfirmationDecision.DENY) }) {
                        Text("拒绝操作", color = colors.red)
                    }
                }
            )
        }
    }
}
