package com.dailyprogress.app.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.dailyprogress.app.ui.placeholder.PlaceholderScreen
import com.dailyprogress.app.ui.stats.StatsScreen
import com.dailyprogress.app.ui.stats.StatsViewModel
import com.dailyprogress.app.ui.plans.PlanDetailScreen
import com.dailyprogress.app.ui.plans.PlanDetailViewModel
import com.dailyprogress.app.ui.plans.PlanEditorScreen
import com.dailyprogress.app.ui.plans.PlanEditorViewModel
import com.dailyprogress.app.ui.plans.PlanListScreen
import com.dailyprogress.app.ui.plans.PlanListViewModel
import com.dailyprogress.app.ui.plans.StageGoalScreen
import com.dailyprogress.app.ui.plans.StageGoalViewModel
import com.dailyprogress.app.ui.today.TodayScreen
import com.dailyprogress.app.ui.today.TodayViewModel

private data class Tab(val route: String, val label: String, val icon: ImageVector, val tag: String)

private val tabs = listOf(
    Tab(Routes.TODAY, "今日", Icons.Filled.Home, "tab-today"),
    Tab(Routes.PLANS, "计划", Icons.AutoMirrored.Filled.List, "tab-plans"),
    Tab(Routes.WORKSPACE, "工作区", Icons.Filled.Edit, "tab-workspace"),
    Tab(Routes.STATS, "统计", Icons.Filled.DateRange, "tab-stats"),
)

@Composable
fun AppShell(container: AppContainer) {
    val navController = rememberNavController()
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    val showTabs = tabs.any { it.route == route }
    Scaffold(bottomBar = {
        if (showTabs) {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(Routes.TODAY) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag(tab.tag),
                    )
                }
            }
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
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onNewPlan = { navController.navigate(Routes.PLAN_NEW) },
                onOpenGoal = { navController.navigate(Routes.planGoal(it)) },
            )
        }
        composable(Routes.PLANS) {
            val vm: PlanListViewModel = viewModel(factory = viewModelFactory { initializer { container.planListViewModel() } })
            PlanListScreen(
                viewModel = vm,
                onOpenPlan = { navController.navigate(Routes.planDetail(it)) },
                onNewPlan = { navController.navigate(Routes.PLAN_NEW) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.PLAN_NEW) {
            val vm: PlanEditorViewModel = viewModel(factory = viewModelFactory { initializer { container.planEditorViewModel(null) } })
            PlanEditorScreen(vm, onDone = { navController.popBackStack() })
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
                onEdit = { navController.navigate(Routes.planEdit(planId)) },
                onBack = { navController.popBackStack() },
                onDeleted = { navController.popBackStack() },
                onOpenGoal = { navController.navigate(Routes.planGoal(planId)) },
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
                onOpenPlan = { navController.navigate(Routes.planDetail(it)) },
                onNewPlan = { navController.navigate(Routes.PLAN_NEW) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.WORKSPACE) {
            // 计划（二）换成工作区页面
            PlaceholderScreen(
                title = "工作区", text = "记录与成果将在后续版本提供。", tag = "page-workspace",
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.SETTINGS) {
            // 计划（三）换成设置页面
            PlaceholderScreen(
                title = "设置", text = "AI 服务、数据与关于将在后续版本提供。", tag = "page-settings",
                onBack = { navController.popBackStack() },
            )
        }
    }
}
