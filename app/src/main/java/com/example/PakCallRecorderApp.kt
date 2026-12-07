package com.example

import android.app.Application
import com.example.data.cloud.BackupScheduler
import com.example.data.cloud.GoogleAuthManager
import com.example.data.cloud.GoogleDriveService
import com.example.data.crypto.AudioCryptoManager
import com.example.data.local.PakCallDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repository.RecordingRepository

class PakCallRecorderApp : Application() {
    val database by lazy { PakCallDatabase.getInstance(this) }
    val cryptoManager by lazy { AudioCryptoManager(this) }
    val preferencesRepository by lazy { AppPreferencesRepository(this) }
    val recordingRepository by lazy { RecordingRepository(this, database, cryptoManager) }
    val googleAuthManager by lazy { GoogleAuthManager(this, preferencesRepository) }
    val driveService by lazy { GoogleDriveService() }
    val backupScheduler by lazy { BackupScheduler(this, recordingRepository) }
}
