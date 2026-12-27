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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.cybermate.app.data.PreflightReport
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
    onRunNow: (String) -> String,
    onDelete: (String) -> Unit,
    onCreateRule: (String, TriggerType, String, String, Int, Boolean, Int) -> Unit,
    onRunPreflight: () -> PreflightReport,
    detectConflicts: (AutomationRule) -> List<AutomationRule> = { emptyList() },
    onArchiveRule: (String, Boolean) -> Unit = { _, _ -> },
    onArchiveAllDisabled: () -> Int = { 0 },
    onClearNotifications: () -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var latestReport by remember { mutableStateOf<PreflightReport?>(null) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }
    val colors = AppTheme.colors
    val timeSdf = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    val visibleRules = rules.filterNot { it.archived }
    val archivedRules = rules.filter { it.archived }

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
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("执行通道自检与即时试跑", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                Text("提前排查通知、闹钟、联网与 API 权限，告别盲等", fontSize = 11.sp, color = colors.textSecondary)
                            }
                            OutlinedButton(
                                border = BorderStroke(1.dp, colors.cyan),
                                shape = RoundedCornerShape(10.dp),
                                onClick = { latestReport = onRunPreflight() }
                            ) {
                                Text("通道自检", fontSize = 12.sp, color = colors.cyan)
                            }
                        }
                        latestReport?.let { report ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (report.channelHealthSummary.isNotBlank()) {
                                    Text(report.channelHealthSummary, fontSize = 11.sp, color = colors.textPrimary)
                                }
                                if (report.taskReadinessSummary.isNotBlank()) {
                                    Text(report.taskReadinessSummary, fontSize = 11.sp, color = colors.amber)
                                }
                                report.items.forEach { item ->
                                    Text(
                                        text = "${if (item.passed) "✅" else "❌"} ${item.name}：${item.detail}",
                                        fontSize = 11.sp,
                                        color = if (item.passed) colors.green else colors.red
                                    )
                                }
                            }
                        }
                        val disabledCount = visibleRules.count { !it.enabled }
                        if (disabledCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = {
                                    val cnt = onArchiveAllDisabled()
                                    actionFeedback = "已归档 $cnt 条停用规则，清单仅保留待执行任务"
                                }) {
                                    Text("归档全部停用规则 ($disabledCount)", fontSize = 11.sp, color = colors.textSecondary)
                                }
                            }
                        }
                        actionFeedback?.let { fb ->
                            Text(fb, fontSize = 12.sp, color = colors.cyan)
                        }
                    }
                }
            }

            items(visibleRules, key = { it.id }) { rule ->
                val conflicts = detectConflicts(rule)
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, if (conflicts.isNotEmpty()) colors.amber else colors.border),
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
                                val nextHint = if (rule.enabled) {
                                    AutomationScheduler.formatNextTriggerLabel(rule.triggerType, rule.triggerValue)
                                } else {
                                    "当前已停用"
                                }
                                if (nextHint.isNotBlank()) {
                                    Text(
                                        text = "⏰ $nextHint",
                                        fontSize = 11.sp,
                                        color = if (rule.enabled) colors.green else colors.textSecondary
                                    )
                                }
                                val remainText = if (rule.maxRuns > 0) {
                                    "剩余 ${(rule.maxRuns - rule.runCount).coerceAtLeast(0)}/${rule.maxRuns} 次"
                                } else if (rule.triggerType == TriggerType.ONE_SHOT_TIME) {
                                    if (rule.enabled) "剩余 1 次" else "已执行完毕"
                                } else {
                                    "已运行 ${rule.runCount} 次 (不限)"
                                }
                                val retryText = if (rule.maxRetries > 0) " · 失败重试 ${rule.maxRetries} 次" else ""
                                val stopTag = if (rule.stopOnSuccess) " · 成功即停" else ""
                                Text(remainText + retryText + stopTag, fontSize = 11.sp, color = colors.textSecondary)

                                val lastTimeText = rule.lastRunAt?.let { timeSdf.format(Date(it)) } ?: "尚未运行"
                                val lastOutcome = rule.lastResult?.take(48) ?: "暂无回执"
                                Text("回执 [$lastTimeText]：$lastOutcome", fontSize = 11.sp, color = colors.textSecondary)
                                if (!rule.enabled && rule.disabledReason.isNotBlank()) {
                                    Text(
                                        text = "停用原因：${rule.disabledReason}",
                                        fontSize = 11.sp,
                                        color = colors.amber
                                    )
                                }
                                if (conflicts.isNotEmpty()) {
                                    Text(
                                        text = "⚠️ 与「${conflicts.joinToString("、") { it.name }}」触发重叠，请确认是否合并",
                                        fontSize = 11.sp,
                                        color = colors.amber
                                    )
                                }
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
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                latestReport = onRunPreflight()
                                val msg = onRunNow(rule.id)
                                actionFeedback = msg
                            }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = colors.green)
                                Text("立即试跑一次", fontSize = 12.sp, color = colors.green)
                            }
                            if (!rule.enabled) {
                                TextButton(onClick = {
                                    onArchiveRule(rule.id, true)
                                    actionFeedback = "已归档「${rule.name}」"
                                }) {
                                    Text("归档", fontSize = 12.sp, color = colors.textSecondary)
                                }
                            }
                            IconButton(onClick = { onDelete(rule.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "删除", tint = colors.textSecondary)
                            }
                        }
                    }
                }
            }

            if (archivedRules.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "已归档历史规则 (${archivedRules.size})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        TextButton(onClick = { showArchived = !showArchived }) {
                            Text(if (showArchived) "收起" else "展开查看", fontSize = 12.sp, color = colors.cyan)
                        }
                    }
                }
                if (showArchived) {
                    items(archivedRules, key = { "arch_${it.id}" }) { archRule ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(archRule.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                    Text(
                                        "${archRule.triggerType.label} ${archRule.triggerValue} · ${archRule.lastResult?.take(36) ?: "已执行"}",
                                        fontSize = 11.sp,
                                        color = colors.textSecondary
                                    )
                                }
                                TextButton(onClick = { onArchiveRule(archRule.id, false) }) {
                                    Text("恢复", fontSize = 12.sp, color = colors.cyan)
                                }
                                IconButton(onClick = { onDelete(archRule.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除", tint = colors.textSecondary)
                                }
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
        var maxRetriesInput by remember { mutableStateOf("2") }
        var stopOnSuccess by remember { mutableStateOf(false) }
        var timeError by remember { mutableStateOf<String?>(null) }

        val candidateRule = AutomationRule(
            id = "preview",
            name = name.trim(),
            triggerType = selectedType,
            triggerValue = triggerValue.trim(),
            actionPrompt = prompt.trim()
        )
        val previewConflicts = if (name.isNotBlank() || triggerValue.isNotBlank()) {
            detectConflicts(candidateRule)
        } else {
            emptyList()
        }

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
                            onValueChange = {
                                triggerValue = it
                                timeError = null
                            },
                            label = {
                                Text(
                                    when (selectedType) {
                                        TriggerType.ONE_SHOT_TIME -> "时间 (如 +30m、+2h 或 2026-12-28 08:30)"
                                        TriggerType.DAILY_TIME -> "时间 (如 08:30)"
                                        TriggerType.INTERVAL_HOURS -> "间隔小时数 (如 4)"
                                        else -> "通知关键词 (如 取件码/消费)"
                                    }
                                )
                            }
                        )
                        timeError?.let { err ->
                            Text(err, fontSize = 11.sp, color = colors.red)
                        }
                    }
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("执行指令 (Prompt)") },
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = maxRetriesInput,
                        onValueChange = { maxRetriesInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("失败后延迟重试次数（默认 2 次，失败后停用并通知）") },
                        singleLine = true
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
                    if (previewConflicts.isNotEmpty()) {
                        Text(
                            text = "⚠️ 检测到与「${previewConflicts.joinToString("、") { it.name }}」触发时刻或名称重叠，确认要同时保留吗？",
                            fontSize = 11.sp,
                            color = colors.amber
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    onClick = {
                        if (name.isNotBlank() && prompt.isNotBlank()) {
                            val rawVal = triggerValue.trim()
                            if (selectedType == TriggerType.ONE_SHOT_TIME) {
                                if (AutomationScheduler.containsAmbiguousDateText(rawVal)) {
                                    timeError = "请填写精确时间格式 yyyy-MM-dd HH:mm 或 +30m（不要使用“明天/8号”等模糊日期）"
                                    return@Button
                                }
                                val parsed = AutomationScheduler.parseOneShotTrigger(rawVal)
                                if (parsed.error != null) {
                                    timeError = parsed.error
                                    return@Button
                                }
                            }
                            val maxRuns = if (selectedType == TriggerType.ONE_SHOT_TIME) 1 else (maxRunsInput.toIntOrNull() ?: 0)
                            val maxRetries = (maxRetriesInput.toIntOrNull() ?: 2).coerceIn(0, 5)
                            onCreateRule(name.trim(), selectedType, rawVal, prompt.trim(), maxRuns, stopOnSuccess, maxRetries)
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
