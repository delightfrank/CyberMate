package com.cybermate.app.accessibility

data class ScreenNodeInfo(
    val text: String,
    val contentDesc: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val centerX: Int,
    val centerY: Int
)

object ActionSafetyGuard {
    private val highRiskKeywords = listOf(
        "立即支付", "确认支付", "去支付", "付款", "转账", "确认转账",
        "发红包", "确认下单", "提交订单", "立即购买", "去结算",
        "确认删除", "彻底删除", "卸载", "清除全部", "注销账号", "删除账号"
    )

    fun isHighRiskAction(targetText: String, screenPackage: String = ""): String? {
        val combined = "$targetText $screenPackage".trim()
        val matched = highRiskKeywords.firstOrNull { combined.contains(it, ignoreCase = true) }
        return if (matched != null) {
            "安全护栏拦截：检测到高危敏感操作「$matched」，已暂停自动执行，请由你本人确认并手动完成。"
        } else {
            null
        }
    }

    fun formatScreenNodes(
        packageName: String,
        nodes: List<ScreenNodeInfo>,
        maxItems: Int = 60
    ): String {
        if (nodes.isEmpty()) {
            return "当前界面 ($packageName) 未检测到可读控件，可能处于系统受保护页面或加载中。"
        }
        val sb = StringBuilder()
        sb.appendLine("当前应用: $packageName | 检测到 ${nodes.size} 个交互/文本节点（展示前 ${minOf(nodes.size, maxItems)} 个）：")
        nodes.take(maxItems).forEachIndexed { idx, node ->
            val label = when {
                node.text.isNotBlank() && node.contentDesc.isNotBlank() && node.text != node.contentDesc ->
                    "${node.text} (${node.contentDesc})"
                node.text.isNotBlank() -> node.text
                else -> node.contentDesc
            }.replace("\n", " ").take(45)

            val flags = buildList {
                if (node.clickable) add("可点")
                if (node.editable) add("可输入")
            }.joinToString(",")
            val flagText = if (flags.isNotEmpty()) " [$flags]" else ""
            sb.appendLine("[${idx + 1}] \"$label\"$flagText @(${node.centerX},${node.centerY})")
        }
        return sb.toString().trim()
    }
}
