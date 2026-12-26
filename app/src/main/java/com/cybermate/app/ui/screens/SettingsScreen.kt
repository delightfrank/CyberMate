package com.cybermate.app.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermate.app.BuildConfig
import com.cybermate.app.model.API_PRESET_TEMPLATES
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.PersonaPreset
import com.cybermate.app.model.UpdateSource
import com.cybermate.app.ui.theme.CyberBg
import com.cybermate.app.ui.theme.CyberCyan
import com.cybermate.app.ui.theme.CyberMuted
import com.cybermate.app.ui.theme.CyberPurple
import com.cybermate.app.ui.theme.CyberSurface

@Composable
fun SettingsScreen(
    config: ApiConfig,
    testStatus: String?,
    updateStatus: String?,
    onSaveConfig: (ApiConfig) -> Unit,
    onTestConnection: (ApiConfig) -> Unit,
    onPickAvatarUri: (String?) -> Unit,
    onCheckUpdate: (UpdateSource, String) -> Unit
) {
    val context = LocalContext.current
    var baseUrl by remember(config) { mutableStateOf(config.baseUrl) }
    var apiKey by remember(config) { mutableStateOf(config.apiKey) }
    var modelName by remember(config) { mutableStateOf(config.modelName) }
    var companionName by remember(config) { mutableStateOf(config.companionName) }
    var persona by remember(config) { mutableStateOf(config.personaPreset) }
    var customPrompt by remember(config) { mutableStateOf(config.customSystemPrompt) }
    var updateSource by remember(config) { mutableStateOf(config.updateSource) }
    var updateRepo by remember(config) { mutableStateOf(config.updateRepo) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onPickAvatarUri(uri.toString())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CyberBg)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("API 与搭子设置", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CyberCyan)

        // 快速预设
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            API_PRESET_TEMPLATES.forEach { tpl ->
                AssistChip(
                    onClick = {
                        baseUrl = tpl.baseUrl
                        modelName = tpl.defaultModel
                    },
                    label = { Text(tpl.name, fontSize = 12.sp) }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL (OpenAI 兼容)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("模型名称 (Model)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            onSaveConfig(
                                ApiConfig(baseUrl, apiKey, modelName, companionName, persona, customPrompt, updateSource, updateRepo)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("保存配置") }

                    OutlinedButton(
                        onClick = {
                            val current = ApiConfig(baseUrl, apiKey, modelName, companionName, persona, customPrompt, updateSource, updateRepo)
                            onSaveConfig(current)
                            onTestConnection(current)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("测试连接") }
                }

                if (!testStatus.isNullOrBlank()) {
                    Text(testStatus, fontSize = 12.sp, color = CyberCyan)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("赛博搭子形象与人设", fontWeight = FontWeight.Bold, color = CyberPurple)
                OutlinedTextField(
                    value = companionName,
                    onValueChange = { companionName = it },
                    label = { Text("搭子昵称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PersonaPreset.entries.forEach { p ->
                        AssistChip(
                            onClick = { persona = p },
                            label = {
                                Text(
                                    p.label,
                                    color = if (persona == p) CyberCyan else CyberMuted,
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = customPrompt,
                    onValueChange = { customPrompt = it },
                    label = { Text("额外自定义人设要求（可选）") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { imagePicker.launch(arrayOf("image/*")) },
                        modifier = Modifier.weight(1f)
                    ) { Text("从相册导入头像") }
                    OutlinedButton(
                        onClick = { onPickAvatarUri(null) },
                        modifier = Modifier.weight(1f)
                    ) { Text("恢复默认立绘") }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("版本与在线更新 (当前 v${BuildConfig.VERSION_NAME})", fontWeight = FontWeight.Bold, color = CyberCyan)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UpdateSource.entries.forEach { src ->
                        AssistChip(
                            onClick = {
                                val oldDefault = updateSource.defaultRepo
                                updateSource = src
                                if (updateRepo.isBlank() || updateRepo == oldDefault) {
                                    updateRepo = src.defaultRepo
                                }
                            },
                            label = {
                                Text(
                                    src.label,
                                    color = if (updateSource == src) CyberCyan else CyberMuted,
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = updateRepo,
                    onValueChange = { updateRepo = it },
                    label = { Text("更新仓库 (owner/repo)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    onClick = {
                        val current = ApiConfig(baseUrl, apiKey, modelName, companionName, persona, customPrompt, updateSource, updateRepo)
                        onSaveConfig(current)
                        onCheckUpdate(updateSource, updateRepo)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("检查更新并覆盖安装") }
                if (!updateStatus.isNullOrBlank()) {
                    Text(updateStatus, fontSize = 12.sp, color = CyberCyan)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("演进路线 (Phase 2 预告)", fontWeight = FontWeight.Bold, color = CyberCyan)
                Spacer(Modifier.height(4.dp))
                Text(
                    "当前 v0.1 已具备：OpenAI Tool Calling、联网抓网页、用户画像、长期记忆、定时/电量自动化与桌面小组件。\n" +
                        "下一阶段将接入：无障碍跨 App 操控（读屏+点击）与通知栏感知（自动提取取件码/消费）。",
                    fontSize = 12.sp,
                    color = CyberMuted
                )
            }
        }
    }
}
