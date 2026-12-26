package com.dailyprogress.app.ui.sync

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.sync.SyncProblem
import com.dailyprogress.app.domain.sync.SyncSummary
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.theme.Dimens

data class SyncActions(
    val onBack: () -> Unit = {},
    val onStartHost: () -> Unit = {},
    val onChooseJoin: () -> Unit = {},
    val onAddressChange: (String) -> Unit = {},
    val onCodeInputChange: (String) -> Unit = {},
    val onStartJoin: () -> Unit = {},
    val onConfirmJoin: () -> Unit = {},
    val onCancelJoin: () -> Unit = {},
)

fun syncProblemText(problem: SyncProblem): String = when (problem) {
    SyncProblem.BAD_ADDRESS -> "地址格式不对，要写成 192.168.1.5:端口"
    SyncProblem.UNREACHABLE -> "连不上对方手机：请确认两台手机连的是同一个 Wi-Fi，对方点了「让另一台手机连我」，地址和端口没填错"
    SyncProblem.BAD_CODE -> "配对码不对，再看一眼对方屏幕上的配对码"
    SyncProblem.BAD_DATA -> "对方发来的数据读不了，这次没有改动任何数据"
    SyncProblem.NO_PERMISSION -> "需要允许「附近的设备」权限才能在同一 Wi-Fi 下同步，请再试一次并在弹窗里点允许"
    SyncProblem.FAILED -> "同步没有完成，数据没有变，请再试一次"
}

