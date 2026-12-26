package com.cybermate.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.cybermate.app.ui.theme.ChatBg
import com.cybermate.app.ui.theme.ChatBorder
import com.cybermate.app.ui.theme.ChatSurface
import com.cybermate.app.ui.theme.ChatTextPrimary
import com.cybermate.app.ui.theme.ChatTextSecondary
import com.cybermate.app.ui.theme.CyberCyan
import java.io.File
import java.io.FileOutputStream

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
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val savedPath = runCatching {
                val dest = File(context.filesDir, "custom_avatar.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                dest.absolutePath
            }.getOrNull()
            onPickAvatarUri(savedPath ?: uri.toString())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChatBg)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("模型与 API", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ChatTextSecondary)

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
                    label = { Text(tpl.name, fontSize = 12.sp, color = ChatTextPrimary) }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = ChatSurface),
            border = BorderStroke(1.dp, ChatBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        colors = ButtonDefaults.buttonColors(containerColor = ChatTextPrimary, contentColor = ChatBg),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            onSaveConfig(
                                ApiConfig(baseUrl, apiKey, modelName, companionName, persona, customPrompt, updateSource, updateRepo)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("保存配置") }

                    OutlinedButton(
                        border = BorderStroke(1.dp, ChatBorder),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            val current = ApiConfig(baseUrl, apiKey, modelName, companionName, persona, customPrompt, updateSource, updateRepo)
                            onSaveConfig(current)
                            onTestConnection(current)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("测试连接", color = ChatTextPrimary) }
                }

                if (!testStatus.isNullOrBlank()) {
                    Text(testStatus, fontSize = 12.sp, color = CyberCyan)
                }
            }
        }

        Text("搭子形象与人设", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ChatTextSecondary)

        Card(
            colors = CardDefaults.cardColors(containerColor = ChatSurface),
            border = BorderStroke(1.dp, ChatBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    color = if (persona == p) CyberCyan else ChatTextSecondary,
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
                        border = BorderStroke(1.dp, ChatBorder),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("从相册换头像", color = ChatTextPrimary) }
                    OutlinedButton(
                        border = BorderStroke(1.dp, ChatBorder),
                        shape = RoundedCornerShape(12.dp),
                        onClick = { onPickAvatarUri(null) },
                        modifier = Modifier.weight(1f)
                    ) { Text("恢复默认立绘", color = ChatTextPrimary) }
                }
            }
        }

        Text("版本与在线更新", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ChatTextSecondary)

        Card(
            colors = CardDefaults.cardColors(containerColor = ChatSurface),
            border = BorderStroke(1.dp, ChatBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("当前版本 v${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.SemiBold, color = ChatTextPrimary)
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
                                    color = if (updateSource == src) CyberCyan else ChatTextSecondary,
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
                    colors = ButtonDefaults.buttonColors(containerColor = ChatTextPrimary, contentColor = ChatBg),
                    shape = RoundedCornerShape(12.dp),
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
        Spacer(Modifier.height(16.dp))
    }
}
