package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val contactName: String?,
    val phoneNumber: String?,
    val callType: CallType,
    val captureSourceLabel: String,
    val startedAtMillis: Long,
    val durationMillis: Long,
    val fileSizeBytes: Long,
    val encryptedFilePath: String,
    val mimeType: String = "audio/mp4",
    val sha256Checksum: String,
    val isEncrypted: Boolean = true,
    val localStatus: LocalStorageStatus = LocalStorageStatus.AVAILABLE,
    val backupStatus: CloudBackupStatus = CloudBackupStatus.NOT_BACKED_UP,
    val backupProgress: Float = 0f,
    val driveFileId: String? = null,
    val driveWebLink: String? = null,
    val lastBackupError: String? = null,
    val backedUpAtMillis: Long? = null
)
