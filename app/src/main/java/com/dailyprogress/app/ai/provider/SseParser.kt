package com.dailyprogress.app.ai.provider

/**
 * 一行一行地读 SSE：只认 `data` 行，别的行（`event:`、`id:`、`: 注释`）不要。
 * 空行表示一个事件结束，把它的 data 用换行拼起来交出来；流结束时最后一个事件可能没有空行收尾，用 [end] 取。
 */
internal class SseParser {
    private val data = ArrayList<String>()

    /** 喂进去一行。事件结束（空行）时返回它的 data，否则返回 null */
    fun feed(line: String): String? = when {
        line.isEmpty() -> flush()
        line.startsWith("data:") -> {
            data += line.removePrefix("data:").removePrefix(" ")
            null
        }
        else -> null
    }

    fun end(): String? = flush()

    private fun flush(): String? = if (data.isEmpty()) null else data.joinToString("\n").also { data.clear() }
}
