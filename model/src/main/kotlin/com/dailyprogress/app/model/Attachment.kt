package com.dailyprogress.app.model

import kotlinx.serialization.Serializable

/**
 * 一条消息附带过的一份资料，存在 ai_message.attachments 里（JSON 数组）。
 * 三种：entry（记录）用 id、title、chars、truncated、note；dayStats 用 date；periodStats 用 from、to。
 */
@Serializable
data class Attachment(
    val type: String,
    val id: Long? = null,
    val title: String? = null,
    val chars: Int? = null,
    val truncated: Boolean? = null,
    val note: String? = null,
    val date: String? = null,
    val from: String? = null,
    val to: String? = null,
)
