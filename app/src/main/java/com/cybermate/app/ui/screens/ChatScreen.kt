package com.cybermate.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.cybermate.app.BuildConfig
import com.cybermate.app.IncomingSharePayload
import com.cybermate.app.accessibility.CyberMateAccessibilityService
import com.cybermate.app.agent.ConfirmationDecision
import com.cybermate.app.agent.PendingConfirmation
import com.cybermate.app.data.AttachmentHelper
import com.cybermate.app.data.DeviceSnapshot
import com.cybermate.app.data.PermissionHelper
import com.cybermate.app.data.PreparedFile
import com.cybermate.app.data.PreparedImage
import com.cybermate.app.data.SkillRepository
import com.cybermate.app.data.VoiceAssistantHelper
import com.cybermate.app.model.AgentPlan
import com.cybermate.app.model.AttachmentKind
import com.cybermate.app.model.ChatMessage
import com.cybermate.app.model.CustomSkill
import com.cybermate.app.model.PlanStepStatus
import kotlinx.coroutines.launch
import com.cybermate.app.model.LessonCategory
import com.cybermate.app.model.PetState
import com.cybermate.app.ui.components.ComposerIcons
import com.cybermate.app.ui.components.CyberPetAvatar
import com.cybermate.app.ui.components.MarkdownText
import com.cybermate.app.ui.theme.AppTheme
import coil.compose.AsyncImage
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    petState: PetState,
    deviceSnapshot: DeviceSnapshot,
    messages: List<ChatMessage>,
    isSending: Boolean,
    modelName: String = "",
    hasVisionModel: Boolean = false,
    skills: List<CustomSkill> = emptyList(),
    todayUsageLabel: String = "",
    isOverBudget: Boolean = false,
    isLiteModeActive: Boolean = false,
    onStartNewChat: () -> Unit = {},
    voiceHelper: VoiceAssistantHelper? = null,
    onTranscribeAudio: (suspend (File) -> Result<String>)? = null,
    incomingShare: IncomingSharePayload? = null,
    onConsumeIncomingShare: () -> Unit = {},
    dailyBriefingHint: String = "",
    streamingText: String = "",
    streamingReasoning: String = "",
    liveProgress: String? = null,
    evolutionNotice: String? = null,
    missingCriticalPermHint: String? = null,
    onOpenPermissions: () -> Unit = {},
    activePlan: AgentPlan? = null,
    onTogglePausePlan: (AgentPlan) -> Unit = {},
    onResumePlanInChat: (AgentPlan) -> Unit = {},
    onCancelPlan: (AgentPlan) -> Unit = {},
    pendingConfirmation: PendingConfirmation? = null,
    onResolveConfirmation: (ConfirmationDecision) -> Unit = {},
    errorText: String?,
    showPetPanel: Boolean,
    onSend: (String, List<PreparedImage>, List<PreparedFile>) -> Unit,
    onStop: () -> Unit,
    onDismissEvolutionNotice: () -> Unit = {},
    onRegenerate: () -> Unit = {},
    onSaveAsSkill: (ChatMessage) -> Unit = {},
    onCopyText: (String) -> Unit = {},
    onPositiveFeedback: () -> Unit = {},
    onNegativeFeedback: (LessonCategory, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var feedbackMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showAttachStrip by remember { mutableStateOf(false) }
    val pendingImages = remember { mutableStateListOf<PreparedImage>() }
    val pendingFiles = remember { mutableStateListOf<PreparedFile>() }
    var pendingCameraUriStr by rememberSaveable { mutableStateOf<String?>(null) }
    var localMediaError by remember { mutableStateOf<String?>(null) }
    var isListening by remember { mutableStateOf(false) }
    var isUsingFallbackRecorder by remember { mutableStateOf(false) }
    var isTranscribingAudio by remember { mutableStateOf(false) }
    var expandPlanCard by remember { mutableStateOf(false) }
    var hasStagedShare by remember { mutableStateOf(false) }

    LaunchedEffect(incomingShare?.id) {
        val payload = incomingShare ?: return@LaunchedEffect
        if (payload.text.isNotBlank()) {
            input = payload.text
        }
        payload.imageUris.take(4).forEach { uri ->
            AttachmentHelper.prepareImage(context, uri).fold(
                onSuccess = { img ->
                    localMediaError = null
                    pendingImages.add(img)
                },
                onFailure = { err ->
                    localMediaError = err.message
                }
            )
        }
        hasStagedShare = payload.text.isNotBlank() || payload.imageUris.isNotEmpty()
        onConsumeIncomingShare()
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            showAttachStrip = false
            scope.launch {
                AttachmentHelper.prepareImage(context, uri).fold(
                    onSuccess = { img ->
                        localMediaError = null
                        pendingImages.add(img)
                    },
                    onFailure = { err -> localMediaError = err.message }
                )
            }
        }
    }

    val fallbackImageDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            showAttachStrip = false
            scope.launch {
                AttachmentHelper.prepareImage(context, uri).fold(
                    onSuccess = { img ->
                        localMediaError = null
                        pendingImages.add(img)
                    },
                    onFailure = { err -> localMediaError = err.message }
                )
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (success && uri != null) {
            showAttachStrip = false
            scope.launch {
                AttachmentHelper.prepareImage(context, uri).fold(
                    onSuccess = { img ->
                        localMediaError = null
                        pendingImages.add(img)
                    },
                    onFailure = { err -> localMediaError = err.message }
                )
            }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runCatching {
                val (_, uri) = AttachmentHelper.createTempCameraFileAndUri(context)
                pendingCameraUriStr = uri.toString()
                cameraLauncher.launch(uri)
            }.onFailure { localMediaError = "无法启动相机：${it.message}" }
        } else {
            localMediaError = "未授予相机权限，无法拍照识图"
        }
    }

    val docLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            showAttachStrip = false
            scope.launch {
                AttachmentHelper.readTextFile(context, uri).fold(
                    onSuccess = { file ->
                        localMediaError = null
                        pendingFiles.add(file)
                    },
                    onFailure = { err -> localMediaError = err.message }
                )
            }
        }
    }

    val startVoiceInput = {
        localMediaError = null
        if (voiceHelper?.isNativeSpeechAvailable() == true) {
            isUsingFallbackRecorder = false
            isListening = true
            voiceHelper.startListening(
                onPartial = { partial -> input = partial },
                onFinal = { finalText ->
                    isListening = false
                    if (finalText.isNotBlank()) input = finalText
                },
                onError = { errMsg ->
                    isListening = false
                    localMediaError = errMsg
                }
            )
        } else if (voiceHelper != null && onTranscribeAudio != null) {
            voiceHelper.startFallbackRecording().fold(
                onSuccess = {
                    isUsingFallbackRecorder = true
                    isListening = true
                },
                onFailure = { err ->
                    isUsingFallbackRecorder = false
                    isListening = false
                    localMediaError = "无法开始录音：${err.message}"
                }
            )
        } else {
            localMediaError = "当前设备无系统语音识别服务，且未启用录音转写"
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceInput()
        } else {
            localMediaError = "请授予麦克风权限后再使用语音输入"
        }
    }

    val lastAssistantId = remember(messages) {
        messages.lastOrNull { it.role == "assistant" }?.id
    }

    LaunchedEffect(messages.size, streamingText.length / 80) {
        if (messages.isNotEmpty() || isSending) {
            val targetIdx = if (isSending) messages.size else (messages.size - 1).coerceAtLeast(0)
            if (targetIdx >= 0) {
                runCatching { listState.animateScrollToItem(targetIdx) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .navigationBarsPadding()
            .imePadding()
    ) {
        if (!missingCriticalPermHint.isNullOrBlank()) {
            val missingAcc = missingCriticalPermHint.contains("无障碍")
            Surface(
                color = colors.red.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, colors.red.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable { onOpenPermissions() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "⚠️ $missingCriticalPermHint",
                        fontSize = 12.sp,
                        color = colors.red,
                        modifier = Modifier.weight(1f)
                    )
                    if (missingAcc) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = colors.red,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { PermissionHelper.openAccessibilitySettings(context) }
                        ) {
                            Text(
                                text = "一键开无障碍",
                                fontSize = 11.sp,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                        Text("去开启", fontSize = 11.sp, color = colors.red, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (todayUsageLabel.isNotBlank() || isLiteModeActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val baseLabel = todayUsageLabel.ifBlank { "省流已开启" }
                val stripText = when {
                    isLiteModeActive -> "⚡ 精简省流模式 · $baseLabel"
                    isOverBudget -> "⚠️ $baseLabel（已超每日预算，建议精简或开新对话）"
                    else -> "📊 $baseLabel"
                }
                Text(
                    text = stripText,
                    fontSize = 11.sp,
                    color = if (isOverBudget || isLiteModeActive) colors.amber else colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                if ((isOverBudget || isLiteModeActive) && messages.size > 4) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "开新对话",
                        fontSize = 11.sp,
                        color = colors.cyan,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onStartNewChat() }
                    )
                }
            }
        }
        if (dailyBriefingHint.isNotBlank()) {
            Surface(
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 3.dp)
                    .clickable(enabled = !isSending) {
                        onSend("请结合最近捕获的取件码通知和当前生效自动化规则，给我一份简明的今日待办汇总。", emptyList(), emptyList())
                    }
            ) {
                Text(
                    text = "📋 $dailyBriefingHint · 点此一键汇总",
                    fontSize = 11.sp,
                    color = colors.cyan,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        if (activePlan != null) {
            val doneCount = activePlan.steps.count { it.status == PlanStepStatus.DONE }
            val isPaused = activePlan.status == "PAUSED"
            Surface(
                color = colors.surface,
                border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable { expandPlanCard = !expandPlanCard }
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "📋 ${activePlan.goal} ($doneCount/${activePlan.steps.size} 步 · ${if (isPaused) "已暂停" else "进行中"})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (isPaused) "继续" else "暂停",
                                fontSize = 11.sp,
                                color = colors.cyan,
                                modifier = Modifier.clickable { onTogglePausePlan(activePlan) }
                            )
                            if (isPaused) {
                                Text(
                                    text = "续跑",
                                    fontSize = 11.sp,
                                    color = colors.green,
                                    modifier = Modifier.clickable { onResumePlanInChat(activePlan) }
                                )
                            }
                            Text(
                                text = "取消",
                                fontSize = 11.sp,
                                color = colors.red,
                                modifier = Modifier.clickable { onCancelPlan(activePlan) }
                            )
                        }
                    }
                    AnimatedVisibility(visible = expandPlanCard) {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            activePlan.steps.forEach { step ->
                                val stColor = when (step.status) {
                                    PlanStepStatus.DONE -> colors.green
                                    PlanStepStatus.FAILED -> colors.red
                                    PlanStepStatus.IN_PROGRESS -> colors.cyan
                                    else -> colors.textSecondary
                                }
                                Text(
                                    text = "${step.index}. [${step.status.label}] ${step.title}${if (step.evidence.isNotBlank()) " · ${step.evidence}" else ""}",
                                    fontSize = 11.sp,
                                    color = stColor
                                )
                            }
                        }
                    }
                }
            }
        }
        if (!evolutionNotice.isNullOrBlank()) {
            Surface(
                color = colors.purple.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, colors.purple.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable { onDismissEvolutionNotice() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "🧬 $evolutionNotice",
                        fontSize = 12.sp,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("知道了", fontSize = 11.sp, color = colors.purple, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        // 可折叠的搭子实时状态抽屉卡片（点击顶部栏搭子胶囊展开/收起）
        AnimatedVisibility(visible = showPetPanel) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CyberPetAvatar(
                        mood = petState.mood,
                        preset = petState.presetStyle,
                        customAvatarUri = petState.customAvatarUri,
                        size = 56.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${petState.name} · Lv.${petState.level}",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${petState.mood.emoji} ${petState.mood.label}",
                                fontSize = 12.sp,
                                color = colors.cyan
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = petState.statusBubble,
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (petState.exp.toFloat() / petState.expForNextLevel.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                            color = colors.accent,
                            trackColor = colors.surfaceElevated
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "电量 ${deviceSnapshot.batteryPct}% · Wi-Fi ${if (deviceSnapshot.isWifiConnected) "已连接" else "未连接"} · 音量 ${deviceSnapshot.mediaVolumePct}%",
                            fontSize = 11.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        // 主对话流 / 空态居中迎宾
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                WelcomeEmptyState(
                    petState = petState,
                    isSending = isSending,
                    onPickPrompt = { prompt -> onSend(prompt, emptyList(), emptyList()) }
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatGptMessageItem(
                            message = msg,
                            petState = petState,
                            isLastAssistant = !isSending && msg.id == lastAssistantId,
                            onRegenerate = onRegenerate,
                            onSaveAsSkill = { onSaveAsSkill(msg) },
                            onCopy = { onCopyText(msg.content) },
                            onThumbsUp = onPositiveFeedback,
                            onThumbsDown = { feedbackMessage = msg }
                        )
                    }

                    if (isSending) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (streamingReasoning.isNotBlank()) {
                                    Surface(
                                        color = colors.surface,
                                        border = BorderStroke(1.dp, colors.border),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "💭 正在推理：\n${streamingReasoning.takeLast(500)}",
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp,
                                            color = colors.textSecondary,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                if (streamingText.isNotBlank()) {
                                    MarkdownText(
                                        text = streamingText,
                                        color = colors.textPrimary,
                                        accentColor = colors.cyan,
                                        codeBgColor = colors.codeBg,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.cyan
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = liveProgress ?: if (streamingText.isNotBlank()) "正在输出中..." else "思考与调用工具中...",
                                        fontSize = 13.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (pendingConfirmation != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.5.dp, colors.amber),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "⚠️ ${pendingConfirmation.actionTitle}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.amber
                    )
                    Text(
                        text = pendingConfirmation.detail,
                        fontSize = 12.sp,
                        color = colors.textPrimary,
                        lineHeight = 17.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { onResolveConfirmation(ConfirmationDecision.DENY) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("拒绝", color = colors.red, fontSize = 12.sp)
                        }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = colors.amber, contentColor = colors.onAccent),
                            shape = RoundedCornerShape(10.dp),
                            onClick = { onResolveConfirmation(ConfirmationDecision.ALLOW_ONCE) },
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Text("这次允许", fontSize = 12.sp)
                        }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = colors.green, contentColor = colors.onAccent),
                            shape = RoundedCornerShape(10.dp),
                            onClick = { onResolveConfirmation(ConfirmationDecision.ALLOW_ALWAYS) },
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Text("以后都允许", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        val shownError = errorText?.takeIf { it.isNotBlank() } ?: localMediaError
        if (!shownError.isNullOrBlank()) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = shownError,
                        color = colors.red,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (!localMediaError.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "关闭",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { localMediaError = null }
                        )
                    }
                }
                if (!localMediaError.isNullOrBlank() && (localMediaError!!.contains("图片") || localMediaError!!.contains("相机"))) {
                    val accConnected = PermissionHelper.isAccessibilityEnabled(context) &&
                        CyberMateAccessibilityService.instance != null
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                fallbackImageDocLauncher.launch(arrayOf("image/*"))
                            }
                        ) {
                            Text(
                                text = "📂 换系统文件选图",
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        if (!accConnected) {
                            Surface(
                                color = colors.cyan.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { PermissionHelper.openAccessibilitySettings(context) }
                            ) {
                                Text(
                                    text = "⚡ 一键去开无障碍",
                                    color = colors.cyan,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    if (accConnected) {
                        Text(
                            text = "💡 替代路径：在相册打开图片停留后，点此直接「截屏读字」→",
                            color = colors.cyan,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable {
                                localMediaError = null
                                onSend("请帮我截屏读字并提取关键信息", emptyList(), emptyList())
                            }
                        )
                    }
                }
            }
        }

        // 待发送附件预览条（真实缩略图 + 离线 OCR/视觉说明）
        if (pendingImages.isNotEmpty() || pendingFiles.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    pendingImages.forEachIndexed { idx, img ->
                        Box(modifier = Modifier.size(64.dp)) {
                            Surface(
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.border),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                AsyncImage(
                                    model = File(img.localPath),
                                    contentDescription = img.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.68f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { pendingImages.removeAt(idx) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = ComposerIcons.CloseSmall,
                                        contentDescription = "移除图片",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                    pendingFiles.forEachIndexed { idx, f ->
                        Surface(
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Icon(
                                    imageVector = ComposerIcons.Document,
                                    contentDescription = null,
                                    tint = colors.cyan,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(f.name.take(18), fontSize = 12.sp, color = colors.textPrimary)
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = ComposerIcons.CloseSmall,
                                    contentDescription = "移除文件",
                                    tint = colors.textSecondary,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { pendingFiles.removeAt(idx) }
                                )
                            }
                        }
                    }
                }
                if (pendingImages.isNotEmpty() && AttachmentHelper.isLikelyTextOnlyModel(modelName) && !hasVisionModel) {
                    Text(
                        text = "已启用本地离线 OCR 与二维码识别（支持当前模型 $modelName）；如需纯画面理解可在「设置」选填视觉模型。",
                        fontSize = 11.sp,
                        color = colors.textSecondary
                    )
                }
            }
        }

        // 多模态附件卡片面板（统一矢量线框风，零后台功耗）
        AnimatedVisibility(visible = showAttachStrip) {
            Surface(
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AttachActionTile(
                        icon = ComposerIcons.Camera,
                        label = "拍照识图",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                runCatching {
                                    val (_, uri) = AttachmentHelper.createTempCameraFileAndUri(context)
                                    pendingCameraUriStr = uri.toString()
                                    cameraLauncher.launch(uri)
                                }.onFailure { localMediaError = "无法启动相机：${it.message}" }
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    )
                    AttachActionTile(
                        icon = ComposerIcons.Photo,
                        label = "相册图片",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    )
                    AttachActionTile(
                        icon = ComposerIcons.Document,
                        label = "文本文件",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            docLauncher.launch(arrayOf("text/*", "application/json", "application/xml"))
                        }
                    )
                }
            }
        }

        val matchedSkill = remember(input, skills, isSending) {
            if (isSending || input.trim().length < 2) null
            else SkillRepository.matchSkillsForQuery(skills, input, limit = 1).firstOrNull()
        }
        if (matchedSkill != null) {
            Surface(
                color = colors.cyan.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 3.dp)
                    .clickable {
                        val text = input.trim()
                        val imgs = pendingImages.toList()
                        val fls = pendingFiles.toList()
                        input = ""
                        pendingImages.clear()
                        pendingFiles.clear()
                        showAttachStrip = false
                        onSend("请优先使用技能「${matchedSkill.name}」(id=${matchedSkill.id}) 处理：$text", imgs, fls)
                    }
            ) {
                Text(
                    text = "⚡ 命中现成技能「${matchedSkill.name}」· 点此一键调用",
                    fontSize = 12.sp,
                    color = colors.cyan,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        if (hasStagedShare && (input.isNotBlank() || pendingImages.isNotEmpty()) && !isSending) {
            val quickIntents = listOf(
                "📝 提炼总结" to "请提炼并总结以下内容的核心重点：",
                "🔍 提取码/报错" to "请提取以下内容中的取件码、验证码或关键报错信息：",
                "💬 高情商回复" to "请帮我为以下消息写 2 条自然高情商的回复：",
                "🧠 记住信息" to "请记住以下关键信息并存入合适分类："
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickIntents.forEach { (chipLabel, promptPrefix) ->
                    AssistChip(
                        onClick = {
                            val combined = if (input.isNotBlank()) "$promptPrefix\n\n${input.trim()}" else promptPrefix
                            val imgs = pendingImages.toList()
                            val fls = pendingFiles.toList()
                            input = ""
                            pendingImages.clear()
                            pendingFiles.clear()
                            showAttachStrip = false
                            hasStagedShare = false
                            onSend(combined, imgs, fls)
                        },
                        label = { Text(chipLabel, fontSize = 11.sp, color = colors.cyan) }
                    )
                }
            }
        }

        // 统一简约胶囊输入栏
        val plusRotation by animateFloatAsState(
            targetValue = if (showAttachStrip) 45f else 0f,
            label = "plusRotate"
        )
        Surface(
            color = colors.surfaceElevated,
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (showAttachStrip) colors.accent.copy(alpha = 0.14f) else colors.surface,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { showAttachStrip = !showAttachStrip }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = ComposerIcons.Plus,
                            contentDescription = "添加附件",
                            tint = if (showAttachStrip) colors.accent else colors.textPrimary,
                            modifier = Modifier
                                .size(19.dp)
                                .rotate(plusRotation)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (input.isEmpty()) {
                        Text(
                            text = when {
                                isTranscribingAudio -> "正在语音转文字…"
                                isListening -> if (isUsingFallbackRecorder) "正在录音，再点红色方块结束…" else "正在聆听说话…"
                                else -> "给 ${petState.name} 发消息…"
                            },
                            color = if (isListening || isTranscribingAudio) colors.cyan else colors.textSecondary,
                            fontSize = 15.sp
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        textStyle = TextStyle(color = colors.textPrimary, fontSize = 15.sp, lineHeight = 21.sp),
                        cursorBrush = SolidColor(colors.accent),
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (voiceHelper != null && !isSending) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = if (isListening) colors.red.copy(alpha = 0.18f) else colors.surface,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isTranscribingAudio) {
                                if (isListening) {
                                    if (isUsingFallbackRecorder) {
                                        isListening = false
                                        isUsingFallbackRecorder = false
                                        val recorded = voiceHelper.stopFallbackRecording()
                                        if (recorded != null && onTranscribeAudio != null) {
                                            isTranscribingAudio = true
                                            scope.launch {
                                                try {
                                                    onTranscribeAudio(recorded).fold(
                                                        onSuccess = { text ->
                                                            if (text.isNotBlank()) {
                                                                input = if (input.isBlank()) text else "${input.trim()} $text"
                                                            } else {
                                                                localMediaError = "未识别出清晰语音内容"
                                                            }
                                                        },
                                                        onFailure = { err ->
                                                            localMediaError = err.message
                                                        }
                                                    )
                                                } finally {
                                                    recorded.delete()
                                                    isTranscribingAudio = false
                                                }
                                            }
                                        } else {
                                            localMediaError = "录音时间过短或文件为空"
                                        }
                                    } else {
                                        voiceHelper.stopListening()
                                        isListening = false
                                    }
                                } else {
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic) {
                                        startVoiceInput()
                                    } else {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isListening) ComposerIcons.StopSquare else ComposerIcons.Mic,
                                contentDescription = if (isListening) "停止录音" else "语音输入",
                                tint = if (isListening) colors.red else colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                val canSend = !isSending && (input.isNotBlank() || pendingImages.isNotEmpty() || pendingFiles.isNotEmpty())
                Surface(
                    shape = CircleShape,
                    color = if (isSending || canSend) colors.accent else colors.border,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(enabled = isSending || canSend) {
                            if (isSending) {
                                onStop()
                            } else {
                                val text = input.trim()
                                val imgs = pendingImages.toList()
                                val fls = pendingFiles.toList()
                                if (text.isNotEmpty() || imgs.isNotEmpty() || fls.isNotEmpty()) {
                                    input = ""
                                    pendingImages.clear()
                                    pendingFiles.clear()
                                    showAttachStrip = false
                                    hasStagedShare = false
                                    onSend(text, imgs, fls)
                                }
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isSending) ComposerIcons.StopSquare else ComposerIcons.SendUp,
                            contentDescription = if (isSending) "停止生成" else "发送",
                            tint = if (isSending || canSend) colors.onAccent else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    feedbackMessage?.let {
        var selectedCategory by remember { mutableStateOf(LessonCategory.STYLE_PREF) }
        var correctionText by remember { mutableStateOf("") }
        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { feedbackMessage = null },
            title = { Text("告诉搭子哪里可以改进", color = colors.textPrimary, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "这条纠偏会立即写入「自我进化经验库」，下次同类场景将自动规避。",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LessonCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = correctionText,
                        onValueChange = { correctionText = it },
                        label = { Text("例如：回答太啰嗦，以后直接给3条要点即可") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    enabled = correctionText.isNotBlank(),
                    onClick = {
                        onNegativeFeedback(selectedCategory, correctionText.trim())
                        feedbackMessage = null
                    }
                ) { Text("写入进化库") }
            },
            dismissButton = {
                TextButton(onClick = { feedbackMessage = null }) {
                    Text("取消", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun AttachActionTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Surface(
            color = colors.surfaceElevated,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary
        )
    }
}

@Composable
private fun WelcomeEmptyState(
    petState: PetState,
    isSending: Boolean,
    onPickPrompt: (String) -> Unit
) {
    val colors = AppTheme.colors
    val suggestions = listOf(
        "查快递与通知" to "帮我查一下最近有没有快递取件码或重要通知",
        "技能自我开发" to "帮我创建一个实用技能，比如查询城市实时天气并运行一次",
        "跨应用小助手" to "帮我打开设置并查看当前屏幕上的选项",
        "自动科技早报" to "每天早上8点半抓科技早报发通知给我"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CyberPetAvatar(
            mood = petState.mood,
            preset = petState.presetStyle,
            customAvatarUri = petState.customAvatarUri,
            size = 82.dp
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "有什么可以帮你的？",
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "${petState.mood.emoji} ${petState.statusBubble}",
            fontSize = 13.sp,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(26.dp))

        // 2x2 ChatGPT 快捷建议卡片
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            suggestions.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { (title, prompt) ->
                        Card(
                            onClick = { if (!isSending) onPickPrompt(prompt) },
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = prompt,
                                    fontSize = 11.sp,
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatGptMessageItem(
    message: ChatMessage,
    petState: PetState,
    isLastAssistant: Boolean,
    onRegenerate: () -> Unit,
    onSaveAsSkill: () -> Unit,
    onCopy: () -> Unit,
    onThumbsUp: () -> Unit,
    onThumbsDown: () -> Unit
) {
    val colors = AppTheme.colors
    val isUser = message.role == "user"
    var showTools by remember { mutableStateOf(false) }
    var showReasoning by remember { mutableStateOf(false) }
    var showImageOcr by remember(message.id) { mutableStateOf(false) }
    var actionHint by remember(message.id) { mutableStateOf<String?>(null) }

    if (isUser) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                color = colors.surfaceElevated,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.widthIn(max = 290.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    if (message.attachments.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 6.dp)
                        ) {
                            message.attachments.forEach { att ->
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    if (att.kind == AttachmentKind.IMAGE && att.localPath.isNotBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(4.dp)
                                        ) {
                                            AsyncImage(
                                                model = File(att.localPath),
                                                contentDescription = att.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = att.name.take(14),
                                                fontSize = 11.sp,
                                                color = colors.cyan,
                                                modifier = Modifier.padding(end = 4.dp)
                                            )
                                        }
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = ComposerIcons.Document,
                                                contentDescription = null,
                                                tint = colors.cyan,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = att.name.take(16),
                                                fontSize = 11.sp,
                                                color = colors.cyan
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        val ocrPreviews = message.attachments
                            .filter { it.kind == AttachmentKind.IMAGE && it.previewText.isNotBlank() }
                        if (ocrPreviews.isNotEmpty()) {
                            Text(
                                text = "🔍 离线识图回执（${if (showImageOcr) "收起" else "查看提取文本"}）",
                                fontSize = 11.sp,
                                color = colors.cyan,
                                modifier = Modifier
                                    .clickable { showImageOcr = !showImageOcr }
                                    .padding(bottom = 4.dp)
                            )
                            AnimatedVisibility(visible = showImageOcr) {
                                Text(
                                    text = ocrPreviews.joinToString("\n\n") { "【${it.name}】\n${it.previewText}" }.take(1200),
                                    fontSize = 11.sp,
                                    color = colors.textSecondary,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = message.content,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = colors.textPrimary
                    )
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CyberPetAvatar(
                    mood = petState.mood,
                    preset = petState.presetStyle,
                    customAvatarUri = petState.customAvatarUri,
                    size = 24.dp,
                    animateFloat = false
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = petState.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }

            if (!message.reasoning.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable { showReasoning = !showReasoning }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(
                            text = "💭 深度思考过程（${if (showReasoning) "收起" else "展开"}）",
                            fontSize = 11.sp,
                            color = colors.purple
                        )
                        AnimatedVisibility(visible = showReasoning) {
                            Text(
                                text = message.reasoning,
                                fontSize = 11.sp,
                                color = colors.textSecondary,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }

            if (message.toolLogs.isNotEmpty()) {
                val okCount = message.toolLogs.count { it.success }
                val totalMs = message.toolLogs.sumOf { it.durationMs }
                val allOk = okCount == message.toolLogs.size
                val headerColor = if (allOk) colors.cyan else colors.amber
                val sdf = remember { SimpleDateFormat("HH:mm:ss", Locale.CHINA) }
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = colors.surface,
                    border = BorderStroke(1.dp, if (allOk) colors.border else colors.amber.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable { showTools = !showTools }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Build,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = headerColor
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${if (allOk) "✅" else "⚠️"} 客观执行回执：$okCount/${message.toolLogs.size} 项通过 · ${totalMs}ms（${if (showTools) "收起" else "展开详情"}）",
                                fontSize = 11.sp,
                                color = headerColor
                            )
                        }
                        AnimatedVisibility(visible = showTools) {
                            Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                message.toolLogs.forEach { log ->
                                    val statusIcon = if (log.success) "✅" else "❌"
                                    val tStr = sdf.format(Date(log.timestamp))
                                    Text(
                                        text = "$statusIcon [$tStr · ${log.durationMs}ms] ${log.toolName}: ${log.result.take(160)}",
                                        fontSize = 11.sp,
                                        color = if (log.success) colors.textSecondary else colors.red,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            MarkdownText(
                text = message.content,
                color = colors.textPrimary,
                accentColor = colors.cyan,
                codeBgColor = colors.codeBg,
                modifier = Modifier.fillMaxWidth()
            )
            if (message.content.contains("无障碍服务尚未开启") || message.content.contains("未开启 CyberMate 无障碍服务")) {
                val ctx = LocalContext.current
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = colors.cyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable { PermissionHelper.openAccessibilitySettings(ctx) }
                ) {
                    Text(
                        text = "⚡ 一键前往开启无障碍服务 →",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.cyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "复制",
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.clickable {
                        onCopy()
                        actionHint = "已复制"
                    }
                )
                Text(
                    text = "👍 好评",
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.clickable {
                        onThumbsUp()
                        actionHint = "已奖励搭子经验"
                    }
                )
                Text(
                    text = "👎 纠偏",
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.clickable { onThumbsDown() }
                )
                if (isLastAssistant) {
                    Text(
                        text = "🔄 重试",
                        fontSize = 11.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.clickable { onRegenerate() }
                    )
                }
                if (message.toolLogs.size >= 2) {
                    Text(
                        text = "⚡ 沉淀技能",
                        fontSize = 11.sp,
                        color = colors.cyan,
                        modifier = Modifier.clickable { onSaveAsSkill() }
                    )
                }
                if (!actionHint.isNullOrBlank()) {
                    Text(
                        text = actionHint!!,
                        fontSize = 11.sp,
                        color = colors.green
                    )
                }
            }
        }
    }
}
