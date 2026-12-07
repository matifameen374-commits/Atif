package com.example.data.cloud

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.local.BackupFrequency
import com.example.data.local.CloudBackupStatus
import com.example.data.repository.RecordingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class BackupScheduler(
    private val context: Context,
    private val repository: RecordingRepository
) {
    companion object {
        private const val TAG_BACKUP = "pak_drive_backup"
        private const val UNIQUE_ONE_TIME = "pak_drive_backup_once"
        private const val UNIQUE_PERIODIC = "pak_drive_backup_periodic"
    }

    private val workManager = WorkManager.getInstance(context)

    fun enqueueRecordingBackup(recordingId: Long, wifiOnly: Boolean) {
        enqueueSelectedBackups(listOf(recordingId), wifiOnly)
    }

    fun enqueueSelectedBackups(recordingIds: List<Long>, wifiOnly: Boolean) {
        if (recordingIds.isEmpty()) return
        CoroutineScope(Dispatchers.IO).launch {
            recordingIds.forEach { id ->
                repository.updateBackupProgress(id, CloudBackupStatus.QUEUED, 0f)
            }
        }
        val constraints = buildConstraints(wifiOnly)
        val req = OneTimeWorkRequestBuilder<DriveBackupWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(DriveBackupWorker.KEY_RECORDING_IDS to recordingIds.toLongArray()))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(TAG_BACKUP)
            .build()
        workManager.enqueueUniqueWork(
            "pak_backup_${System.currentTimeMillis()}",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            req
        )
    }

    fun enqueueAllPending(wifiOnly: Boolean) {
        CoroutineScope(Dispatchers.IO).launch {
            val candidates = repository.getPendingBackupCandidates()
            if (candidates.isEmpty()) return@launch
            candidates.forEach {
                repository.updateBackupProgress(it.id, CloudBackupStatus.QUEUED, 0f)
            }
            val constraints = buildConstraints(wifiOnly)
            val req = OneTimeWorkRequestBuilder<DriveBackupWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag(TAG_BACKUP)
                .build()
            workManager.enqueueUniqueWork(UNIQUE_ONE_TIME, ExistingWorkPolicy.REPLACE, req)
        }
    }

    fun pauseAllBackups() {
        workManager.cancelAllWorkByTag(TAG_BACKUP)
        CoroutineScope(Dispatchers.IO).launch {
            repository.getQueuedOrPaused().forEach { rec ->
                if (rec.backupStatus == CloudBackupStatus.QUEUED || rec.backupStatus == CloudBackupStatus.UPLOADING) {
                    repository.updateBackupProgress(rec.id, CloudBackupStatus.PAUSED, rec.backupProgress)
                }
            }
        }
    }

    fun resumePausedAndRetryFailed(wifiOnly: Boolean) {
        enqueueAllPending(wifiOnly)
    }

    fun syncPeriodicSchedule(enabled: Boolean, frequency: BackupFrequency, wifiOnly: Boolean) {
        if (!enabled || frequency == BackupFrequency.IMMEDIATE) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC)
            return
        }
        val req = PeriodicWorkRequestBuilder<DriveBackupWorker>(
            frequency.intervalHours,
            TimeUnit.HOURS
        )
            .setConstraints(buildConstraints(wifiOnly))
            .addTag(TAG_BACKUP)
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC,
            ExistingPeriodicWorkPolicy.UPDATE,
            req
        )
    }

    private fun buildConstraints(wifiOnly: Boolean): Constraints {
        return Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
    }
}
