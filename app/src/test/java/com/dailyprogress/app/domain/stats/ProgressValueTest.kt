package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.ValueType
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressValueTest {
    private fun parse(text: String, type: ValueType = ValueType.COUNT) = ProgressValue.parse(text, type)

    @Test fun `a valid number gives its value`() {
        assertEquals(ProgressInput.Valid(50.0), parse("50"))
        assertEquals(ProgressInput.Valid(12.5), parse(" 12.5 "))
        assertEquals(ProgressInput.Valid(100000.0), parse("100000"))
        assertEquals(ProgressInput.Valid(30.0), parse("30", ValueType.DURATION))
    }

    @Test fun `blank or non-numeric text is rejected`() {
        for (text in listOf("", "  ", "abc", "12.3.4", "NaN", "Infinity", "1,5")) assertEquals(text, ProgressInput.Invalid("请输入数字"), parse(text))
    }

    @Test fun `zero and negative numbers are rejected`() {
        assertEquals(ProgressInput.Invalid("数值要大于 0"), parse("0"))
        assertEquals(ProgressInput.Invalid("数值要大于 0"), parse("-3"))
        assertEquals(ProgressInput.Invalid("数值要大于 0"), parse("0.0", ValueType.DURATION))
    }

    @Test fun `values above 100000 are rejected`() {
        assertEquals(ProgressInput.Invalid("数值不能超过 100000"), parse("100000.01"))
        assertEquals(ProgressInput.Invalid("数值不能超过 100000"), parse("999999", ValueType.DURATION))
    }

    @Test fun `a count has at most two decimals`() {
        assertEquals(ProgressInput.Invalid("最多两位小数"), parse("1.234"))
        assertEquals(ProgressInput.Valid(1.23), parse("1.23"))
        assertEquals(ProgressInput.Valid(1.23), parse("1.230"))
    }

    @Test fun `a duration is whole minutes`() {
        assertEquals(ProgressInput.Invalid("时长请填整数分钟"), parse("30.5", ValueType.DURATION))
        assertEquals(ProgressInput.Valid(45.0), parse("45", ValueType.DURATION))
    }
}
