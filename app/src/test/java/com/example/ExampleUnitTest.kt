package com.example

import com.example.data.local.AudioQualityPreset
import com.example.data.local.CallType
import com.example.data.local.CloudBackupStatus
import com.example.data.local.LocalStorageStatus
import com.example.data.local.RecordingEntity
import com.example.data.local.RetentionPolicy
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun callType_classification_is_accurate() {
        assertTrue(CallType.SIM_INCOMING.isSim())
        assertTrue(CallType.SIM_OUTGOING.isSim())
        assertTrue(CallType.SIM_UNKNOWN.isSim())
        assertFalse(CallType.SIM_INCOMING.isWhatsApp())

        assertTrue(CallType.WHATSAPP_VOICE.isWhatsApp())
        assertTrue(CallType.WHATSAPP_VIDEO.isWhatsApp())
        assertFalse(CallType.WHATSAPP_VOICE.isSim())

        assertFalse(CallType.IMPORTED_AUDIO.isSim())
        assertFalse(CallType.IMPORTED_AUDIO.isWhatsApp())
    }

    @Test
    fun formatDuration_formats_seconds_minutes_and_hours() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("00:45", formatDuration(45_000L))
        assertEquals("02:05", formatDuration(125_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))
    }

    @Test
    fun formatBytes_scales_units_cleanly() {
        assertEquals("512 B", formatBytes(512L))
        assertEquals("2.0 KB", formatBytes(2048L))
        assertEquals("1.50 MB", formatBytes(1572864L))
    }

    @Test
    fun audioQuality_and_retention_presets_have_valid_values() {
        assertTrue(AudioQualityPreset.STUDIO.bitrateBps > AudioQualityPreset.HIGH.bitrateBps)
        assertTrue(AudioQualityPreset.HIGH.bitrateBps > AudioQualityPreset.STANDARD.bitrateBps)
        assertEquals(0, RetentionPolicy.FOREVER.days)
        assertEquals(30, RetentionPolicy.DAYS_30.days)
    }

    @Test
    fun recordingEntity_defaults_to_encrypted_and_not_backed_up() {
        val rec = RecordingEntity(
            title = "Test",
            contactName = null,
            phoneNumber = null,
            callType = CallType.SIM_OUTGOING,
            captureSourceLabel = "MIC",
            startedAtMillis = 1000L,
            durationMillis = 5000L,
            fileSizeBytes = 1024L,
            encryptedFilePath = "/data/user/0/app/files/recordings/test.pakenc",
            sha256Checksum = "0".repeat(64)
        )
        assertTrue(rec.isEncrypted)
        assertEquals(LocalStorageStatus.AVAILABLE, rec.localStatus)
        assertEquals(CloudBackupStatus.NOT_BACKED_UP, rec.backupStatus)
    }
}
