package com.cybermate.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.CapturedNotification
import com.cybermate.app.model.ExecutionLog
import com.cybermate.app.model.TriggerType
import com.cybermate.app.ui.theme.ChatBg
import com.cybermate.app.ui.theme.ChatBorder
import com.cybermate.app.ui.theme.ChatSurface
import com.cybermate.app.ui.theme.ChatTextPrimary
import com.cybermate.app.ui.theme.ChatTextSecondary
import com.cybermate.app.ui.theme.CyberCyan
import com.cybermate.app.ui.theme.CyberGreen
import com.cybermate.app.ui.theme.CyberRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AutomationScreen(
    rules: List<AutomationRule>,
    logs: List<ExecutionLog>,
    notifications: List<CapturedNotification>,
    onToggle: (String, Boolean) -> Unit,
    onRunNow: (String) -> Unit,
    onDelete: (String) -> Unit,
    onCreateRule: (String, TriggerType, String, String) -> Unit,
    onClearNotifications: () -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ChatBg,
        modifier = Modifier.navigationBarsPadding(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showDialog = true },
                containerColor = ChatTextPrimary,
                contentColor = ChatBg
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建规则")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ChatBg)
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "支持在对话中用自然语言直接创建规则，或点击右下角手动添加",
                    fontSize = 13.sp,
                    color = ChatTextSecondary
                )
            }

            items(rules, key = { it.id }) { rule ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChatSurface),
                    border = BorderStroke(1.dp, ChatBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = ChatTextPrimary)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${rule.triggerType.label} ${rule.triggerValue}".trim(),
                                    fontSize = 12.sp,
                                    color = CyberCyan
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggle(rule.id, it) }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(rule.actionPrompt, fontSize = 13.sp, color = ChatTextSecondary, maxLines = 2, lineHeight = 18.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = { onRunNow(rule.id) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "立即试跑", tint = CyberGreen)
                            }
                            IconButton(onClick = { onDelete(rule.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "删除", tint = ChatTextSecondary)
                            }
                        }
                    }
                }
            }

            if (logs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("最近执行日志", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ChatTextPrimary)
                }
                items(logs.take(15), key = { it.id }) { log ->
                    val timeStr = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(log.timestamp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ChatSurface),
                        border = BorderStroke(1.dp, ChatBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${if (log.success) "✅" else "❌"} ${log.ruleName}",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = if (log.success) CyberGreen else CyberRed
                                )
                                Text(timeStr, fontSize = 11.sp, color = ChatTextSecondary)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(log.summary, fontSize = 12.sp, color = ChatTextSecondary, maxLines = 3, lineHeight = 17.sp)
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "最近捕获的通知 (${notifications.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ChatTextPrimary
                    )
                    if (notifications.isNotEmpty()) {
                        TextButton(onClick = onClearNotifications) {
                            Text("清空", fontSize = 12.sp, color = ChatTextSecondary)
                        }
                    }
                }
            }

            if (notifications.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ChatSurface),
                        border = BorderStroke(1.dp, ChatBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "暂无捕获通知。前往「权限中心」开启「通知使用权」后，快递取件码与消费账单会自动汇总在这里。",
                            fontSize = 12.sp,
                            color = ChatTextSecondary,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(notifications.take(20), key = { it.id }) { item ->
                    val timeStr = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(item.timestamp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ChatSurface),
                        border = BorderStroke(1.dp, ChatBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${item.tag.emoji} ${item.tag.label} · ${item.appLabel}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CyberCyan
                                )
                                Text(timeStr, fontSize = 11.sp, color = ChatTextSecondary)
                            }
                            if (item.title.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ChatTextPrimary)
                            }
                            if (item.text.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(item.text, fontSize = 12.sp, color = ChatTextSecondary, maxLines = 2)
                            }
                            if (!item.extractedCode.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("提取关键信息：${item.extractedCode}", fontSize = 12.sp, color = CyberGreen, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        var name by remember { mutableStateOf("") }
        var triggerValue by remember { mutableStateOf("08:30") }
        var prompt by remember { mutableStateOf("") }
        var selectedType by remember { mutableStateOf(TriggerType.DAILY_TIME) }

        AlertDialog(
            containerColor = ChatSurface,
            onDismissRequest = { showDialog = false },
            title = { Text("新建自动化规则", color = ChatTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("规则名称") })
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            TriggerType.DAILY_TIME,
                            TriggerType.INTERVAL_HOURS,
                            TriggerType.NOTIFICATION_RECEIVED,
                            TriggerType.CHARGING_CONNECTED
                        ).forEach { t ->
                            TextButton(onClick = {
                                selectedType = t
                                if (t == TriggerType.NOTIFICATION_RECEIVED && triggerValue == "08:30") {
                                    triggerValue = "取件码"
                                }
                            }) {
                                Text(
                                    t.label,
                                    color = if (selectedType == t) CyberCyan else ChatTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    if (selectedType == TriggerType.DAILY_TIME ||
                        selectedType == TriggerType.INTERVAL_HOURS ||
                        selectedType == TriggerType.NOTIFICATION_RECEIVED
                    ) {
                        OutlinedTextField(
                            value = triggerValue,
                            onValueChange = { triggerValue = it },
                            label = {
                                Text(
                                    when (selectedType) {
                                        TriggerType.DAILY_TIME -> "时间 (如 08:30)"
                                        TriggerType.INTERVAL_HOURS -> "间隔小时数 (如 4)"
                                        else -> "通知关键词 (如 取件码/消费)"
                                    }
                                )
                            }
                        )
                    }
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("执行指令 (Prompt)") },
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ChatTextPrimary, contentColor = ChatBg),
                    onClick = {
                        if (name.isNotBlank() && prompt.isNotBlank()) {
                            onCreateRule(name.trim(), selectedType, triggerValue.trim(), prompt.trim())
                            showDialog = false
                        }
                    }
                ) { Text("保存并启用") }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("取消", color = ChatTextSecondary) }
            }
        )
    }
}
