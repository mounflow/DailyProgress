package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class TestConnectionTest {
    @get:Rule val main = MainDispatcherRule()
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private val typed = ProviderConfig("https://ai.example/v1", "sk-test-typed", "m9")

    @Test fun `the time comes back`() = runTest(main.dispatcher) {
        // 测的是表单里现填的那一套（还没保存的密钥也算），不是已保存的配置
        val ai = FakeAiService().apply { pingTime = Duration.ofMillis(321) }
        val container = createTestContainer(clock, aiService = ai)
        try {
            assertEquals(Duration.ofMillis(321), container.testConnection.test(typed))
            assertEquals(AiMode.COACH, ai.calls.single().first.mode)
            assertEquals(typed, ai.calls.single().second)
        } finally {
            container.close()
        }
    }

    @Test fun `the failure comes back`() = runTest(main.dispatcher) {
        val ai = FakeAiService().apply { pingError = AiException(AiErrorKind.AUTH) }
        val container = createTestContainer(clock, aiService = ai)
        try {
            container.testConnection.test(typed)
            fail("应该出错")
        } catch (e: AiException) {
            assertEquals(AiErrorKind.AUTH, e.kind)
        } finally {
            container.close()
        }
    }
}
