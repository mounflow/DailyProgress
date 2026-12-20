package com.dailyprogress.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.PlanField
import com.dailyprogress.app.domain.stats.displayUnit
import com.dailyprogress.app.ui.components.DatePickerField
import java.time.DayOfWeek
import java.time.LocalDate

data class PlanEditorActions(
    val onBack: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onScheduleTypeChange: (ScheduleType) -> Unit = {},
    val onToggleDay: (DayOfWeek) -> Unit = {},
    val onTimesChange: (String) -> Unit = {},
    val onValueTypeChange: (ValueType) -> Unit = {},
    val onUnitChange: (String) -> Unit = {},
    val onTargetChange: (String) -> Unit = {},
    val onEndDateChange: (LocalDate?) -> Unit = {},
    val onTotalTargetChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
)

@Composable
fun PlanEditorScreen(viewModel: PlanEditorViewModel, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved, state.notFound) {
        if (state.saved || state.notFound) onDone()
    }
    PlanEditorContent(
        state = state,
        actions = PlanEditorActions(
            onBack = onDone,
            onTitleChange = viewModel::onTitleChange,
            onScheduleTypeChange = viewModel::onScheduleTypeChange,
            onToggleDay = viewModel::onToggleDay,
            onTimesChange = viewModel::onTimesChange,
            onValueTypeChange = viewModel::onValueTypeChange,
            onUnitChange = viewModel::onUnitChange,
            onTargetChange = viewModel::onTargetChange,
            onEndDateChange = viewModel::onEndDateChange,
            onTotalTargetChange = viewModel::onTotalTargetChange,
            onSave = viewModel::save,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlanEditorContent(state: PlanEditorUiState, actions: PlanEditorActions) {
    Scaffold(
        modifier = Modifier.testTag("page-plan-editor"),
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "新建计划" else "编辑计划") },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            // Android 15 起内容铺到系统栏下面，键盘弹出时要把表单顶上去，否则下面的字段和“保存”在键盘后面
            Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.title,
                onValueChange = actions.onTitleChange,
                label = { Text("名称") },
                singleLine = true,
                isError = state.errorFor(PlanField.TITLE) != null,
                modifier = Modifier.fillMaxWidth().testTag("editor-title"),
            )
            FieldError("editor-title-error", state.errorFor(PlanField.TITLE))

            Text("排期", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val options = listOf(
                    Triple(ScheduleType.DAILY, "每日", "editor-schedule-DAILY"),
                    Triple(ScheduleType.WEEKLY_DAYS, "每周固定星期", "editor-schedule-WEEKLY_DAYS"),
                    Triple(ScheduleType.WEEKLY_TIMES, "每周 N 次", "editor-schedule-WEEKLY_TIMES"),
                )
                options.forEachIndexed { index, (type, label, tag) ->
                    SegmentedButton(
                        selected = state.scheduleType == type,
                        onClick = { actions.onScheduleTypeChange(type) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        modifier = Modifier.testTag(tag),
                    ) { Text(label) }
                }
            }
            if (state.scheduleType == ScheduleType.WEEKLY_DAYS) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val weekDays = listOf(
                        DayOfWeek.MONDAY to "一", DayOfWeek.TUESDAY to "二", DayOfWeek.WEDNESDAY to "三",
                        DayOfWeek.THURSDAY to "四", DayOfWeek.FRIDAY to "五", DayOfWeek.SATURDAY to "六", DayOfWeek.SUNDAY to "日",
                    )
                    for ((day, label) in weekDays) {
                        FilterChip(
                            selected = day in state.weekDays,
                            onClick = { actions.onToggleDay(day) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("editor-day-${day.name}"),
                        )
                    }
                }
            }
            if (state.scheduleType == ScheduleType.WEEKLY_TIMES) {
                OutlinedTextField(
                    value = state.timesPerWeek,
                    onValueChange = actions.onTimesChange,
                    label = { Text("每周次数（1–6）") },
                    singleLine = true,
                    isError = state.errorFor(PlanField.SCHEDULE) != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("editor-times"),
                )
            }
            FieldError("editor-schedule-error", state.errorFor(PlanField.SCHEDULE))

            Text("记录方式", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val options = listOf(
                    Triple(ValueType.NONE, "仅打卡", "editor-value-NONE"),
                    Triple(ValueType.COUNT, "数量", "editor-value-COUNT"),
                    Triple(ValueType.DURATION, "时长", "editor-value-DURATION"),
                )
                options.forEachIndexed { index, (type, label, tag) ->
                    SegmentedButton(
                        selected = state.valueType == type,
                        onClick = { actions.onValueTypeChange(type) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        modifier = Modifier.testTag(tag),
                    ) { Text(label) }
                }
            }

            if (state.valueType == ValueType.COUNT) {
                OutlinedTextField(
                    value = state.unit,
                    onValueChange = actions.onUnitChange,
                    label = { Text("单位（可不填）") },
                    singleLine = true,
                    isError = state.errorFor(PlanField.UNIT) != null,
                    modifier = Modifier.fillMaxWidth().testTag("editor-unit"),
                )
                FieldError("editor-unit-error", state.errorFor(PlanField.UNIT))
            }

            if (state.valueType != ValueType.NONE) {
                OutlinedTextField(
                    value = state.target,
                    onValueChange = actions.onTargetChange,
                    label = { Text("每次目标（可不填）") },
                    suffix = { Text(state.valueType.displayUnit(state.unit)) },
                    singleLine = true,
                    isError = state.errorFor(PlanField.TARGET) != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("editor-target"),
                )
                FieldError("editor-target-error", state.errorFor(PlanField.TARGET))
            }

            DatePickerField("截止日期", state.endDate, actions.onEndDateChange, clearable = true)
            FieldError("editor-end-date-error", state.errorFor(PlanField.END_DATE))
            if (state.notice != null) {
                Text(state.notice, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("editor-notice"))
            }

            if (state.endDate != null && state.valueType != ValueType.NONE) {
                OutlinedTextField(
                    value = state.totalTarget,
                    onValueChange = actions.onTotalTargetChange,
                    label = { Text("阶段总量（可不填）") },
                    singleLine = true,
                    isError = state.errorFor(PlanField.TOTAL_TARGET) != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("editor-total-target"),
                )
                FieldError("editor-total-target-error", state.errorFor(PlanField.TOTAL_TARGET))
                if (state.totalHint != null) {
                    Text(
                        state.totalHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("editor-total-hint"),
                    )
                }
            }

            if (state.formError != null) {
                Text(state.formError, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("editor-error"))
            }

            Button(onClick = actions.onSave, modifier = Modifier.fillMaxWidth().testTag("editor-save")) { Text("保存") }
        }
    }
}

@Composable
private fun FieldError(tag: String, message: String?) {
    if (message != null) {
        Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(tag))
    }
}
