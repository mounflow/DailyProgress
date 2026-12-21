package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** 一行里的文字按钮（“恢复”“彻底删除”）：绿字；danger 是红字。触摸区保持 48dp 高，左右只留 8dp */
@Composable
fun TextAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    TextButton(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(
            label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.W600),
            color = if (danger) scheme.error else scheme.primary, maxLines = 1,
        )
    }
}
