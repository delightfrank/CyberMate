package com.cybermate.app.notification

import com.cybermate.app.model.NotificationTag

object NotificationClassifier {
    private val pickupHints = listOf("取件码", "驿站", "菜鸟", "丰巢", "快递", "代收", "快递柜", "包裹")
    private val pickupCodeRegex = Regex("""(?:取件码|凭|码)[：:\s]*([A-Za-z0-9]{1,4}(?:-[A-Za-z0-9]{1,6}){1,3}|[0-9]{6,8})""")
    private val verifyHints = listOf("验证码", "校验码", "动态码", "OTP", "verification code")
    private val verifyCodeRegex = Regex("""\b([0-9]{4,8})\b""")
    private val paymentHints = listOf("支付", "付款", "消费", "扣款", "支出", "收款", "到账", "微信支付", "支付宝", "银行卡")
    private val amountRegex = Regex("""(?:¥|￥|RMB|元\s*|金额[：:]?\s*)([0-9]+(?:\.[0-9]{1,2})?)|([0-9]+(?:\.[0-9]{1,2})?)\s*元""")

    fun classify(title: String, text: String): Pair<NotificationTag, String?> {
        val full = "$title $text".trim()
        if (pickupHints.any { full.contains(it, ignoreCase = true) }) {
            val code = pickupCodeRegex.find(full)?.groupValues?.getOrNull(1)
            return NotificationTag.PICKUP_CODE to code
        }
        if (verifyHints.any { full.contains(it, ignoreCase = true) }) {
            val code = verifyCodeRegex.find(full)?.groupValues?.getOrNull(1)
            return NotificationTag.VERIFICATION to code
        }
        if (paymentHints.any { full.contains(it, ignoreCase = true) }) {
            val m = amountRegex.find(full)
            val amt = m?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: m?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
            return NotificationTag.PAYMENT to amt?.let { "¥$it" }
        }
        if (title.isNotBlank() && text.isNotBlank()) {
            return NotificationTag.MESSAGE to null
        }
        return NotificationTag.GENERAL to null
    }
}
