package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.Formatting
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 日期字段：左边是日期（“12月19日”），没设置时写“未设置”；点了开日期选择器。clearable 且有日期时，右边多一个“清除”。
 * 标签由外面的 FormRow 写。testTag："{tagBase}-field"（日期本身）、"{tagBase}-clear"、date-confirm（确认按钮）。一页里有几个时各给一个 tagBase
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    date: LocalDate?,
    onChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    clearable: Boolean = false,
    tagBase: String = "date",
) {
    var showPicker by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // 不留左右内边距：日期的第一个字和上面的标签左对齐
        TextButton(onClick = { showPicker = true }, modifier = Modifier.testTag("$tagBase-field"), contentPadding = PaddingValues(0.dp)) {
            Text(
                if (date == null) "未设置" else Formatting.dateLabel(date),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (clearable && date != null) {
            TextButton(onClick = { onChange(null) }, modifier = Modifier.testTag("$tagBase-clear")) { Text("清除", color = MaterialTheme.colorScheme.primary) }
        }
    }
    if (showPicker) {
        val initialMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showPicker = false
                    },
                    modifier = Modifier.testTag("date-confirm"),
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
