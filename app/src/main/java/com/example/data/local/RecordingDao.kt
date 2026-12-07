package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY startedAtMillis DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun getById(id: Long): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE sha256Checksum = :sha256 AND driveFileId IS NOT NULL LIMIT 1")
    suspend fun findBackedUpByChecksum(sha256: String): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE backupStatus IN ('NOT_BACKED_UP', 'QUEUED', 'FAILED', 'PAUSED') AND localStatus = 'AVAILABLE'")
    suspend fun getPendingBackupCandidates(): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE backupStatus IN ('QUEUED', 'UPLOADING', 'PAUSED') AND localStatus = 'AVAILABLE'")
    suspend fun getQueuedOrPaused(): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE startedAtMillis < :cutoffMillis AND localStatus = 'AVAILABLE'")
    suspend fun getOlderThan(cutoffMillis: Long): List<RecordingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RecordingEntity): Long

    @Update
    suspend fun update(entity: RecordingEntity)

    @Query("UPDATE recordings SET title = :newTitle WHERE id = :id")
    suspend fun rename(id: Long, newTitle: String)

    @Query("UPDATE recordings SET backupStatus = :status, backupProgress = :progress, lastBackupError = :error WHERE id = :id")
    suspend fun updateBackupProgress(
        id: Long,
        status: CloudBackupStatus,
        progress: Float,
        error: String?
    )

    @Query("UPDATE recordings SET backupStatus = 'BACKED_UP', backupProgress = 1.0, driveFileId = :driveFileId, driveWebLink = :webLink, backedUpAtMillis = :backedUpAt, lastBackupError = NULL WHERE id = :id")
    suspend fun markBackedUp(
        id: Long,
        driveFileId: String,
        webLink: String?,
        backedUpAt: Long
    )

    @Query("UPDATE recordings SET backupStatus = 'NOT_BACKED_UP', backupProgress = 0.0, driveFileId = NULL, driveWebLink = NULL, backedUpAtMillis = NULL, lastBackupError = NULL WHERE id = :id")
    suspend fun clearCloudMetadata(id: Long)

    @Query("UPDATE recordings SET localStatus = :localStatus, encryptedFilePath = :filePath, fileSizeBytes = :fileSize WHERE id = :id")
    suspend fun updateLocalState(
        id: Long,
        localStatus: LocalStorageStatus,
        filePath: String,
        fileSize: Long
    )

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT MAX(backedUpAtMillis) FROM recordings")
    fun observeLastBackupMillis(): Flow<Long?>
}
