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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermate.app.data.DeviceSnapshot
import com.cybermate.app.model.ChatMessage
import com.cybermate.app.model.PetState
import com.cybermate.app.ui.components.CyberPetAvatar
import com.cybermate.app.ui.theme.ChatBg
import com.cybermate.app.ui.theme.ChatBorder
import com.cybermate.app.ui.theme.ChatSurface
import com.cybermate.app.ui.theme.ChatSurfaceElevated
import com.cybermate.app.ui.theme.ChatTextPrimary
import com.cybermate.app.ui.theme.ChatTextSecondary
import com.cybermate.app.ui.theme.CyberCyan
import com.cybermate.app.ui.theme.CyberRed

@Composable
fun ChatScreen(
    petState: PetState,
    deviceSnapshot: DeviceSnapshot,
    messages: List<ChatMessage>,
    isSending: Boolean,
    errorText: String?,
    showPetPanel: Boolean,
    onSend: (String) -> Unit,
    onStop: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChatBg)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // 可折叠的搭子实时状态抽屉卡片（点击顶部栏搭子胶囊展开/收起）
        AnimatedVisibility(visible = showPetPanel) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = ChatSurface),
                border = BorderStroke(1.dp, ChatBorder),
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
                                color = ChatTextPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${petState.mood.emoji} ${petState.mood.label}",
                                fontSize = 12.sp,
                                color = CyberCyan
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = petState.statusBubble,
                            fontSize = 12.sp,
                            color = ChatTextSecondary,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (petState.exp.toFloat() / petState.expForNextLevel.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                            color = ChatTextPrimary,
                            trackColor = ChatSurfaceElevated
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "电量 ${deviceSnapshot.batteryPct}% · Wi-Fi ${if (deviceSnapshot.isWifiConnected) "已连接" else "未连接"} · 音量 ${deviceSnapshot.mediaVolumePct}%",
                            fontSize = 11.sp,
                            color = ChatTextSecondary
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
                            petState = petState
                        )
                    }

                    if (isSending) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = ChatTextPrimary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("思考与调用工具中...", fontSize = 13.sp, color = ChatTextSecondary)
                            }
                        }
                    }
                }
            }
        }

        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                color = CyberRed,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        // ChatGPT 风格底部悬浮胶囊输入栏
        Surface(
            color = ChatSurfaceElevated,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, ChatBorder),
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
                            color = ChatTextSecondary,
                            fontSize = 15.sp
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        textStyle = TextStyle(color = ChatTextPrimary, fontSize = 15.sp, lineHeight = 21.sp),
                        cursorBrush = SolidColor(ChatTextPrimary),
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(8.dp))
                val canSend = !isSending && input.isNotBlank()
                Surface(
                    shape = CircleShape,
                    color = if (isSending || canSend) Color.White else Color(0xFF4A4A4A),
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
                                    .background(ChatBg)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "发送",
                                tint = if (canSend) ChatBg else ChatTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeEmptyState(
    petState: PetState,
    isSending: Boolean,
    onPickPrompt: (String) -> Unit
) {
    val suggestions = listOf(
        "查快递与通知" to "帮我查一下最近有没有快递取件码或重要通知",
        "记住生活偏好" to "记住我喜欢晚上11点半前休息",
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
            color = ChatTextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "${petState.mood.emoji} ${petState.statusBubble}",
            fontSize = 13.sp,
            color = ChatTextSecondary,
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
                            colors = CardDefaults.cardColors(containerColor = ChatSurface),
                            border = BorderStroke(1.dp, ChatBorder),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ChatTextPrimary
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = prompt,
                                    fontSize = 11.sp,
                                    color = ChatTextSecondary,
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
    petState: PetState
) {
    val isUser = message.role == "user"
    var showTools by remember { mutableStateOf(false) }

    if (isUser) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                color = ChatSurfaceElevated,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.widthIn(max = 290.dp)
            ) {
                Text(
                    text = message.content,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = ChatTextPrimary,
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
                    color = ChatTextPrimary
                )
            }

            if (message.toolLogs.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = ChatSurface,
                    border = BorderStroke(1.dp, ChatBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable { showTools = !showTools }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Build,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = CyberCyan
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "已调用 ${message.toolLogs.size} 项本地/联网工具（${if (showTools) "收起" else "展开详情"}）",
                                fontSize = 11.sp,
                                color = CyberCyan
                            )
                        }
                        AnimatedVisibility(visible = showTools) {
                            Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                message.toolLogs.forEach { log ->
                                    Text(
                                        text = "• ${log.toolName}: ${log.result.take(140)}",
                                        fontSize = 11.sp,
                                        color = ChatTextSecondary,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = message.content,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                color = ChatTextPrimary,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
