package com.dailyprogress.app.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import com.dailyprogress.app.ui.components.AppTab
import com.dailyprogress.app.ui.components.AppTabBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.usecase.ai.ConversationStart
import com.dailyprogress.app.ui.ai.ChatHistoryScreen
import com.dailyprogress.app.ui.ai.ChatHistoryViewModel
import com.dailyprogress.app.ui.ai.ChatScreen
import com.dailyprogress.app.ui.ai.ChatViewModel
import java.time.LocalDate
import com.dailyprogress.app.ui.stats.StatsScreen
import com.dailyprogress.app.ui.stats.StatsViewModel
import com.dailyprogress.app.ui.plans.PlanDetailScreen
import com.dailyprogress.app.ui.plans.PlanAssistScreen
import com.dailyprogress.app.ui.plans.PlanAssistViewModel
import com.dailyprogress.app.ui.plans.PlanDetailViewModel
import com.dailyprogress.app.ui.plans.PlanEditorScreen
import com.dailyprogress.app.ui.plans.PlanEditorViewModel
import com.dailyprogress.app.ui.plans.PlanListScreen
import com.dailyprogress.app.ui.plans.PlanListViewModel
import com.dailyprogress.app.ui.plans.StageGoalScreen
import com.dailyprogress.app.ui.plans.StageGoalViewModel
import com.dailyprogress.app.ui.today.TodayScreen
import com.dailyprogress.app.ui.today.TodayViewModel
import com.dailyprogress.app.ui.workspace.EntryEditorScreen
import com.dailyprogress.app.ui.workspace.ArtifactEditorScreen
import com.dailyprogress.app.ui.workspace.ArtifactEditorViewModel
import com.dailyprogress.app.ui.workspace.ArtifactScreen
import com.dailyprogress.app.ui.workspace.ArtifactViewModel
import com.dailyprogress.app.ui.workspace.EntryDetailScreen
import com.dailyprogress.app.ui.workspace.EntryDetailViewModel
import com.dailyprogress.app.ui.settings.AboutScreen
import com.dailyprogress.app.ui.settings.DataScreen
import com.dailyprogress.app.ui.settings.AiSettingsScreen
import com.dailyprogress.app.ui.settings.AiSettingsViewModel
import com.dailyprogress.app.ui.settings.DataViewModel
import com.dailyprogress.app.ui.settings.ProviderEditorScreen
import com.dailyprogress.app.ui.settings.ProviderEditorViewModel
import com.dailyprogress.app.ui.settings.SettingsViewModel
import com.dailyprogress.app.ui.settings.SettingsScreen
import com.dailyprogress.app.ui.settings.TrashScreen
import com.dailyprogress.app.ui.settings.TrashViewModel
import com.dailyprogress.app.ui.sync.SyncScreen
import com.dailyprogress.app.ui.sync.SyncViewModel
import com.dailyprogress.app.ui.workspace.EntryEditorViewModel
import com.dailyprogress.app.ui.workspace.RelatedScreen
import com.dailyprogress.app.ui.workspace.RelatedViewModel
import com.dailyprogress.app.ui.workspace.WorkspaceScreen
import com.dailyprogress.app.ui.workspace.WorkspaceViewModel

private val appTabs = listOf(
    AppTab(Routes.TODAY, "今日", Icons.Filled.Home, "tab-today"),
    AppTab(Routes.PLANS, "计划", Icons.AutoMirrored.Filled.List, "tab-plans"),
    AppTab(Routes.WORKSPACE, "工作区", Icons.Filled.Edit, "tab-workspace"),
    AppTab(Routes.STATS, "统计", Icons.Filled.DateRange, "tab-stats"),
)

