package com.dailyprogress.app.domain.usecase

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.Fixtures.d
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext

/** 架构文档第 6 节：统计在 Dispatchers.Default 上算，不占主线程。这里用一个会记账的调度器代替它。 */
@RunWith(RobolectricTestRunner::class)
class ComputeDispatcherTest {
    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private val today = d("2026-12-19")

    /**
     * 记下自己有没有被用到；用到时就在当前线程直接跑，测试结果保持确定。
     * 不能转交给 Dispatchers.Unconfined.dispatch：那是给它自己当调度器时用的，从别的调度器转过去会卡死。
     */
    private class RecordingDispatcher : CoroutineDispatcher() {
        val used = AtomicBoolean(false)
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            used.set(true)
            block.run()
        }
    }

    private suspend fun withContainer(block: suspend (AppContainer, RecordingDispatcher) -> Unit) {
        val dispatcher = RecordingDispatcher()
        val container = createTestContainer(clock, dispatcher)
        try {
            container.planRepository.create(
                PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0),
                d("2026-12-01"),
            )
            block(container, dispatcher)
        } finally {
            container.database.close()
        }
    }

    @Test fun `the today page is prepared on the compute dispatcher`() = runTest {
        withContainer { c, d ->
            assertNotNull(c.observeDay.day(today, today).first())
            assertTrue(d.used.get())
        }
    }

    @Test fun `the plan list is prepared on the compute dispatcher`() = runTest {
        withContainer { c, d ->
            org.junit.Assert.assertEquals(1, c.observePlanList.observe(flowOf(today)).first().active.size)
            assertTrue(d.used.get())
        }
    }

    @Test fun `the plan detail is prepared on the compute dispatcher`() = runTest {
        withContainer { c, d ->
            assertNotNull(c.observePlanDetail.observe(1, flowOf(today)).first())
            assertTrue(d.used.get())
        }
    }

    @Test fun `the statistics are prepared on the compute dispatcher`() = runTest {
        withContainer { c, d ->
            assertNotNull(c.observeStats.observe(flowOf(today), flowOf(today)).first())
            assertTrue(d.used.get())
        }
    }
}
