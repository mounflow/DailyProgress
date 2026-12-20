package com.dailyprogress.app.ui.today

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.dailyprogress.app.ui.components.DatePickerField
import com.dailyprogress.app.ui.components.FormRow
import java.time.LocalDate

data class TaskFormState(val taskId: Long?, val title: String, val date: LocalDate, val error: String?)

@Composable
fun TaskDialog(
    state: TaskFormState,
    onTitleChange: (String) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("task-dialog"),
        title = { Text(if (state.taskId == null) "添加临时任务" else "编辑临时任务") },
        text = {
            Column {
                OutlinedTextField(
                    value = state.title,
                    onValueChange = onTitleChange,
                    label = { Text("任务标题") },
                    singleLine = true,
                    isError = state.error != null,
                    modifier = Modifier.testTag("task-title"),
                )
                if (state.error != null) {
                    Text(state.error, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("task-error"))
                }
                FormRow("日期", last = true) { DatePickerField(state.date, onChange = { date -> if (date != null) onDateChange(date) }) }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, modifier = Modifier.testTag("task-save")) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
