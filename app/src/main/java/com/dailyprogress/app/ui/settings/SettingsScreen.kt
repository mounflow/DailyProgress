package com.dailyprogress.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.Chevron
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

data class SettingsUiState(
    val aiSubtitle: String = "还没有配置",      // 现在用的模型；没有配置好的是“还没有配置”
)

data class SettingsActions(
    val onBack: () -> Unit = {},
    val onOpenAi: () -> Unit = {},
    val onOpenData: () -> Unit = {},
    val onOpenAbout: () -> Unit = {},
)

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, onOpenAi: () -> Unit, onOpenData: () -> Unit, onOpenAbout: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(state, SettingsActions(onBack = onBack, onOpenAi = onOpenAi, onOpenData = onOpenData, onOpenAbout = onOpenAbout))
}

/** 设置（设计文档 4.9）：一张卡片三行——AI 服务、数据、关于 */
@Composable
fun SettingsContent(state: SettingsUiState, actions: SettingsActions) {
    Scaffold(
        modifier = Modifier.testTag("page-settings"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar("设置", onBack = actions.onBack) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(Dimens.pagePadding)) {
            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                SettingRow("AI 服务", state.aiSubtitle, "settings-ai", actions.onOpenAi)
                HorizontalDivider(Modifier.fillMaxWidth().padding(horizontal = Dimens.cardPadding), 1.dp, MaterialTheme.appColors.hairline)
                SettingRow("数据", "导出、导入、回收站", "settings-data", actions.onOpenData)
                HorizontalDivider(Modifier.fillMaxWidth().padding(horizontal = Dimens.cardPadding), 1.dp, MaterialTheme.appColors.hairline)
                SettingRow("关于", null, "settings-about", actions.onOpenAbout)
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String?, tag: String, onClick: () -> Unit) {
    ListRow(
        title = title,
        modifier = Modifier.padding(horizontal = 6.dp).testTag(tag),
        subtitle = subtitle,
        onClick = onClick,
        trailing = { Chevron() },
    )
}
