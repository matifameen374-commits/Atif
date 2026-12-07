package com.example.recording

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.PakCallRecorderApp
import com.example.data.local.CallType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Listens for permitted SIM call state transitions (RINGING / OFFHOOK / IDLE).
 * Never uses AccessibilityService or hidden APIs.
 */
class PhoneCallStateReceiver : BroadcastReceiver() {

    companion object {
        @Volatile
        private var lastState: String = TelephonyManager.EXTRA_STATE_IDLE
        @Volatile
        private var wasRinging: Boolean = false
        @Volatile
        private var trackedNumber: String? = null
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        if (!incomingNumber.isNullOrBlank()) {
            trackedNumber = incomingNumber
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? PakCallRecorderApp ?: return@launch
                val settings = app.preferencesRepository.settingsFlow.first()

                if (!settings.consentAccepted || !settings.autoRecordEnabled || !settings.simRecordingEnabled) {
                    return@launch
                }

                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMic) {
                    app.preferencesRepository.setRecordingServiceStatus(
                        "Unavailable",
                        "Automatic SIM recording skipped: microphone permission not granted."
                    )
                    return@launch
                }

                when (state) {
                    TelephonyManager.EXTRA_STATE_RINGING -> {
                        wasRinging = true
                    }
                    TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                        if (lastState != TelephonyManager.EXTRA_STATE_OFFHOOK) {
                            val callType = if (wasRinging) CallType.SIM_INCOMING else CallType.SIM_OUTGOING
                            val startResult = CallRecordingService.startRecording(
                                context = context,
                                callType = callType,
                                phoneNumber = trackedNumber,
                                isManualTest = false
                            )
                            startResult.onFailure { err ->
                                app.preferencesRepository.setRecordingServiceStatus(
                                    "Background Restricted",
                                    "Android blocked starting microphone foreground service from background: ${err.message}"
                                )
                            }
                        }
                    }
                    TelephonyManager.EXTRA_STATE_IDLE -> {
                        if (lastState == TelephonyManager.EXTRA_STATE_OFFHOOK) {
                            CallRecordingService.stopRecording(context)
                        }
                        wasRinging = false
                        trackedNumber = null
                    }
                }
                lastState = state
            } finally {
                pendingResult.finish()
            }
        }
    }
}
