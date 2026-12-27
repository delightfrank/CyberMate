package com.cybermate.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermate.app.model.MemoryCategory
import com.cybermate.app.model.MemoryItem
import com.cybermate.app.model.ProfileAuditEntry
import com.cybermate.app.model.UserProfile
import com.cybermate.app.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfileScreen(
    profile: UserProfile,
    memories: List<MemoryItem>,
    onSaveProfile: (UserProfile) -> Unit,
    onUpdateField: (field: String, value: String, reason: String) -> Unit = { _, _, _ -> },
    onAddMemory: (String, MemoryCategory) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onPruneExpiredMemories: () -> Unit = {},
    onDeduplicateMemories: () -> Int = { 0 },
    onClearAllMemories: () -> Unit = {},
    onExportMemories: () -> Unit = {}
) {
    val colors = AppTheme.colors
    var editingProfile by remember(profile) { mutableStateOf(false) }
    var editingSingleField by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var showAddMemory by remember { mutableStateOf(false) }
    var showClearMemoriesConfirm by remember { mutableStateOf(false) }
    var memoryFilter by remember { mutableIntStateOf(0) } // 0=生效中, 1=全部含过期
    var actionNotice by remember { mutableStateOf<String?>(null) }
    val sdf = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI 眼中的你（点击任意项可直接改写）", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    Text("标明每个字段的写入时间与来源依据，保持完全可控", fontSize = 11.sp, color = colors.textSecondary)
                }
                TextButton(onClick = { editingProfile = true }) {
                    Text("批量编辑", color = colors.cyan, fontSize = 12.sp)
                }
            }
        }

        item {
            fun latestAudit(fieldKey: String): ProfileAuditEntry? =
                profile.auditTrail.firstOrNull { it.field == fieldKey }

            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val fields = listOf(
                        Triple("nickname", "称呼", profile.nickname),
                        Triple("sleepHabit", "作息规律", profile.sleepHabit),
                        Triple("interests", "兴趣爱好", profile.interests),
                        Triple("preferences", "偏好习惯", profile.preferences),
                        Triple("frequentPlaces", "常驻环境", profile.frequentPlaces),
                        Triple("communicationStyle", "沟通风格", profile.communicationStyle),
                        Triple("recentFocus", "近期关注", profile.recentFocus),
                        Triple("personality", "人格 / MBTI", profile.personality),
                        Triple("customTags", "自定义标签", profile.customTags)
                    )
                    fields.forEachIndexed { idx, (key, label, value) ->
                        val audit = latestAudit(key)
                        val sourceHint = if (audit != null) {
                            "${sdf.format(Date(audit.timestamp))} · ${audit.reason.ifBlank { "对话更新" }}"
                        } else {
                            "默认或初始设置"
                        }
                        ProfileRow(
                            label = label,
                            value = value,
                            sourceHint = sourceHint,
                            onClick = { editingSingleField = Triple(key, label, value) }
                        )
                        if (idx < fields.lastIndex) {
                            HorizontalDivider(color = colors.border, thickness = 0.5.dp)
                        }
                    }
                }
            }
        }

        item {
            val expiredCount = memories.count { it.isExpired() }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "记忆管理中心 (${memories.size - expiredCount} 生效 / $expiredCount 过期)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    IconButton(onClick = { showAddMemory = true }) {
                        Icon(Icons.Default.Add, contentDescription = "新增记忆", tint = colors.textPrimary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = memoryFilter == 0,
                        onClick = { memoryFilter = 0 },
                        label = { Text("仅生效", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = memoryFilter == 1,
                        onClick = { memoryFilter = 1 },
                        label = { Text("全部含过期", fontSize = 11.sp) }
                    )
                    if (expiredCount > 0) {
                        TextButton(onClick = {
                            onPruneExpiredMemories()
                            actionNotice = "已清理 $expiredCount 条过期休眠记忆"
                        }) {
                            Text("清理过期", fontSize = 11.sp, color = colors.amber)
                        }
                    }
                    TextButton(onClick = {
                        onExportMemories()
                        actionNotice = "已导出 Markdown 到剪贴板"
                    }) {
                        Text("导出", fontSize = 11.sp, color = colors.cyan)
                    }
                    if (memories.size - expiredCount > 1) {
                        TextButton(onClick = {
                            val merged = onDeduplicateMemories()
                            actionNotice = if (merged > 0) "已去重合并 $merged 条重复记忆" else "当前记忆无明显重复"
                        }) {
                            Text("去重合并", fontSize = 11.sp, color = colors.purple)
                        }
                    }
                    if (memories.isNotEmpty()) {
                        TextButton(onClick = { showClearMemoriesConfirm = true }) {
                            Text("一键清空", fontSize = 11.sp, color = colors.red)
                        }
                    }
                }
                actionNotice?.let { Text(it, fontSize = 11.sp, color = colors.green) }
            }
        }

        val displayedMemories = if (memoryFilter == 0) memories.filterNot { it.isExpired() } else memories

        if (displayedMemories.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (memories.isEmpty()) "暂无长期记忆。试着在对话里告诉搭子“记住我喝美式不加糖”，它会自动写入这里。"
                        else "当前筛选下暂无条目（可切换到「全部含过期」查看休眠事件）。",
                        fontSize = 13.sp,
                        color = colors.textSecondary,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(displayedMemories, key = { it.id }) { mem ->
                val isExp = mem.isExpired()
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, if (isExp) colors.border else colors.border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "[${mem.category.label}] · ${sdf.format(Date(mem.createdAt))}",
                                    fontSize = 11.sp,
                                    color = if (isExp) colors.textSecondary else colors.cyan
                                )
                                if (isExp) {
                                    Surface(
                                        color = colors.amber.copy(alpha = 0.18f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "已过期休眠",
                                            fontSize = 10.sp,
                                            color = colors.amber,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = mem.content,
                                fontSize = 14.sp,
                                color = if (isExp) colors.textSecondary else colors.textPrimary
                            )
                            if (mem.reason.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text("依据：${mem.reason}", fontSize = 11.sp, color = colors.textSecondary)
                            }
                            mem.expiresAt?.let { expTs ->
                                Text("时效至：${sdf.format(Date(expTs))}", fontSize = 11.sp, color = colors.textSecondary)
                            }
                        }
                        IconButton(onClick = { onDeleteMemory(mem.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除记忆", tint = colors.textSecondary)
                        }
                    }
                }
            }
        }

        if (profile.auditTrail.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    "画像变更审计记录 (${profile.auditTrail.size})",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }
            items(profile.auditTrail.take(15)) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "${entry.field} · ${sdf.format(Date(entry.timestamp))}",
                            fontSize = 11.sp,
                            color = colors.cyan
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "「${entry.oldValue}」→「${entry.newValue}」",
                            fontSize = 12.sp,
                            color = colors.textPrimary
                        )
                        if (entry.reason.isNotBlank()) {
                            Text("原因：${entry.reason}", fontSize = 11.sp, color = colors.textSecondary)
                        }
                    }
                }
            }
        }
    }

    if (editingProfile) {
        var nickname by remember { mutableStateOf(profile.nickname) }
        var sleep by remember { mutableStateOf(profile.sleepHabit) }
        var interests by remember { mutableStateOf(profile.interests) }
        var prefs by remember { mutableStateOf(profile.preferences) }
        var focus by remember { mutableStateOf(profile.recentFocus) }
        var personality by remember { mutableStateOf(profile.personality) }
        var customTags by remember { mutableStateOf(profile.customTags) }

        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { editingProfile = false },
            title = { Text("编辑用户画像", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = nickname, onValueChange = { nickname = it }, label = { Text("称呼") })
                    OutlinedTextField(value = sleep, onValueChange = { sleep = it }, label = { Text("作息规律") })
                    OutlinedTextField(value = interests, onValueChange = { interests = it }, label = { Text("兴趣爱好") })
                    OutlinedTextField(value = prefs, onValueChange = { prefs = it }, label = { Text("偏好习惯") })
                    OutlinedTextField(value = focus, onValueChange = { focus = it }, label = { Text("近期关注") })
                    OutlinedTextField(value = personality, onValueChange = { personality = it }, label = { Text("人格 / MBTI") })
                    OutlinedTextField(value = customTags, onValueChange = { customTags = it }, label = { Text("自定义标签") })
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    onClick = {
                        onSaveProfile(
                            profile.copy(
                                nickname = nickname,
                                sleepHabit = sleep,
                                interests = interests,
                                preferences = prefs,
                                recentFocus = focus,
                                personality = personality,
                                customTags = customTags
                            )
                        )
                        editingProfile = false
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingProfile = false }) { Text("取消", color = colors.textSecondary) }
            }
        )
    }

    if (showAddMemory) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { showAddMemory = false },
            title = { Text("手动写入长期记忆", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("记忆内容") },
                    minLines = 2
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    onClick = {
                        if (text.isNotBlank()) {
                            onAddMemory(text.trim(), MemoryCategory.FACT)
                            showAddMemory = false
                        }
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemory = false }) { Text("取消", color = colors.textSecondary) }
            }
        )
    }
    editingSingleField?.let { (fieldKey, fieldLabel, initialValue) ->
        var editedVal by remember(fieldKey) { mutableStateOf(initialValue) }
        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { editingSingleField = null },
            title = { Text("修改画像：$fieldLabel", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = editedVal,
                    onValueChange = { editedVal = it },
                    label = { Text(fieldLabel) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    onClick = {
                        onUpdateField(fieldKey, editedVal.trim(), "博士手动修改")
                        editingSingleField = null
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingSingleField = null }) {
                    Text("取消", color = colors.textSecondary)
                }
            }
        )
    }

    if (showClearMemoriesConfirm) {
        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { showClearMemoriesConfirm = false },
            title = { Text("确认清空所有长期记忆？", color = colors.textPrimary) },
            text = { Text("将清除全部记忆条目（保留用户画像），不可撤销。", color = colors.textSecondary, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.red, contentColor = colors.onAccent),
                    onClick = {
                        onClearAllMemories()
                        showClearMemoriesConfirm = false
                        actionNotice = "已清空全部记忆"
                    }
                ) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearMemoriesConfirm = false }) {
                    Text("取消", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun ProfileRow(
    label: String,
    value: String,
    sourceHint: String,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 13.sp, color = colors.textSecondary)
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
        }
        Text(sourceHint, fontSize = 10.sp, color = colors.textSecondary)
    }
}
