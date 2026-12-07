package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AudioQualityPreset
import com.example.data.local.BackupFrequency
import com.example.data.local.RetentionPolicy
import com.example.data.local.ThemeMode
import com.example.data.preferences.AppSettings
import com.example.domain.capability.DeviceCapabilityReport
import com.example.ui.DashboardStats
import com.example.ui.components.formatBytes

@Composable
fun SettingsScreen(
    settings: AppSettings,
    stats: DashboardStats,
    capability: DeviceCapabilityReport,
    onToggleAutoRecord: (Boolean) -> Unit,
    onToggleSimRecording: (Boolean) -> Unit,
    onSelectQuality: (AudioQualityPreset) -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onSelectBackupFrequency: (BackupFrequency) -> Unit,
    onToggleEmailNotification: (Boolean) -> Unit,
    onSelectRetention: (RetentionPolicy) -> Unit,
    onApplyRetentionNow: () -> Unit,
    onClearCache: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onOpenCapabilities: () -> Unit,
    onOpenGoogleAccount: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onRequestConsent: () -> Unit,
    onRevokeConsent: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Recording Engine Settings
        item {
            SectionCard(title = "Call Recording & Capture") {
                SettingSwitchRow(
                    title = "Automatic Recording",
                    subtitle = if (settings.consentAccepted) {
                        "Monitors SIM call state when technically permitted"
                    } else "Requires informed consent first",
                    checked = settings.autoRecordEnabled,
                    onCheckedChange = { want ->
                        if (want && !settings.consentAccepted) onRequestConsent() else onToggleAutoRecord(want)
                    },
                    testTag = "setting_auto_record"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingSwitchRow(
                    title = "SIM Recording",
                    subtitle = capability.simCapability.badge,
                    checked = settings.simRecordingEnabled,
                    onCheckedChange = onToggleSimRecording,
                    testTag = "setting_sim_record"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingActionRow(
                    title = "Compatible VoIP Capture Status",
                    subtitle = "${capability.voipCapability.badge} (WhatsApp requires manual import)",
                    onClick = onOpenCapabilities
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Audio Quality", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioQualityPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.audioQuality == preset,
                                onClick = { onSelectQuality(preset) },
                                label = { Text(preset.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    Text(
                        text = settings.audioQuality.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Google Account & Cloud Backup
        item {
            SectionCard(title = "Google Account & Cloud Backup") {
                SettingActionRow(
                    title = "Google Account Settings",
                    subtitle = settings.connectedEmail ?: "No Google account connected",
                    leadingIcon = Icons.Filled.AccountCircle,
                    onClick = onOpenGoogleAccount
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingSwitchRow(
                    title = "Auto Backup to Google Drive",
                    subtitle = "Automatically queue completed recordings",
                    checked = settings.autoBackupEnabled,
                    onCheckedChange = onToggleAutoBackup,
                    testTag = "setting_auto_backup"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingSwitchRow(
                    title = "Wi-Fi-Only Backup",
                    subtitle = "Wait for unmetered Wi-Fi before uploading",
                    checked = settings.wifiOnlyBackup,
                    onCheckedChange = onToggleWifiOnly,
                    testTag = "setting_wifi_only"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingSwitchRow(
                    title = "Mobile Data Backup",
                    subtitle = "Allow uploads over cellular data",
                    checked = !settings.wifiOnlyBackup,
                    onCheckedChange = { allowMobile -> onToggleWifiOnly(!allowMobile) },
                    testTag = "setting_mobile_data"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Backup Frequency", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BackupFrequency.entries.forEach { freq ->
                            FilterChip(
                                selected = settings.backupFrequency == freq,
                                onClick = { onSelectBackupFrequency(freq) },
                                label = {
                                    Text(
                                        when (freq) {
                                            BackupFrequency.IMMEDIATE -> "Immediate"
                                            BackupFrequency.EVERY_6_HOURS -> "6 Hours"
                                            BackupFrequency.DAILY -> "Daily"
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingSwitchRow(
                    title = "Email Drive Link Option",
                    subtitle = "Enable quick email sharing of completed Drive backup links",
                    checked = settings.emailLinkNotificationEnabled,
                    onCheckedChange = onToggleEmailNotification,
                    testTag = "setting_email_notif"
                )
            }
        }

        // Appearance & Storage Management
        item {
            SectionCard(title = "Appearance & Storage Management") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Interface Theme", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Encrypted Local Storage Used: ${formatBytes(stats.totalStorageBytes)} (${stats.totalCount} items)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recording Retention", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RetentionPolicy.entries.forEach { policy ->
                            FilterChip(
                                selected = settings.retentionPolicy == policy,
                                onClick = { onSelectRetention(policy) },
                                label = {
                                    Text(
                                        when (policy) {
                                            RetentionPolicy.FOREVER -> "Forever"
                                            RetentionPolicy.DAYS_30 -> "30d"
                                            RetentionPolicy.DAYS_90 -> "90d"
                                            RetentionPolicy.DAYS_180 -> "180d"
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onApplyRetentionNow,
                        enabled = settings.retentionPolicy != RetentionPolicy.FOREVER,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply Retention")
                    }
                    OutlinedButton(
                        onClick = onClearCache,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear Cache")
                    }
                }
            }
        }

        // Privacy, Consent & Security Guarantees
        item {
            SectionCard(title = "Privacy, Consent & Security") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Visible Indicator Enforced: Recording always displays a persistent system notification and never operates covertly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingActionRow(
                    title = if (settings.consentAccepted) "Consent Accepted (Tap to Revoke)" else "Informed Consent Pending",
                    subtitle = if (settings.consentAccepted) "Tap to revoke automatic recording consent" else "Review and accept recording terms",
                    leadingIcon = Icons.Filled.Security,
                    onClick = { if (settings.consentAccepted) onRevokeConsent() else onRequestConsent() }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingActionRow(
                    title = "Privacy Policy",
                    subtitle = "Encryption, permissions, and Google Drive scope details",
                    leadingIcon = Icons.Filled.Policy,
                    onClick = onOpenPrivacyPolicy
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingActionRow(
    title: String,
    subtitle: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
