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

/**
 * destructive = true 是删除、丢弃、放弃这类收不回来的事：确认按钮的字是红的。暂停、结束不传，是绿的。
 * 取消那边的字默认是“取消”；这里留下不走更贴切的时候换掉（“继续编辑”）。
 * 同一页有两句问话时用 tag、confirmTag、dismissTag 分开找。
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    dismissLabel: String = "取消",
    tag: String = "confirm-dialog",
    confirmTag: String = "confirm-ok",
    dismissTag: String = "confirm-cancel",
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(tag),
        shape = RoundedCornerShape(Dimens.dialogRadius),
        containerColor = MaterialTheme.appColors.card,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag(confirmTag)) {
                Text(confirmLabel, color = if (destructive) scheme.error else scheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag(dismissTag)) { Text(dismissLabel) }
        },
    )
}
