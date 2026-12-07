package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "backup_history")
data class BackupHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val recordingId: Long,
    val recordingTitle: String,
    val status: BackupHistoryStatus,
    val timestampMillis: Long,
    val bytesTransferred: Long,
    val driveFileId: String? = null,
    val driveWebLink: String? = null,
    val message: String
)
