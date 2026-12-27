package com.cybermate.app.security

object PrivacyGuard {

    private val exactSensitivePackages = setOf(
        "com.eg.android.AlipayGphone",
        "com.unionpay",
        "com.icbc",
        "com.chinamworld.main",
        "cmb.pb",
        "com.chinamworld.bocmbci",
        "com.android.bankabc",
        "com.pingan.paces.ccms",
        "com.x8bit.bitwarden",
        "com.onepassword.android",
        "keepass2android.keepass2android",
        "com.google.android.apps.authenticator2",
        "com.azure.authenticator"
    )

    private val sensitivePackageMarkers = listOf(
        ".bank", "ebank", "mobilebank", "unionpay", "wallet",
        "password", "keepass", "bitwarden", "authenticator", "keyguard"
    )

    private val idCardRegex = Regex("(?<!\\d)(\\d{4})\\d{10}(\\d{3}[0-9Xx])(?!\\d)")
    private val bankCardRegex = Regex("(?<!\\d)(\\d{4})\\d{8,11}(\\d{4})(?!\\d)")
    private val phoneRegex = Regex("(?<!\\d)(1[3-9]\\d)\\d{4}(\\d{4})(?!\\d)")
    private val otpRegex = Regex(
        "((?:验证码|校验码|动态码|授权码|OTP|code)\\s*[:：是为]?\\s*)([0-9]{4,8})",
        RegexOption.IGNORE_CASE
    )

    fun isSensitivePackage(packageName: String): Boolean {
        val pkg = packageName.trim()
        if (pkg.isEmpty()) return false
        if (exactSensitivePackages.any { it.equals(pkg, ignoreCase = true) }) return true
        val lower = pkg.lowercase()
        return sensitivePackageMarkers.any { lower.contains(it) }
    }

    fun maskSensitiveText(input: String, maskOtpAndPhone: Boolean = true): String {
        if (input.isEmpty()) return input
        var out = input
        if (maskOtpAndPhone) {
            out = otpRegex.replace(out) { m -> "${m.groupValues[1]}[已脱敏验证码]" }
            out = phoneRegex.replace(out) { m -> "${m.groupValues[1]}****${m.groupValues[2]}" }
        }
        out = idCardRegex.replace(out) { m -> "${m.groupValues[1]}**********${m.groupValues[2]}" }
        out = bankCardRegex.replace(out) { m -> "${m.groupValues[1]}********${m.groupValues[2]}" }
        return out
    }
}
