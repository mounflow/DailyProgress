package com.dailyprogress.app.testutil

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.dailyprogress.app.data.prefs.AppSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File

/** 一个落在本进程临时目录里的 DataStore（Robolectric 下可用）。用完调 close() 停掉它的作用域 */
class TestDataStore(val store: DataStore<Preferences>, val file: File, private val scope: CoroutineScope) {
    fun close() {
        scope.cancel()
        file.delete()
    }
}

/** [file] 可以先准备好（比如写坏），再在上面建仓库 */
fun testDataStore(file: File = File.createTempFile("settings", ".preferences_pb")): TestDataStore {
    val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    return TestDataStore(AppSettingsStore.create(scope, file), file, scope)
}
