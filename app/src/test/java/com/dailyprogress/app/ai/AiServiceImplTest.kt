package com.dailyprogress.app.ai

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiEvent
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.TurnRole
import com.dailyprogress.app.ai.provider.ChatRequest
import com.dailyprogress.app.ai.provider.ProviderAdapter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Duration
import java.time.LocalDate

class AiServiceImplTest {
    /** 按剧本回话的适配器：一段一段给字，或者出错 */
    private class Script(vararg steps: Any) : ProviderAdapter {
        val requests = mutableListOf<Pair<ChatRequest, ProviderConfig>>()
        private val steps = ArrayDeque(steps.toList())
        override fun stream(request: ChatRequest, config: ProviderConfig): Flow<String> {
            requests += request to config
            return flow {
                while (steps.isNotEmpty()) when (val step = steps.removeFirst()) {
                    is AiException -> throw step
                    is String -> emit(step)
                }
            }
        }

        override suspend fun listModels(config: ProviderConfig): List<String> = error("用不到")
    }

    private val config = ProviderConfig("https://ai.example/v1", "sk-test-xyz", "m1")

    private fun chat(script: Script, request: AiRequest) = words(runBlocking { AiServiceImpl(script).chat(request, config).toList() })

    /** 事件写成能比较的样子。出错只比种类：异常对象每次都是新的 */
    private fun words(events: List<AiEvent>) = events.map {
        when (it) {
            AiEvent.Start -> "开始"
            is AiEvent.Delta -> it.text
            AiEvent.Complete -> "完成"
            is AiEvent.Failed -> "出错：" + it.error.kind
            AiEvent.ResetText -> "清空"
        }
    }

    @Test fun `chat reports start once, then the deltas, then complete`() {
        assertEquals(listOf("开始", "你", "好", "完成"), chat(Script("你", "好"), AiRequest(AiMode.DISCUSS, "你好")))
    }

    @Test fun `a reply without any text is empty`() {
        assertEquals(listOf("出错：EMPTY"), chat(Script(), AiRequest(AiMode.DISCUSS, "你好")))
    }

    @Test fun `an adapter failure becomes a failed event`() {
        assertEquals(listOf("开始", "半", "出错：AUTH"), chat(Script("半", AiException(AiErrorKind.AUTH)), AiRequest(AiMode.DISCUSS, "你好")))
    }

    @Test fun `the system prompt and the messages come from the request`() {
        val script = Script("好")
        val request = AiRequest(
            AiMode.ORGANIZE, "请把这条记录整理成“学习总结”。", context = listOf(ContextItem.Entry(7, "标题", LocalDate.of(2026, 12, 5), "正文")),
            history = listOf(ChatTurn(TurnRole.USER, "第一问")), organizeType = "学习总结",
        )
        chat(script, request)
        val http = script.requests.single().first
        assertEquals(0.5, http.temperature, 0.0)
        assertEquals(2500, http.maxTokens)
        assertTrue(http.systemPrompt.contains("只使用"))
        assertTrue(http.systemPrompt.contains("学到的要点、自己的理解和疑问、下一步"))
        assertTrue(http.turns.first().content.startsWith("以下是这次对话的参考资料："))
        assertTrue(http.turns.first().content.endsWith("第一问"))
        assertEquals("请把这条记录整理成“学习总结”。", http.turns.last().content)
    }

    @Test fun `a discussion of several records is told about it`() {
        // 只带一条记录和带好几条时，系统提示词说的话不一样（设计上“一起讨论”要说明为什么相关）
        val records = (1L..2L).map { ContextItem.Entry(it, "标题$it", LocalDate.of(2026, 12, 5), "正文") }
        val several = Script("好")
        chat(several, AiRequest(AiMode.DISCUSS, "你好", context = records))
        val one = Script("好")
        chat(one, AiRequest(AiMode.DISCUSS, "你好", context = records.take(1)))
        assertTrue(several.requests.single().first.systemPrompt.contains("说明为什么认为它们相关"))
        assertFalse(one.requests.single().first.systemPrompt.contains("说明为什么认为它们相关"))
    }

    @Test fun `completeText joins the deltas and turns an empty reply into an error`() {
        val service = AiServiceImpl(Script("a", "b"))
        assertEquals("ab", runBlocking { service.completeText(AiRequest(AiMode.KEYWORDS, "记录"), config) })
        try {
            runBlocking { AiServiceImpl(Script()).completeText(AiRequest(AiMode.KEYWORDS, "记录"), config) }
            fail("应该出错")
        } catch (e: AiException) {
            assertEquals(AiErrorKind.EMPTY, e.kind)
        }
    }

    @Test fun `ping sends a short request and reports the time or the failure`() {
        val script = Script("OK")
        val time = runBlocking { AiServiceImpl(script).ping(config) }
        assertTrue("用了 $time", time > Duration.ZERO && time < Duration.ofSeconds(5))
        assertEquals(16, script.requests.single().first.maxTokens)
        // 智谱的 temperature 区间不含 0：测试连接也用 0.1（设计文档决定 6）
        assertEquals(0.1, script.requests.single().first.temperature, 0.0)
        assertTrue(script.requests.single().first.systemPrompt.isNotEmpty())
        assertEquals(1, script.requests.single().first.turns.size)
        try {
            runBlocking { AiServiceImpl(Script(AiException(AiErrorKind.AUTH))).ping(config) }
            fail("应该出错")
        } catch (e: AiException) {
            assertEquals(AiErrorKind.AUTH, e.kind)
        }
    }
}
