package com.example.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import com.example.data.crypto.AudioCryptoManager
import com.example.data.local.BackupHistoryDao
import com.example.data.local.BackupHistoryEntity
import com.example.data.local.BackupHistoryStatus
import com.example.data.local.CallType
import com.example.data.local.CloudBackupStatus
import com.example.data.local.LocalStorageStatus
import com.example.data.local.PakCallDatabase
import com.example.data.local.RecordingDao
import com.example.data.local.RecordingEntity
import com.example.data.local.RetentionPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class RecordingRepository(
    private val context: Context,
    private val database: PakCallDatabase,
    private val cryptoManager: AudioCryptoManager
) {
    private val recordingDao: RecordingDao = database.recordingDao()
    private val backupHistoryDao: BackupHistoryDao = database.backupHistoryDao()

    val allRecordings: Flow<List<RecordingEntity>> = recordingDao.observeAll()
    val backupHistory: Flow<List<BackupHistoryEntity>> = backupHistoryDao.observeRecent()
    val lastBackupMillis: Flow<Long?> = recordingDao.observeLastBackupMillis()

    suspend fun getById(id: Long): RecordingEntity? = recordingDao.getById(id)

    suspend fun findBackedUpDuplicate(sha256: String): RecordingEntity? =
        recordingDao.findBackedUpByChecksum(sha256)

    suspend fun getPendingBackupCandidates(): List<RecordingEntity> =
        recordingDao.getPendingBackupCandidates()

    suspend fun getQueuedOrPaused(): List<RecordingEntity> =
        recordingDao.getQueuedOrPaused()

    suspend fun saveCapturedAudio(
        plainAudioFile: File,
        callType: CallType,
        captureSourceLabel: String,
        phoneNumber: String?,
        startedAtMillis: Long,
        durationMillis: Long,
        customTitle: String? = null
    ): RecordingEntity = withContext(Dispatchers.IO) {
        val contactName = resolveContactName(phoneNumber)
        val encFileName = "rec_${startedAtMillis}_${UUID.randomUUID().toString().take(8)}.pakenc"
        val encResult = cryptoManager.encryptStreamFramed(
            plainAudioFile.inputStream(),
            File(cryptoManager.recordingsDir, encFileName)
        )
        // Securely remove unencrypted temporary capture file immediately
        plainAudioFile.delete()

        val title = customTitle ?: buildDefaultTitle(callType, contactName, phoneNumber)
        val entity = RecordingEntity(
            title = title,
            contactName = contactName,
            phoneNumber = phoneNumber,
            callType = callType,
            captureSourceLabel = captureSourceLabel,
            startedAtMillis = startedAtMillis,
            durationMillis = durationMillis,
            fileSizeBytes = encResult.plainByteCount,
            encryptedFilePath = encResult.encryptedFile.absolutePath,
            mimeType = "audio/mp4",
            sha256Checksum = encResult.sha256Hex,
            isEncrypted = true,
            localStatus = LocalStorageStatus.AVAILABLE,
            backupStatus = CloudBackupStatus.NOT_BACKED_UP
        )
        val insertedId = recordingDao.insert(entity)
        entity.copy(id = insertedId)
    }

    suspend fun importAudioUri(
        uri: Uri,
        callType: CallType = CallType.IMPORTED_AUDIO
    ): Result<RecordingEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "audio/mp4"
            val displayName = queryDisplayName(uri) ?: "Imported Audio"
            val ext = when {
                mimeType.contains("ogg") -> ".ogg"
                mimeType.contains("opus") -> ".opus"
                mimeType.contains("wav") -> ".wav"
                mimeType.contains("mpeg") -> ".mp3"
                else -> ".m4a"
            }
            val tempImport = File.createTempFile("pak_import_", ext, cryptoManager.exportsCacheDir)
            resolver.openInputStream(uri)?.use { input ->
                tempImport.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot open selected audio file")

            require(tempImport.length() > 0L) { "Selected audio file is empty" }

            val durationMs = extractDurationMillis(tempImport)
            val now = System.currentTimeMillis()
            val encFileName = "imp_${now}_${UUID.randomUUID().toString().take(8)}.pakenc"
            val encResult = cryptoManager.encryptStreamFramed(
                tempImport.inputStream(),
                File(cryptoManager.recordingsDir, encFileName)
            )
            tempImport.delete()

            val cleanTitle = displayName.substringBeforeLast('.').ifBlank { "Imported Audio" }
            val entity = RecordingEntity(
                title = cleanTitle,
                contactName = null,
                phoneNumber = null,
                callType = callType,
                captureSourceLabel = "USER_IMPORTED",
                startedAtMillis = now,
                durationMillis = durationMs,
                fileSizeBytes = encResult.plainByteCount,
                encryptedFilePath = encResult.encryptedFile.absolutePath,
                mimeType = mimeType,
                sha256Checksum = encResult.sha256Hex,
                isEncrypted = true,
                localStatus = LocalStorageStatus.AVAILABLE,
                backupStatus = CloudBackupStatus.NOT_BACKED_UP
            )
            val id = recordingDao.insert(entity)
            entity.copy(id = id)
        }
    }

    suspend fun renameRecording(id: Long, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            recordingDao.rename(id, trimmed)
        }
    }

    suspend fun deleteLocalRecording(recording: RecordingEntity, removeDatabaseRowIfNoCloud: Boolean = true) {
        withContext(Dispatchers.IO) {
            if (recording.encryptedFilePath.isNotBlank()) {
                File(recording.encryptedFilePath).delete()
            }
            if (recording.driveFileId != null && !removeDatabaseRowIfNoCloud) {
                recordingDao.updateLocalState(
                    id = recording.id,
                    localStatus = LocalStorageStatus.DELETED_LOCAL,
                    filePath = "",
                    fileSize = recording.fileSizeBytes
                )
            } else {
                recordingDao.deleteById(recording.id)
            }
        }
    }

    suspend fun deletePermanent(recording: RecordingEntity) {
        withContext(Dispatchers.IO) {
            if (recording.encryptedFilePath.isNotBlank()) {
                File(recording.encryptedFilePath).delete()
            }
            recordingDao.deleteById(recording.id)
        }
    }

    suspend fun clearCloudReference(recording: RecordingEntity) {
        recordingDao.clearCloudMetadata(recording.id)
        logBackupEvent(
            recordingId = recording.id,
            title = recording.title,
            status = BackupHistoryStatus.CLOUD_DELETED,
            bytes = 0L,
            driveFileId = recording.driveFileId,
            webLink = null,
            message = "Deleted cloud copy from Google Drive after user confirmation"
        )
    }

    suspend fun updateBackupProgress(
        recordingId: Long,
        status: CloudBackupStatus,
        progress: Float,
        error: String? = null
    ) {
        recordingDao.updateBackupProgress(recordingId, status, progress, error)
    }

    suspend fun markBackedUp(
        recordingId: Long,
        driveFileId: String,
        webLink: String?,
        backedUpAt: Long
    ) {
        recordingDao.markBackedUp(recordingId, driveFileId, webLink, backedUpAt)
    }

    suspend fun updateLocalRestoredFile(
        recordingId: Long,
        encryptedFile: File,
        plainSizeBytes: Long
    ) {
        recordingDao.updateLocalState(
            id = recordingId,
            localStatus = LocalStorageStatus.AVAILABLE,
            filePath = encryptedFile.absolutePath,
            fileSize = plainSizeBytes
        )
    }

    suspend fun logBackupEvent(
        recordingId: Long,
        title: String,
        status: BackupHistoryStatus,
        bytes: Long,
        driveFileId: String? = null,
        webLink: String? = null,
        message: String
    ) {
        backupHistoryDao.insert(
            BackupHistoryEntity(
                recordingId = recordingId,
                recordingTitle = title,
                status = status,
                timestampMillis = System.currentTimeMillis(),
                bytesTransferred = bytes,
                driveFileId = driveFileId,
                driveWebLink = webLink,
                message = message
            )
        )
    }

    suspend fun applyRetentionPolicy(policy: RetentionPolicy): Int = withContext(Dispatchers.IO) {
        if (policy == RetentionPolicy.FOREVER || policy.days <= 0) return@withContext 0
        val cutoff = System.currentTimeMillis() - policy.days.toLong() * 24L * 60L * 60L * 1000L
        val oldItems = recordingDao.getOlderThan(cutoff)
        var removed = 0
        oldItems.forEach { rec ->
            if (rec.driveFileId != null) {
                deleteLocalRecording(rec, removeDatabaseRowIfNoCloud = false)
            } else {
                deletePermanent(rec)
            }
            removed++
        }
        removed
    }

    fun resolveContactName(phoneNumber: String?): String? {
        if (phoneNumber.isNullOrBlank()) return null
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null

        return runCatching {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun extractDurationMillis(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun buildDefaultTitle(callType: CallType, contactName: String?, phoneNumber: String?): String {
        val label = contactName ?: phoneNumber?.takeIf { it.isNotBlank() }
        return when {
            label != null -> "${callType.displayLabel} • $label"
            else -> callType.displayLabel
        }
    }
}
