package com.dailyprogress.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * 设置文件（DataStore）。同一个文件同一时间只能有一个实例：
 * 应用里只有 [get] 给的那一个；测试用 [create] 指定一个临时文件。
 * 文件坏了（读到一半、格式不对）就当成空的重新开始：里面只有草稿，丢了不算大事。
 */
object AppSettingsStore {
    private var appStore: DataStore<Preferences>? = null

    /** 应用里的那一个：第一次调用时建，以后都是它 */
    @Synchronized
    fun get(context: Context): DataStore<Preferences> = appStore ?: create(
        CoroutineScope(Dispatchers.IO + SupervisorJob()),
        context.applicationContext.preferencesDataStoreFile("settings"),
    ).also { appStore = it }

    fun create(scope: CoroutineScope, file: File): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = scope,
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { file },
    )
}
