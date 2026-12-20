package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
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

/** 记录面板：从下面弹出，上面两个角是圆的，底色和卡片一样 */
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
        shape = RoundedCornerShape(topStart = Dimens.sheetTopRadius, topEnd = Dimens.sheetTopRadius),
        containerColor = MaterialTheme.appColors.card,
    ) {
        ValueSheetContent(state, onInput, onSave, onQuick, onFillTarget, onClear)
    }
}

/**
 * 记录面板的内容。从上到下：标题（右边小字“目标 30 分钟”）；高高的灰色输入框，数字是大号字、居中，单位跟在后面；
 * 出错时的说明；时长类四个快捷按钮（填的数正好是哪个，哪个亮）；“记满目标”和“保存”；有记录时最下面一个红色的“清除”。
 */
@Composable
fun ValueSheetContent(
    state: ValueSheetState,
    onInput: (String) -> Unit,
    onSave: () -> Unit,
    onQuick: (Double) -> Unit,
    onFillTarget: () -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    val numberStyle = MaterialTheme.typography.displaySmall.copy(color = scheme.onSurface, textAlign = TextAlign.Center)
    // 输入框只有数字本身那么宽（再给光标留 10dp），这样数字和单位才能在框里居中
    val measurer = rememberTextMeasurer()
    val typed = state.input.ifEmpty { "0" }
    val numberWidth = with(LocalDensity.current) { measurer.measure(AnnotatedString(typed), style = numberStyle, softWrap = false, maxLines = 1).size.width.toDp() }

    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
            .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, top = 4.dp, bottom = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(state.title, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            state.target?.let {
                Text(
                    "目标 " + Formatting.value(it, state.unit),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp).testTag("value-target"),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        val boxShape = RoundedCornerShape(18.dp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fieldWidth = (numberWidth + 10.dp).coerceAtMost(maxWidth - if (state.unit.isNotEmpty()) 72.dp else 24.dp)
            Box(
                Modifier.fillMaxWidth().height(Dimens.sheetInputHeight).clip(boxShape).background(app.track)
                    .then(if (state.error != null) Modifier.border(1.dp, scheme.error, boxShape) else Modifier)
                    .testTag("value-box"),
                contentAlignment = Alignment.Center,
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    ControlledTextField(
                        state.input,
                        onInput,
                        Modifier.width(fieldWidth).testTag("value-input"),
                        textStyle = numberStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = if (state.valueType == ValueType.DURATION) KeyboardType.Number else KeyboardType.Decimal),
                    )
                    if (state.unit.isNotEmpty()) {
                        Text(state.unit, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
        if (state.error != null) {
            Spacer(Modifier.height(6.dp))
            Text(state.error, style = MaterialTheme.typography.labelMedium, color = scheme.error, modifier = Modifier.testTag("value-error"))
        }
        if (state.valueType == ValueType.DURATION) {
            Spacer(Modifier.height(14.dp))
            val fontScale = LocalDensity.current.fontScale
            BoxWithConstraints {
                // 一行放得下四个就四个一行；屏幕窄或字体大时排成两行，不把字挤掉
                val columns = if (maxWidth >= 76.dp * fontScale * 4) 4 else 2
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).chunked(columns).forEach { group ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.forEach { minutes ->
                                val on = state.input.toDoubleOrNull() == minutes.toDouble()
                                Box(
                                    Modifier.weight(1f)
                                        .height(Dimens.quickChipHeight)
                                        .clip(CircleShape)
                                        .background(if (on) app.tint else app.track)
                                        .clickable { onQuick(minutes.toDouble()) }
                                        .testTag("value-quick-$minutes"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("$minutes 分钟", style = MaterialTheme.typography.labelLarge, color = if (on) app.onTint else scheme.onSurface, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.target?.let { PillButton("记满目标", onFillTarget, Modifier.weight(1f).testTag("value-fill"), PillKind.TONAL) }
            PillButton("保存", onSave, Modifier.weight(1f).testTag("value-save"), PillKind.SOLID)
        }
        if (state.hasRecord) {
            Spacer(Modifier.height(8.dp))
            PillButton("清除", onClear, Modifier.fillMaxWidth().testTag("value-clear"), PillKind.DANGER)
        }
    }
}
