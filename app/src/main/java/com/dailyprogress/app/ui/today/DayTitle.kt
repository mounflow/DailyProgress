package com.dailyprogress.app.ui.today

/**
 * 把 [com.dailyprogress.app.domain.stats.Formatting.dayTitle] 的结果拆成顶栏的两行：
 * “今天 · 12月19日 周六” → (“今天” to “12月19日 周六”)；“12月18日 周五” → (“12月18日” to “周五”)。
 * 拆不开时整句当第一行，第二行是 null。
 */
internal fun splitDayTitle(title: String): Pair<String, String?> {
    val dot = title.indexOf(" · ")
    if (dot >= 0) return title.substring(0, dot) to title.substring(dot + 3)
    val space = title.indexOf(' ')
    return if (space in 1 until title.lastIndex) title.substring(0, space) to title.substring(space + 1) else title to null
}