@Composable
fun SyncScreen(viewModel: SyncViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val next = pending
        pending = null
        if (granted && next != null) next() else if (!granted) viewModel.permissionDenied()
    }
    // Android 17（targetSdk 37）起访问同一 Wi-Fi 下的设备要运行时权限；点按钮时再要，不给就说明一下
    fun guard(block: () -> Unit) {
        val need = Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
        if (!need) {
            block()
        } else {
            pending = block
            permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
    SyncContent(
        state,
        SyncActions(
            onBack = { viewModel.reset(); onBack() },
            onStartHost = { guard { viewModel.startHost() } },
            onChooseJoin = { guard { viewModel.chooseJoin() } },
            onAddressChange = viewModel::onAddressChange,
            onCodeInputChange = viewModel::onCodeInputChange,
            onStartJoin = { guard { viewModel.startJoin() } },
            onConfirmJoin = viewModel::confirmJoin,
            onCancelJoin = viewModel::cancelJoin,
        ),
    )
}

/** 手机间同步（放在设置 → 数据下面）：同一 Wi-Fi 下两台手机直接覆盖数据 */
@Composable
fun SyncContent(state: SyncUiState, actions: SyncActions) {
    val scheme = MaterialTheme.colorScheme
    Scaffold(
        modifier = Modifier.testTag("page-sync"),
        containerColor = scheme.background,
        topBar = { AppTopBar("手机间同步", onBack = actions.onBack) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Dimens.pagePadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
        ) {
            AppCard(Modifier.fillMaxWidth()) {
                Text(
                    "两台手机连同一个 Wi-Fi。一台点「让另一台手机连我」作为数据来源，另一台点「连接另一台手机」并填上屏幕上的地址和配对码。" +
                        "同步是直接覆盖：连接的一方会被对方手机上的计划、打卡、记录、成果和对话替换；AI 服务商和 API Key 不同步。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            when (state.role) {
                SyncRole.PICK -> PickCard(state, actions)
                SyncRole.HOST -> HostCard(state, actions)
                SyncRole.JOIN -> JoinCard(state, actions)
            }
        }
    }
    if (state.confirmJoin) {
        ConfirmDialog(
            title = "用对方的数据覆盖这台手机？",
            text = "这台手机现在的计划、打卡、记录、成果和对话会被对方手机的数据替换，不能恢复",
            confirmLabel = "覆盖",
            onConfirm = actions.onConfirmJoin,
            onDismiss = actions.onCancelJoin,
            destructive = true,
        )
    }
}

@Composable
private fun PickCard(state: SyncUiState, actions: SyncActions) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.problem != null) ProblemText(state.problem)
            PillButton("让另一台手机连我", actions.onStartHost, Modifier.fillMaxWidth().testTag("sync-host-start"), kind = PillKind.SOLID)
            Text("这台手机作为数据来源，用这台的数据覆盖另一台", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PillButton("连接另一台手机", actions.onChooseJoin, Modifier.fillMaxWidth().testTag("sync-join-start"), kind = PillKind.TONAL)
            Text("用另一台手机的数据覆盖这台（会先确认）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HostCard(state: SyncUiState, actions: SyncActions) {
    val scheme = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth()) {
        Text("让另一台手机连我", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text("对方连上后，会拿到这台手机的数据并覆盖它自己的数据；这台手机不变。", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        when (state.phase) {
            SyncPhase.WAITING -> {
                if (state.hosts.isEmpty()) {
                    Text(
                        "这台手机没有连上 Wi-Fi，请先连接 Wi-Fi（两台手机要连同一个 Wi-Fi）",
                        Modifier.testTag("sync-no-wifi"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.error,
                    )
                } else {
                    Label("在另一台手机上填这个地址")
                    Text(
                        state.hosts.joinToString("\n") { host -> "${host}:${state.port ?: ""}" },
                        Modifier.testTag("sync-host-address"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.W700),
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Label("配对码")
                Text(
                    state.code,
                    Modifier.testTag("sync-host-code"),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.W700),
                    color = scheme.primary,
                )
                Spacer(Modifier.height(10.dp))
                Text("等待另一台手机连接…（端口 ${state.port ?: "…"}）", Modifier.testTag("sync-host-status"), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                PillButton("取消", actions.onBack, Modifier.fillMaxWidth().testTag("sync-cancel"))
            }
            SyncPhase.DONE -> {
                DoneText(state.role, state.summary)
                Spacer(Modifier.height(12.dp))
                PillButton("完成", actions.onBack, Modifier.fillMaxWidth().testTag("sync-done"), kind = PillKind.SOLID)
            }
            SyncPhase.FAILED -> {
                ProblemText(state.problem)
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("重新等待", actions.onStartHost, Modifier.fillMaxWidth().testTag("sync-retry"), kind = PillKind.SOLID)
                    PillButton("取消", actions.onBack, Modifier.fillMaxWidth().testTag("sync-cancel"))
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun JoinCard(state: SyncUiState, actions: SyncActions) {
    val scheme = MaterialTheme.colorScheme
    val running = state.phase == SyncPhase.SYNCING
    AppCard(Modifier.fillMaxWidth()) {
        Text("连接另一台手机", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text("这台手机的数据会被对方的数据替换。", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        FormTextField(
            state.address,
            actions.onAddressChange,
            Modifier.fillMaxWidth().testTag("sync-address-input"),
            placeholder = "对方屏幕上的地址，如 192.168.1.5:18765",
            enabled = !running && state.phase != SyncPhase.DONE,
        )
        Spacer(Modifier.height(8.dp))
        FormTextField(
            state.codeInput,
            actions.onCodeInputChange,
            Modifier.fillMaxWidth().testTag("sync-code-input"),
            placeholder = "对方屏幕上的 8 位配对码",
            enabled = !running && state.phase != SyncPhase.DONE,
        )
        Spacer(Modifier.height(12.dp))
        when (state.phase) {
            SyncPhase.SYNCING -> Text("正在同步…", Modifier.testTag("sync-join-status"), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            SyncPhase.DONE -> {
                DoneText(state.role, state.summary)
                Spacer(Modifier.height(12.dp))
                PillButton("完成", actions.onBack, Modifier.fillMaxWidth().testTag("sync-done"), kind = PillKind.SOLID)
            }
            else -> {
                if (state.phase == SyncPhase.FAILED) {
                    ProblemText(state.problem)
                    Spacer(Modifier.height(12.dp))
                }
                PillButton(
                    "开始同步",
                    actions.onStartJoin,
                    Modifier.fillMaxWidth().testTag("sync-join-submit"),
                    kind = PillKind.SOLID,
                    enabled = !running && state.address.isNotBlank() && state.codeInput.isNotBlank(),
                )
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DoneText(role: SyncRole, summary: SyncSummary?) {
    val scheme = MaterialTheme.colorScheme
    val title = if (role == SyncRole.HOST) "同步完成，对方手机已用这台手机的数据覆盖" else "同步完成，这台手机已用对方的数据覆盖"
    Text(title, Modifier.testTag("sync-done-title"), style = MaterialTheme.typography.titleSmall, color = scheme.primary)
    summary?.let {
        Spacer(Modifier.height(4.dp))
        Text(
            "计划 ${it.plans} 个 · 记录 ${it.entries} 条 · 对话 ${it.conversations} 个",
            Modifier.testTag("sync-summary"),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProblemText(problem: SyncProblem?) {
    if (problem == null) return
    Text(syncProblemText(problem), Modifier.testTag("sync-problem"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}
