package com.example.data.cloud

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.PakCallRecorderApp
import com.example.R
import com.example.data.local.BackupHistoryStatus
import com.example.data.local.CloudBackupStatus
import com.example.data.local.LocalStorageStatus
import com.example.data.local.RecordingEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.io.File

class DriveBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_RECORDING_IDS = "recording_ids"
        private const val CHANNEL_ID = "pak_backup_channel"
        private const val NOTIF_ID = 4201
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as PakCallRecorderApp
        val settings = app.preferencesRepository.settingsFlow.first()

        if (settings.connectedEmail.isNullOrBlank() || !settings.driveScopeGranted) {
            return Result.failure()
        }

        val tokenResult = app.googleAuthManager.acquireAccessTokenSilently()
        val accessToken = tokenResult.getOrElse { err ->
            markPendingFailed(app, err.message ?: "Google Drive re-authorization needed")
            return Result.failure()
        }

        val folderResult = app.driveService.ensureTargetFolders(accessToken)
        val (rootId, recordingsFolderId) = folderResult.getOrElse { err ->
            markPendingFailed(app, err.message ?: "Could not access Google Drive folder")
            return Result.retry()
        }
        app.preferencesRepository.setDriveAuthorized(true, rootId, recordingsFolderId)

        val explicitIds = inputData.getLongArray(KEY_RECORDING_IDS)?.toList().orEmpty()
        val targets: List<RecordingEntity> = if (explicitIds.isNotEmpty()) {
            explicitIds.mapNotNull { app.recordingRepository.getById(it) }
                .filter { it.localStatus == LocalStorageStatus.AVAILABLE }
        } else {
            app.recordingRepository.getPendingBackupCandidates()
        }

        if (targets.isEmpty()) return Result.success()

        runCatching { setForeground(createForegroundInfo("Backing up ${targets.size} recording(s)…")) }

        var anyTransientFailure = false
        for ((index, rec) in targets.withIndex()) {
            if (isStopped) {
                app.recordingRepository.updateBackupProgress(rec.id, CloudBackupStatus.PAUSED, rec.backupProgress)
                app.recordingRepository.logBackupEvent(
                    rec.id, rec.title, BackupHistoryStatus.PAUSED, 0L,
                    message = "Upload paused by user"
                )
                return Result.success()
            }

            // Deduplicate locally first
            val localDup = app.recordingRepository.findBackedUpDuplicate(rec.sha256Checksum)
            if (localDup != null && localDup.driveFileId != null) {
                app.recordingRepository.markBackedUp(
                    rec.id,
                    localDup.driveFileId,
                    localDup.driveWebLink,
                    System.currentTimeMillis()
                )
                app.recordingRepository.logBackupEvent(
                    rec.id, rec.title, BackupHistoryStatus.SUCCESS, 0L,
                    driveFileId = localDup.driveFileId,
                    webLink = localDup.driveWebLink,
                    message = "Skipped duplicate upload (matching SHA-256 already on Drive)"
                )
                continue
            }

            val encFile = File(rec.encryptedFilePath)
            if (!encFile.exists()) {
                app.recordingRepository.updateBackupProgress(
                    rec.id, CloudBackupStatus.FAILED, 0f, "Encrypted local file not found"
                )
                continue
            }

            runCatching {
                setForeground(createForegroundInfo("Uploading ${index + 1}/${targets.size}: ${rec.title}"))
            }

            app.recordingRepository.updateBackupProgress(rec.id, CloudBackupStatus.UPLOADING, 0.02f)
            app.recordingRepository.logBackupEvent(
                rec.id, rec.title, BackupHistoryStatus.STARTED, 0L,
                message = "Started upload to Pak Call Recorder / Recordings"
            )

            var tempPlain: File? = null
            try {
                tempPlain = app.cryptoManager.decryptToTempFile(encFile, ".m4a")
                var lastReported = 0f
                val uploadRes = app.driveService.uploadRecording(
                    accessToken = accessToken,
                    recordingsFolderId = recordingsFolderId,
                    recording = rec,
                    plainAudioFile = tempPlain
                ) { progress ->
                    if (progress - lastReported >= 0.08f || progress >= 0.99f) {
                        lastReported = progress
                        kotlinx.coroutines.runBlocking {
                            app.recordingRepository.updateBackupProgress(
                                rec.id, CloudBackupStatus.UPLOADING, progress
                            )
                        }
                    }
                }

                uploadRes.onSuccess { uploaded ->
                    val now = System.currentTimeMillis()
                    app.recordingRepository.markBackedUp(
                        rec.id,
                        uploaded.fileId,
                        uploaded.webViewLink,
                        now
                    )
                    app.recordingRepository.logBackupEvent(
                        rec.id,
                        rec.title,
                        BackupHistoryStatus.SUCCESS,
                        if (uploaded.deduplicated) 0L else rec.fileSizeBytes,
                        driveFileId = uploaded.fileId,
                        webLink = uploaded.webViewLink,
                        message = if (uploaded.deduplicated) {
                            "Matched existing file in Drive folder"
                        } else {
                            "Uploaded to Pak Call Recorder / Recordings"
                        }
                    )
                }.onFailure { err ->
                    anyTransientFailure = true
                    app.recordingRepository.updateBackupProgress(
                        rec.id,
                        CloudBackupStatus.FAILED,
                        0f,
                        err.message ?: "Upload failed"
                    )
                    app.recordingRepository.logBackupEvent(
                        rec.id, rec.title, BackupHistoryStatus.FAILED, 0L,
                        message = err.message ?: "Upload failed"
                    )
                }
            } catch (_: CancellationException) {
                app.recordingRepository.updateBackupProgress(rec.id, CloudBackupStatus.PAUSED, rec.backupProgress)
                app.recordingRepository.logBackupEvent(
                    rec.id, rec.title, BackupHistoryStatus.PAUSED, 0L,
                    message = "Upload paused"
                )
                return Result.success()
            } catch (t: Throwable) {
                anyTransientFailure = true
                app.recordingRepository.updateBackupProgress(
                    rec.id, CloudBackupStatus.FAILED, 0f, t.message ?: "Decryption/upload error"
                )
            } finally {
                tempPlain?.delete()
            }
        }

        return if (anyTransientFailure) Result.retry() else Result.success()
    }

    private suspend fun markPendingFailed(app: PakCallRecorderApp, reason: String) {
        val ids = inputData.getLongArray(KEY_RECORDING_IDS)?.toList().orEmpty()
        val list = if (ids.isNotEmpty()) {
            ids.mapNotNull { app.recordingRepository.getById(it) }
        } else {
            app.recordingRepository.getQueuedOrPaused()
        }
        list.forEach { rec ->
            app.recordingRepository.updateBackupProgress(rec.id, CloudBackupStatus.FAILED, 0f, reason)
        }
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        ensureChannel()
        val notif: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Pak Call Recorder Backup")
            .setContentText(text)
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notif)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.channel_backup_name),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }
}
