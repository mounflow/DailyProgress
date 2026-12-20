package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.ValueType
import java.time.LocalDate

data class ValueSheetState(
    val planId: Long,
    val date: LocalDate,
    val title: String,
    val valueType: ValueType,
    val unit: String,
    val target: Double?,
    val hasRecord: Boolean,
    val input: String,
    val error: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValueSheet(
    state: ValueSheetState,
    onInput: (String) -> Unit,
    onSave: () -> Unit,
    onQuick: (Double) -> Unit,
    onFillTarget: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        ValueSheetContent(state, onInput, onSave, onQuick, onFillTarget, onClear)
    }
}

@Composable
fun ValueSheetContent(
    state: ValueSheetState,
    onInput: (String) -> Unit,
    onSave: () -> Unit,
    onQuick: (Double) -> Unit,
    onFillTarget: () -> Unit,
    onClear: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(state.title, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = state.input,
            onValueChange = onInput,
            modifier = Modifier.fillMaxWidth().testTag("value-input"),
            singleLine = true,
            isError = state.error != null,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (state.valueType == ValueType.DURATION) KeyboardType.Number else KeyboardType.Decimal,
            ),
        )
        if (state.error != null) {
            Text(state.error, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("value-error"))
        }
        if (state.valueType == ValueType.DURATION) {
            // 四个按钮平分一行；屏幕窄或字体大时一行放不下，就排成两行，不把最后一个挤成竖排
            val fontScale = LocalDensity.current.fontScale
            BoxWithConstraints {
                val columns = if (maxWidth >= 76.dp * fontScale * 4) 4 else 2
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).chunked(columns).forEach { group ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.forEach { minutes ->
                                OutlinedButton(
                                    onClick = { onQuick(minutes.toDouble()) },
                                    modifier = Modifier.weight(1f).testTag("value-quick-$minutes"),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                ) { Text("$minutes 分钟", maxLines = 1, softWrap = false) }
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSave, modifier = Modifier.testTag("value-save")) { Text("保存") }
            if (state.target != null) {
                OutlinedButton(onClick = onFillTarget, modifier = Modifier.testTag("value-fill")) { Text("记满目标") }
            }
            if (state.hasRecord) {
                TextButton(onClick = onClear, modifier = Modifier.testTag("value-clear")) { Text("清除") }
            }
        }
    }
}
