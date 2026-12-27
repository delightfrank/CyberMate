package com.cybermate.app.accessibility

import com.cybermate.app.security.PrivacyGuard

data class ScreenNodeInfo(
    val index: Int = 0,
    val text: String,
    val contentDesc: String,
    val resourceId: String = "",
    val shortClass: String = "",
    val clickable: Boolean,
    val editable: Boolean,
    val centerX: Int,
    val centerY: Int,
    val bounds: String = ""
)

enum class RiskLevel {
    SAFE,
    REQUIRE_CONFIRMATION,
    HARD_BLOCK
}

object ActionSafetyGuard {
    private val highRiskKeywords = listOf(
        "立即支付", "确认支付", "去支付", "付款", "转账", "确认转账",
        "发红包", "确认下单", "提交订单", "立即购买", "去结算",
        "确认删除", "彻底删除", "卸载", "清除全部", "注销账号", "删除账号"
    )

    fun buildActionTrustKey(targetText: String, screenPackage: String = ""): String {
        val combined = "$targetText $screenPackage".trim()
        val matched = highRiskKeywords.firstOrNull { combined.contains(it, ignoreCase = true) }
            ?: targetText.take(24)
        val pkg = screenPackage.ifBlank { "unknown" }
        return "$pkg|$matched"
    }

    fun classifyActionRisk(targetText: String, screenPackage: String = ""): Pair<RiskLevel, String?> {
        if (screenPackage.isNotBlank() && PrivacyGuard.isSensitivePackage(screenPackage)) {
            return RiskLevel.HARD_BLOCK to "安全护栏拦截（隐私硬拦截）：当前属于敏感金融/密码应用 ($screenPackage)，严禁自动操作。"
        }
        val combined = "$targetText $screenPackage".trim()
        val matched = highRiskKeywords.firstOrNull { combined.contains(it, ignoreCase = true) }
        return if (matched != null) {
            RiskLevel.REQUIRE_CONFIRMATION to "高危敏感操作「$matched」，需由你亲自确认后再执行。"
        } else {
            RiskLevel.SAFE to null
        }
    }

    fun isHighRiskAction(targetText: String, screenPackage: String = ""): String? {
        val (level, reason) = classifyActionRisk(targetText, screenPackage)
        return when (level) {
            RiskLevel.SAFE -> null
            RiskLevel.REQUIRE_CONFIRMATION ->
                "安全护栏拦截：检测到${reason ?: "高危敏感操作"} 已暂停自动执行，请由你本人确认并手动完成。"
            RiskLevel.HARD_BLOCK -> reason
        }
    }

    fun deduplicateAndSort(
        rawNodes: List<ScreenNodeInfo>,
        screenWidth: Int = 1080,
        screenHeight: Int = 2400
    ): List<ScreenNodeInfo> {
        val valid = rawNodes.filter { n ->
            n.centerX in 1..screenWidth &&
                n.centerY in 1..screenHeight &&
                (n.text.isNotBlank() || n.contentDesc.isNotBlank() || n.editable || (n.clickable && n.resourceId.isNotBlank()))
        }

        val sorted = valid.sortedWith(
            compareBy<ScreenNodeInfo> { it.centerY / 32 }.thenBy { it.centerX }
        )

        val seenKeys = HashSet<String>()
        val deduped = mutableListOf<ScreenNodeInfo>()
        for (node in sorted) {
            val label = bestLabel(node)
            val key = "$label|${node.centerX / 24}|${node.centerY / 24}|${node.editable}|${node.clickable}"
            if (seenKeys.add(key)) {
                deduped.add(node.copy(index = deduped.size + 1))
            }
        }
        return deduped
    }

    fun computeScreenFingerprint(packageName: String, nodes: List<ScreenNodeInfo>): String {
        val sig = nodes.take(30).joinToString("|") {
            "${bestLabel(it)}@${it.centerX / 20},${it.centerY / 20}"
        }
        return "$packageName#${nodes.size}#${sig.hashCode()}"
    }

    fun formatScreenNodes(
        packageName: String,
        nodes: List<ScreenNodeInfo>,
        appLabel: String = "",
        screenWidth: Int = 1080,
        screenHeight: Int = 2400,
        maxItems: Int = 45
    ): String {
        if (nodes.isEmpty()) {
            val midX = screenWidth / 2
            val midY = screenHeight / 2
            val topY = (screenHeight * 0.10f).toInt()
            val botY = (screenHeight * 0.90f).toInt()
            return "当前界面 ($packageName) 控件树为空（可能是 WebView/游戏/动态渲染页）。\n" +
                "【坐标与截图回退指引】屏幕分辨率 ${screenWidth}x${screenHeight}：\n" +
                "- 顶部搜索/标题栏参考：($midX, $topY)\n" +
                "- 中部主内容区参考：($midX, $midY)\n" +
                "- 底部导航/操作栏参考：($midX, $botY)\n" +
                "如无法识别控件树，可改用 tap_screen(x, y)、swipe_screen 或 global_action(\"back\") 尝试交互；若需精准识图，也可请用户截图拍照发给你分析后再按坐标点击。"
        }
        val safeMax = maxItems.coerceAtLeast(1)
        val displayNodes = if (nodes.size <= safeMax) {
            nodes
        } else {
            val interactive = nodes.filter { it.clickable || it.editable }
            if (interactive.size >= safeMax) {
                interactive.take(safeMax)
            } else {
                val interactiveSet = interactive.toHashSet()
                val fillers = nodes.filterNot { it in interactiveSet }.take(safeMax - interactive.size)
                val keptSet = (interactive + fillers).toHashSet()
                nodes.filter { it in keptSet }
            }
        }
        val appTitle = if (appLabel.isNotBlank() && appLabel != packageName) "$appLabel ($packageName)" else packageName
        val sb = StringBuilder()
        sb.appendLine("应用: $appTitle | ${screenWidth}x${screenHeight} | 控件 ${displayNodes.size}/${nodes.size}：")
        displayNodes.forEachIndexed { idx, node ->
            val idNum = if (node.index > 0) node.index else idx + 1
            val label = bestLabel(node).replace("\n", " ").take(45)
            val flags = buildList {
                if (node.clickable) add("点")
                if (node.editable) add("输")
            }.joinToString("|")
            val flagText = if (flags.isNotEmpty()) "[$flags]" else ""
            val resPart = if (label.isBlank() && node.resourceId.isNotBlank()) " (id=${node.resourceId})" else ""
            val labelPart = if (label.isNotBlank()) " \"$label\"" else " \"<图标>\""
            sb.appendLine("#$idNum$flagText$labelPart$resPart (${node.centerX},${node.centerY})")
        }
        return sb.toString().trim()
    }

    private fun bestLabel(node: ScreenNodeInfo): String {
        return when {
            node.text.isNotBlank() && node.contentDesc.isNotBlank() && node.text != node.contentDesc ->
                "${node.text} (${node.contentDesc})"
            node.text.isNotBlank() -> node.text
            else -> node.contentDesc
        }
    }
}
