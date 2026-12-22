package com.dailyprogress.app.testutil

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.ai.AiService
import com.dailyprogress.app.data.prefs.AppSettingsRepositoryImpl
import com.dailyprogress.app.data.security.KeyProvider
import com.dailyprogress.app.di.AppContainer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.time.Clock
import java.util.concurrent.Executor

/**
 * 内存数据库 + 落在临时文件上的设置 + 注入的时钟。Room 的查询和事务都在调用线程直接执行，测试里好断言。
 * 用完调 close()：停掉设置文件的写入协程、删掉临时文件。
 */
fun createTestContainer(
    clock: Clock,
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    keyProvider: KeyProvider = fixedKey(),
    aiService: AiService = FakeAiService(),
): AppContainer {
    val direct = Executor { it.run() }
    val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(direct)
        .setTransactionExecutor(direct)
        .build()
    val store = testDataStore()
    return AppContainer(db, clock, dispatcher, settingsStore = store.store, keyProvider = keyProvider, aiService = aiService, release = store::close)
}
