package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BackupHistoryDao {
    @Query("SELECT * FROM backup_history ORDER BY timestampMillis DESC LIMIT 100")
    fun observeRecent(): Flow<List<BackupHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: BackupHistoryEntity): Long

    @Query("DELETE FROM backup_history")
    suspend fun clearAll()
}
