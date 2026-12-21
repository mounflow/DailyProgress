package com.dailyprogress.app.model

import kotlinx.serialization.Serializable

/**
 * AI 给的计划建议（架构 7.5 的 JSON）。字段都是最宽松的写法：缺的、不认得的都不要紧，
 * 是否合规由 SuggestPlan 换成 PlanInput 以后用编辑页的规则去查。
 */
@Serializable
data class PlanSuggestion(
    val title: String = "",
    val scheduleType: String = "",
    val weekDays: List<Int> = emptyList(),
    val timesPerWeek: Int? = null,
    val valueType: String = "",
    val unit: String? = null,
    val targetValue: Double? = null,
    val endDate: String? = null,
    val totalTarget: Double? = null,
    val rationale: String = "",
)
