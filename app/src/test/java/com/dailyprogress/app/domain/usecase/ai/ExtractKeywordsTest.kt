package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class ExtractKeywordsTest {
    @get:Rule val main = MainDispatcherRule()
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))

    private suspend fun failure(container: AppContainer): AiErrorKind {
        try {
            container.extractKeywords.extract("内容")
        } catch (e: AiException) {
            return e.kind
        }
        throw AssertionError("应该出错")
    }

    @Test fun `only the first 2000 characters are sent`() = runTest(main.dispatcher) {
        val ai = FakeAiService()
        val container = createAiContainer(clock, ai)
        try {
            ai.text("""{"keywords": ["malloc", "free"]}""")
            val content = (1..3000).joinToString("") { (it % 10).toString() }
            assertEquals(listOf("malloc", "free"), container.extractKeywords.extract(content))
            val request = ai.calls.single().first
            assertEquals(AiMode.KEYWORDS, request.mode)
            assertEquals(2000, request.userText.length)
            assertEquals(content.take(2000), request.userText)
            assertTrue(request.context.isEmpty())
            assertTrue(request.history.isEmpty())
            // 不够长的原样发
            ai.text("""{"keywords": ["短"]}""")
            container.extractKeywords.extract("短内容")
            assertEquals("短内容", ai.calls.last().first.userText)
        } finally {
            container.close()
        }
    }

    @Test fun `failures are passed on`() = runTest(main.dispatcher) {
        val ai = FakeAiService()
        val container = createAiContainer(clock, ai)
        try {
            ai.fail(AiException(AiErrorKind.NETWORK))
            assertEquals(AiErrorKind.NETWORK, failure(container))
            ai.text("")
            assertEquals(AiErrorKind.EMPTY, failure(container))
            val bare = createAiContainer(clock, ai, withProvider = false)
            try {
                assertEquals(AiErrorKind.NOT_CONFIGURED, failure(bare))
            } finally {
                bare.close()
            }
            assertEquals(2, ai.calls.size)
        } finally {
            container.close()
        }
    }
}
