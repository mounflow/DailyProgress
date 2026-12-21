package com.dailyprogress.app

import android.app.Application
import androidx.room.Room
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.prefs.AppSettingsRepositoryImpl
import com.dailyprogress.app.data.prefs.AppSettingsStore
import com.dailyprogress.app.di.AppContainer

class DailyProgressApp : Application() {
    val container: AppContainer by lazy {
        AppContainer(
            Room.databaseBuilder(this, AppDatabase::class.java, "daily-progress.db").build(),
            settings = AppSettingsRepositoryImpl(AppSettingsStore.get(this)),
        )
    }

    override fun onCreate() {
        super.onCreate()
        container.purgeTrashOnStart()
    }
}
