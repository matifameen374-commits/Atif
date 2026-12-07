package com.example.media

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.crypto.AudioCryptoManager
import com.example.data.local.RecordingEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PlaybackState(
    val activeRecordingId: Long? = null,
    val title: String = "",
    val isPlaying: Boolean = false,
    val positionMillis: Int = 0,
    val durationMillis: Int = 0,
    val error: String? = null
)

class RecordingPlayerManager(
    private val context: Context,
    private val cryptoManager: AudioCryptoManager,
    private val scope: CoroutineScope
) {
    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var tempDecryptedFile: File? = null
    private var progressJob: Job? = null

    fun playOrToggle(recording: RecordingEntity) {
        val current = _playbackState.value
        if (current.activeRecordingId == recording.id && mediaPlayer != null) {
            val player = mediaPlayer!!
            if (player.isPlaying) {
                player.pause()
                _playbackState.value = current.copy(isPlaying = false)
            } else {
                player.start()
                _playbackState.value = current.copy(isPlaying = true)
                startTicker()
            }
            return
        }

        stop()
        scope.launch {
            try {
                val encFile = File(recording.encryptedFilePath)
                if (!encFile.exists()) {
                    _playbackState.value = PlaybackState(
                        activeRecordingId = recording.id,
                        title = recording.title,
                        error = "Local encrypted file is missing. Download from Google Drive if backed up."
                    )
                    return@launch
                }

                val suffix = when {
                    recording.mimeType.contains("ogg") -> ".ogg"
                    recording.mimeType.contains("mp3") || recording.mimeType.contains("mpeg") -> ".mp3"
                    recording.mimeType.contains("wav") -> ".wav"
                    else -> ".m4a"
                }

                val decrypted = withContext(Dispatchers.IO) {
                    cryptoManager.decryptToTempFile(encFile, suffix)
                }
                tempDecryptedFile = decrypted

                val player = MediaPlayer().apply {
                    setDataSource(decrypted.absolutePath)
                    prepare()
                    setOnCompletionListener {
                        _playbackState.value = _playbackState.value.copy(
                            isPlaying = false,
                            positionMillis = 0
                        )
                        progressJob?.cancel()
                    }
                    start()
                }
                mediaPlayer = player
                _playbackState.value = PlaybackState(
                    activeRecordingId = recording.id,
                    title = recording.title,
                    isPlaying = true,
                    positionMillis = 0,
                    durationMillis = player.duration.coerceAtLeast(recording.durationMillis.toInt())
                )
                startTicker()
            } catch (t: Throwable) {
                _playbackState.value = PlaybackState(
                    activeRecordingId = recording.id,
                    title = recording.title,
                    error = "Unable to decrypt/play audio: ${t.message}"
                )
            }
        }
    }

    fun seekTo(positionMillis: Int) {
        val player = mediaPlayer ?: return
        runCatching {
            player.seekTo(positionMillis.coerceIn(0, player.duration.coerceAtLeast(0)))
            _playbackState.value = _playbackState.value.copy(positionMillis = player.currentPosition)
        }
    }

    fun stop() {
        progressJob?.cancel()
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        tempDecryptedFile?.delete()
        tempDecryptedFile = null
        _playbackState.value = PlaybackState()
    }

    suspend fun prepareShareIntent(recording: RecordingEntity): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val encFile = File(recording.encryptedFilePath)
            require(encFile.exists()) { "Local file not available" }
            val safeName = recording.title.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val exportFile = File(cryptoManager.exportsCacheDir, "${safeName}.m4a")
            exportFile.outputStream().use { out ->
                cryptoManager.decryptToStream(encFile, out)
            }
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                exportFile
            )
            Intent(Intent.ACTION_SEND).apply {
                type = recording.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, recording.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    suspend fun exportToUri(recording: RecordingEntity, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encFile = File(recording.encryptedFilePath)
            require(encFile.exists()) { "Local file not available" }
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                cryptoManager.decryptToStream(encFile, out)
            } ?: error("Could not open destination URI")
            Unit
        }
    }

    private fun startTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                if (player.isPlaying) {
                    _playbackState.value = _playbackState.value.copy(
                        positionMillis = player.currentPosition,
                        durationMillis = player.duration.coerceAtLeast(1)
                    )
                }
                delay(250L)
            }
        }
    }
}
