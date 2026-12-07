package com.example.recording

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.example.data.local.AudioQualityPreset
import java.io.File

sealed interface RecordingStopOutcome {
    data class Success(
        val tempAudioFile: File,
        val durationMillis: Long,
        val peakAmplitude: Int,
        val nonZeroSampleCount: Int,
        val sourceLabel: String
    ) : RecordingStopOutcome

    data class BlockedBySystem(val reason: String) : RecordingStopOutcome
    data class Failed(val reason: String) : RecordingStopOutcome
}

/**
 * Wraps MediaRecorder with real amplitude/byte verification so the app never claims
 * a recording succeeded when Android silences or blocks audio capture during a call.
 */
class CallRecordingEngine(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMillis: Long = 0L
    private var activeSourceLabel: String = "MIC"
    private var peakAmplitude: Int = 0
    private var nonZeroSamples: Int = 0
    private var totalPolls: Int = 0

    @Synchronized
    fun start(
        audioSource: Int,
        sourceLabel: String,
        quality: AudioQualityPreset
    ): Result<Unit> {
        if (recorder != null) {
            return Result.failure(IllegalStateException("Recording is already active"))
        }

        val tempDir = File(context.cacheDir, "active_capture").apply { mkdirs() }
        val file = File(tempDir, "capture_${System.currentTimeMillis()}.m4a")

        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        return try {
            mediaRecorder.apply {
                setAudioSource(audioSource)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(quality.sampleRateHz)
                setAudioEncodingBitRate(quality.bitrateBps)
                setAudioChannels(1)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            outputFile = file
            startedAtMillis = System.currentTimeMillis()
            activeSourceLabel = sourceLabel
            peakAmplitude = 0
            nonZeroSamples = 0
            totalPolls = 0
            Result.success(Unit)
        } catch (t: Throwable) {
            runCatching { mediaRecorder.reset() }
            runCatching { mediaRecorder.release() }
            file.delete()
            recorder = null
            outputFile = null
            Result.failure(t)
        }
    }

    @Synchronized
    fun pollAmplitude(): Int {
        val r = recorder ?: return 0
        return try {
            val amp = r.maxAmplitude
            totalPolls++
            if (amp > 0) {
                nonZeroSamples++
                if (amp > peakAmplitude) peakAmplitude = amp
            }
            amp
        } catch (_: Throwable) {
            0
        }
    }

    @Synchronized
    fun stop(enforceNonSilentCheck: Boolean = true): RecordingStopOutcome {
        val r = recorder
        val file = outputFile
        val duration = (System.currentTimeMillis() - startedAtMillis).coerceAtLeast(0L)
        val source = activeSourceLabel

        recorder = null
        outputFile = null

        if (r == null || file == null) {
            return RecordingStopOutcome.Failed("No active recorder session")
        }

        return try {
            r.stop()
            r.release()

            val size = file.length()
            if (!file.exists() || size < 512L) {
                file.delete()
                return RecordingStopOutcome.BlockedBySystem(
                    "Android produced an empty audio stream (${size}B). Call audio capture is restricted on this device."
                )
            }

            // If we polled multiple times over >2 seconds and Android returned strictly 0 amplitude
            // on every poll, audio capture was silenced by OS concurrent-audio privacy policy.
            if (enforceNonSilentCheck && duration >= 2000L && totalPolls >= 4 && peakAmplitude == 0) {
                file.delete()
                return RecordingStopOutcome.BlockedBySystem(
                    "Microphone input was muted by Android during this session (0 signal across $totalPolls checks)."
                )
            }

            RecordingStopOutcome.Success(
                tempAudioFile = file,
                durationMillis = duration,
                peakAmplitude = peakAmplitude,
                nonZeroSampleCount = nonZeroSamples,
                sourceLabel = source
            )
        } catch (t: Throwable) {
            runCatching { r.reset() }
            runCatching { r.release() }
            file.delete()
            RecordingStopOutcome.Failed(
                t.message ?: "Recorder stopped without valid audio frames"
            )
        }
    }
}
