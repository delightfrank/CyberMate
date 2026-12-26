package com.cybermate.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cybermate.app.ui.theme.AppTheme

sealed class MdSegment {
    data class Plain(val text: String) : MdSegment()
    data class Bold(val text: String) : MdSegment()
    data class Code(val text: String) : MdSegment()
}

fun parseMarkdownSegments(input: String): List<MdSegment> {
    if (input.isEmpty()) return emptyList()
    val result = mutableListOf<MdSegment>()
    var i = 0
    val plainBuf = StringBuilder()

    fun flushPlain() {
        if (plainBuf.isNotEmpty()) {
            result.add(MdSegment.Plain(plainBuf.toString()))
            plainBuf.clear()
        }
    }

    while (i < input.length) {
        when {
            input.startsWith("**", i) -> {
                val end = input.indexOf("**", i + 2)
                if (end > i + 2) {
                    flushPlain()
                    result.add(MdSegment.Bold(input.substring(i + 2, end)))
                    i = end + 2
                } else {
                    plainBuf.append("**")
                    i += 2
                }
            }
            input[i] == '`' -> {
                val end = input.indexOf('`', i + 1)
                if (end > i + 1) {
                    flushPlain()
                    result.add(MdSegment.Code(input.substring(i + 1, end)))
                    i = end + 1
                } else {
                    plainBuf.append('`')
                    i += 1
                }
            }
            else -> {
                plainBuf.append(input[i])
                i += 1
            }
        }
    }
    flushPlain()
    return result
}

private sealed class MdBlock {
    data class Paragraph(val line: String, val headingLevel: Int = 0, val isBullet: Boolean = false) : MdBlock()
    data class CodeBlock(val lang: String, val code: String) : MdBlock()
}

private fun parseBlocks(raw: String): List<MdBlock> {
    val lines = raw.lines()
    val blocks = mutableListOf<MdBlock>()
    var inFence = false
    var fenceLang = ""
    val codeBuf = StringBuilder()

    for (line in lines) {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inFence) {
                inFence = true
                fenceLang = trimmed.removePrefix("```").trim()
                codeBuf.clear()
            } else {
                blocks.add(MdBlock.CodeBlock(fenceLang, codeBuf.toString().trimEnd()))
                inFence = false
                fenceLang = ""
                codeBuf.clear()
            }
            continue
        }
        if (inFence) {
            codeBuf.appendLine(line)
            continue
        }

        when {
            trimmed.startsWith("### ") ->
                blocks.add(MdBlock.Paragraph(trimmed.removePrefix("### "), headingLevel = 3))
            trimmed.startsWith("## ") ->
                blocks.add(MdBlock.Paragraph(trimmed.removePrefix("## "), headingLevel = 2))
            trimmed.startsWith("# ") ->
                blocks.add(MdBlock.Paragraph(trimmed.removePrefix("# "), headingLevel = 1))
            trimmed.startsWith("- ") || trimmed.startsWith("* ") ->
                blocks.add(MdBlock.Paragraph(trimmed.drop(2), isBullet = true))
            else ->
                blocks.add(MdBlock.Paragraph(line))
        }
    }
    if (inFence && codeBuf.isNotEmpty()) {
        blocks.add(MdBlock.CodeBlock(fenceLang, codeBuf.toString().trimEnd()))
    }
    return blocks
}

@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 15.sp,
    lineHeight: TextUnit = 23.sp,
    color: Color = AppTheme.colors.textPrimary,
    accentColor: Color = AppTheme.colors.cyan,
    codeBgColor: Color = AppTheme.colors.codeBg
) {
    val blocks = parseBlocks(text)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.CodeBlock -> {
                    Surface(
                        color = codeBgColor,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            if (block.lang.isNotBlank()) {
                                Text(
                                    text = block.lang,
                                    fontSize = 11.sp,
                                    color = AppTheme.colors.textSecondary,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            Text(
                                text = block.code,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                fontFamily = FontFamily.Monospace,
                                color = color,
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
                is MdBlock.Paragraph -> {
                    if (block.line.isBlank()) {
                        Spacer(modifier = Modifier.padding(vertical = 1.dp))
                    } else {
                        val effectiveSize = when (block.headingLevel) {
                            1 -> 18.sp
                            2 -> 17.sp
                            3 -> 16.sp
                            else -> fontSize
                        }
                        val baseWeight = if (block.headingLevel > 0) FontWeight.SemiBold else FontWeight.Normal
                        val annotated = buildAnnotatedString {
                            parseMarkdownSegments(block.line).forEach { seg ->
                                when (seg) {
                                    is MdSegment.Plain -> append(seg.text)
                                    is MdSegment.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append(seg.text)
                                    }
                                    is MdSegment.Code -> withStyle(
                                        SpanStyle(
                                            fontFamily = FontFamily.Monospace,
                                            background = codeBgColor,
                                            color = accentColor,
                                            fontSize = 13.sp
                                        )
                                    ) {
                                        append(" ${seg.text} ")
                                    }
                                }
                            }
                        }
                        if (block.isBullet) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "•",
                                    color = accentColor,
                                    fontSize = effectiveSize,
                                    lineHeight = lineHeight,
                                    modifier = Modifier.padding(start = 4.dp, end = 6.dp)
                                )
                                Text(
                                    text = annotated,
                                    color = color,
                                    fontSize = effectiveSize,
                                    lineHeight = lineHeight,
                                    fontWeight = baseWeight
                                )
                            }
                        } else {
                            Text(
                                text = annotated,
                                color = color,
                                fontSize = effectiveSize,
                                lineHeight = lineHeight,
                                fontWeight = baseWeight
                            )
                        }
                    }
                }
            }
        }
    }
}
