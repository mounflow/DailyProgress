package com.dailyprogress.app.data.export

import com.dailyprogress.app.domain.repository.BackupFormat
import com.dailyprogress.app.model.BackupData
import kotlinx.serialization.json.Json

/** 备份文件的编和解（架构 §11）。写出来是缩进过的，人能看；读的时候跳过不认得的字段 */
object BackupCodec : BackupFormat {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    override fun encode(data: BackupData): String = json.encodeToString(BackupData.serializer(), data)

    /** 不是 JSON、不是这个格式、必填的字段不全：都是 null */
    override fun decode(text: String): BackupData? = runCatching { json.decodeFromString(BackupData.serializer(), text) }.getOrNull()
}
