package com.example.recording

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.PakCallRecorderApp
import com.example.R
import com.example.data.local.CallType
import com.example.domain.capability.DeviceCapabilityDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ActiveRecordingState(
    val isRecording: Boolean = false,
    val callType: CallType = CallType.SIM_UNKNOWN,
    val phoneNumber: String? = null,
    val captureSourceLabel: String = "",
    val startedAtMillis: Long = 0L,
    val elapsedMillis: Long = 0L,
    val currentAmplitude: Int = 0,
    val statusText: String = "Idle",
    val lastError: String? = null
)

class CallRecordingService : Service() {

    companion object {
        const val ACTION_START = "com.example.recording.ACTION_START"
        const val ACTION_STOP = "com.example.recording.ACTION_STOP"
        const val EXTRA_CALL_TYPE = "extra_call_type"
        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
        const val EXTRA_IS_MANUAL_TEST = "extra_is_manual_test"

        private const val CHANNEL_ID = "pak_active_recording_channel"
        private const val NOTIFICATION_ID = 4101

        private val _state = MutableStateFlow(ActiveRecordingState())
        val state: StateFlow<ActiveRecordingState> = _state.asStateFlow()

        fun startRecording(
            context: Context,
            callType: CallType,
            phoneNumber: String? = null,
            isManualTest: Boolean = false
        ): Result<Unit> {
            val intent = Intent(context, CallRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_CALL_TYPE, callType.name)
                putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
                putExtra(EXTRA_IS_MANUAL_TEST, isManualTest)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stopRecording(context: Context) {
            val intent = Intent(context, CallRecordingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var engine: CallRecordingEngine
    private var pollJob: Job? = null
    private var activeCallType: CallType = CallType.SIM_UNKNOWN
    private var activePhoneNumber: String? = null
    private var activeStartMillis: Long = 0L
    private var activeIsManualTest: Boolean = false

    override fun onCreate() {
        super.onCreate()
        engine = CallRecordingEngine(this)
        ensureChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val typeName = intent.getStringExtra(EXTRA_CALL_TYPE) ?: CallType.SIM_UNKNOWN.name
                val callType = runCatching { CallType.valueOf(typeName) }.getOrDefault(CallType.SIM_UNKNOWN)
                val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER)
                val isManual = intent.getBooleanExtra(EXTRA_IS_MANUAL_TEST, false)
                handleStart(callType, phoneNumber, isManual)
            }
            ACTION_STOP -> {
                handleStop()
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStart(callType: CallType, phoneNumber: String?, isManualTest: Boolean) {
        if (_state.value.isRecording) return

        val app = application as PakCallRecorderApp
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMic) {
            val msg = "RECORD_AUDIO permission not granted. Recording did not start."
            _state.value = ActiveRecordingState(statusText = "Unavailable", lastError = msg)
            serviceScope.launch { app.preferencesRepository.setRecordingServiceStatus("Unavailable", msg) }
            stopSelf()
            return
        }

        // Must enter foreground immediately before heavy work
        val initialNotif = buildNotification(callType, phoneNumber)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotif)
        }

        serviceScope.launch {
            val settings = app.preferencesRepository.settingsFlow.first()
            if (!settings.consentAccepted) {
                val msg = "Recording consent not accepted."
                _state.value = ActiveRecordingState(statusText = "Consent Required", lastError = msg)
                app.preferencesRepository.setRecordingServiceStatus("Consent Required", msg)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@launch
            }

            val capability = DeviceCapabilityDetector(this@CallRecordingService).inspect()
            val startResult = engine.start(
                audioSource = capability.recommendedAudioSource,
                sourceLabel = capability.recommendedAudioSourceLabel,
                quality = settings.audioQuality
            )

            startResult.onSuccess {
                activeCallType = callType
                activePhoneNumber = phoneNumber
                activeStartMillis = System.currentTimeMillis()
                activeIsManualTest = isManualTest
                _state.value = ActiveRecordingState(
                    isRecording = true,
                    callType = callType,
                    phoneNumber = phoneNumber,
                    captureSourceLabel = capability.recommendedAudioSourceLabel,
                    startedAtMillis = activeStartMillis,
                    elapsedMillis = 0L,
                    currentAmplitude = 0,
                    statusText = "Recording (${capability.recommendedAudioSourceLabel})",
                    lastError = null
                )
                app.preferencesRepository.setRecordingServiceStatus(
                    "Recording (${capability.recommendedAudioSourceLabel})",
                    null
                )
                startPolling()
            }.onFailure { err ->
                val msg = "OS blocked audio capture (${capability.recommendedAudioSourceLabel}): ${err.message ?: "Access denied"}"
                _state.value = ActiveRecordingState(
                    isRecording = false,
                    statusText = "Blocked",
                    lastError = msg
                )
                app.preferencesRepository.setRecordingServiceStatus("Blocked", msg)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = serviceScope.launch {
            while (isActive && _state.value.isRecording) {
                val amp = engine.pollAmplitude()
                val elapsed = System.currentTimeMillis() - activeStartMillis
                _state.value = _state.value.copy(
                    elapsedMillis = elapsed,
                    currentAmplitude = amp
                )
                delay(300L)
            }
        }
    }

    private fun handleStop() {
        pollJob?.cancel()
        if (!_state.value.isRecording) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val outcome = engine.stop(enforceNonSilentCheck = !activeIsManualTest)
        val app = application as PakCallRecorderApp

        serviceScope.launch {
            when (outcome) {
                is RecordingStopOutcome.Success -> {
                    val customTitle = if (activeIsManualTest) {
                        "Mic Capture Test"
                    } else null
                    val saved = app.recordingRepository.saveCapturedAudio(
                        plainAudioFile = outcome.tempAudioFile,
                        callType = activeCallType,
                        captureSourceLabel = outcome.sourceLabel,
                        phoneNumber = activePhoneNumber,
                        startedAtMillis = activeStartMillis,
                        durationMillis = outcome.durationMillis,
                        customTitle = customTitle
                    )
                    _state.value = ActiveRecordingState(
                        isRecording = false,
                        statusText = "Idle • Saved encrypted",
                        lastError = null
                    )
                    app.preferencesRepository.setRecordingServiceStatus("Idle", null)

                    // Trigger automatic backup if enabled and connected
                    val settings = app.preferencesRepository.settingsFlow.first()
                    if (settings.autoBackupEnabled && settings.connectedEmail != null && settings.driveScopeGranted) {
                        app.backupScheduler.enqueueRecordingBackup(
                            recordingId = saved.id,
                            wifiOnly = settings.wifiOnlyBackup
                        )
                    }
                }
                is RecordingStopOutcome.BlockedBySystem -> {
                    _state.value = ActiveRecordingState(
                        isRecording = false,
                        statusText = "Blocked by OS",
                        lastError = outcome.reason
                    )
                    app.preferencesRepository.setRecordingServiceStatus("Blocked by OS", outcome.reason)
                }
                is RecordingStopOutcome.Failed -> {
                    _state.value = ActiveRecordingState(
                        isRecording = false,
                        statusText = "Failed",
                        lastError = outcome.reason
                    )
                    app.preferencesRepository.setRecordingServiceStatus("Failed", outcome.reason)
                }
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_recording_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_recording_desc)
                setShowBadge(true)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(callType: CallType, phoneNumber: String?): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CallRecordingService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val target = phoneNumber?.takeIf { it.isNotBlank() } ?: callType.displayLabel
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notif_recording_title))
            .setContentText("$target • Encrypted local capture")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.notif_stop_action), stopIntent)
            .build()
    }

    override fun onDestroy() {
        pollJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
