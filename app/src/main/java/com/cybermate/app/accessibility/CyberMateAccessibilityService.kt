package com.cybermate.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.cybermate.app.security.PrivacyGuard
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class CyberMateAccessibilityService : AccessibilityService() {

    @Volatile
    private var lastCapturedNodes: List<ScreenNodeInfo> = emptyList()

    @Volatile
    private var lastPackageName: String = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 按需主动抓取并维护最新节点快照，避免后台高频遍历耗电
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

    fun captureScreenSummary(): String = captureScreenWithFingerprint().first

    fun captureScreenWithFingerprint(maxItems: Int = 45): Pair<String, String> {
        val root = rootInActiveWindow
            ?: return "无法获取当前屏幕内容，请确认屏幕处于亮屏解锁状态。" to "none"

        val pkg = root.packageName?.toString().orEmpty().ifBlank { "unknown" }
        if (PrivacyGuard.isSensitivePackage(pkg)) {
            lastCapturedNodes = emptyList()
            lastPackageName = pkg
            return "安全隐私保护：当前界面属于银行/支付/密码类敏感应用 ($pkg)，已禁止读屏与数据上传。" to "blocked:$pkg"
        }
        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg)

        val metrics = resources.displayMetrics
        val rawNodes = mutableListOf<ScreenNodeInfo>()
        collectNodes(root, inheritedClickable = false, out = rawNodes)

        val ordered = ActionSafetyGuard.deduplicateAndSort(
            rawNodes = rawNodes,
            screenWidth = metrics.widthPixels,
            screenHeight = metrics.heightPixels
        )
        lastCapturedNodes = ordered
        lastPackageName = pkg

        val formatted = ActionSafetyGuard.formatScreenNodes(
            packageName = pkg,
            nodes = ordered,
            appLabel = appLabel,
            screenWidth = metrics.widthPixels,
            screenHeight = metrics.heightPixels,
            maxItems = maxItems
        )
        val fp = ActionSafetyGuard.computeScreenFingerprint(pkg, ordered)
        return formatted to fp
    }

    fun describeNodeForRisk(nodeId: Int): Pair<String, String>? {
        val node = lastCapturedNodes.firstOrNull { it.index == nodeId } ?: return null
        val label = node.text.ifBlank { node.contentDesc }.ifBlank { node.resourceId }.ifBlank { "#$nodeId" }
        return label to lastPackageName
    }

    fun currentActivePackage(): String =
        rootInActiveWindow?.packageName?.toString().orEmpty().ifBlank { lastPackageName }

    suspend fun captureScreenshotBitmap(): Pair<Bitmap?, String> {
        val pkg = currentActivePackage()
        if (pkg.isNotBlank() && PrivacyGuard.isSensitivePackage(pkg)) {
            return null to "安全隐私保护：当前界面属于银行/支付/密码类敏感应用 ($pkg)，禁止截屏识图。"
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return null to "当前系统低于 Android 11，无障碍直截功能暂不支持，请直接从相册或拍照发送截图。"
        }
        val bmp = withTimeoutOrNull(4000L) {
            suspendCancellableCoroutine<Bitmap?> { cont ->
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val hw = screenshot.hardwareBuffer
                            val cs = screenshot.colorSpace
                            val soft = try {
                                Bitmap.wrapHardwareBuffer(hw, cs)?.copy(Bitmap.Config.ARGB_8888, false)
                            } catch (_: Throwable) {
                                null
                            } finally {
                                hw.close()
                            }
                            if (cont.isActive) cont.resume(soft)
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                )
            }
        }
        return if (bmp != null) {
            bmp to pkg
        } else {
            null to "屏幕截图超时或被当前应用（如防截屏保护页面）拦截，无法采集像素画面。"
        }
    }

    fun clickByNodeId(nodeId: Int, bypassConfirmation: Boolean = false): String {
        val node = lastCapturedNodes.firstOrNull { it.index == nodeId }
            ?: return "未找到编号 #$nodeId（当前缓存共 ${lastCapturedNodes.size} 个控件），请先调用 read_screen 刷新屏幕。"

        val label = node.text.ifBlank { node.contentDesc }.ifBlank { node.resourceId }.ifBlank { "#$nodeId" }
        val (riskLevel, riskMsg) = ActionSafetyGuard.classifyActionRisk(label, lastPackageName)
        if (riskLevel == RiskLevel.HARD_BLOCK || (riskLevel == RiskLevel.REQUIRE_CONFIRMATION && !bypassConfirmation)) {
            return ActionSafetyGuard.isHighRiskAction(label, lastPackageName) ?: riskMsg ?: "安全拦截"
        }

        val root = rootInActiveWindow
        if (root != null) {
            val liveNode = findLiveNodeMatching(root, node)
            if (liveNode != null) {
                var clickable: AccessibilityNodeInfo? = liveNode
                while (clickable != null && !clickable.isClickable) {
                    clickable = clickable.parent
                }
                if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return "已点击 #$nodeId「$label」"
                }
            }
        }
        return tapAt(node.centerX.toFloat(), node.centerY.toFloat(), labelHint = "#$nodeId「$label」")
    }

    fun clickByText(queryText: String, bypassConfirmation: Boolean = false): String {
        val root = rootInActiveWindow ?: return "无法读取当前屏幕，请确认无障碍服务处于可用状态。"
        val pkg = root.packageName?.toString().orEmpty()
        val (qLevel, qMsg) = ActionSafetyGuard.classifyActionRisk(queryText, pkg)
        if (qLevel == RiskLevel.HARD_BLOCK || (qLevel == RiskLevel.REQUIRE_CONFIRMATION && !bypassConfirmation)) {
            return ActionSafetyGuard.isHighRiskAction(queryText, pkg) ?: qMsg ?: "安全拦截"
        }

        val target = findNodeByText(root, queryText)
            ?: return "当前屏幕上未找到包含「$queryText」的控件，建议调用 read_screen 后改用 click_node(node_id) 点击。"

        val label = target.text?.toString() ?: target.contentDescription?.toString() ?: queryText
        val (lLevel, lMsg) = ActionSafetyGuard.classifyActionRisk(label, pkg)
        if (lLevel == RiskLevel.HARD_BLOCK || (lLevel == RiskLevel.REQUIRE_CONFIRMATION && !bypassConfirmation)) {
            return ActionSafetyGuard.isHighRiskAction(label, pkg) ?: lMsg ?: "安全拦截"
        }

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
            return tapAt(rect.centerX().toFloat(), rect.centerY().toFloat(), labelHint = "「$label」")
        }
        return "找到「$label」，但该控件不支持直接点击"
    }

    fun tapAt(x: Float, y: Float, labelHint: String? = null): String {
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, null, null)
        val targetDesc = labelHint ?: "(${safeX.toInt()}, ${safeY.toInt()})"
        return if (dispatched) {
            "已点击 $targetDesc"
        } else {
            "点击 $targetDesc 失败，请检查无障碍手势权限"
        }
    }

    fun inputText(text: String, nodeId: Int? = null, submit: Boolean = false): String {
        var root = rootInActiveWindow ?: return "无法读取当前屏幕"

        if (nodeId != null) {
            val cached = lastCapturedNodes.firstOrNull { it.index == nodeId }
            if (cached != null) {
                val matched = findLiveNodeMatching(root, cached)
                if (matched != null) {
                    matched.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    matched.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                } else {
                    tapAt(cached.centerX.toFloat(), cached.centerY.toFloat())
                }
                Thread.sleep(250)
                root = rootInActiveWindow ?: root
            }
        }

        val editable = findFocusedOrEditableNode(root)
            ?: return "当前屏幕未找到可输入的文本框，请先点击搜索框/输入框（或传入 node_id）后再输入。"

        editable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!setOk) {
            return "填入文本失败，目标输入框可能不支持直接设值"
        }

        if (!submit) {
            return "已向输入框填入文本：「${text.take(40)}」"
        }

        var submittedBy = ""
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val imeAction = AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER
            if (editable.performAction(imeAction.id)) {
                submittedBy = "（已触发键盘搜索/回车）"
            }
        }
        if (submittedBy.isEmpty()) {
            val submitBtn = listOf("搜索", "发送", "前往", "确定", "确认").firstNotNullOfOrNull { kw ->
                findNodeByText(root, kw)?.takeIf { !it.isEditable }
            }
            if (submitBtn != null) {
                var clickable: AccessibilityNodeInfo? = submitBtn
                while (clickable != null && !clickable.isClickable) clickable = clickable.parent
                if (clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) {
                    submittedBy = "（已自动点击提交按钮）"
                }
            }
        }
        return "已向输入框填入文本：「${text.take(40)}」$submittedBy"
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

    fun dismissNotificationShade(): Boolean {
        val actionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
        } else {
            GLOBAL_ACTION_BACK
        }
        return performGlobalAction(actionCode)
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo?,
        inheritedClickable: Boolean,
        out: MutableList<ScreenNodeInfo>
    ) {
        if (node == null || !node.isVisibleToUser) return
        val effectiveClickable = node.isClickable || inheritedClickable
        val text = node.text?.toString().orEmpty().trim()
        val desc = node.contentDescription?.toString().orEmpty().trim()
        val resId = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()
        val shortClass = node.className?.toString()?.substringAfterLast(".")?.trim().orEmpty()

        val hasLabel = text.isNotEmpty() || desc.isNotEmpty()
        val isInteractiveIcon = node.isClickable && (resId.isNotEmpty() || desc.isNotEmpty())
        if (hasLabel || node.isEditable || isInteractiveIcon) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                out.add(
                    ScreenNodeInfo(
                        text = text,
                        contentDesc = desc,
                        resourceId = resId,
                        shortClass = shortClass,
                        clickable = effectiveClickable,
                        editable = node.isEditable,
                        centerX = rect.centerX(),
                        centerY = rect.centerY(),
                        bounds = "${rect.left},${rect.top},${rect.right},${rect.bottom}"
                    )
                )
            }
        }
        for (i in 0 until node.childCount) {
            collectNodes(node.getChild(i), effectiveClickable, out)
        }
    }

    private fun findLiveNodeMatching(root: AccessibilityNodeInfo?, target: ScreenNodeInfo): AccessibilityNodeInfo? {
        if (root == null || !root.isVisibleToUser) return null
        val rect = Rect()
        root.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            val dx = kotlin.math.abs(rect.centerX() - target.centerX)
            val dy = kotlin.math.abs(rect.centerY() - target.centerY)
            if (dx <= 10 && dy <= 10) {
                val resId = root.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()
                val txt = root.text?.toString().orEmpty().trim()
                val desc = root.contentDescription?.toString().orEmpty().trim()
                if ((target.resourceId.isNotEmpty() && resId == target.resourceId) ||
                    (target.text.isNotEmpty() && txt == target.text) ||
                    (target.contentDesc.isNotEmpty() && desc == target.contentDesc) ||
                    (target.editable && root.isEditable)
                ) {
                    return root
                }
            }
        }
        for (i in 0 until root.childCount) {
            val found = findLiveNodeMatching(root.getChild(i), target)
            if (found != null) return found
        }
        return null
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
