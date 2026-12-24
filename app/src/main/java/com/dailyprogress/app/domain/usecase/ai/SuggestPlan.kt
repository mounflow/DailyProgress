package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.AiService
import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.parser.ResponseParser
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.repository.AiConfigRepository
import com.dailyprogress.app.domain.stats.PlanValidation
import com.dailyprogress.app.model.PlanSuggestion
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate

/** AI 制定计划的结果：给编辑页的输入，加一句理由 */
data class PlanAdvice(val input: PlanInput, val rationale: String)

/**
 * AI 帮我制定（PRD 4.11）：把一句描述交给模型，换成编辑页能接受的计划输入。
 * 解析不出、或者不合编辑页的规则：带着纠正说明自动重试一次；再不行抛 AiException(PARSE)。没配置好抛 NOT_CONFIGURED。
 * 用户消息里带上今天，模型才能把“一年内”“三个月”换算成截止日期。
 */
class SuggestPlan(
    private val config: AiConfigRepository,
    private val ai: AiService,
    private val clock: Clock,
) {
    /** 解析不出、或者不合编辑页的规则：带着纠正说明自动重试一次；再不行抛 AiException(PARSE)。没配置好抛 NOT_CONFIGURED */
    suspend fun suggest(description: String): PlanAdvice {
        val ready = config.requestConfig() ?: throw AiException(AiErrorKind.NOT_CONFIGURED)
        val today = today()
        val first = ai.completeText(AiRequest(AiMode.PLAN, "今天是 $today。\n$description\n$ASK"), ready)
        usable(first)?.let { return it }
        val problem = problemOf(first)
        val second = ai.completeText(AiRequest(AiMode.PLAN, "$description\n上一次的输出不能用：$problem。请修正后重新输出，只输出 JSON。"), ready)
        // 第二次还是“有阶段总量、没截止日期”：忽略总量、其余照用，不因为这一处让整份建议作废
        return usable(second) ?: usable(second, dropTotalWithoutEnd = true) ?: throw AiException(AiErrorKind.PARSE)
    }

    private fun usable(reply: String, dropTotalWithoutEnd: Boolean = false): PlanAdvice? {
        val suggestion = ResponseParser.plan(reply) ?: return null
        val input = toInput(suggestion, dropTotalWithoutEnd) ?: return null
        return if (PlanValidation.validate(input, today()).isEmpty()) PlanAdvice(input.normalized(), suggestion.rationale.trim()) else null
    }

    /** 给纠正说明用的一句话：读不出 JSON，或者第一条不合规则的地方 */
    private fun problemOf(reply: String): String {
        val suggestion = ResponseParser.plan(reply) ?: return NO_JSON
        val input = toInput(suggestion, dropTotalWithoutEnd = false) ?: return UNREADABLE
        if (input.totalTarget != null && input.endDate == null) return TOTAL_WITHOUT_END
        return PlanValidation.validate(input, today()).firstOrNull()?.message ?: UNREADABLE
    }

    /** 换成编辑页的输入：枚举按名字（不分大小写），weekDays 只要 1 到 7 的，空的截止日期和单位当没有。认不出来的返回 null */
    private fun toInput(s: PlanSuggestion, dropTotalWithoutEnd: Boolean): PlanInput? {
        val schedule = enumOrNull<ScheduleType>(s.scheduleType) ?: return null
        val value = enumOrNull<ValueType>(s.valueType) ?: return null
        val endText = s.endDate?.trim()?.takeIf { it.isNotEmpty() }
        val end = if (endText == null) null else runCatching { LocalDate.parse(endText) }.getOrNull() ?: return null
        return PlanInput(
            title = s.title,
            scheduleType = schedule,
            weekDays = s.weekDays.filter { it in 1..7 }.map(DayOfWeek::of).toSet(),
            timesPerWeek = s.timesPerWeek,
            valueType = value,
            unit = s.unit?.trim()?.takeIf { it.isNotEmpty() },
            targetValue = s.targetValue,
            endDate = end,
            // 阶段总量必须配合截止日期；不丢弃时交给 PlanValidation 报“阶段总量需要先填截止日期”
            totalTarget = if (dropTotalWithoutEnd) s.totalTarget.takeIf { end != null } else s.totalTarget,
        )
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? = enumValues<T>().firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    private fun today() = LocalDate.now(clock)

    private companion object {
        const val ASK = "只输出一份计划建议的 JSON 对象。"
        const val NO_JSON = "没有读到 JSON 对象"
        const val UNREADABLE = "计划建议里有认不出来的内容"
        const val TOTAL_WITHOUT_END = "totalTarget 必须和 endDate 一起给：用户说了时限就按它从今天（用户消息里的日期）起算 endDate（YYYY-MM-DD），没说就把 totalTarget 改成 null"
    }
}
