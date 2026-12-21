package com.dailyprogress.app.model

import kotlinx.serialization.Serializable

/** 快速记录页没写完的内容：整个应用只有一份草稿，存在设置文件里（JSON） */
@Serializable
data class EntryDraft(
    val title: String = "",
    val content: String = "",
    val category: String? = null,
    val tags: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = title.isEmpty() && content.isEmpty() && category == null && tags.isEmpty()
}
