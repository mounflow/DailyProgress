package com.dailyprogress.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dailyprogress.app.data.db.entity.SyncTombstoneEntity

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_tombstone ORDER BY key") suspend fun all(): List<SyncTombstoneEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(tombstone: SyncTombstoneEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(tombstones: List<SyncTombstoneEntity>)
    @Query("DELETE FROM sync_tombstone WHERE key = :key") suspend fun delete(key: String)
    @Query("DELETE FROM sync_tombstone") suspend fun deleteAll()
}
