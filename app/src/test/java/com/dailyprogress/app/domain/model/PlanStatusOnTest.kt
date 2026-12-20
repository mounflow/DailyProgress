package com.dailyprogress.app.domain.model

import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.t0
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PlanStatusOnTest {
    private val today = LocalDate.of(2026, 12, 19)
    private fun plan(status: PlanStatus, endDate: LocalDate?) =
        Plan(1, "计划", d("2026-12-01"), config(status = status, endDate = endDate), t0, t0)

    @Test fun `an active plan past its end date counts as ended`() = assertEquals(PlanStatus.ENDED, plan(PlanStatus.ACTIVE, d("2026-12-18")).statusOn(today))

    @Test fun `the end date itself is still active`() = assertEquals(PlanStatus.ACTIVE, plan(PlanStatus.ACTIVE, today).statusOn(today))

    @Test fun `other statuses are unchanged`() {
        assertEquals(PlanStatus.PAUSED, plan(PlanStatus.PAUSED, d("2026-12-18")).statusOn(today))
        assertEquals(PlanStatus.ENDED, plan(PlanStatus.ENDED, null).statusOn(today))
        assertEquals(PlanStatus.ACTIVE, plan(PlanStatus.ACTIVE, null).statusOn(today))
    }
}
