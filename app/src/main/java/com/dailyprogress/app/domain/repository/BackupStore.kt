package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.model.BackupData

/** 全部数据的读和整体替换。实现在数据层 */
interface BackupStore {
    /** 把八张用户表都读出来（含回收站里的记录和成果） */
    suspend fun readAll(): BackupData

    /** 用这份备份换掉现在的全部数据：一个事务，中途出错就全部退回原来的样子 */
    suspend fun replaceAll(data: BackupData)
}

/** 备份文件的编和解。解不出来（不是这个格式的文件）返回 null */
interface BackupFormat {
    fun encode(data: BackupData): String
    fun decode(text: String): BackupData?
}
