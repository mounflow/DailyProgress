package com.dailyprogress.app.ai

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiEvent
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.ToolCall
import com.dailyprogress.app.ai.model.ToolSpec
import com.dailyprogress.app.ai.model.TurnRole
import com.dailyprogress.app.ai.provider.ChatRequest
import com.dailyprogress.app.ai.provider.ProviderAdapter
import com.dailyprogress.app.ai.provider.TurnChunk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiToolLoopTest {
    private class Script : ProviderAdapter {
        val requests = mutableListOf<ChatRequest>()
        val rounds = ArrayDeque<List<TurnChunk>>()
        override fun stream(request: ChatRequest, config: ProviderConfig): Flow<String> = error("用不到")
        override fun streamTurn(request: ChatRequest, config: ProviderConfig): Flow<TurnChunk> = kotlinx.coroutines.flow.flow {
            requests += request
            rounds.removeFirstOrNull()?.forEach { emit(it) }
        }
        override suspend fun listModels(config: ProviderConfig): List<String> = emptyList()
    }

    private val config = ProviderConfig("https://ai.example/v1", "sk-test-xyz", "m1")
    private val tool = ToolSpec("search_entries", "搜索", "{}")
    private val request = AiRequest(AiMode.COACH, "帮我查一下")

    @Test fun `tool calls are executed and their results sent back for the final answer`() = runBlocking {
        val adapter = Script()
        adapter.rounds += listOf(TurnChunk.Text("我先查"), TurnChunk.ToolCalls(listOf(ToolCall("c1", "search_entries", """{"query":"x"}""")), "思考"))
        adapter.rounds += listOf(TurnChunk.Text("查到了"))
        val executed = mutableListOf<ToolCall>()
        val events = AiServiceImpl(adapter).chatWithTools(request, config, listOf(tool)) { call ->
            executed += call
            "结果文本"
        }.toList()
        assertEquals(listOf(ToolCall("c1", "search_entries", """{"query":"x"}""")), executed)
        val deltas = events.filterIsInstance<AiEvent.Delta>()
        assertTrue(events.any { it is AiEvent.ResetText })
        assertEquals("我先查", deltas.first().text)
        assertEquals("查到了", deltas.last().text)
        assertTrue(events.last() is AiEvent.Complete)
        assertEquals(2, adapter.requests.size)
        assertEquals(listOf(tool), adapter.requests[0].tools)
        val second = adapter.requests[1]
        assertEquals(listOf(tool), second.tools)
        val assistant = second.turns[second.turns.size - 2]
        assertEquals(TurnRole.ASSISTANT, assistant.role)
        assertEquals(listOf(ToolCall("c1", "search_entries", """{"query":"x"}""")), assistant.toolCalls)
        assertEquals("思考", assistant.reasoning)
        val result = second.turns.last()
        assertEquals(TurnRole.TOOL, result.role)
        assertEquals("c1", result.toolCallId)
        assertEquals("结果文本", result.content)
    }

    @Test fun `an execution error is sent back to the model as text`() = runBlocking {
        val adapter = Script()
        adapter.rounds += listOf(TurnChunk.ToolCalls(listOf(ToolCall("c1", "search_entries", "{}"))))
        adapter.rounds += listOf(TurnChunk.Text("好的"))
        val events = AiServiceImpl(adapter).chatWithTools(request, config, listOf(tool)) { throw IllegalStateException("坏了") }.toList()
        assertTrue(events.last() is AiEvent.Complete)
        val result = adapter.requests[1].turns.last()
        assertEquals(TurnRole.TOOL, result.role)
        assertTrue(result.content, result.content.contains("坏了"))
    }

    @Test fun `after too many tool rounds the last round has no tools and fails with server`() = runBlocking {
        val adapter = Script()
        repeat(10) { adapter.rounds += listOf(TurnChunk.ToolCalls(listOf(ToolCall("c$it", "search_entries", "{}")))) }
        val events = AiServiceImpl(adapter).chatWithTools(request, config, listOf(tool)) { "结果" }.toList()
        val failed = events.last() as AiEvent.Failed
        assertEquals(AiErrorKind.SERVER, failed.error.kind)
        assertEquals(6, adapter.requests.size)
        assertEquals(listOf(tool), adapter.requests[4].tools)
        assertEquals(emptyList<ToolSpec>(), adapter.requests[5].tools)
    }
}
