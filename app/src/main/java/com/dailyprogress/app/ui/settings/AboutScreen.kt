package com.dailyprogress.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.BuildConfig
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.theme.Dimens

@Composable
fun AboutScreen(onBack: () -> Unit) = AboutContent(onBack = onBack)

/** 关于（设计文档 4.9）：应用名、版本号、一句隐私说明 */
@Composable
fun AboutContent(modifier: Modifier = Modifier, onBack: () -> Unit = {}) {
    Scaffold(
        modifier = modifier.testTag("page-about"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar("关于", onBack = onBack) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(Dimens.pagePadding)) {
            AppCard(Modifier.fillMaxWidth()) {
                val scheme = MaterialTheme.colorScheme
                Text("日拱一足", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.W700), color = scheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text("版本 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.testTag("about-version"))
                Spacer(Modifier.height(14.dp))
                Text(
                    "数据全部保存在本机。只有你使用 AI 功能时，才会把你选中的内容发给你配置的服务商。",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
