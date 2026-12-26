package com.cybermate.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class CyberMateAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 按需在工具调用时主动读取当前窗口控件树，避免高频后台开销
    }

    override fun onInterrupt() {
        // no-op
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun captureScreenSummary(): String {
        val root = rootInActiveWindow ?: return "无法获取当前屏幕内容，请确认屏幕处于亮屏解锁状态。"
        val pkg = root.packageName?.toString().orEmpty().ifBlank { "unknown" }
        val nodes = mutableListOf<ScreenNodeInfo>()
        collectNodes(root, nodes)
        return ActionSafetyGuard.formatScreenNodes(pkg, nodes)
    }

    fun clickByText(queryText: String): String {
        val root = rootInActiveWindow ?: return "无法读取当前屏幕，请确认无障碍服务处于可用状态。"
        val pkg = root.packageName?.toString().orEmpty()
        ActionSafetyGuard.isHighRiskAction(queryText, pkg)?.let { return it }

        val target = findNodeByText(root, queryText)
            ?: return "当前屏幕上未找到包含「$queryText」的控件，建议先调用 read_screen 核对屏幕文字或坐标。"

        val label = target.text?.toString() ?: target.contentDescription?.toString() ?: queryText
        ActionSafetyGuard.isHighRiskAction(label, pkg)?.let { return it }

        var clickableNode: AccessibilityNodeInfo? = target
        while (clickableNode != null && !clickableNode.isClickable) {
            clickableNode = clickableNode.parent
        }
        if (clickableNode != null && clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return "已点击控件「$label」"
        }

        val rect = Rect()
        target.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            return tapAt(rect.centerX().toFloat(), rect.centerY().toFloat())
        }
        return "找到「$label」，但该控件不支持直接点击"
    }

    fun tapAt(x: Float, y: Float): String {
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, null, null)
        return if (dispatched) {
            "已点击屏幕坐标 (${safeX.toInt()}, ${safeY.toInt()})"
        } else {
            "坐标点击发起失败，请检查无障碍手势权限"
        }
    }

    fun inputText(text: String): String {
        val root = rootInActiveWindow ?: return "无法读取当前屏幕"
        val editable = findFocusedOrEditableNode(root)
            ?: return "当前屏幕未找到可输入的文本框，请先点击输入框后再输入。"

        editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (ok) {
            "已向输入框填入文本：「${text.take(40)}」"
        } else {
            "填入文本失败，目标输入框可能不支持直接设值"
        }
    }

    fun swipe(direction: String): String {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat()
        val h = metrics.heightPixels.toFloat()
        val (sx, sy, ex, ey) = when (direction.lowercase()) {
            "up" -> listOf(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.28f)
            "down" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.72f)
            "left" -> listOf(w * 0.80f, h * 0.5f, w * 0.20f, h * 0.5f)
            "right" -> listOf(w * 0.20f, h * 0.5f, w * 0.80f, h * 0.5f)
            else -> return "不支持的方向：$direction，请使用 up / down / left / right"
        }
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 320)
        val ok = dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        return if (ok) "已向 $direction 方向滑动屏幕" else "屏幕滑动发起失败"
    }

    fun performGlobal(actionName: String): String {
        val code = when (actionName.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            else -> return "不支持的系统按键：$actionName，请使用 back / home / recents / notifications"
        }
        val ok = performGlobalAction(code)
        return if (ok) "已执行系统操作：$actionName" else "系统操作执行失败：$actionName"
    }

    private fun collectNodes(node: AccessibilityNodeInfo?, out: MutableList<ScreenNodeInfo>) {
        if (node == null || !node.isVisibleToUser) return
        val text = node.text?.toString().orEmpty().trim()
        val desc = node.contentDescription?.toString().orEmpty().trim()
        if (text.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isEditable) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty && (text.isNotEmpty() || desc.isNotEmpty() || node.isEditable)) {
                out.add(
                    ScreenNodeInfo(
                        text = text,
                        contentDesc = desc,
                        className = node.className?.toString().orEmpty(),
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        centerX = rect.centerX(),
                        centerY = rect.centerY()
                    )
                )
            }
        }
        for (i in 0 until node.childCount) {
            collectNodes(node.getChild(i), out)
        }
    }

    private fun findNodeByText(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null || !node.isVisibleToUser) return null
        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        if (text.contains(query, ignoreCase = true) || desc.contains(query, ignoreCase = true)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findNodeByText(node.getChild(i), query)
            if (found != null) return found
        }
        return null
    }

    private fun findFocusedOrEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null || !node.isVisibleToUser) return null
        if (node.isEditable && node.isFocused) return node
        for (i in 0 until node.childCount) {
            val found = findFocusedOrEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return findFirstEditableNode(node)
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null || !node.isVisibleToUser) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        var instance: CyberMateAccessibilityService? = null
            private set
    }
}
