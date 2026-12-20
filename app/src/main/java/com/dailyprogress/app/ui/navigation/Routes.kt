package com.dailyprogress.app.ui.navigation

object Routes {
    const val TODAY = "today"
    const val PLANS = "plans"
    const val PLAN_NEW = "plans/edit"
    const val PLAN_EDIT = "plans/edit/{planId}"          // 参数 planId: Long
    const val PLAN_DETAIL = "plans/detail/{planId}"      // 参数 planId: Long
    const val PLAN_GOAL = "plans/goal/{planId}"          // 阶段目标页；参数 planId: Long
    const val STATS = "stats"
    const val WORKSPACE = "workspace"
    const val SETTINGS = "settings"

    fun planDetail(planId: Long): String = "plans/detail/$planId"
    fun planEdit(planId: Long): String = "plans/edit/$planId"
    fun planGoal(planId: Long): String = "plans/goal/$planId"
}
