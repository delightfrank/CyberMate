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
import com.cybermate.app.ui.theme.ChatBg
import com.cybermate.app.ui.theme.ChatBorder
import com.cybermate.app.ui.theme.ChatSurface
import com.cybermate.app.ui.theme.ChatTextPrimary
import com.cybermate.app.ui.theme.ChatTextSecondary
import com.cybermate.app.ui.theme.CyberCyan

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
            .background(ChatBg)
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
                    Text("AI 眼中的你", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ChatTextPrimary)
                    Text("对话中会自动提炼并更新你的习惯画像", fontSize = 12.sp, color = ChatTextSecondary)
                }
                TextButton(onClick = { editingProfile = true }) {
                    Text("编辑", color = CyberCyan)
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ChatSurface),
                border = BorderStroke(1.dp, ChatBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfileRow("称呼", profile.nickname)
                    HorizontalDivider(color = ChatBorder, thickness = 0.5.dp)
                    ProfileRow("作息规律", profile.sleepHabit)
                    HorizontalDivider(color = ChatBorder, thickness = 0.5.dp)
                    ProfileRow("兴趣爱好", profile.interests)
                    HorizontalDivider(color = ChatBorder, thickness = 0.5.dp)
                    ProfileRow("偏好习惯", profile.preferences)
                    HorizontalDivider(color = ChatBorder, thickness = 0.5.dp)
                    ProfileRow("常驻环境", profile.frequentPlaces)
                    HorizontalDivider(color = ChatBorder, thickness = 0.5.dp)
                    ProfileRow("沟通风格", profile.communicationStyle)
                    HorizontalDivider(color = ChatBorder, thickness = 0.5.dp)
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
                Text("长期记忆库 (${memories.size})", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ChatTextPrimary)
                IconButton(onClick = { showAddMemory = true }) {
                    Icon(Icons.Default.Add, contentDescription = "新增记忆", tint = ChatTextPrimary)
                }
            }
        }

        if (memories.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChatSurface),
                    border = BorderStroke(1.dp, ChatBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "暂无长期记忆。试着在对话里告诉搭子“记住我喝美式不加糖”，它会自动写入这里。",
                        fontSize = 13.sp,
                        color = ChatTextSecondary,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(memories, key = { it.id }) { mem ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChatSurface),
                    border = BorderStroke(1.dp, ChatBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("[${mem.category.label}]", fontSize = 11.sp, color = CyberCyan)
                            Spacer(Modifier.height(3.dp))
                            Text(mem.content, fontSize = 14.sp, color = ChatTextPrimary)
                        }
                        IconButton(onClick = { onDeleteMemory(mem.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除记忆", tint = ChatTextSecondary)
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
            containerColor = ChatSurface,
            onDismissRequest = { editingProfile = false },
            title = { Text("编辑用户画像", color = ChatTextPrimary) },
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
                    colors = ButtonDefaults.buttonColors(containerColor = ChatTextPrimary, contentColor = ChatBg),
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
                TextButton(onClick = { editingProfile = false }) { Text("取消", color = ChatTextSecondary) }
            }
        )
    }

    if (showAddMemory) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            containerColor = ChatSurface,
            onDismissRequest = { showAddMemory = false },
            title = { Text("手动写入长期记忆", color = ChatTextPrimary) },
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
                    colors = ButtonDefaults.buttonColors(containerColor = ChatTextPrimary, contentColor = ChatBg),
                    onClick = {
                        if (text.isNotBlank()) {
                            onAddMemory(text.trim(), MemoryCategory.FACT)
                            showAddMemory = false
                        }
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemory = false }) { Text("取消", color = ChatTextSecondary) }
            }
        )
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = ChatTextSecondary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ChatTextPrimary)
    }
}
