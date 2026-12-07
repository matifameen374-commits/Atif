package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PakCallRecorderApp
import com.example.data.cloud.DriveAuthOutcome
import com.example.data.cloud.GoogleSignInOutcome
import com.example.data.local.AudioQualityPreset
import com.example.data.local.BackupFrequency
import com.example.data.local.BackupHistoryEntity
import com.example.data.local.CallType
import com.example.data.local.CloudBackupStatus
import com.example.data.local.LocalStorageStatus
import com.example.data.local.RecordingEntity
import com.example.data.local.RetentionPolicy
import com.example.data.local.ThemeMode
import com.example.data.preferences.AppSettings
import com.example.domain.capability.DeviceCapabilityDetector
import com.example.domain.capability.DeviceCapabilityReport
import com.example.media.PlaybackState
import com.example.media.RecordingPlayerManager
import com.example.recording.ActiveRecordingState
import com.example.recording.CallRecordingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class LibraryFilter(val label: String) {
    ALL("All"),
    SIM("SIM Calls"),
    WHATSAPP("WhatsApp"),
    IMPORTED("Imported"),
    BACKED_UP("Backed Up"),
    LOCAL_ONLY("Local Only")
}

data class DashboardStats(
    val totalCount: Int = 0,
    val simCount: Int = 0,
    val whatsappCount: Int = 0,
    val totalStorageBytes: Long = 0L,
    val backedUpCount: Int = 0,
    val pendingBackupCount: Int = 0,
    val lastBackupMillis: Long? = null
)

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class LaunchIntent(val intent: Intent) : UiEvent
    data class LaunchDriveResolution(val intentSender: IntentSender) : UiEvent
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PakCallRecorderApp
    private val prefsRepo = app.preferencesRepository
    private val recordingRepo = app.recordingRepository
    private val authManager = app.googleAuthManager
    private val driveService = app.driveService
    private val backupScheduler = app.backupScheduler
    private val capabilityDetector = DeviceCapabilityDetector(application)
    val playerManager = RecordingPlayerManager(application, app.cryptoManager, viewModelScope)

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val _capabilityReport = MutableStateFlow(capabilityDetector.inspect())
    val capabilityReport: StateFlow<DeviceCapabilityReport> = _capabilityReport.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(LibraryFilter.ALL)
    val selectedFilter: StateFlow<LibraryFilter> = _selectedFilter.asStateFlow()

    private val _sortNewestFirst = MutableStateFlow(true)
    val sortNewestFirst: StateFlow<Boolean> = _sortNewestFirst.asStateFlow()

    private val _selectedBackupIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedBackupIds: StateFlow<Set<Long>> = _selectedBackupIds.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    val settings: StateFlow<AppSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val allRecordings: StateFlow<List<RecordingEntity>> = recordingRepo.allRecordings
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val backupHistory: StateFlow<List<BackupHistoryEntity>> = recordingRepo.backupHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeRecordingState: StateFlow<ActiveRecordingState> = CallRecordingService.state
    val playbackState: StateFlow<PlaybackState> = playerManager.playbackState

    val dashboardStats: StateFlow<DashboardStats> = combine(
        allRecordings,
        recordingRepo.lastBackupMillis
    ) { list, lastBackup ->
        DashboardStats(
            totalCount = list.size,
            simCount = list.count { it.callType.isSim() },
            whatsappCount = list.count { it.callType.isWhatsApp() },
            totalStorageBytes = list.filter { it.localStatus == LocalStorageStatus.AVAILABLE }
                .sumOf { it.fileSizeBytes },
            backedUpCount = list.count { it.backupStatus == CloudBackupStatus.BACKED_UP },
            pendingBackupCount = list.count {
                it.localStatus == LocalStorageStatus.AVAILABLE &&
                    it.backupStatus != CloudBackupStatus.BACKED_UP
            },
            lastBackupMillis = lastBackup
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DashboardStats())

    val filteredRecordings: StateFlow<List<RecordingEntity>> = combine(
        allRecordings,
        _searchQuery,
        _selectedFilter,
        _sortNewestFirst
    ) { list, query, filter, newestFirst ->
        val byFilter = when (filter) {
            LibraryFilter.ALL -> list
            LibraryFilter.SIM -> list.filter { it.callType.isSim() }
            LibraryFilter.WHATSAPP -> list.filter { it.callType.isWhatsApp() }
            LibraryFilter.IMPORTED -> list.filter { it.callType == CallType.IMPORTED_AUDIO }
            LibraryFilter.BACKED_UP -> list.filter { it.backupStatus == CloudBackupStatus.BACKED_UP }
            LibraryFilter.LOCAL_ONLY -> list.filter { it.backupStatus != CloudBackupStatus.BACKED_UP }
        }
        val q = query.trim().lowercase()
        val bySearch = if (q.isEmpty()) {
            byFilter
        } else {
            byFilter.filter { rec ->
                rec.title.lowercase().contains(q) ||
                    (rec.contactName?.lowercase()?.contains(q) == true) ||
                    (rec.phoneNumber?.lowercase()?.contains(q) == true) ||
                    rec.callType.displayLabel.lowercase().contains(q)
            }
        }
        if (newestFirst) bySearch.sortedByDescending { it.startedAtMillis }
        else bySearch.sortedBy { it.startedAtMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun refreshCapabilities() {
        _capabilityReport.value = capabilityDetector.inspect()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        _selectedFilter.value = filter
    }

    fun toggleSortOrder() {
        _sortNewestFirst.value = !_sortNewestFirst.value
    }

    fun toggleBackupSelection(id: Long) {
        val current = _selectedBackupIds.value.toMutableSet()
        if (current.contains(id)) current.remove(id) else current.add(id)
        _selectedBackupIds.value = current
    }

    fun clearBackupSelection() {
        _selectedBackupIds.value = emptySet()
    }

    // --- Consent & Recording Controls ---

    fun acceptConsent() {
        viewModelScope.launch {
            prefsRepo.setConsentAccepted(true)
            emitMessage("Recording consent saved. Visible indicator is always enforced.")
        }
    }

    fun revokeConsent() {
        viewModelScope.launch {
            prefsRepo.setConsentAccepted(false)
            if (activeRecordingState.value.isRecording) {
                CallRecordingService.stopRecording(app)
            }
            emitMessage("Recording consent revoked and automatic recording disabled.")
        }
    }

    fun startManualCaptureTest() {
        viewModelScope.launch {
            if (!settings.value.consentAccepted) {
                emitMessage("Please review and accept recording consent first.")
                return@launch
            }
            refreshCapabilities()
            if (!_capabilityReport.value.permissions.recordAudio) {
                emitMessage("Microphone permission is required to test audio capture.")
                return@launch
            }
            val result = CallRecordingService.startRecording(
                context = app,
                callType = CallType.SIM_UNKNOWN,
                phoneNumber = null,
                isManualTest = true
            )
            result.onFailure { err ->
                emitMessage("Could not start recording service: ${err.message}")
            }
        }
    }

    fun stopActiveRecording() {
        CallRecordingService.stopRecording(app)
    }

    fun importAudioFile(uri: Uri, callType: CallType) {
        viewModelScope.launch {
            val result = recordingRepo.importAudioUri(uri, callType)
            result.onSuccess { rec ->
                emitMessage("Encrypted & imported \"${rec.title}\"")
                val cfg = settings.value
                if (cfg.autoBackupEnabled && cfg.connectedEmail != null && cfg.driveScopeGranted) {
                    backupScheduler.enqueueRecordingBackup(rec.id, cfg.wifiOnlyBackup)
                }
            }.onFailure { err ->
                emitMessage("Import failed: ${err.message}")
            }
        }
    }

    // --- Library Playback & Actions ---

    fun playOrToggle(recording: RecordingEntity) {
        playerManager.playOrToggle(recording)
    }

    fun seekTo(millis: Int) {
        playerManager.seekTo(millis)
    }

    fun stopPlayback() {
        playerManager.stop()
    }

    fun renameRecording(recordingId: Long, newTitle: String) {
        viewModelScope.launch {
            recordingRepo.renameRecording(recordingId, newTitle)
            emitMessage("Recording renamed")
        }
    }

    fun shareRecording(recording: RecordingEntity) {
        viewModelScope.launch {
            playerManager.prepareShareIntent(recording)
                .onSuccess { intent ->
                    _events.tryEmit(UiEvent.LaunchIntent(Intent.createChooser(intent, "Share Recording")))
                }
                .onFailure { err ->
                    emitMessage("Share failed: ${err.message}")
                }
        }
    }

    fun exportRecordingToUri(recording: RecordingEntity, destUri: Uri) {
        viewModelScope.launch {
            playerManager.exportToUri(recording, destUri)
                .onSuccess { emitMessage("Audio exported cleanly") }
                .onFailure { err -> emitMessage("Export failed: ${err.message}") }
        }
    }

    fun deleteLocalOnly(recording: RecordingEntity) {
        viewModelScope.launch {
            if (playbackState.value.activeRecordingId == recording.id) {
                playerManager.stop()
            }
            recordingRepo.deleteLocalRecording(recording, removeDatabaseRowIfNoCloud = false)
            emitMessage("Local encrypted copy deleted")
        }
    }

    fun deletePermanently(recording: RecordingEntity, alsoDeleteCloud: Boolean) {
        viewModelScope.launch {
            if (playbackState.value.activeRecordingId == recording.id) {
                playerManager.stop()
            }
            if (alsoDeleteCloud && recording.driveFileId != null) {
                val token = authManager.acquireAccessTokenSilently().getOrElse { err ->
                    emitMessage("Could not delete cloud copy: ${err.message}")
                    return@launch
                }
                driveService.deleteCloudFile(token, recording.driveFileId).onFailure { err ->
                    emitMessage("Cloud deletion failed: ${err.message}")
                    return@launch
                }
            }
            recordingRepo.deletePermanent(recording)
            emitMessage("Recording permanently deleted")
        }
    }

    fun deleteCloudCopyConfirmed(recording: RecordingEntity) {
        viewModelScope.launch {
            val fileId = recording.driveFileId ?: return@launch
            val token = authManager.acquireAccessTokenSilently().getOrElse { err ->
                emitMessage("Authorization needed to delete cloud copy: ${err.message}")
                return@launch
            }
            driveService.deleteCloudFile(token, fileId)
                .onSuccess {
                    recordingRepo.clearCloudReference(recording)
                    emitMessage("Cloud copy deleted from Google Drive")
                }
                .onFailure { err ->
                    emitMessage("Failed to delete cloud copy: ${err.message}")
                }
        }
    }

    fun downloadFromCloud(recording: RecordingEntity) {
        viewModelScope.launch {
            val fileId = recording.driveFileId ?: return@launch
            val token = authManager.acquireAccessTokenSilently().getOrElse { err ->
                emitMessage("Connect Google Drive first: ${err.message}")
                return@launch
            }
            val tempDownload = File.createTempFile("pak_dl_", ".m4a", app.cryptoManager.exportsCacheDir)
            driveService.downloadFile(token, fileId, tempDownload)
                .onSuccess { plainFile ->
                    withContext(Dispatchers.IO) {
                        val encName = "restored_${recording.id}_${System.currentTimeMillis()}.pakenc"
                        val encFile = File(app.cryptoManager.recordingsDir, encName)
                        val res = app.cryptoManager.encryptStreamFramed(plainFile.inputStream(), encFile)
                        plainFile.delete()
                        recordingRepo.updateLocalRestoredFile(
                            recording.id,
                            res.encryptedFile,
                            res.plainByteCount
                        )
                    }
                    emitMessage("Downloaded & encrypted locally")
                }
                .onFailure { err ->
                    tempDownload.delete()
                    emitMessage("Download failed: ${err.message}")
                }
        }
    }

    fun sendEmailNotificationWithDriveLink(recording: RecordingEntity) {
        val link = recording.driveWebLink ?: return
        val email = settings.value.connectedEmail.orEmpty()
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$email")
            putExtra(Intent.EXTRA_SUBJECT, "Pak Call Recorder Backup: ${recording.title}")
            putExtra(
                Intent.EXTRA_TEXT,
                "Backup completed for \"${recording.title}\".\n\nGoogle Drive Link:\n$link"
            )
        }
        _events.tryEmit(UiEvent.LaunchIntent(Intent.createChooser(intent, "Send Backup Link")))
    }

    // --- Google Account & Drive Backup ---

    fun signInWithGoogle(activity: Activity, switchAccount: Boolean = false) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            when (val outcome = authManager.signInWithGoogle(activity, forceAccountChooser = switchAccount)) {
                is GoogleSignInOutcome.SignedIn -> {
                    emitMessage("Signed in as ${outcome.email}")
                    // Automatically follow up with Google Drive scope check
                    requestDriveAuthorization()
                }
                is GoogleSignInOutcome.Cancelled -> {
                    emitMessage(outcome.message)
                }
                is GoogleSignInOutcome.Failed -> {
                    emitMessage(outcome.reason)
                }
            }
            _isAuthBusy.value = false
        }
    }

    fun requestDriveAuthorization() {
        viewModelScope.launch {
            _isAuthBusy.value = true
            when (val outcome = authManager.authorizeGoogleDrive(app)) {
                is DriveAuthOutcome.Authorized -> {
                    handleAuthorizedToken(outcome.accessToken)
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    _events.tryEmit(UiEvent.LaunchDriveResolution(outcome.intentSender))
                }
                is DriveAuthOutcome.Failed -> {
                    emitMessage(outcome.reason)
                }
            }
            _isAuthBusy.value = false
        }
    }

    fun handleDriveResolutionResult(data: Intent?) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            when (val outcome = authManager.handleAuthorizationIntentResult(data)) {
                is DriveAuthOutcome.Authorized -> {
                    handleAuthorizedToken(outcome.accessToken)
                }
                is DriveAuthOutcome.NeedsResolution -> Unit
                is DriveAuthOutcome.Failed -> {
                    emitMessage(outcome.reason)
                }
            }
            _isAuthBusy.value = false
        }
    }

    private suspend fun handleAuthorizedToken(accessToken: String) {
        if (settings.value.connectedEmail.isNullOrBlank()) {
            authManager.fetchAndSaveUserInfo(accessToken)
        }
        val folders = driveService.ensureTargetFolders(accessToken)
        folders.onSuccess { (rootId, recordingsId) ->
            prefsRepo.setDriveAuthorized(true, rootId, recordingsId)
            emitMessage("Google Drive connected (Pak Call Recorder / Recordings)")
        }.onFailure { err ->
            prefsRepo.setDriveAuthorized(true)
            emitMessage("Drive authorized, folder check deferred: ${err.message}")
        }
    }

    fun disconnectGoogleAccount() {
        viewModelScope.launch {
            backupScheduler.pauseAllBackups()
            authManager.disconnectAccount()
            emitMessage("Google account disconnected")
        }
    }

    fun backUpSingleRecording(recording: RecordingEntity) {
        val cfg = settings.value
        if (cfg.connectedEmail.isNullOrBlank() || !cfg.driveScopeGranted) {
            emitMessage("Connect Google Drive in Cloud Backup first")
            return
        }
        backupScheduler.enqueueRecordingBackup(recording.id, cfg.wifiOnlyBackup)
        emitMessage("Queued \"${recording.title}\" for Google Drive backup")
    }

    fun backUpSelectedRecordings() {
        val cfg = settings.value
        if (cfg.connectedEmail.isNullOrBlank() || !cfg.driveScopeGranted) {
            emitMessage("Connect Google Drive first")
            return
        }
        val ids = _selectedBackupIds.value.toList()
        if (ids.isEmpty()) {
            emitMessage("Select at least one recording to back up")
            return
        }
        backupScheduler.enqueueSelectedBackups(ids, cfg.wifiOnlyBackup)
        _selectedBackupIds.value = emptySet()
        emitMessage("Queued ${ids.size} recording(s) for upload")
    }

    fun backUpAllPending() {
        val cfg = settings.value
        if (cfg.connectedEmail.isNullOrBlank() || !cfg.driveScopeGranted) {
            emitMessage("Connect Google Drive first")
            return
        }
        backupScheduler.enqueueAllPending(cfg.wifiOnlyBackup)
        emitMessage("Backup started for pending recordings")
    }

    fun pauseBackups() {
        backupScheduler.pauseAllBackups()
        emitMessage("Cloud uploads paused")
    }

    fun resumeOrRetryBackups() {
        val cfg = settings.value
        if (cfg.connectedEmail.isNullOrBlank() || !cfg.driveScopeGranted) {
            emitMessage("Connect Google Drive first")
            return
        }
        backupScheduler.resumePausedAndRetryFailed(cfg.wifiOnlyBackup)
        emitMessage("Resuming paused and failed uploads")
    }

    // --- Settings ---

    fun setAutoRecordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !settings.value.consentAccepted) {
                emitMessage("Accept recording consent before enabling automatic capture.")
                return@launch
            }
            prefsRepo.setAutoRecordEnabled(enabled)
        }
    }

    fun setSimRecordingEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSimRecordingEnabled(enabled) }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && (!settings.value.driveScopeGranted || settings.value.connectedEmail.isNullOrBlank())) {
                emitMessage("Connect your Google Drive account before enabling auto backup.")
                return@launch
            }
            prefsRepo.setAutoBackupEnabled(enabled)
            backupScheduler.syncPeriodicSchedule(
                enabled = enabled,
                frequency = settings.value.backupFrequency,
                wifiOnly = settings.value.wifiOnlyBackup
            )
        }
    }

    fun setWifiOnlyBackup(wifiOnly: Boolean) {
        viewModelScope.launch {
            prefsRepo.setWifiOnlyBackup(wifiOnly)
            backupScheduler.syncPeriodicSchedule(
                enabled = settings.value.autoBackupEnabled,
                frequency = settings.value.backupFrequency,
                wifiOnly = wifiOnly
            )
        }
    }

    fun setBackupFrequency(frequency: BackupFrequency) {
        viewModelScope.launch {
            prefsRepo.setBackupFrequency(frequency)
            backupScheduler.syncPeriodicSchedule(
                enabled = settings.value.autoBackupEnabled,
                frequency = frequency,
                wifiOnly = settings.value.wifiOnlyBackup
            )
        }
    }

    fun setAudioQuality(quality: AudioQualityPreset) {
        viewModelScope.launch { prefsRepo.setAudioQuality(quality) }
    }

    fun setRetentionPolicy(policy: RetentionPolicy) {
        viewModelScope.launch { prefsRepo.setRetentionPolicy(policy) }
    }

    fun applyRetentionNow() {
        viewModelScope.launch {
            val removed = recordingRepo.applyRetentionPolicy(settings.value.retentionPolicy)
            emitMessage(
                if (removed == 0) "No local recordings exceeded the retention policy."
                else "Cleaned up $removed local recording(s) per retention policy."
            )
        }
    }

    fun clearTempExportCache() {
        viewModelScope.launch(Dispatchers.IO) {
            app.cryptoManager.clearTempExports()
            emitMessage("Temporary decrypted cache cleared")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setEmailLinkNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setEmailLinkNotificationEnabled(enabled) }
    }

    fun isOAuthConfigured(): Boolean = authManager.hasOAuthClientConfigured()

    private fun emitMessage(msg: String) {
        _events.tryEmit(UiEvent.ShowMessage(msg))
    }

    override fun onCleared() {
        playerManager.stop()
        super.onCleared()
    }
}
