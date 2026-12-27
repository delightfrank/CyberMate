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
import com.cybermate.app.automation.AutomationScheduler
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.CapturedNotification
import com.cybermate.app.model.ExecutionLog
import com.cybermate.app.model.TriggerType
import com.cybermate.app.ui.theme.AppTheme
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
    onCreateRule: (String, TriggerType, String, String, Int, Boolean) -> Unit,
    onClearNotifications: () -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    val colors = AppTheme.colors

    Scaffold(
        containerColor = colors.bg,
        modifier = Modifier.navigationBarsPadding(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showDialog = true },
                containerColor = colors.accent,
                contentColor = colors.onAccent
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建规则")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "支持在对话中用自然语言直接创建规则，或点击右下角手动添加",
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )
            }

            items(rules, key = { it.id }) { rule ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.textPrimary)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${rule.triggerType.label} ${rule.triggerValue}".trim(),
                                    fontSize = 12.sp,
                                    color = colors.cyan
                                )
                                if (rule.enabled) {
                                    val nextHint = AutomationScheduler.formatNextTriggerLabel(rule.triggerType, rule.triggerValue)
                                    if (nextHint.isNotBlank()) {
                                        Text(nextHint, fontSize = 11.sp, color = colors.green)
                                    }
                                }
                                val metaParts = buildList {
                                    add("已运行 ${rule.runCount} 次")
                                    if (rule.maxRuns > 0) add("上限 ${rule.maxRuns} 次")
                                    if (rule.stopOnSuccess) add("成功即停")
                                    if (rule.triggerType == TriggerType.ONE_SHOT_TIME) add("执行一次自动关")
                                }.joinToString(" · ")
                                Text(metaParts, fontSize = 11.sp, color = colors.textSecondary)
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggle(rule.id, it) }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(rule.actionPrompt, fontSize = 13.sp, color = colors.textSecondary, maxLines = 2, lineHeight = 18.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = { onRunNow(rule.id) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "立即试跑", tint = colors.green)
                            }
                            IconButton(onClick = { onDelete(rule.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "删除", tint = colors.textSecondary)
                            }
                        }
                    }
                }
            }

            if (logs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("最近执行日志", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                }
                items(logs.take(15), key = { it.id }) { log ->
                    val timeStr = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(log.timestamp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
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
                                    color = if (log.success) colors.green else colors.red
                                )
                                Text(timeStr, fontSize = 11.sp, color = colors.textSecondary)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(log.summary, fontSize = 12.sp, color = colors.textSecondary, maxLines = 3, lineHeight = 17.sp)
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
                        color = colors.textPrimary
                    )
                    if (notifications.isNotEmpty()) {
                        TextButton(onClick = onClearNotifications) {
                            Text("清空", fontSize = 12.sp, color = colors.textSecondary)
                        }
                    }
                }
            }

            if (notifications.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "暂无捕获通知。前往「权限中心」开启「通知使用权」后，快递取件码与消费账单会自动汇总在这里。",
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(notifications.take(20), key = { it.id }) { item ->
                    val timeStr = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(item.timestamp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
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
                                    color = colors.cyan
                                )
                                Text(timeStr, fontSize = 11.sp, color = colors.textSecondary)
                            }
                            if (item.title.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            }
                            if (item.text.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(item.text, fontSize = 12.sp, color = colors.textSecondary, maxLines = 2)
                            }
                            if (!item.extractedCode.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("提取关键信息：${item.extractedCode}", fontSize = 12.sp, color = colors.green, fontWeight = FontWeight.SemiBold)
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
        var maxRunsInput by remember { mutableStateOf("0") }
        var stopOnSuccess by remember { mutableStateOf(false) }

        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { showDialog = false },
            title = { Text("新建自动化规则", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("规则名称") })
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            TriggerType.ONE_SHOT_TIME,
                            TriggerType.DAILY_TIME,
                            TriggerType.INTERVAL_HOURS,
                            TriggerType.NOTIFICATION_RECEIVED,
                            TriggerType.CHARGING_CONNECTED
                        ).forEach { t ->
                            TextButton(onClick = {
                                selectedType = t
                                if (t == TriggerType.ONE_SHOT_TIME) {
                                    triggerValue = "+30m"
                                    stopOnSuccess = true
                                } else if (t == TriggerType.NOTIFICATION_RECEIVED && (triggerValue == "08:30" || triggerValue == "+30m")) {
                                    triggerValue = "取件码"
                                } else if (t == TriggerType.DAILY_TIME && triggerValue == "+30m") {
                                    triggerValue = "08:30"
                                }
                            }) {
                                Text(
                                    t.label,
                                    color = if (selectedType == t) colors.cyan else colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    if (selectedType == TriggerType.ONE_SHOT_TIME ||
                        selectedType == TriggerType.DAILY_TIME ||
                        selectedType == TriggerType.INTERVAL_HOURS ||
                        selectedType == TriggerType.NOTIFICATION_RECEIVED
                    ) {
                        OutlinedTextField(
                            value = triggerValue,
                            onValueChange = { triggerValue = it },
                            label = {
                                Text(
                                    when (selectedType) {
                                        TriggerType.ONE_SHOT_TIME -> "时间 (如 +30m、+2h 或 08:30)"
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
                    if (selectedType != TriggerType.ONE_SHOT_TIME) {
                        OutlinedTextField(
                            value = maxRunsInput,
                            onValueChange = { maxRunsInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("最大执行次数（0 = 不限）") },
                            singleLine = true
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("成功执行一次后自动停用", fontSize = 12.sp, color = colors.textPrimary)
                            Switch(checked = stopOnSuccess, onCheckedChange = { stopOnSuccess = it })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    onClick = {
                        if (name.isNotBlank() && prompt.isNotBlank()) {
                            val maxRuns = if (selectedType == TriggerType.ONE_SHOT_TIME) 1 else (maxRunsInput.toIntOrNull() ?: 0)
                            onCreateRule(name.trim(), selectedType, triggerValue.trim(), prompt.trim(), maxRuns, stopOnSuccess)
                            showDialog = false
                        }
                    }
                ) { Text("保存并启用") }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("取消", color = colors.textSecondary) }
            }
        )
    }
}
