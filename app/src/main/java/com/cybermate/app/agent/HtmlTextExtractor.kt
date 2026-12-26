package com.cybermate.app.agent

object HtmlTextExtractor {
    private val scriptRegex = Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE)
    private val styleRegex = Regex("<style[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE)
    private val tagRegex = Regex("<[^>]+>")
    private val multiSpaceRegex = Regex("[ \\t\\x0B\\f\\r]+")
    private val multiNewlineRegex = Regex("\\n{3,}")

    fun extractReadableText(html: String, maxLength: Int = 6000): String {
        if (html.isBlank()) return ""
        val noScript = scriptRegex.replace(html, " ")
        val noStyle = styleRegex.replace(noScript, " ")
        val withBreaks = noStyle
            .replace(Regex("</(p|div|li|h[1-6]|tr|br)\\s*>", RegexOption.IGNORE_CASE), "\n")
        val plain = tagRegex.replace(withBreaks, " ")
        val unescaped = plain
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        val cleaned = multiSpaceRegex.replace(unescaped, " ")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        val compact = multiNewlineRegex.replace(cleaned, "\n\n")
        return if (compact.length > maxLength) compact.take(maxLength) + "\n...(内容过长已截断)" else compact
    }
}
