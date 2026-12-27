package com.cybermate.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import com.cybermate.app.model.MemoryCategory
import com.cybermate.app.model.MemoryItem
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
    onAddMemory: (String, MemoryCategory) -> Unit,
    onDeleteMemory: (String) -> Unit
) {
    val colors = AppTheme.colors
    var editingProfile by remember(profile) { mutableStateOf(false) }
    var showAddMemory by remember { mutableStateOf(false) }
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
                Column {
                    Text("AI 眼中的你", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    Text("对话中会自动提炼并更新你的习惯画像", fontSize = 12.sp, color = colors.textSecondary)
                }
                TextButton(onClick = { editingProfile = true }) {
                    Text("编辑", color = colors.cyan)
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfileRow("称呼", profile.nickname)
                    HorizontalDivider(color = colors.border, thickness = 0.5.dp)
                    ProfileRow("作息规律", profile.sleepHabit)
                    HorizontalDivider(color = colors.border, thickness = 0.5.dp)
                    ProfileRow("兴趣爱好", profile.interests)
                    HorizontalDivider(color = colors.border, thickness = 0.5.dp)
                    ProfileRow("偏好习惯", profile.preferences)
                    HorizontalDivider(color = colors.border, thickness = 0.5.dp)
                    ProfileRow("常驻环境", profile.frequentPlaces)
                    HorizontalDivider(color = colors.border, thickness = 0.5.dp)
                    ProfileRow("沟通风格", profile.communicationStyle)
                    HorizontalDivider(color = colors.border, thickness = 0.5.dp)
                    ProfileRow("近期关注", profile.recentFocus)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("长期记忆库 (${memories.size})", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                IconButton(onClick = { showAddMemory = true }) {
                    Icon(Icons.Default.Add, contentDescription = "新增记忆", tint = colors.textPrimary)
                }
            }
        }

        if (memories.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "暂无长期记忆。试着在对话里告诉搭子“记住我喝美式不加糖”，它会自动写入这里。",
                        fontSize = 13.sp,
                        color = colors.textSecondary,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(memories, key = { it.id }) { mem ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "[${mem.category.label}] · ${sdf.format(Date(mem.createdAt))}",
                                fontSize = 11.sp,
                                color = colors.cyan
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(mem.content, fontSize = 14.sp, color = colors.textPrimary)
                            if (mem.reason.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text("依据：${mem.reason}", fontSize = 11.sp, color = colors.textSecondary)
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
                                recentFocus = focus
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
}

@Composable
private fun ProfileRow(label: String, value: String) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = colors.textSecondary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
    }
}
