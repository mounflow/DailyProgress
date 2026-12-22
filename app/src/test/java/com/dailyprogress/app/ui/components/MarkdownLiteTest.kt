package com.dailyprogress.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 纯 JVM：只测怎么读，不画出来 */
class MarkdownLiteTest {
    private fun parse(text: String) = MarkdownLite.parse(text).map { "${it.kind}${if (it.level > 0) it.level else ""}${if (it.number > 0) "(${it.number})" else ""}: ${it.text}" }
    private fun paragraph(text: String) = "PARAGRAPH: $text"

    @Test fun `headings keep their level`() {
        assertEquals(
            listOf("HEADING1: 一", "HEADING2: 二", "HEADING3: 三", "HEADING4: 四", "HEADING5: 五", "HEADING6: 六", paragraph("####### 七个井号不是标题\n#后面没有空格"), paragraph("井号在中间 # 不算")),
            parse("# 一\n## 二\n### 三\n#### 四\n##### 五\n###### 六\n####### 七个井号不是标题\n#后面没有空格\n   \n井号在中间 # 不算"),
        )
        // 前面有缩进也算标题，首尾的空白去掉
        assertEquals(listOf("HEADING2: 带空白"), parse("   ##   带空白   "))
    }

    @Test fun `lists keep their items and numbers`() {
        assertEquals(
            listOf("BULLET: 甲", "BULLET: 乙", "NUMBERED(1): 第一", "NUMBERED(3): 第三", "NUMBERED(10): 第十", paragraph("1.没有空格\n-没有空格\n3) 括号的不算")),
            parse("- 甲\n* 乙\n1. 第一\n3. 第三\n10. 第十\n1.没有空格\n-没有空格\n3) 括号的不算"),
        )
    }

    @Test fun `a code block is kept verbatim and an open fence runs to the end`() {
        assertEquals(listOf(paragraph("前面"), "CODE: val x = **1**\n# 不是标题\n- 也不是列表", paragraph("后面")), parse("前面\n```kotlin\nval x = **1**\n# 不是标题\n- 也不是列表\n```\n后面"))
        assertEquals(listOf("CODE: 没有收尾\n- 原样"), parse("```\n没有收尾\n- 原样"))
        // 关上的是一块空的；最后那个没有收尾的围栏也是一块（流式输出时刚打出围栏的那一瞬间就是空的）
        assertEquals(listOf("CODE: ", "CODE: "), parse("```\n```\n\n```"))
        assertEquals(listOf("CODE: 一行", paragraph("后面紧跟着")), parse("```\n一行\n```\n后面紧跟着"))
        assertEquals(listOf("CODE: 一行", "BULLET: 后面"), parse("```\n一行\n  ```\n- 后面"))
        // 里面的空白一个不动
        assertEquals(listOf("CODE:   缩进  \n\t制表\n\n空行"), parse("```\n  缩进  \n\t制表\n\n空行\n```"))
    }

    @Test fun `bold and inline code become spans and unmatched markers stay`() {
        val marked = MarkdownLite.inline("这是**重点**和`code`", codeBackground = Color(0x12345678))
        // 配上对的符号本身不显示，文字里也不留
        assertEquals("这是重点和code", marked.text)
        val styles = marked.spanStyles.associate { it.start until it.end to it.item }
        assertEquals(setOf(2 until 4, 5 until 9), styles.keys)
        assertEquals(FontWeight.W700, styles.getValue(2 until 4).fontWeight)
        val code = styles.getValue(5 until 9)
        assertEquals(FontFamily.Monospace, code.fontFamily)
        assertEquals(Color(0x12345678), code.background)
        // 没配上对的、里面是空的、跨行的：原样留着，不加任何样式
        for (raw in listOf("只有一个 ** 星号", "a ** b ` c", "空的``不算", "`跨\n行`", "**", "`")) {
            val plain = MarkdownLite.inline(raw)
            assertEquals(raw, plain.text)
            assertTrue("不该有样式：$raw", plain.spanStyles.isEmpty())
        }
        // 配上对的那部分照样生效，剩下的一对星号原样留着
        val mixed = MarkdownLite.inline("**甲**乙**丙")
        assertEquals("甲乙**丙", mixed.text)
        // 样式的位置按去掉符号以后的文字算
        assertEquals(setOf(0 until 1), mixed.spanStyles.map { it.start until it.end }.toSet())
    }

    @Test fun `plain text is one paragraph`() {
        assertEquals(listOf(paragraph("只有一段\n第二行还在这一段里")), parse("只有一段\n第二行还在这一段里"))
        assertEquals(emptyList<String>(), parse(""))
        assertEquals(emptyList<String>(), parse("  \n\n   "))
    }

    @Test fun `blank lines split paragraphs and windows line endings work`() {
        assertEquals(listOf(paragraph("甲"), paragraph("乙\n丙"), paragraph("丁")), parse("甲\r\n\r\n乙\r\n丙\r\n\r\n\r\n丁"))
        // 只用 \r 换行的也算换行
        assertEquals(listOf("HEADING2: 不是标题", "HEADING1: 标题", "BULLET: 项"), parse("## 不是标题\r# 标题\r- 项"))
        assertEquals(listOf("CODE: a\nb"), parse("```\r\na\r\nb\r\n```"))
        assertNull(MarkdownLite.parse("甲\r\n\r\n乙").firstOrNull { it.text.contains("\r") })
        // 只有空白的行也是空行
        assertEquals(listOf(paragraph("甲"), paragraph("乙")), parse("甲\n   \n\t\n乙"))
    }

    @Test fun `tables and links stay as written`() {
        val table = "| 列一 | 列二 |\n|---|---|\n| 1 | 2 |"
        assertEquals(listOf(paragraph(table), paragraph("[链接](https://example.com)\n> 引用的话\n    缩进四格")), parse("$table\n\n[链接](https://example.com)\n> 引用的话\n    缩进四格"))
    }
}