@Composable
fun AppShell(container: AppContainer) {
    val navController = rememberNavController()
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    val showTabs = appTabs.any { it.route == route }
    Scaffold(bottomBar = {
        if (showTabs) {
            AppTabBar(selected = route ?: Routes.TODAY, tabs = appTabs, onSelect = { tab ->
                navController.navigate(tab) {
                    popUpTo(Routes.TODAY) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            })
        }
    }) { padding ->
        // 底部标签栏已经给系统导航栏让过位，页面里面不再重复留
        AppNavHost(navController, container, Modifier.padding(padding).consumeWindowInsets(padding))
    }
}

@Composable
fun AppNavHost(navController: NavHostController, container: AppContainer, modifier: Modifier = Modifier) {
    NavHost(navController = navController, startDestination = Routes.TODAY, modifier = modifier) {
        composable(Routes.TODAY) {
            val vm: TodayViewModel = viewModel(factory = viewModelFactory { initializer { container.todayViewModel() } })
            TodayScreen(
                viewModel = vm,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                onNewPlan = { navController.navigate(Routes.PLAN_NEW) { launchSingleTop = true } },
                onOpenGoal = { navController.navigate(Routes.planGoal(it)) { launchSingleTop = true } },
                onDailyReview = { navController.navigate(Routes.aiReviewDay(it)) { launchSingleTop = true } },
                onAskCoach = { navController.navigate(Routes.AI_COACH) { launchSingleTop = true } },
                onConfigureAi = { navController.navigate(Routes.SETTINGS_AI) { launchSingleTop = true } },
            )
        }
        composable(Routes.PLANS) {
            val vm: PlanListViewModel = viewModel(factory = viewModelFactory { initializer { container.planListViewModel() } })
            PlanListScreen(
                viewModel = vm,
                onOpenPlan = { navController.navigate(Routes.planDetail(it)) { launchSingleTop = true } },
                onNewPlan = { navController.navigate(Routes.PLAN_NEW) { launchSingleTop = true } },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
            )
        }
        composable(Routes.PLAN_NEW) {
            val vm: PlanEditorViewModel = viewModel(factory = viewModelFactory { initializer { container.planEditorViewModel(null) } })
            PlanEditorScreen(
                vm, onDone = { navController.popBackStack() },
                onAssist = { navController.navigate(Routes.PLAN_ASSIST) { launchSingleTop = true } },
            )
        }
        composable(Routes.PLAN_ASSIST) {
            val vm: PlanAssistViewModel = viewModel(factory = viewModelFactory { initializer { container.planAssistViewModel() } })
            PlanAssistScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onUsed = { navController.popBackStack() },
                onConfigureAi = { navController.navigate(Routes.SETTINGS_AI) { launchSingleTop = true } },
                onOpenSettings = { navController.navigate(Routes.SETTINGS_AI) { launchSingleTop = true } },
            )
        }
        composable(
            Routes.PLAN_EDIT,
            arguments = listOf(navArgument("planId") { type = NavType.LongType }),
        ) { entry ->
            val planId = entry.arguments?.getLong("planId") ?: 0L
            val vm: PlanEditorViewModel = viewModel(factory = viewModelFactory { initializer { container.planEditorViewModel(planId) } })
            PlanEditorScreen(vm, onDone = { navController.popBackStack() })
        }
        composable(
            Routes.PLAN_DETAIL,
            arguments = listOf(navArgument("planId") { type = NavType.LongType }),
        ) { entry ->
            val planId = requireNotNull(entry.arguments).getLong("planId")
            val vm: PlanDetailViewModel = viewModel(factory = viewModelFactory { initializer { container.planDetailViewModel(planId) } })
            PlanDetailScreen(
                viewModel = vm,
                onEdit = { navController.navigate(Routes.planEdit(planId)) { launchSingleTop = true } },
                onBack = { navController.popBackStack() },
                onDeleted = { navController.popBackStack() },
                onOpenGoal = { navController.navigate(Routes.planGoal(planId)) { launchSingleTop = true } },
            )
        }
        composable(
            Routes.PLAN_GOAL,
            arguments = listOf(navArgument("planId") { type = NavType.LongType }),
        ) { entry ->
            val planId = requireNotNull(entry.arguments).getLong("planId")
            val vm: StageGoalViewModel = viewModel(factory = viewModelFactory { initializer { container.stageGoalViewModel(planId) } })
            StageGoalScreen(vm, onBack = { navController.popBackStack() })
        }
        composable(Routes.STATS) {
            val vm: StatsViewModel = viewModel(factory = viewModelFactory { initializer { container.statsViewModel() } })
            StatsScreen(
                viewModel = vm,
                onOpenPlan = { navController.navigate(Routes.planDetail(it)) { launchSingleTop = true } },
                onNewPlan = { navController.navigate(Routes.PLAN_NEW) { launchSingleTop = true } },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                onWeeklyReview = { navController.navigate(Routes.aiReviewWeek(it)) { launchSingleTop = true } },
                onConfigureAi = { navController.navigate(Routes.SETTINGS_AI) { launchSingleTop = true } },
            )
        }
        composable(Routes.WORKSPACE) {
            val vm: WorkspaceViewModel = viewModel(factory = viewModelFactory { initializer { container.workspaceViewModel() } })
            WorkspaceScreen(
                viewModel = vm,
                onNewEntry = { navController.navigate(Routes.entryEdit()) { launchSingleTop = true } },
                onOpenEntry = { navController.navigate(Routes.entryDetail(it)) { launchSingleTop = true } },
                onOpenArtifact = { navController.navigate(Routes.artifactDetail(it)) { launchSingleTop = true } },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
            )
        }
        composable(Routes.ENTRY_NEW) {
            EntryEditorRoute(null, container, onDone = { navController.popBackStack() })
        }
        composable(
            Routes.ENTRY_EDIT,
            arguments = listOf(navArgument("entryId") { type = NavType.LongType }),
        ) { entry ->
            EntryEditorRoute(requireNotNull(entry.arguments).getLong("entryId"), container, onDone = { navController.popBackStack() })
        }
        composable(
            Routes.ENTRY_DETAIL,
            arguments = listOf(navArgument("entryId") { type = NavType.LongType }),
        ) { entry ->
            val entryId = requireNotNull(entry.arguments).getLong("entryId")
            val vm: EntryDetailViewModel = viewModel(factory = viewModelFactory { initializer { container.entryDetailViewModel(entryId) } })
            EntryDetailScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(Routes.entryEdit(entryId)) { launchSingleTop = true } },
                onOpenEntry = { navController.navigate(Routes.entryDetail(it)) { launchSingleTop = true } },
                onOpenArtifact = { navController.navigate(Routes.artifactDetail(it)) { launchSingleTop = true } },
                onOpenConversation = { navController.navigate(Routes.conversation(it)) { launchSingleTop = true } },
                onFindRelated = { navController.navigate(Routes.entryRelated(entryId)) { launchSingleTop = true } },
                onDiscuss = { navController.navigate(Routes.aiDiscuss(entryId)) { launchSingleTop = true } },
                onOrganize = { type, ids -> navController.navigate(Routes.aiOrganize(entryId, type, ids)) { launchSingleTop = true } },
                onConfigureAi = { navController.navigate(Routes.SETTINGS_AI) { launchSingleTop = true } },
            )
        }
        composable(
            Routes.ENTRY_RELATED,
            arguments = listOf(navArgument("entryId") { type = NavType.LongType }),
        ) { entry ->
            val entryId = requireNotNull(entry.arguments).getLong("entryId")
            val vm: RelatedViewModel = viewModel(factory = viewModelFactory { initializer { container.relatedViewModel(entryId) } })
            RelatedScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenEntry = { navController.navigate(Routes.entryDetail(it)) { launchSingleTop = true } },
                onDiscussTogether = { ids -> navController.navigate(Routes.aiDiscussTogether(entryId, ids)) { launchSingleTop = true } },
                onConfigureAi = { navController.navigate(Routes.SETTINGS_AI) { launchSingleTop = true } },
            )
        }
        composable(
            Routes.ARTIFACT_DETAIL,
            arguments = listOf(navArgument("artifactId") { type = NavType.LongType }),
        ) { entry ->
            val artifactId = requireNotNull(entry.arguments).getLong("artifactId")
            val vm: ArtifactViewModel = viewModel(factory = viewModelFactory { initializer { container.artifactViewModel(artifactId) } })
            ArtifactScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenEntry = { navController.navigate(Routes.entryDetail(it)) { launchSingleTop = true } },
                onEdit = { navController.navigate(Routes.artifactEdit(artifactId)) { launchSingleTop = true } },
            )
        }
        composable(
            Routes.ARTIFACT_EDIT,
            arguments = listOf(navArgument("artifactId") { type = NavType.LongType }),
        ) { entry ->
            val artifactId = requireNotNull(entry.arguments).getLong("artifactId")
            val vm: ArtifactEditorViewModel = viewModel(factory = viewModelFactory { initializer { container.artifactEditorViewModel(artifactId) } })
            ArtifactEditorScreen(vm, onDone = { navController.popBackStack() })
        }
        composable(Routes.TRASH) {
            // 入口在数据页里（任务 10）
            val vm: TrashViewModel = viewModel(factory = viewModelFactory { initializer { container.trashViewModel() } })
            TrashScreen(viewModel = vm, onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { container.settingsViewModel() } })
            SettingsScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenAi = { navController.navigate(Routes.SETTINGS_AI) { launchSingleTop = true } },
                onOpenData = { navController.navigate(Routes.SETTINGS_DATA) { launchSingleTop = true } },
                onOpenAbout = { navController.navigate(Routes.SETTINGS_ABOUT) { launchSingleTop = true } },
            )
        }
        composable(Routes.SETTINGS_AI) {
            val vm: AiSettingsViewModel = viewModel(factory = viewModelFactory { initializer { container.aiSettingsViewModel() } })
            AiSettingsScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenProvider = { navController.navigate(Routes.aiProvider(it)) { launchSingleTop = true } },
            )
        }
        composable(Routes.AI_PROVIDER, arguments = listOf(navArgument("id") { type = NavType.IntType; defaultValue = -1 })) { entry ->
            // 缺省的 -1 是新增
            val id = entry.arguments?.getInt("id")?.takeIf { it >= 0 }?.toLong()
            val vm: ProviderEditorViewModel = viewModel(factory = viewModelFactory { initializer { container.providerEditorViewModel(id) } })
            ProviderEditorScreen(vm, onBack = { navController.popBackStack() }, onDone = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS_DATA) {
            val vm: DataViewModel = viewModel(factory = viewModelFactory { initializer { container.dataViewModel() } })
            DataScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenTrash = { navController.navigate(Routes.TRASH) { launchSingleTop = true } },
                onOpenSync = { navController.navigate(Routes.SETTINGS_SYNC) { launchSingleTop = true } },
            )
        }
        composable(Routes.SETTINGS_SYNC) {
            val vm: SyncViewModel = viewModel(factory = viewModelFactory { initializer { container.syncViewModel() } })
            SyncScreen(viewModel = vm, onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS_ABOUT) {
            AboutScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.CONVERSATIONS) {
            val vm: ChatHistoryViewModel = viewModel(factory = viewModelFactory { initializer { container.chatHistoryViewModel() } })
            ChatHistoryScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpen = { navController.navigate(Routes.conversation(it)) { launchSingleTop = true } },
            )
        }
        composable(Routes.CONVERSATION, arguments = listOf(navArgument("conversationId") { type = NavType.LongType })) { entry ->
            ChatRoute(container, conversationId = entry.arguments?.getLong("conversationId"), start = null, navController)
        }
        composable(Routes.AI_DISCUSS, arguments = listOf(navArgument("entryId") { type = NavType.LongType })) { entry ->
            ChatRoute(container, null, ConversationStart.Discuss(entry.arguments?.getLong("entryId") ?: 0L), navController)
        }
        composable(
            Routes.AI_DISCUSS_TOGETHER,
            arguments = listOf(navArgument("entryId") { type = NavType.LongType }, navArgument("ids") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            val args = requireNotNull(entry.arguments)
            ChatRoute(container, null, ConversationStart.DiscussTogether(args.getLong("entryId"), routeIds(args.getString("ids"))), navController)
        }
        composable(
            Routes.AI_ORGANIZE,
            arguments = listOf(
                navArgument("entryId") { type = NavType.LongType },
                navArgument("type") { type = NavType.StringType; defaultValue = "" },
                navArgument("ids") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val args = requireNotNull(entry.arguments)
            // 类型认不出来当技术笔记
            val type = ArtifactType.entries.firstOrNull { it.name == args.getString("type") } ?: ArtifactType.TECH_NOTE
            ChatRoute(container, null, ConversationStart.Organize(args.getLong("entryId"), type, routeIds(args.getString("ids"))), navController)
        }
        composable(Routes.AI_REVIEW_DAY, arguments = listOf(navArgument("date") { type = NavType.StringType })) { entry ->
            ChatRoute(container, null, ConversationStart.DayReview(LocalDate.parse(requireNotNull(entry.arguments).getString("date"))), navController)
        }
        composable(Routes.AI_REVIEW_WEEK, arguments = listOf(navArgument("monday") { type = NavType.StringType })) { entry ->
            ChatRoute(container, null, ConversationStart.WeekReview(LocalDate.parse(requireNotNull(entry.arguments).getString("monday"))), navController)
        }
        composable(Routes.AI_COACH) {
            ChatRoute(container, null, ConversationStart.Coach, navController)
        }
    }
}

