package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal enum class BlockKind { PARAGRAPH, HEADING, BULLET, NUMBERED, CODE }

/** 一块文字：段落、标题（[level] 1 到 6）、无序列表的一项、有序列表的一项（[number] 是原来的编号）、代码块 */
internal data class MdBlock(val kind: BlockKind, val text: String, val level: Int = 0, val number: Int = 0)

/**
 * 轻量的 Markdown 读写（设计文档决定 4）：认标题、有序无序列表、三个反引号围起来的代码块、**粗体**、`行内代码`。
 * 表格、链接、引用这些写法按原文显示。流式输出时文字在一块一块地长出来，所以读的每一步都只看已经有的字。
 */
internal object MarkdownLite {
    private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
    private val BULLET = Regex("^[-*]\\s+(.*)$")
    private val NUMBERED = Regex("^(\\d{1,9})\\.\\s+(.*)$")

    /** 空行分段；\\r\\n 当换行。没有收尾的围栏到结尾都算代码块 */
    fun parse(text: String): List<MdBlock> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = ArrayList<MdBlock>()
        val paragraph = ArrayList<String>()
        fun flush() {
            if (paragraph.isNotEmpty()) blocks += MdBlock(BlockKind.PARAGRAPH, paragraph.joinToString("\n"))
            paragraph.clear()
        }
        var i = 0
        while (i < lines.size) {
            val trimmed = lines[i].trim()
            val heading = HEADING.find(trimmed)
            val bullet = BULLET.find(trimmed)
            val numbered = NUMBERED.find(trimmed)
            when {
                trimmed.startsWith("```") -> {
                    flush()
                    val close = (i + 1 until lines.size).firstOrNull { lines[it].trim().startsWith("```") }
                    blocks += MdBlock(BlockKind.CODE, lines.subList(i + 1, close ?: lines.size).joinToString("\n"))
                    i = (close ?: lines.size) + 1
                }
                heading != null -> {
                    flush()
                    blocks += MdBlock(BlockKind.HEADING, heading.groupValues[2].trim(), level = heading.groupValues[1].length)
                    i++
                }
                bullet != null -> {
                    flush()
                    blocks += MdBlock(BlockKind.BULLET, bullet.groupValues[1].trim())
                    i++
                }
                numbered != null -> {
                    flush()
                    blocks += MdBlock(BlockKind.NUMBERED, numbered.groupValues[2].trim(), number = numbered.groupValues[1].toInt())
                    i++
                }
                trimmed.isEmpty() -> {
                    flush()
                    i++
                }
                else -> {
                    paragraph += lines[i].trimEnd()
                    i++
                }
            }
        }
        flush()
        return blocks
    }

    /** 一行里的 **粗体**（粗体字重）和 `行内代码`（等宽字、[codeBackground] 底）。没配上对的符号原样留着，不加样式 */
    fun inline(text: String, codeBackground: Color = Color(0x1A000000)): AnnotatedString = buildAnnotatedString {
        var plain = 0
        var i = 0
        while (i < text.length) {
            val bold = text.startsWith("**", i)
            val width = if (bold) 2 else if (text[i] == '`') 1 else 0
            // 配对的那一个符号：中间至少有一个字；行内代码不能跨行
            val close = if (width == 0) -1 else text.indexOf(if (bold) "**" else "`", i + width + 1)
            val paired = close > 0 && (bold || !text.substring(i, close).contains('\n'))
            if (!paired) {
                i++
                continue
            }
            if (i > plain) append(text, plain, i)
            val style = if (bold) SpanStyle(fontWeight = FontWeight.W700) else SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)
            pushStyle(style)
            append(text, i + width, close)
            pop()
            plain = close + width
            i = plain
        }
        append(text, plain, text.length)
    }
}

/**
 * 把一段 Markdown 画出来（AI 的回复、成果的正文）。一块一行文字，可以长按选中复制。
 * 标题用 onSurface，正文、列表项用柔和一点的 onSurfaceVariant；代码块是一块 surfaceVariant 底、圆角的框。
 * 每一块的 testTag 是 `markdown-{序号}`。
 */
/**
 * [dense]：对话气泡里的样子——正文小一号（14）、标题 15。成果详情那种整页的用默认的
 */
@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier, dense: Boolean = false) {
    val blocks = remember(text) { MarkdownLite.parse(text) }
    val scheme = MaterialTheme.colorScheme
    val body = (if (dense) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge).copy(fontWeight = FontWeight.W400)
    val heading = if (dense) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium
    SelectionContainer(modifier) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            blocks.forEachIndexed { index, block ->
                val tag = Modifier.testTag("markdown-$index")
                when (block.kind) {
                    BlockKind.HEADING -> Text(
                        MarkdownLite.inline(block.text, scheme.surfaceVariant), style = heading, color = scheme.onSurface, modifier = tag,
                    )
                    BlockKind.CODE -> Text(
                        block.text, style = body.copy(fontFamily = FontFamily.Monospace), color = scheme.onSurface,
                        modifier = tag.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(scheme.surfaceVariant).padding(10.dp),
                    )
                    BlockKind.BULLET -> Text(MarkdownLite.inline("• ${block.text}", scheme.surfaceVariant), style = body, color = scheme.onSurfaceVariant, modifier = tag)
                    BlockKind.NUMBERED -> Text(MarkdownLite.inline("${block.number}. ${block.text}", scheme.surfaceVariant), style = body, color = scheme.onSurfaceVariant, modifier = tag)
                    BlockKind.PARAGRAPH -> Text(MarkdownLite.inline(block.text, scheme.surfaceVariant), style = body, color = scheme.onSurfaceVariant, modifier = tag)
                }
            }
        }
    }
}
