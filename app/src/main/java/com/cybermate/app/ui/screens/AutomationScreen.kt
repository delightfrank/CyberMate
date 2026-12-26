package com.cybermate.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.cybermate.app.model.ExecutionLog
import com.cybermate.app.model.TriggerType
import com.cybermate.app.ui.theme.CyberBg
import com.cybermate.app.ui.theme.CyberCyan
import com.cybermate.app.ui.theme.CyberGreen
import com.cybermate.app.ui.theme.CyberMuted
import com.cybermate.app.ui.theme.CyberRed
import com.cybermate.app.ui.theme.CyberSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AutomationScreen(
    rules: List<AutomationRule>,
    logs: List<ExecutionLog>,
    onToggle: (String, Boolean) -> Unit,
    onRunNow: (String) -> Unit,
    onDelete: (String) -> Unit,
    onCreateRule: (String, TriggerType, String, String) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = CyberBg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showDialog = true },
                containerColor = CyberCyan
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建规则", tint = CyberBg)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(CyberBg)
                .padding(innerPadding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("自动化规则", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                Text("支持在对话里用自然语言直接创建，也可在此管理", fontSize = 12.sp, color = CyberMuted)
            }

            items(rules, key = { it.id }) { rule ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberSurface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
                        Spacer(Modifier.height(6.dp))
                        Text(rule.actionPrompt, fontSize = 12.sp, color = CyberMuted, maxLines = 2)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = { onRunNow(rule.id) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "立即试跑", tint = CyberGreen)
                            }
                            IconButton(onClick = { onDelete(rule.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "删除", tint = CyberMuted)
                            }
                        }
                    }
                }
            }

            if (logs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("最近执行日志", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                }
                items(logs.take(15), key = { it.id }) { log ->
                    val timeStr = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(log.timestamp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CyberSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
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
                                Text(timeStr, fontSize = 11.sp, color = CyberMuted)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(log.summary, fontSize = 12.sp, color = CyberMuted, maxLines = 3)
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
            onDismissRequest = { showDialog = false },
            title = { Text("新建自动化规则") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("规则名称") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(TriggerType.DAILY_TIME, TriggerType.INTERVAL_HOURS, TriggerType.CHARGING_CONNECTED).forEach { t ->
                            TextButton(onClick = { selectedType = t }) {
                                Text(
                                    t.label,
                                    color = if (selectedType == t) CyberCyan else CyberMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    if (selectedType == TriggerType.DAILY_TIME || selectedType == TriggerType.INTERVAL_HOURS) {
                        OutlinedTextField(
                            value = triggerValue,
                            onValueChange = { triggerValue = it },
                            label = { Text(if (selectedType == TriggerType.DAILY_TIME) "时间 (如 08:30)" else "间隔小时数 (如 4)") }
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
                    onClick = {
                        if (name.isNotBlank() && prompt.isNotBlank()) {
                            onCreateRule(name.trim(), selectedType, triggerValue.trim(), prompt.trim())
                            showDialog = false
                        }
                    }
                ) { Text("保存并启用") }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("取消") }
            }
        )
    }
}