/**
 * 对话页：打开已有的对话（[conversationId]），或者从入口进来（[start]）。两个只有一个不是 null。
 * 对话没了、删掉了，页面自己关掉
 */
@Composable
private fun ChatRoute(container: AppContainer, conversationId: Long?, start: ConversationStart?, navController: NavHostController) {
    val vm: ChatViewModel = viewModel(factory = viewModelFactory { initializer { container.chatViewModel(conversationId, start) } })
    ChatScreen(
        viewModel = vm,
        onBack = { navController.popBackStack() },
        onOpenHistory = { navController.navigate(Routes.CONVERSATIONS) { launchSingleTop = true } },
        onOpenSettings = { navController.navigate(Routes.SETTINGS_AI) { launchSingleTop = true } },
        onDone = { navController.popBackStack() },
    )
}

/** 路由里逗号隔开的记录 id：“1,2,3”是三个，空的、认不出的不要 */
internal fun routeIds(text: String?): List<Long> = text.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }

/** 快速记录和编辑记录是同一个页面：新建时 entryId 是 null */
@Composable
private fun EntryEditorRoute(entryId: Long?, container: AppContainer, onDone: () -> Unit) {
    val vm: EntryEditorViewModel = viewModel(factory = viewModelFactory { initializer { container.entryEditorViewModel(entryId) } })
    EntryEditorScreen(vm, onDone = onDone)
}
