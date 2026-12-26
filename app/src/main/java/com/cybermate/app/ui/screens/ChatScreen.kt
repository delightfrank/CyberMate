package com.cybermate.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermate.app.data.DeviceSnapshot
import com.cybermate.app.model.ChatMessage
import com.cybermate.app.model.PetState
import com.cybermate.app.ui.components.CyberPetAvatar
import com.cybermate.app.ui.theme.CyberBg
import com.cybermate.app.ui.theme.CyberCyan
import com.cybermate.app.ui.theme.CyberMuted
import com.cybermate.app.ui.theme.CyberPurple
import com.cybermate.app.ui.theme.CyberSurface
import com.cybermate.app.ui.theme.CyberSurfaceHigh

@Composable
fun ChatScreen(
    petState: PetState,
    deviceSnapshot: DeviceSnapshot,
    messages: List<ChatMessage>,
    isSending: Boolean,
    errorText: String?,
    onSend: (String) -> Unit,
    onClear: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(CyberBg)) {
        // 顶部活体赛博搭子状态卡片
        Card(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CyberPetAvatar(
                    mood = petState.mood,
                    preset = petState.presetStyle,
                    customAvatarUri = petState.customAvatarUri,
                    size = 68.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${petState.name}  Lv.${petState.level}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = CyberCyan
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${petState.mood.emoji} ${petState.mood.label}",
                            fontSize = 12.sp,
                            color = CyberPurple
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = petState.statusBubble,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator(
                            progress = { (petState.exp.toFloat() / petState.expForNextLevel.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(4.dp)),
                            color = CyberCyan,
                            trackColor = CyberSurfaceHigh
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "电量 ${deviceSnapshot.batteryPct}%",
                            fontSize = 11.sp,
                            color = CyberMuted
                        )
                    }
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "清空对话", tint = CyberMuted)
                }
            }
        }

        // 对话列表
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CyberSurfaceHigh.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("👋 你好！我是你的手机赛博搭子", fontWeight = FontWeight.Bold, color = CyberCyan)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "我可以帮你：\n" +
                                    "• 查手机状态、调音量、直接打开已安装 App\n" +
                                    "• 联网抓网页新闻、总结文章、调用外部 API\n" +
                                    "• 记住你的习惯与偏好，越用越懂你\n" +
                                    "• 一句话创建定时或低电量/充电自动化规则",
                                fontSize = 13.sp,
                                color = CyberMuted
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                ChatBubble(msg)
            }

            if (isSending) {
                item {
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CyberCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("搭子正在思考并调用工具...", fontSize = 12.sp, color = CyberMuted)
                    }
                }
            }
        }

        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )
        }

        // 快捷指令芯片
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "查一下手机当前状态",
                "记住我喜欢晚上11点半前睡觉",
                "每天早上8点半抓科技早报发通知给我",
                "把媒体音量调到40%"
            ).forEach { prompt ->
                AssistChip(
                    onClick = { if (!isSending) onSend(prompt) },
                    label = { Text(prompt, fontSize = 12.sp) }
                )
            }
        }

        // 输入栏
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("跟搭子说点什么，或直接下达任务...") },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty() && !isSending) {
                        input = ""
                        onSend(text)
                    }
                },
                enabled = !isSending && input.isNotBlank()
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送", tint = CyberCyan)
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    var showTools by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        if (!isUser && message.toolLogs.isNotEmpty()) {
            Surface(
                color = CyberSurfaceHigh,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .clickable { showTools = !showTools }
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(13.dp), tint = CyberCyan)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "已调用 ${message.toolLogs.size} 个工具 (${if (showTools) "点击收起" else "点击查看"})",
                            fontSize = 11.sp,
                            color = CyberCyan
                        )
                    }
                    AnimatedVisibility(visible = showTools) {
                        Column(modifier = Modifier.padding(top = 6.dp)) {
                            message.toolLogs.forEach { log ->
                                Text(
                                    text = "• ${log.toolName}: ${log.result.take(120)}",
                                    fontSize = 11.sp,
                                    color = CyberMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isUser) CyberCyan.copy(alpha = 0.22f) else CyberSurface)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = message.content,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
