package com.dailyprogress.app.testutil

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.di.AppContainer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.time.Clock
import java.util.concurrent.Executor

/** 内存数据库 + 注入的时钟。Room 的查询和事务都在调用线程直接执行，测试里好断言。 */
fun createTestContainer(clock: Clock, dispatcher: CoroutineDispatcher = Dispatchers.Unconfined): AppContainer {
    val direct = Executor { it.run() }
    val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(direct)
        .setTransactionExecutor(direct)
        .build()
    return AppContainer(db, clock, dispatcher)
}
