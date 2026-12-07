package com.example.domain.capability

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat

enum class SimCaptureCapability(val badge: String) {
    SYSTEM_VOICE_CALL("System Line Supported"),
    LOCAL_MIC_ONLY("Mic / Speaker Capture Only"),
    MISSING_PERMISSIONS("Permissions Required"),
    UNAVAILABLE("Blocked by OS / Hardware")
}

enum class VoipCaptureCapability(val badge: String) {
    OS_RESTRICTED_MANUAL_IMPORT("Import & Local Mic Only"),
    WHATSAPP_NOT_INSTALLED("WhatsApp Not Installed")
}

data class PermissionSnapshot(
    val recordAudio: Boolean,
    val readPhoneState: Boolean,
    val readCallLog: Boolean,
    val readContacts: Boolean,
    val postNotifications: Boolean
) {
    val coreSimRecordingReady: Boolean
        get() = recordAudio && readPhoneState
}

data class DeviceCapabilityReport(
    val manufacturer: String,
    val model: String,
    val androidVersionLabel: String,
    val sdkInt: Int,
    val permissions: PermissionSnapshot,
    val hasCaptureAudioOutputPrivilege: Boolean,
    val supportsUnprocessedSource: Boolean,
    val micProbePassed: Boolean,
    val voiceCommunicationProbePassed: Boolean,
    val simCapability: SimCaptureCapability,
    val simExplanation: String,
    val whatsappInstalled: Boolean,
    val whatsappBusinessInstalled: Boolean,
    val voipCapability: VoipCaptureCapability,
    val voipExplanation: String,
    val recommendedAudioSource: Int,
    val recommendedAudioSourceLabel: String
)

/**
 * Modular strategy interface so OEM/system recording extensions can be added
 * on certified devices without altering core recording logic.
 */
interface AudioSourceStrategy {
    val sourceId: Int
    val label: String
    fun isAvailable(context: Context): Boolean
}

class SystemVoiceCallStrategy : AudioSourceStrategy {
    override val sourceId: Int = MediaRecorder.AudioSource.VOICE_CALL
    override val label: String = "VOICE_CALL"
    override fun isAvailable(context: Context): Boolean {
        return context.checkSelfPermission("android.permission.CAPTURE_AUDIO_OUTPUT") ==
            PackageManager.PERMISSION_GRANTED
    }
}

class VoiceCommunicationStrategy : AudioSourceStrategy {
    override val sourceId: Int = MediaRecorder.AudioSource.VOICE_COMMUNICATION
    override val label: String = "VOICE_COMMUNICATION"
    override fun isAvailable(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
}

class StandardMicStrategy : AudioSourceStrategy {
    override val sourceId: Int = MediaRecorder.AudioSource.MIC
    override val label: String = "MIC"
    override fun isAvailable(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
}

class DeviceCapabilityDetector(private val context: Context) {

    private val strategies: List<AudioSourceStrategy> = listOf(
        SystemVoiceCallStrategy(),
        VoiceCommunicationStrategy(),
        StandardMicStrategy()
    )

    fun inspect(): DeviceCapabilityReport {
        val pm = context.packageManager
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        val recordAudio = hasPermission(Manifest.permission.RECORD_AUDIO)
        val readPhoneState = hasPermission(Manifest.permission.READ_PHONE_STATE)
        val readCallLog = hasPermission(Manifest.permission.READ_CALL_LOG)
        val readContacts = hasPermission(Manifest.permission.READ_CONTACTS)
        val postNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        val permissions = PermissionSnapshot(
            recordAudio = recordAudio,
            readPhoneState = readPhoneState,
            readCallLog = readCallLog,
            readContacts = readContacts,
            postNotifications = postNotifications
        )

        val hasCaptureOutput = context.checkSelfPermission("android.permission.CAPTURE_AUDIO_OUTPUT") ==
            PackageManager.PERMISSION_GRANTED
        val supportsUnprocessed = audioManager?.getProperty(
            AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED
        )?.equals("true", ignoreCase = true) == true

        val micProbe = if (recordAudio) probeAudioSource(MediaRecorder.AudioSource.MIC) else false
        val voiceCommProbe = if (recordAudio) probeAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION) else false

