package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.ValueType
import kotlin.math.abs
import kotlin.math.round

sealed interface ProgressInput {
    data class Valid(val value: Double) : ProgressInput
    data class Invalid(val message: String) : ProgressInput
}

object ProgressValue {
    /** 解析数值输入框的文本；不合法时给出要显示在输入框下的提示 */
    fun parse(text: String, valueType: ValueType): ProgressInput {
        val value = text.trim().toDoubleOrNull()
        if (value == null || !value.isFinite()) return ProgressInput.Invalid("请输入数字")
        if (value <= 0.0) return ProgressInput.Invalid("数值要大于 0")
        if (value > 100_000.0) return ProgressInput.Invalid("数值不能超过 100000")
        if (valueType == ValueType.COUNT && abs(value * 100 - round(value * 100)) > 1e-6) {
            return ProgressInput.Invalid("最多两位小数")
        }
        if (valueType == ValueType.DURATION && abs(value - round(value)) > 1e-6) {
            return ProgressInput.Invalid("时长请填整数分钟")
        }
        return ProgressInput.Valid(value)
    }
}
