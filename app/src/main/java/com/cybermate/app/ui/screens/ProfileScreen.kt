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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.cybermate.app.ui.theme.CyberBg
import com.cybermate.app.ui.theme.CyberCyan
import com.cybermate.app.ui.theme.CyberMuted
import com.cybermate.app.ui.theme.CyberPurple
import com.cybermate.app.ui.theme.CyberSurface

@Composable
fun ProfileScreen(
    profile: UserProfile,
    memories: List<MemoryItem>,
    onSaveProfile: (UserProfile) -> Unit,
    onAddMemory: (String, MemoryCategory) -> Unit,
    onDeleteMemory: (String) -> Unit
) {
    var editingProfile by remember(profile) { mutableStateOf(false) }
    var showAddMemory by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CyberBg)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("AI 眼中的你", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                    Text("搭子会在对话中自动提炼并更新你的画像", fontSize = 12.sp, color = CyberMuted)
                }
                TextButton(onClick = { editingProfile = true }) {
                    Text("编辑画像")
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProfileRow("称呼", profile.nickname)
                    ProfileRow("作息规律", profile.sleepHabit)
                    ProfileRow("兴趣爱好", profile.interests)
                    ProfileRow("偏好习惯", profile.preferences)
                    ProfileRow("常驻环境", profile.frequentPlaces)
                    ProfileRow("沟通风格", profile.communicationStyle)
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
                Text("长期记忆库 (${memories.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CyberPurple)
                IconButton(onClick = { showAddMemory = true }) {
                    Icon(Icons.Default.Add, contentDescription = "新增记忆", tint = CyberCyan)
                }
            }
        }

        if (memories.isEmpty()) {
            item {
                Text(
                    "暂无长期记忆。试着在对话里告诉搭子“记住我喝美式不加糖”，它会自动存到这里。",
                    fontSize = 12.sp,
                    color = CyberMuted
                )
            }
        } else {
            items(memories, key = { it.id }) { mem ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberSurface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("[${mem.category.label}]", fontSize = 11.sp, color = CyberCyan)
                            Spacer(Modifier.height(2.dp))
                            Text(mem.content, fontSize = 13.sp)
                        }
                        IconButton(onClick = { onDeleteMemory(mem.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除记忆", tint = CyberMuted)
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
            onDismissRequest = { editingProfile = false },
            title = { Text("编辑用户画像") },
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
                Button(onClick = {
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
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingProfile = false }) { Text("取消") }
            }
        )
    }

    if (showAddMemory) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddMemory = false },
            title = { Text("手动写入长期记忆") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("记忆内容") },
                    minLines = 2
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (text.isNotBlank()) {
                        onAddMemory(text.trim(), MemoryCategory.FACT)
                        showAddMemory = false
                    }
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemory = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text("$label：", fontSize = 13.sp, color = CyberMuted)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