        val whatsappInstalled = isPackageInstalled(pm, "com.whatsapp")
        val whatsappBusinessInstalled = isPackageInstalled(pm, "com.whatsapp.w4b")

        val selectedStrategy = strategies.firstOrNull { it.isAvailable(context) }
            ?: StandardMicStrategy()

        val simCapability: SimCaptureCapability
        val simExplanation: String
        when {
            !recordAudio || !readPhoneState -> {
                simCapability = SimCaptureCapability.MISSING_PERMISSIONS
                simExplanation = "Microphone and Phone State permissions are needed to detect SIM call state and attempt permitted audio capture."
            }
            hasCaptureOutput && micProbe -> {
                simCapability = SimCaptureCapability.SYSTEM_VOICE_CALL
                simExplanation = "System-privileged CAPTURE_AUDIO_OUTPUT is available on this device, permitting two-way VOICE_CALL capture."
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (micProbe || voiceCommProbe) -> {
                simCapability = SimCaptureCapability.LOCAL_MIC_ONLY
                simExplanation = "Android ${Build.VERSION.RELEASE} restricts third-party apps from reading the cellular downlink line (VOICE_CALL). Local microphone/speakerphone capture is attempted when permitted; if the modem/OS mutes the mic during a call, capture is marked unavailable rather than faked."
            }
            micProbe || voiceCommProbe -> {
                simCapability = SimCaptureCapability.LOCAL_MIC_ONLY
                simExplanation = "Standard microphone and VOICE_COMMUNICATION sources initialized cleanly. Remote voice clarity depends on ${Build.MANUFACTURER} ${Build.MODEL} acoustic routing."
            }
            else -> {
                simCapability = SimCaptureCapability.UNAVAILABLE
                simExplanation = "AudioRecord probe could not initialize a permitted capture source on this device."
            }
        }

        val anyWhatsapp = whatsappInstalled || whatsappBusinessInstalled
        val voipCapability = if (anyWhatsapp) {
            VoipCaptureCapability.OS_RESTRICTED_MANUAL_IMPORT
        } else {
            VoipCaptureCapability.WHATSAPP_NOT_INSTALLED
        }

        val voipExplanation = if (anyWhatsapp) {
            "WhatsApp is installed. Android and WhatsApp block third-party apps from capturing remote VoIP call audio without system privileges or Accessibility exploits (which this app never uses). Use Manual Audio Import to encrypt and back up permitted external recordings."
        } else {
            "WhatsApp is not detected on this device. Even when installed, Android blocks third-party VoIP downlink capture; Manual Audio Import remains available for permitted audio files."
        }

        return DeviceCapabilityReport(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            sdkInt = Build.VERSION.SDK_INT,
            permissions = permissions,
            hasCaptureAudioOutputPrivilege = hasCaptureOutput,
            supportsUnprocessedSource = supportsUnprocessed,
            micProbePassed = micProbe,
            voiceCommunicationProbePassed = voiceCommProbe,
            simCapability = simCapability,
            simExplanation = simExplanation,
            whatsappInstalled = whatsappInstalled,
            whatsappBusinessInstalled = whatsappBusinessInstalled,
            voipCapability = voipCapability,
            voipExplanation = voipExplanation,
            recommendedAudioSource = selectedStrategy.sourceId,
            recommendedAudioSourceLabel = selectedStrategy.label
        )
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun probeAudioSource(audioSource: Int): Boolean {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false
        var record: AudioRecord? = null
        return try {
            record = AudioRecord(
                audioSource,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf
            )
            record.state == AudioRecord.STATE_INITIALIZED
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { record?.release() }
        }
    }
}
