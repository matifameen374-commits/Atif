package com.example.data.local

enum class CallType(val displayLabel: String) {
    SIM_INCOMING("SIM Incoming"),
    SIM_OUTGOING("SIM Outgoing"),
    SIM_UNKNOWN("SIM Call"),
    WHATSAPP_VOICE("WhatsApp Voice"),
    WHATSAPP_VIDEO("WhatsApp Video"),
    IMPORTED_AUDIO("Imported Audio");

    fun isSim(): Boolean = this == SIM_INCOMING || this == SIM_OUTGOING || this == SIM_UNKNOWN
    fun isWhatsApp(): Boolean = this == WHATSAPP_VOICE || this == WHATSAPP_VIDEO
}

enum class LocalStorageStatus(val label: String) {
    AVAILABLE("Encrypted Local"),
    MISSING("Local File Missing"),
    DELETED_LOCAL("Cloud Only")
}

enum class CloudBackupStatus(val label: String) {
    NOT_BACKED_UP("Not Backed Up"),
    QUEUED("Queued"),
    UPLOADING("Uploading"),
    PAUSED("Paused"),
    BACKED_UP("Backed Up"),
    FAILED("Failed")
}

enum class BackupHistoryStatus(val label: String) {
    STARTED("Started"),
    SUCCESS("Uploaded"),
    FAILED("Failed"),
    PAUSED("Paused"),
    CLOUD_DELETED("Cloud Deleted")
}

enum class AudioQualityPreset(
    val label: String,
    val sampleRateHz: Int,
    val bitrateBps: Int
) {
    STANDARD("Standard (64 kbps)", 16000, 64000),
    HIGH("High (128 kbps)", 44100, 128000),
    STUDIO("Studio (256 kbps)", 48000, 256000)
}

enum class BackupFrequency(val label: String, val intervalHours: Long) {
    IMMEDIATE("Immediate after call", 0L),
    EVERY_6_HOURS("Every 6 hours", 6L),
    DAILY("Daily", 24L)
}

enum class RetentionPolicy(val label: String, val days: Int) {
    FOREVER("Keep forever", 0),
    DAYS_30("30 days", 30),
    DAYS_90("90 days", 90),
    DAYS_180("180 days", 180)
}

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    DARK("Dark (Obsidian)"),
    LIGHT("Light (Crisp)")
}
