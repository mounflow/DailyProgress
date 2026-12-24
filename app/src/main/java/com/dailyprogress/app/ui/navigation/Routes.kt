package com.dailyprogress.app.ui.navigation

import com.dailyprogress.app.domain.model.ArtifactType
import java.time.LocalDate

object Routes {
    const val TODAY = "today"
    const val PLANS = "plans"
    const val PLAN_NEW = "plans/edit"
    const val PLAN_ASSIST = "plans/assist"                // AI 帮我制定
    const val PLAN_EDIT = "plans/edit/{planId}"          // 参数 planId: Long
    const val PLAN_DETAIL = "plans/detail/{planId}"      // 参数 planId: Long
    const val PLAN_GOAL = "plans/goal/{planId}"          // 阶段目标页；参数 planId: Long
    const val STATS = "stats"
    const val WORKSPACE = "workspace"
    const val ENTRY_NEW = "workspace/edit"                  // 快速记录
    const val ENTRY_EDIT = "workspace/edit/{entryId}"      // 编辑记录；参数 entryId: Long
    const val ENTRY_DETAIL = "workspace/entry/{entryId}"   // 记录详情；参数 entryId: Long
    const val ENTRY_RELATED = "workspace/related/{entryId}" // 找相关记录；参数 entryId: Long
    const val ARTIFACT_DETAIL = "workspace/artifact/{artifactId}" // 成果详情；参数 artifactId: Long
    const val ARTIFACT_EDIT = "workspace/artifact/{artifactId}/edit" // 编辑成果；参数 artifactId: Long
    const val TRASH = "settings/recycle-bin"              // 回收站
    const val SETTINGS = "settings"
    const val SETTINGS_DATA = "settings/data"              // 数据：导出、导入、回收站
    const val SETTINGS_SYNC = "settings/sync"              // 手机间同步：同一 Wi-Fi 下合并数据
    const val SETTINGS_AI = "settings/ai"                  // AI 服务：当前模型、服务商、关键词开关
    const val AI_PROVIDER = "settings/ai/provider?id={id}" // 编辑服务商；id 缺省 -1 表示新增
    const val SETTINGS_ABOUT = "settings/about"
    const val CONVERSATION = "conversation/{conversationId}"                  // 对话页；参数 conversationId: Long
    const val CONVERSATIONS = "conversations"                                  // 历史对话
    const val AI_DISCUSS = "ai/discuss/{entryId}"                              // 从入口进的对话页
    const val AI_DISCUSS_TOGETHER = "ai/discuss-together/{entryId}?ids={ids}"  // ids：逗号隔开的 id；没有就是空
    const val AI_ORGANIZE = "ai/organize/{entryId}?type={type}&ids={ids}"      // type：ArtifactType 的 name
    const val AI_REVIEW_DAY = "ai/review-day/{date}"                           // date：yyyy-MM-dd
    const val AI_REVIEW_WEEK = "ai/review-week/{monday}"                       // monday：这一周的周一
    const val AI_COACH = "ai/coach"

    fun planDetail(planId: Long): String = "plans/detail/$planId"
    fun planEdit(planId: Long): String = "plans/edit/$planId"
    fun planGoal(planId: Long): String = "plans/goal/$planId"
    fun entryEdit(entryId: Long? = null): String = if (entryId == null) ENTRY_NEW else "workspace/edit/$entryId"
    fun entryDetail(entryId: Long): String = "workspace/entry/$entryId"
    fun entryRelated(entryId: Long): String = "workspace/related/$entryId"
    fun artifactDetail(artifactId: Long): String = "workspace/artifact/$artifactId"
    fun artifactEdit(artifactId: Long): String = "workspace/artifact/$artifactId/edit"
    fun aiProvider(id: Long? = null): String = "settings/ai/provider?id=${id ?: -1}"
    fun conversation(id: Long): String = "conversation/$id"
    fun aiDiscuss(entryId: Long): String = "ai/discuss/$entryId"
    fun aiDiscussTogether(entryId: Long, ids: List<Long>): String = "ai/discuss-together/$entryId?ids=${ids.joinToString(",")}"
    fun aiOrganize(entryId: Long, type: ArtifactType, ids: List<Long>): String = "ai/organize/$entryId?type=${type.name}&ids=${ids.joinToString(",")}"
    fun aiReviewDay(date: LocalDate): String = "ai/review-day/$date"
    fun aiReviewWeek(monday: LocalDate): String = "ai/review-week/$monday"
}
