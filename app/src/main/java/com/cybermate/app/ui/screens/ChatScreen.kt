package com.cybermate.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermate.app.data.DeviceSnapshot
import com.cybermate.app.model.ChatMessage
import com.cybermate.app.model.LessonCategory
import com.cybermate.app.model.PetState
import com.cybermate.app.ui.components.CyberPetAvatar
import com.cybermate.app.ui.components.MarkdownText
import com.cybermate.app.ui.theme.AppTheme

@Composable
fun ChatScreen(
    petState: PetState,
    deviceSnapshot: DeviceSnapshot,
    messages: List<ChatMessage>,
    isSending: Boolean,
    streamingText: String = "",
    streamingReasoning: String = "",
    liveProgress: String? = null,
    evolutionNotice: String? = null,
    errorText: String?,
    showPetPanel: Boolean,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onDismissEvolutionNotice: () -> Unit = {},
    onRegenerate: () -> Unit = {},
    onSaveAsSkill: (ChatMessage) -> Unit = {},
    onCopyText: (String) -> Unit = {},
    onPositiveFeedback: () -> Unit = {},
    onNegativeFeedback: (LessonCategory, String) -> Unit = { _, _ -> }
) {
    val colors = AppTheme.colors
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var feedbackMessage by remember { mutableStateOf<ChatMessage?>(null) }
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
                    onPickPrompt = onSend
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

        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                color = colors.red,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        // ChatGPT 风格底部悬浮胶囊输入栏
        Surface(
            color = colors.surfaceElevated,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (input.isEmpty()) {
                        Text(
                            text = "给 ${petState.name} 发消息或下达任务…",
                            color = colors.textSecondary,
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
                Spacer(Modifier.width(8.dp))
                val canSend = !isSending && input.isNotBlank()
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
                                if (text.isNotEmpty()) {
                                    input = ""
                                    onSend(text)
                                }
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isSending) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors.onAccent)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "发送",
                                tint = if (canSend) colors.onAccent else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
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
                Text(
                    text = message.content,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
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
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable { showTools = !showTools }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Build,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = colors.cyan
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "已调用 ${message.toolLogs.size} 项本地/联网工具（${if (showTools) "收起" else "展开详情"}）",
                                fontSize = 11.sp,
                                color = colors.cyan
                            )
                        }
                        AnimatedVisibility(visible = showTools) {
                            Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                message.toolLogs.forEach { log ->
                                    Text(
                                        text = "• ${log.toolName}: ${log.result.take(140)}",
                                        fontSize = 11.sp,
                                        color = colors.textSecondary,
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
