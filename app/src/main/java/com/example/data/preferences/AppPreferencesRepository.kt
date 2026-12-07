package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.AudioQualityPreset
import com.example.data.local.BackupFrequency
import com.example.data.local.RetentionPolicy
import com.example.data.local.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pak_call_recorder_prefs")

data class AppSettings(
    val autoRecordEnabled: Boolean = false,
    val simRecordingEnabled: Boolean = true,
    val autoBackupEnabled: Boolean = false,
    val wifiOnlyBackup: Boolean = true,
    val mobileDataBackup: Boolean = false,
    val backupFrequency: BackupFrequency = BackupFrequency.IMMEDIATE,
    val audioQuality: AudioQualityPreset = AudioQualityPreset.HIGH,
    val retentionPolicy: RetentionPolicy = RetentionPolicy.FOREVER,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val consentAccepted: Boolean = false,
    val consentAcceptedAtMillis: Long = 0L,
    val emailLinkNotificationEnabled: Boolean = false,
    val connectedEmail: String? = null,
    val connectedDisplayName: String? = null,
    val driveScopeGranted: Boolean = false,
    val rootDriveFolderId: String? = null,
    val recordingsDriveFolderId: String? = null,
    val recordingServiceStatus: String = "Idle",
    val lastRecordingError: String? = null
)

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val AUTO_RECORD = booleanPreferencesKey("auto_record_enabled")
        val SIM_RECORDING = booleanPreferencesKey("sim_recording_enabled")
        val AUTO_BACKUP = booleanPreferencesKey("auto_backup_enabled")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_backup")
        val MOBILE_DATA = booleanPreferencesKey("mobile_data_backup")
        val BACKUP_FREQ = stringPreferencesKey("backup_frequency")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val RETENTION_POLICY = stringPreferencesKey("retention_policy")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CONSENT_ACCEPTED = booleanPreferencesKey("consent_accepted")
        val CONSENT_AT = longPreferencesKey("consent_accepted_at")
        val EMAIL_LINK_NOTIF = booleanPreferencesKey("email_link_notification")
        val CONNECTED_EMAIL = stringPreferencesKey("connected_email")
        val CONNECTED_NAME = stringPreferencesKey("connected_name")
        val DRIVE_GRANTED = booleanPreferencesKey("drive_scope_granted")
        val ROOT_FOLDER_ID = stringPreferencesKey("root_drive_folder_id")
        val RECORDINGS_FOLDER_ID = stringPreferencesKey("recordings_drive_folder_id")
        val SERVICE_STATUS = stringPreferencesKey("recording_service_status")
        val LAST_RECORDING_ERROR = stringPreferencesKey("last_recording_error")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            autoRecordEnabled = prefs[Keys.AUTO_RECORD] ?: false,
            simRecordingEnabled = prefs[Keys.SIM_RECORDING] ?: true,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP] ?: false,
            wifiOnlyBackup = prefs[Keys.WIFI_ONLY] ?: true,
            mobileDataBackup = prefs[Keys.MOBILE_DATA] ?: false,
            backupFrequency = prefs[Keys.BACKUP_FREQ]?.let { runCatching { BackupFrequency.valueOf(it) }.getOrNull() }
                ?: BackupFrequency.IMMEDIATE,
            audioQuality = prefs[Keys.AUDIO_QUALITY]?.let { runCatching { AudioQualityPreset.valueOf(it) }.getOrNull() }
                ?: AudioQualityPreset.HIGH,
            retentionPolicy = prefs[Keys.RETENTION_POLICY]?.let { runCatching { RetentionPolicy.valueOf(it) }.getOrNull() }
                ?: RetentionPolicy.FOREVER,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            consentAccepted = prefs[Keys.CONSENT_ACCEPTED] ?: false,
            consentAcceptedAtMillis = prefs[Keys.CONSENT_AT] ?: 0L,
            emailLinkNotificationEnabled = prefs[Keys.EMAIL_LINK_NOTIF] ?: false,
            connectedEmail = prefs[Keys.CONNECTED_EMAIL],
            connectedDisplayName = prefs[Keys.CONNECTED_NAME],
            driveScopeGranted = prefs[Keys.DRIVE_GRANTED] ?: false,
            rootDriveFolderId = prefs[Keys.ROOT_FOLDER_ID],
            recordingsDriveFolderId = prefs[Keys.RECORDINGS_FOLDER_ID],
            recordingServiceStatus = prefs[Keys.SERVICE_STATUS] ?: "Idle",
            lastRecordingError = prefs[Keys.LAST_RECORDING_ERROR]
        )
    }

    suspend fun setAutoRecordEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_RECORD] = enabled }
    }

    suspend fun setSimRecordingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SIM_RECORDING] = enabled }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP] = enabled }
    }

    suspend fun setWifiOnlyBackup(wifiOnly: Boolean) {
        context.dataStore.edit {
            it[Keys.WIFI_ONLY] = wifiOnly
            it[Keys.MOBILE_DATA] = !wifiOnly
        }
    }

    suspend fun setMobileDataBackup(allowMobileData: Boolean) {
        context.dataStore.edit {
            it[Keys.MOBILE_DATA] = allowMobileData
            it[Keys.WIFI_ONLY] = !allowMobileData
        }
    }

    suspend fun setBackupFrequency(frequency: BackupFrequency) {
        context.dataStore.edit { it[Keys.BACKUP_FREQ] = frequency.name }
    }

    suspend fun setAudioQuality(quality: AudioQualityPreset) {
        context.dataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setRetentionPolicy(policy: RetentionPolicy) {
        context.dataStore.edit { it[Keys.RETENTION_POLICY] = policy.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setConsentAccepted(accepted: Boolean) {
        context.dataStore.edit {
            it[Keys.CONSENT_ACCEPTED] = accepted
            it[Keys.CONSENT_AT] = if (accepted) System.currentTimeMillis() else 0L
            if (!accepted) {
                it[Keys.AUTO_RECORD] = false
            }
        }
    }

    suspend fun setEmailLinkNotificationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.EMAIL_LINK_NOTIF] = enabled }
    }

    suspend fun saveGoogleAccount(email: String, displayName: String?) {
        context.dataStore.edit {
            it[Keys.CONNECTED_EMAIL] = email
            if (displayName != null) {
                it[Keys.CONNECTED_NAME] = displayName
            } else {
                it.remove(Keys.CONNECTED_NAME)
            }
        }
    }

    suspend fun setDriveAuthorized(
        granted: Boolean,
        rootFolderId: String? = null,
        recordingsFolderId: String? = null
    ) {
        context.dataStore.edit {
            it[Keys.DRIVE_GRANTED] = granted
            if (rootFolderId != null) it[Keys.ROOT_FOLDER_ID] = rootFolderId
            if (recordingsFolderId != null) it[Keys.RECORDINGS_FOLDER_ID] = recordingsFolderId
        }
    }

    suspend fun disconnectGoogleAccount() {
        context.dataStore.edit {
            it.remove(Keys.CONNECTED_EMAIL)
            it.remove(Keys.CONNECTED_NAME)
            it[Keys.DRIVE_GRANTED] = false
            it.remove(Keys.ROOT_FOLDER_ID)
            it.remove(Keys.RECORDINGS_FOLDER_ID)
            it[Keys.AUTO_BACKUP] = false
        }
    }

    suspend fun setRecordingServiceStatus(status: String, error: String? = null) {
        context.dataStore.edit {
            it[Keys.SERVICE_STATUS] = status
            if (error != null) {
                it[Keys.LAST_RECORDING_ERROR] = error
            } else {
                it.remove(Keys.LAST_RECORDING_ERROR)
            }
        }
    }
}
