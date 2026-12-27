package com.cybermate.app.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermate.app.model.AgentPlan
import com.cybermate.app.model.CustomSkill
import com.cybermate.app.model.EvolutionLesson
import com.cybermate.app.model.LessonCategory
import com.cybermate.app.model.PlanStepStatus
import com.cybermate.app.model.SkillType
import com.cybermate.app.ui.theme.AppTheme

@Composable
fun SkillsScreen(
    skills: List<CustomSkill>,
    lessons: List<EvolutionLesson>,
    plans: List<AgentPlan> = emptyList(),
    verifyStatus: String? = null,
    onCreateSkill: (name: String, desc: String, type: SkillType, schema: String, content: String, sampleParams: String, expectedKw: String) -> Unit,
    onVerifySkill: (String) -> Unit = {},
    onVerifyAllSkills: () -> Unit = {},
    onDeleteSkill: (String) -> Unit,
    onRunSkillInChat: (prompt: String) -> Unit,
    onAddLesson: (LessonCategory, String) -> Unit,
    onDeleteLesson: (String) -> Unit,
    onDeletePlan: (String) -> Unit = {}
) {
    var subTab by remember { mutableIntStateOf(0) }
    var showCreateSkillDialog by remember { mutableStateOf(false) }
    var runningSkill by remember { mutableStateOf<CustomSkill?>(null) }
    var showAddLessonDialog by remember { mutableStateOf(false) }

    val colors = AppTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .navigationBarsPadding()
    ) {
        TabRow(
            selectedTabIndex = subTab,
            containerColor = colors.surface,
            contentColor = colors.textPrimary
        ) {
            Tab(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                text = { Text("技能 (${skills.size})", fontSize = 12.sp) }
            )
            Tab(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                text = { Text("经验库 (${lessons.size})", fontSize = 12.sp) }
            )
            Tab(
                selected = subTab == 2,
                onClick = { subTab = 2 },
                text = { Text("计划 (${plans.size})", fontSize = 12.sp) }
            )
        }

        if (subTab == 0) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Agent 自我开发功能中心",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "可在对话中直接让搭子帮你打造新技能（如“帮我写个查天气/汇率/早报的技能”），也可在此手动创建、测试运行或交由搭子迭代优化。",
                                fontSize = 12.sp,
                                color = colors.textSecondary,
                                lineHeight = 18.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    onClick = { showCreateSkillDialog = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("新建技能", fontSize = 13.sp)
                                }
                                OutlinedButton(
                                    border = BorderStroke(1.dp, colors.border),
                                    shape = RoundedCornerShape(10.dp),
                                    onClick = {
                                        onRunSkillInChat("请结合我平时的习惯，使用 create_skill 为我自我开发一个实用的每日小工具技能，并运行演示一次。")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("让搭子自造技能", fontSize = 12.sp, color = colors.cyan)
                                }
                            }
                            if (skills.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                OutlinedButton(
                                    border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(10.dp),
                                    onClick = onVerifyAllSkills,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("一键验证全部技能 (${skills.size})", fontSize = 12.sp, color = colors.cyan)
                                }
                            }
                            if (!verifyStatus.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(verifyStatus, fontSize = 12.sp, color = colors.cyan)
                            }
                        }
                    }
                }

                if (skills.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("暂无技能，点击上方按钮新建或让搭子为你生成", color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                }

                items(skills, key = { it.id }) { skill ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = skill.name,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            color = colors.textPrimary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            color = colors.cyan.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "v${skill.version}",
                                                fontSize = 10.sp,
                                                color = colors.cyan,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    val verifyBadge = when (skill.lastVerifyPassed) {
                                        true -> " · ✅ 已验证"
                                        false -> " · ❌ 验证失败"
                                        null -> ""
                                    }
                                    Text(
                                        text = "${skill.type.label} · 已运行 ${skill.runCount} 次$verifyBadge",
                                        fontSize = 11.sp,
                                        color = colors.textSecondary
                                    )
                                }
                                IconButton(onClick = { onDeleteSkill(skill.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除技能", tint = colors.red)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(skill.description, fontSize = 13.sp, color = colors.textPrimary, lineHeight = 19.sp)
                            if (skill.parametersSchema.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("参数：${skill.parametersSchema}", fontSize = 11.sp, color = colors.amber)
                            }
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                color = colors.codeBg,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = skill.content,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.textSecondary,
                                    maxLines = 3,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.cyan,
                                        contentColor = colors.onAccent
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    onClick = { runningSkill = skill },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("运行", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    border = BorderStroke(1.dp, colors.green),
                                    shape = RoundedCornerShape(10.dp),
                                    onClick = { onVerifySkill(skill.id) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("验证用例", fontSize = 12.sp, color = colors.green)
                                }
                                OutlinedButton(
                                    border = BorderStroke(1.dp, colors.border),
                                    shape = RoundedCornerShape(10.dp),
                                    onClick = {
                                        onRunSkillInChat("请帮我优化自定义技能「${skill.name}」(id=${skill.id})，并调用 update_skill 升级它的模板与参数体验。")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("迭代", fontSize = 12.sp, color = colors.textPrimary)
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        } else if (subTab == 1) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Adaptive Playbook（自适应进化规则）",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "搭子会在执行任务、收到你的 👎 纠偏或自行总结避坑规律后，将高价值经验沉淀到这里，并在后续对话中优先遵守。",
                                fontSize = 12.sp,
                                color = colors.textSecondary,
                                lineHeight = 18.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                shape = RoundedCornerShape(10.dp),
                                onClick = { showAddLessonDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("手动教搭子一条规则", fontSize = 13.sp)
                            }
                        }
                    }
                }

                if (lessons.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("还没有积累经验，聊天中的 👎 纠偏或任务复盘会自动写入这里", color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                }

                items(lessons, key = { it.id }) { lesson ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        color = colors.purple.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = lesson.category.label,
                                            fontSize = 10.sp,
                                            color = colors.purple,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    val srcLabel = if (lesson.source == "user_feedback") "用户纠偏" else "搭子总结"
                                    Text(
                                        text = "$srcLabel · 命中 ${lesson.hitCount} 次",
                                        fontSize = 11.sp,
                                        color = colors.textSecondary
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(lesson.content, fontSize = 13.sp, color = colors.textPrimary, lineHeight = 19.sp)
                            }
                            IconButton(onClick = { onDeleteLesson(lesson.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "删除经验", tint = colors.red)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "持久化多步任务计划（断点续做）",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "复杂目标会拆解为可持久化步骤清单并附带每步客观证据回执；即使中断也能从断点继续推进。",
                                fontSize = 12.sp,
                                color = colors.textSecondary,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }

                if (plans.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("暂无任务计划。下达复杂多步任务时搭子会自动拆解建单。", color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                }

                items(plans, key = { it.id }) { plan ->
                    val doneCount = plan.steps.count { it.status == PlanStepStatus.DONE }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(plan.goal, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.textPrimary)
                                    Text(
                                        text = "${if (plan.status == "COMPLETED") "✅ 已完成" else "⏳ 进行中"} · $doneCount/${plan.steps.size} 步",
                                        fontSize = 11.sp,
                                        color = if (plan.status == "COMPLETED") colors.green else colors.cyan
                                    )
                                }
                                IconButton(onClick = { onDeletePlan(plan.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除计划", tint = colors.red)
                                }
                            }
                            plan.steps.forEach { step ->
                                val badgeColor = when (step.status) {
                                    PlanStepStatus.DONE -> colors.green
                                    PlanStepStatus.FAILED -> colors.red
                                    PlanStepStatus.IN_PROGRESS -> colors.cyan
                                    else -> colors.textSecondary
                                }
                                Column {
                                    Text(
                                        text = "${step.index}. [${step.status.label}] ${step.title}",
                                        fontSize = 12.sp,
                                        color = badgeColor
                                    )
                                    if (step.evidence.isNotBlank()) {
                                        Text(
                                            text = "   回执：${step.evidence}",
                                            fontSize = 11.sp,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                            if (plan.status != "COMPLETED") {
                                Button(
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.cyan, contentColor = colors.onAccent),
                                    shape = RoundedCornerShape(10.dp),
                                    onClick = {
                                        onRunSkillInChat("请继续推进任务计划「${plan.goal}」(plan_id=${plan.id}) 未完成的步骤，并在完成后更新 update_plan_step 给出客观回执。")
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("从断点继续推进", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    if (showCreateSkillDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(SkillType.HTTP_TEMPLATE) }
        var schema by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        var sampleParams by remember { mutableStateOf("") }
        var expectedKw by remember { mutableStateOf("") }

        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { showCreateSkillDialog = false },
            title = { Text("新建自定义技能", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkillType.entries.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t.label.take(6), fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("技能名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("功能简介") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = schema,
                        onValueChange = { schema = it },
                        label = { Text("参数名（如 city, keyword）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("模板正文（支持 {{参数}}）") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = sampleParams,
                        onValueChange = { sampleParams = it },
                        label = { Text("验证用例参数 JSON（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = expectedKw,
                        onValueChange = { expectedKw = it },
                        label = { Text("验证预期包含关键词（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    enabled = name.isNotBlank() && content.isNotBlank(),
                    onClick = {
                        onCreateSkill(name, desc.ifBlank { name }, type, schema, content, sampleParams, expectedKw)
                        showCreateSkillDialog = false
                    }
                ) { Text("保存技能") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateSkillDialog = false }) {
                    Text("取消", color = colors.textSecondary)
                }
            }
        )
    }

    runningSkill?.let { skill ->
        var paramInput by remember { mutableStateOf("") }
        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { runningSkill = null },
            title = { Text("运行技能：${skill.name}", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (skill.parametersSchema.isNotBlank()) {
                        Text("参数说明：${skill.parametersSchema}", fontSize = 12.sp, color = colors.textSecondary)
                    }
                    OutlinedTextField(
                        value = paramInput,
                        onValueChange = { paramInput = it },
                        label = { Text("输入参数值或自然语言补充（可选）") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.cyan, contentColor = colors.onAccent),
                    onClick = {
                        val extra = if (paramInput.isNotBlank()) "，参数/要求：${paramInput.trim()}" else ""
                        onRunSkillInChat("请调用 run_skill 执行自定义技能「${skill.name}」(id=${skill.id})$extra")
                        runningSkill = null
                    }
                ) { Text("在对话中执行") }
            },
            dismissButton = {
                TextButton(onClick = { runningSkill = null }) {
                    Text("取消", color = colors.textSecondary)
                }
            }
        )
    }

    if (showAddLessonDialog) {
        var cat by remember { mutableStateOf(LessonCategory.STYLE_PREF) }
        var lessonText by remember { mutableStateOf("") }
        AlertDialog(
            containerColor = colors.surface,
            onDismissRequest = { showAddLessonDialog = false },
            title = { Text("添加经验规则", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LessonCategory.entries.forEach { c ->
                            FilterChip(
                                selected = cat == c,
                                onClick = { cat = c },
                                label = { Text(c.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = lessonText,
                        onValueChange = { lessonText = it },
                        label = { Text("例如：回答尽量控制在3句话内，先给结论") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    enabled = lessonText.isNotBlank(),
                    onClick = {
                        onAddLesson(cat, lessonText)
                        showAddLessonDialog = false
                    }
                ) { Text("写入经验库") }
            },
            dismissButton = {
                TextButton(onClick = { showAddLessonDialog = false }) {
                    Text("取消", color = colors.textSecondary)
                }
            }
        )
    }
}
