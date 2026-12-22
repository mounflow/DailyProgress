package com.dailyprogress.app.domain.usecase.plan

import com.dailyprogress.app.domain.model.PlanInput

/** “AI 帮我制定”交给新建计划页的那份建议：只在内存里，取一次就没了 */
class PlanSuggestionSlot {
    private var pending: PlanInput? = null

    fun put(input: PlanInput) { pending = input }

    /** 拿出来以后就清空；没有是 null */
    fun take(): PlanInput? = pending.also { pending = null }
}
