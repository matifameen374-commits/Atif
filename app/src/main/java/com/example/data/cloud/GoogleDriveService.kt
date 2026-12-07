package com.example.data.cloud

import com.example.data.local.RecordingEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveUploadResult(
    val fileId: String,
    val webViewLink: String?,
    val deduplicated: Boolean
)

class GoogleDriveService {

    companion object {
        private const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3"
        private const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        const val ROOT_FOLDER_NAME = "Pak Call Recorder"
        const val SUB_FOLDER_NAME = "Recordings"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    /**
     * Ensures `Pak Call Recorder / Recordings` exists in the user's Google Drive.
     * Returns Pair(rootFolderId, recordingsFolderId).
     */
    suspend fun ensureTargetFolders(accessToken: String): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rootId = findFolder(accessToken, ROOT_FOLDER_NAME, parentId = null)
                    ?: createFolder(accessToken, ROOT_FOLDER_NAME, parentId = null)
                val recordingsId = findFolder(accessToken, SUB_FOLDER_NAME, parentId = rootId)
                    ?: createFolder(accessToken, SUB_FOLDER_NAME, parentId = rootId)
                rootId to recordingsId
            }
        }

    suspend fun findExistingBySha256(
        accessToken: String,
        recordingsFolderId: String,
        sha256: String
    ): Pair<String, String?>? = withContext(Dispatchers.IO) {
        runCatching {
            val query = "'$recordingsFolderId' in parents and appProperties has { key='pakSha256' and value='$sha256' } and trashed = false"
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val url = "$DRIVE_API_BASE/files?q=$encodedQ&fields=files(id,webViewLink)&pageSize=1"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val json = JSONObject(resp.body?.string().orEmpty())
                val files = json.optJSONArray("files") ?: return@runCatching null
                if (files.length() == 0) return@runCatching null
                val item = files.getJSONObject(0)
                val id = item.getString("id")
                val link = item.optString("webViewLink").takeIf { it.isNotBlank() }
                id to link
            }
        }.getOrNull()
    }

    suspend fun uploadRecording(
        accessToken: String,
        recordingsFolderId: String,
        recording: RecordingEntity,
        plainAudioFile: File,
        onProgress: (Float) -> Unit
    ): Result<DriveUploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            // Check remote Drive folder to avoid duplicate uploads
            val existing = findExistingBySha256(accessToken, recordingsFolderId, recording.sha256Checksum)
            if (existing != null) {
                onProgress(1f)
                return@runCatching DriveUploadResult(
                    fileId = existing.first,
                    webViewLink = existing.second,
                    deduplicated = true
                )
            }

            val ext = when {
                recording.mimeType.contains("ogg") -> "ogg"
                recording.mimeType.contains("mp3") || recording.mimeType.contains("mpeg") -> "mp3"
                recording.mimeType.contains("wav") -> "wav"
                else -> "m4a"
            }
            val safeName = recording.title.replace(Regex("[/\\\\:*?\"<>|]"), "_") + ".$ext"

            val metadata = JSONObject().apply {
                put("name", safeName)
                put("parents", JSONArray().put(recordingsFolderId))
                put(
                    "appProperties",
                    JSONObject().apply {
                        put("pakSha256", recording.sha256Checksum)
                        put("callType", recording.callType.name)
                    }
                )
            }.toString()

            val mediaBody = ProgressFileRequestBody(
                file = plainAudioFile,
                contentType = recording.mimeType.toMediaTypeOrNull() ?: "audio/mp4".toMediaType(),
                onProgress = onProgress
            )

            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addPart(
                    MultipartBody.Part.createFormData(
                        "metadata",
                        null,
                        metadata.toRequestBody("application/json; charset=utf-8".toMediaType())
                    )
                )
                .addPart(
                    MultipartBody.Part.createFormData("file", safeName, mediaBody)
                )
                .build()

            val req = Request.Builder()
                .url("$DRIVE_UPLOAD_BASE/files?uploadType=multipart&fields=id,webViewLink")
                .addHeader("Authorization", "Bearer $accessToken")
                .post(multipart)
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Drive upload HTTP ${resp.code}: ${extractErrorMessage(bodyStr)}")
                }
                val json = JSONObject(bodyStr)
                val fileId = json.getString("id")
                val link = json.optString("webViewLink").takeIf { it.isNotBlank() }
                    ?: "https://drive.google.com/file/d/$fileId/view"
                DriveUploadResult(fileId = fileId, webViewLink = link, deduplicated = false)
            }
        }
    }

    suspend fun downloadFile(
        accessToken: String,
        driveFileId: String,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$DRIVE_API_BASE/files/$driveFileId?alt=media")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Drive download HTTP ${resp.code}")
                }
                val stream = resp.body?.byteStream() ?: error("Empty response stream")
                destFile.outputStream().use { out -> stream.copyTo(out) }
                destFile
            }
        }
    }

    suspend fun deleteCloudFile(
        accessToken: String,
        driveFileId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$DRIVE_API_BASE/files/$driveFileId")
                .addHeader("Authorization", "Bearer $accessToken")
                .delete()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 404) {
                    val bodyStr = resp.body?.string().orEmpty()
                    error("Drive delete HTTP ${resp.code}: ${extractErrorMessage(bodyStr)}")
                }
            }
            Unit
        }
    }

    private fun findFolder(accessToken: String, name: String, parentId: String?): String? {
        val parentClause = if (parentId != null) " and '$parentId' in parents" else " and 'root' in parents"
        val query = "mimeType = '$FOLDER_MIME' and name = '$name' and trashed = false$parentClause"
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("$DRIVE_API_BASE/files?q=$encodedQ&fields=files(id,name)&pageSize=1")
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val json = JSONObject(resp.body?.string().orEmpty())
            val arr = json.optJSONArray("files") ?: return null
            return if (arr.length() > 0) arr.getJSONObject(0).getString("id") else null
        }
    }

    private fun createFolder(accessToken: String, name: String, parentId: String?): String {
        val payload = JSONObject().apply {
            put("name", name)
            put("mimeType", FOLDER_MIME)
            if (parentId != null) {
                put("parents", JSONArray().put(parentId))
            }
        }.toString()

        val req = Request.Builder()
            .url("$DRIVE_API_BASE/files?fields=id")
            .addHeader("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Could not create Drive folder '$name' (HTTP ${resp.code}): ${extractErrorMessage(bodyStr)}")
            }
            return JSONObject(bodyStr).getString("id")
        }
    }

    private fun extractErrorMessage(body: String): String {
        return runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: body.take(180)
    }

    private class ProgressFileRequestBody(
        private val file: File,
        private val contentType: okhttp3.MediaType?,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType() = contentType
        override fun contentLength(): Long = file.length()

        override fun writeTo(sink: BufferedSink) {
            val total = file.length().coerceAtLeast(1L)
            val buffer = ByteArray(16 * 1024)
            var uploaded = 0L
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    sink.write(buffer, 0, read)
                    uploaded += read
                    onProgress((uploaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                }
            }
        }
    }
}
