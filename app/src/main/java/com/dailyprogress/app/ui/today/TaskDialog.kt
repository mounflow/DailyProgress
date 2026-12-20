package com.dailyprogress.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.components.DatePickerField
import com.dailyprogress.app.ui.components.FormRow
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
import java.time.LocalDate

data class TaskFormState(val taskId: Long?, val title: String, val date: LocalDate, val error: String?)

/** 添加 / 编辑临时任务：两项（任务标题、日期），小标签在上 */
@Composable
fun TaskDialog(
    state: TaskFormState,
    onTitleChange: (String) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("task-dialog"),
        shape = RoundedCornerShape(Dimens.dialogRadius),
        containerColor = MaterialTheme.appColors.card,
        title = {
            Text(if (state.taskId == null) "添加临时任务" else "编辑临时任务", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        },
        text = {
            // 分隔线在第一项的末尾，这里留的 10dp 落在分隔线下面
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FormRow("任务标题", error = state.error != null) {
                    FormTextField(state.title, onTitleChange, Modifier.testTag("task-title"), error = state.error != null)
                    state.error?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = scheme.error, modifier = Modifier.padding(top = 6.dp).testTag("task-error"))
                    }
                }
                FormRow("日期", last = true) { DatePickerField(state.date, onChange = { date -> if (date != null) onDateChange(date) }) }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, modifier = Modifier.testTag("task-save")) { Text("保存", color = scheme.primary) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
