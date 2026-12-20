package com.dailyprogress.app.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/** destructive = true 是删除：确认按钮的字是红的。暂停、结束不传，是绿的 */
@Composable
fun ConfirmDialog(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("confirm-dialog"),
        shape = RoundedCornerShape(Dimens.dialogRadius),
        containerColor = MaterialTheme.appColors.card,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm-ok")) {
                Text(confirmLabel, color = if (destructive) scheme.error else scheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("confirm-cancel")) { Text("取消") }
        },
    )
}
