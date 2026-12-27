package com.cybermate.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cybermate.app.data.AppCapabilitiesSnapshot
import com.cybermate.app.data.PermissionHelper
import com.cybermate.app.data.PermissionItemStatus
import com.cybermate.app.data.SystemShortcutHelper
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.security.QuietHoursGuard
import com.cybermate.app.ui.theme.AppTheme

@Composable
fun PermissionsScreen(
    config: ApiConfig = ApiConfig(),
    onUpdateConfig: (ApiConfig) -> Unit = {},
    onRemoveTrustedAction: (String) -> Unit = {},
    onTestSafetyConfirmation: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = AppTheme.colors
    var subTab by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf(PermissionHelper.checkAll(context)) }
    var capabilities by remember { mutableStateOf(SystemShortcutHelper.getCapabilitiesSnapshot(context)) }
    var shortcutFeedback by remember { mutableStateOf<String?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        items = PermissionHelper.checkAll(context)
        if (!granted) {
            PermissionHelper.openNotificationSettings(context)
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        items = PermissionHelper.checkAll(context)
        if (!granted) {
            PermissionHelper.openAppDetailsSettings(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                items = PermissionHelper.checkAll(context)
                capabilities = SystemShortcutHelper.getCapabilitiesSnapshot(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val grantedCount = items.count { it.isGranted }
    val progress = if (items.isEmpty()) 1f else grantedCount.toFloat() / items.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        TabRow(
            selectedTabIndex = subTab,
            containerColor = colors.surface,
            contentColor = colors.textPrimary
        ) {
            Tab(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                text = { Text("系统权限 ($grantedCount/${items.size})", fontSize = 13.sp) }
            )
            Tab(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                text = { Text("隐私分项授权", fontSize = 13.sp) }
            )
        }

        if (subTab == 0) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        item {
            SystemShortcutsCard(
                capabilities = capabilities,
                feedback = shortcutFeedback,
                onPinWidget = {
                    shortcutFeedback = SystemShortcutHelper.requestPinWidget(context)
                    capabilities = SystemShortcutHelper.getCapabilitiesSnapshot(context)
                },
                onAddTile = {
                    SystemShortcutHelper.requestAddQuickSettingsTile(context) { msg ->
                        shortcutFeedback = msg
                        capabilities = SystemShortcutHelper.getCapabilitiesSnapshot(context)
                    }
                },
                onTestShare = {
                    shortcutFeedback = SystemShortcutHelper.launchShareChooserTest(context)
                }
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (grantedCount == items.size) colors.green else colors.amber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "系统授权进度 $grantedCount / ${items.size}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                        color = if (grantedCount == items.size) colors.green else colors.amber,
                        trackColor = colors.surfaceElevated
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "CyberMate 的后台自动化、更新安装与打开第三方应用需要以下系统授权，全部仅在本地运行。",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        items(items, key = { it.id }) { perm ->
            PermissionCard(
                item = perm,
                onAction = {
                    when (perm.id) {
                        "notification" -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                PermissionHelper.openNotificationSettings(context)
                            }
                        }
                        "battery" -> PermissionHelper.requestIgnoreBatteryOptimization(context)
                        "exact_alarm" -> PermissionHelper.openExactAlarmSettings(context)
                        "install" -> PermissionHelper.openUnknownAppSourcesSettings(context)
                        "microphone" -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        "accessibility" -> PermissionHelper.openAccessibilitySettings(context)
                        "notif_listener" -> PermissionHelper.openNotificationListenerSettings(context)
                        "overlay" -> PermissionHelper.openOverlaySettings(context)
                    }
                }
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "国产手机额外提示（小米 / 华为 / OPPO / vivo）",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "若遇到“无法打开某应用”或“后台定时未触发”，请在系统应用详情中手动允许「读取应用列表」、「后台弹出界面」与「自启动」。",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { PermissionHelper.openAppDetailsSettings(context) },
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("打开系统应用详情页", color = colors.textPrimary)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("隐私分项数据授权", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            Text("按需单独开启或切断 Agent 读取对应数据源，关闭后工具层立即拦截。", fontSize = 12.sp, color = colors.textSecondary)
                            PrivacyAuthSwitch(
                                title = "通知读取权限",
                                desc = "允许 Agent 查询系统通知摘要（快递取件码、账单）",
                                checked = config.allowAgentReadNotifications,
                                onCheckedChange = { onUpdateConfig(config.copy(allowAgentReadNotifications = it)) }
                            )
                            PrivacyAuthSwitch(
                                title = "剪贴板读取权限",
                                desc = "允许 Agent 读取当前粘贴板内容",
                                checked = config.allowAgentReadClipboard,
                                onCheckedChange = { onUpdateConfig(config.copy(allowAgentReadClipboard = it)) }
                            )
                            PrivacyAuthSwitch(
                                title = "屏幕读屏与操控权限",
                                desc = "允许 Agent 读取非敏感界面并执行模拟点击/输入",
                                checked = config.allowAgentReadScreen,
                                onCheckedChange = { onUpdateConfig(config.copy(allowAgentReadScreen = it)) }
                            )
                            PrivacyAuthSwitch(
                                title = "出站敏感信息自动脱敏",
                                desc = "发往大模型前自动打码手机号、身份证、银行卡与验证码",
                                checked = config.privacyMaskEnabled,
                                onCheckedChange = { onUpdateConfig(config.copy(privacyMaskEnabled = it)) }
                            )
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
                            PrivacyAuthSwitch(
                                title = "安静免打扰时段收敛通知",
                                desc = "在该时段内不主动发普通通知，不反复催促（当前 ${QuietHoursGuard.formatQuietRange(config.quietStartHour, config.quietEndHour)}）",
                                checked = config.quietHoursEnabled,
                                onCheckedChange = { onUpdateConfig(config.copy(quietHoursEnabled = it)) }
                            )
                            if (config.quietHoursEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = {
                                        onUpdateConfig(config.copy(quietStartHour = (config.quietStartHour + 23) % 24))
                                    }) { Text("开始-1h", fontSize = 11.sp, color = colors.cyan) }
                                    Text("${config.quietStartHour}:00", fontSize = 12.sp, color = colors.textPrimary)
                                    TextButton(onClick = {
                                        onUpdateConfig(config.copy(quietStartHour = (config.quietStartHour + 1) % 24))
                                    }) { Text("+1h", fontSize = 11.sp, color = colors.cyan) }
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = {
                                        onUpdateConfig(config.copy(quietEndHour = (config.quietEndHour + 23) % 24))
                                    }) { Text("结束-1h", fontSize = 11.sp, color = colors.cyan) }
                                    Text("${config.quietEndHour}:00", fontSize = 12.sp, color = colors.textPrimary)
                                    TextButton(onClick = {
                                        onUpdateConfig(config.copy(quietEndHour = (config.quietEndHour + 1) % 24))
                                    }) { Text("+1h", fontSize = 11.sp, color = colors.cyan) }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onUpdateConfig(config.copy(quietStartHour = 23, quietEndHour = 7)) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("常规 23-07", fontSize = 11.sp, color = colors.textPrimary) }
                                    OutlinedButton(
                                        onClick = { onUpdateConfig(config.copy(quietStartHour = 1, quietEndHour = 8)) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("晚睡 01-08", fontSize = 11.sp, color = colors.cyan) }
                                    OutlinedButton(
                                        onClick = { onUpdateConfig(config.copy(quietStartHour = 2, quietEndHour = 9)) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("熬夜 02-09", fontSize = 11.sp, color = colors.cyan) }
                                }
                                PrivacyAuthSwitch(
                                    title = "熬夜亮屏活跃例外",
                                    desc = "深夜亮屏使用手机时不静默提醒，锁屏入睡后再进入免打扰",
                                    checked = config.quietBypassWhenScreenOn,
                                    onCheckedChange = { onUpdateConfig(config.copy(quietBypassWhenScreenOn = it)) }
                                )
                            }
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
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "已信任「以后都允许」的高危操作 (${config.trustedActionKeys.size})",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            if (config.trustedActionKeys.isEmpty()) {
                                Text("暂无永久放行记录，敏感操作将始终先弹窗请博士确认。", fontSize = 12.sp, color = colors.textSecondary)
                            } else {
                                config.trustedActionKeys.forEach { key ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(key, fontSize = 12.sp, color = colors.textPrimary, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { onRemoveTrustedAction(key) }) {
                                            Text("撤销", fontSize = 12.sp, color = colors.red)
                                        }
                                    }
                                }
                            }
                            OutlinedButton(
                                border = BorderStroke(1.dp, colors.amber),
                                shape = RoundedCornerShape(10.dp),
                                onClick = onTestSafetyConfirmation,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("演练高危安全确认卡片", fontSize = 12.sp, color = colors.amber)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyAuthSwitch(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text(desc, fontSize = 11.sp, color = colors.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionCard(
    item: PermissionItemStatus,
    onAction: () -> Unit
) {
    val colors = AppTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.border),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = if (item.isGranted) colors.green.copy(alpha = 0.16f) else colors.amber.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.isGranted) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = colors.green,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = if (item.isGranted) "已授权" else "待开启",
                            fontSize = 11.sp,
                            color = if (item.isGranted) colors.green else colors.amber,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.description,
                fontSize = 13.sp,
                color = colors.textSecondary,
                lineHeight = 18.sp
            )
            if (!item.isGranted) {
                Spacer(Modifier.height(12.dp))
                Box(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onAction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("去授权", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemShortcutsCard(
    capabilities: AppCapabilitiesSnapshot,
    feedback: String?,
    onPinWidget: () -> Unit,
    onAddTile: () -> Unit,
    onTestShare: () -> Unit
) {
    val colors = AppTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "系统快捷入口（一键添加，免手动翻找）",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "桌面已挂小组件：${capabilities.pinnedWidgetCount} 个 · 磁贴清单：${if (capabilities.quickTileRegistered) "已注册" else "未注册"} · 分享直达：${if (capabilities.shareIntentRegistered) "已注册" else "未注册"}",
                fontSize = 12.sp,
                color = colors.textSecondary,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPinWidget,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("一键加桌面组件", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Button(
                    onClick = onAddTile,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceElevated,
                        contentColor = colors.textPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("添加看屏磁贴", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onTestShare,
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("拉起系统分享面板查找「发给阿米娅」", fontSize = 12.sp, color = colors.textPrimary)
            }
            if (!feedback.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = colors.surfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = feedback,
                        fontSize = 12.sp,
                        color = colors.textPrimary,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}
