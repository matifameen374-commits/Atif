package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.crypto.AudioCryptoManager
import com.example.data.local.CallType
import com.example.data.local.CloudBackupStatus
import com.example.data.local.PakCallDatabase
import com.example.data.local.RecordingEntity
import com.example.domain.capability.DeviceCapabilityDetector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches Pak Call Recorder`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Pak Call Recorder", context.getString(R.string.app_name))
    }

    @Test
    fun `audio crypto encrypts and decrypts cleanly with sha256 match`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val crypto = AudioCryptoManager(context)
        val samplePayload = ByteArray(150_000) { (it % 251).toByte() }
        val encFile = File(crypto.recordingsDir, "unit_test_${System.currentTimeMillis()}.pakenc")

        val encResult = crypto.encryptStreamFramed(ByteArrayInputStream(samplePayload), encFile)
        assertTrue(encResult.encryptedFile.exists())
        assertEquals(samplePayload.size.toLong(), encResult.plainByteCount)
        assertEquals(64, encResult.sha256Hex.length)

        val out = ByteArrayOutputStream()
        val decryptedBytes = crypto.decryptToStream(encFile, out)
        assertEquals(samplePayload.size.toLong(), decryptedBytes)
        assertArrayEquals(samplePayload, out.toByteArray())
        encFile.delete()
    }

    @Test
    fun `room database inserts deduplicates by checksum and updates backup state`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PakCallDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.recordingDao()

        val id = dao.insert(
            RecordingEntity(
                title = "SIM Call • Test",
                contactName = "Test Contact",
                phoneNumber = "+923001234567",
                callType = CallType.SIM_INCOMING,
                captureSourceLabel = "MIC",
                startedAtMillis = 1_700_000_000_000L,
                durationMillis = 12_500L,
                fileSizeBytes = 24_000L,
                encryptedFilePath = "/tmp/fake.pakenc",
                sha256Checksum = "abc123sha256",
                isEncrypted = true
            )
        )

        dao.markBackedUp(id, "drive_file_99", "https://drive.google.com/file/d/drive_file_99/view", 1_700_000_050_000L)
        val duplicate = dao.findBackedUpByChecksum("abc123sha256")
        assertNotNull(duplicate)
        assertEquals(CloudBackupStatus.BACKED_UP, duplicate?.backupStatus)
        assertEquals("drive_file_99", duplicate?.driveFileId)

        dao.rename(id, "Important Client Call")
        val list = dao.observeAll().first()
        assertEquals("Important Client Call", list.first().title)
        db.close()
    }

    @Test
    fun `capability detector inspects device honestly without crashing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = DeviceCapabilityDetector(context).inspect()
        assertTrue(report.sdkInt >= 24)
        assertTrue(report.simExplanation.isNotBlank())
        assertTrue(report.voipExplanation.isNotBlank())
    }

    @Test
    fun `dashboard renders core metrics and opens library`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pak Call Recorder").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_all_recordings").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_sim_calls").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_whatsapp_calls").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_cloud_backup").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_settings").assertIsDisplayed()

        composeRule.onNodeWithTag("quick_all_recordings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_search_input").assertIsDisplayed()
    }
}
