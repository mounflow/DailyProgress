package com.dailyprogress.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.appColors
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.PlanField
import com.dailyprogress.app.domain.stats.displayUnit
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.DatePickerField
import com.dailyprogress.app.ui.components.FormRow
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.SegmentOption
import com.dailyprogress.app.ui.components.SegmentedControl
import com.dailyprogress.app.ui.components.TextAction
import com.dailyprogress.app.ui.components.WeekdayChips
import com.dailyprogress.app.ui.theme.Dimens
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
    val onAssist: () -> Unit = {},            // 新建计划底部的“AI 帮我制定”
)

@Composable
fun PlanEditorScreen(viewModel: PlanEditorViewModel, onDone: () -> Unit, onAssist: () -> Unit = {}) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 从“AI 帮我制定”回来时，交接的地方有建议就填进表单（编辑已有计划时没有）
    LifecycleResumeEffect(Unit) {
        viewModel.takeSuggestion()
        onPauseOrDispose { }
    }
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
            onAssist = onAssist,
        ),
    )
}

/** 新建 / 编辑计划：一张卡片，一项一行（小标签在上，内容在下），最下面一个占满一行的绿色“保存” */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanEditorContent(state: PlanEditorUiState, actions: PlanEditorActions) {
    // 有截止日期、又不是仅打卡，才问阶段总量
    val askTotal = state.endDate != null && state.valueType != ValueType.NONE
    val scheme = MaterialTheme.colorScheme
    Scaffold(
        modifier = Modifier.testTag("page-plan-editor"),
        topBar = { AppTopBar(if (state.isNew) "新建计划" else "编辑计划", onBack = actions.onBack) },
    ) { padding ->
        Column(
            // Android 15 起内容铺到系统栏下面，键盘弹出时要把表单顶上去，否则下面的字段和“保存”在键盘后面
            Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(Dimens.pagePadding),
        ) {
            AppCard(Modifier.fillMaxWidth().testTag("editor-card")) {
                // 分隔线在每一项的末尾，这里留的 10dp 落在分隔线下面
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val titleError = state.errorFor(PlanField.TITLE)
                    FormRow("名称", error = titleError != null) {
                        FormTextField(state.title, actions.onTitleChange, Modifier.testTag("editor-title"), error = titleError != null)
                        FieldError("editor-title-error", titleError)
                    }

                    val scheduleError = state.errorFor(PlanField.SCHEDULE)
                    FormRow("排期", error = scheduleError != null) {
                        SegmentedControl(
                            options = listOf(
                                SegmentOption("每日", "editor-schedule-DAILY"),
                                SegmentOption("每周固定星期", "editor-schedule-WEEKLY_DAYS"),
                                SegmentOption("每周 N 次", "editor-schedule-WEEKLY_TIMES"),
                            ),
                            selected = ScheduleType.entries.indexOf(state.scheduleType),
                            onSelect = { actions.onScheduleTypeChange(ScheduleType.entries[it]) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (state.scheduleType == ScheduleType.WEEKLY_DAYS) {
                            Spacer(Modifier.height(10.dp))
                            WeekdayChips(state.weekDays, actions.onToggleDay, tagFor = { "editor-day-${it.name}" })
                        }
                        if (state.scheduleType == ScheduleType.WEEKLY_TIMES) {
                            Spacer(Modifier.height(10.dp))
                            Text("每周次数（1–6）", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            FormTextField(
                                state.timesPerWeek, actions.onTimesChange, Modifier.testTag("editor-times"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), error = scheduleError != null,
                            )
                        }
                        FieldError("editor-schedule-error", scheduleError)
                    }

                    FormRow("记录方式") {
                        SegmentedControl(
                            options = listOf(
                                SegmentOption("仅打卡", "editor-value-NONE"),
                                SegmentOption("数量", "editor-value-COUNT"),
                                SegmentOption("时长", "editor-value-DURATION"),
                            ),
                            selected = ValueType.entries.indexOf(state.valueType),
                            onSelect = { actions.onValueTypeChange(ValueType.entries[it]) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (state.valueType == ValueType.COUNT) {
                        val unitError = state.errorFor(PlanField.UNIT)
                        FormRow("单位（可不填）", error = unitError != null) {
                            FormTextField(state.unit, actions.onUnitChange, Modifier.testTag("editor-unit"), error = unitError != null)
                            FieldError("editor-unit-error", unitError)
                        }
                    }

                    if (state.valueType != ValueType.NONE) {
                        val targetError = state.errorFor(PlanField.TARGET)
                        FormRow("每次目标（可不填）", error = targetError != null) {
                            FormTextField(
                                state.target, actions.onTargetChange, Modifier.testTag("editor-target"),
                                suffix = state.valueType.displayUnit(state.unit),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), error = targetError != null,
                            )
                            FieldError("editor-target-error", targetError)
                        }
                    }

                    val endDateError = state.errorFor(PlanField.END_DATE)
                    FormRow("截止日期", error = endDateError != null, last = !askTotal) {
                        DatePickerField(state.endDate, actions.onEndDateChange, clearable = true)
                        FieldError("editor-end-date-error", endDateError)
                        state.notice?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.appColors.onTint, modifier = Modifier.testTag("editor-notice"))
                        }
                    }

                    if (askTotal) {
                        val totalError = state.errorFor(PlanField.TOTAL_TARGET)
                        FormRow("阶段总量（可不填）", error = totalError != null, last = true) {
                            FormTextField(
                                state.totalTarget, actions.onTotalTargetChange, Modifier.testTag("editor-total-target"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), error = totalError != null,
                            )
                            FieldError("editor-total-target-error", totalError)
                            state.totalHint?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp).testTag("editor-total-hint"),
                                )
                            }
                        }
                    }
                }

                state.formError?.let {
                    Text(it, color = scheme.error, modifier = Modifier.padding(top = 10.dp).testTag("editor-error"))
                }
                Spacer(Modifier.height(14.dp))
                PillButton("保存", actions.onSave, Modifier.fillMaxWidth().testTag("editor-save"), PillKind.SOLID)
                if (state.isNew) {
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextAction("AI 帮我制定", actions.onAssist, Modifier.testTag("plan-editor-assist"))
                    }
                }
            }
        }
    }
}

/** 某一项下面那句出错的说明 */
@Composable
private fun FieldError(tag: String, message: String?) {
    if (message != null) {
        Text(
            message,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 6.dp).testTag(tag),
        )
    }
}
