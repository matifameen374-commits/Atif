package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BackupHistoryEntity
import com.example.data.local.CloudBackupStatus
import com.example.data.local.LocalStorageStatus
import com.example.data.local.RecordingEntity
import com.example.data.preferences.AppSettings
import com.example.ui.components.CloudBackupBadge
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDateTime

@Composable
fun CloudBackupScreen(
    settings: AppSettings,
    recordings: List<RecordingEntity>,
    backupHistory: List<BackupHistoryEntity>,
    selectedIds: Set<Long>,
    isAuthBusy: Boolean,
    oauthConfigured: Boolean,
    onSignInWithGoogle: (switchAccount: Boolean) -> Unit,
    onConnectDrive: () -> Unit,
    onDisconnectAccount: () -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onBackUpSelected: () -> Unit,
    onBackUpAll: () -> Unit,
    onPauseUploads: () -> Unit,
    onResumeRetryUploads: () -> Unit,
    onEmailDriveLink: (RecordingEntity) -> Unit
) {
    val unbackedOrFailed = recordings.filter {
        it.localStatus == LocalStorageStatus.AVAILABLE && it.backupStatus != CloudBackupStatus.BACKED_UP
    }
    val activeUploads = recordings.filter {
        it.backupStatus == CloudBackupStatus.UPLOADING || it.backupStatus == CloudBackupStatus.QUEUED
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Google Account Integration Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = "Google Account",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.connectedDisplayName ?: "Google Account",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = settings.connectedEmail ?: "Not signed in • Secure OAuth 2.0",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isAuthBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    }

                    if (!oauthConfigured) {
                        Text(
                            text = "OAuth Client ID is empty in BuildConfig. Ensure firebase-applet-config.json or GOOGLE_OAUTH_CLIENT_ID is present.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (settings.connectedEmail == null) {
                        Button(
                            onClick = { onSignInWithGoogle(false) },
                            enabled = !isAuthBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("google_sign_in_button")
                        ) {
                            Text("Sign in with Google")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onConnectDrive,
                                enabled = !isAuthBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("connect_drive_button")
                            ) {
                                Icon(Icons.Filled.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (settings.driveScopeGranted) "Reconnect Drive" else "Connect Drive")
                            }
                            OutlinedButton(
                                onClick = { onSignInWithGoogle(true) },
                                enabled = !isAuthBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("switch_account_button")
                            ) {
                                Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Switch Account")
                            }
                        }

                        OutlinedButton(
                            onClick = onDisconnectAccount,
                            enabled = !isAuthBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("disconnect_account_button")
                        ) {
                            Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Disconnect Account")
                        }
                    }
                }
            }
        }

        // Folder & Network Policy Card
        item {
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = "Drive folder",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Target Drive Folder", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Pak Call Recorder / Recordings",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Filled.Wifi,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Wi-Fi Only Backup", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (settings.wifiOnlyBackup) "Uploads paused on mobile data" else "Mobile data backup enabled",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.wifiOnlyBackup,
                            onCheckedChange = onToggleWifiOnly,
                            modifier = Modifier.testTag("cloud_wifi_only_switch")
                        )
                    }
                }
            }
        }

        // Upload Queue Controls
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Backup Queue & Controls", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${unbackedOrFailed.size} pending • SHA-256 deduplication prevents duplicate uploads",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onBackUpAll,
                            enabled = settings.driveScopeGranted && unbackedOrFailed.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("backup_all_button")
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Back Up All")
                        }
                        OutlinedButton(
                            onClick = onBackUpSelected,
                            enabled = settings.driveScopeGranted && selectedIds.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Selected (${selectedIds.size})")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPauseUploads,
                            enabled = activeUploads.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pause")
                        }
                        OutlinedButton(
                            onClick = onResumeRetryUploads,
                            enabled = settings.driveScopeGranted && unbackedOrFailed.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Resume / Retry")
                        }
                    }
                }
            }
        }

        // Selectable Recordings for Manual Upload + Live Progress
        if (unbackedOrFailed.isNotEmpty()) {
            item {
                Text(
                    text = "Select Recordings to Back Up",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(unbackedOrFailed, key = { "sel_${it.id}" }) { rec ->
                Card(
                    shape = MaterialTheme.shapes.small,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = selectedIds.contains(rec.id),
                                onCheckedChange = { onToggleSelection(rec.id) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatBytes(rec.fileSizeBytes)} • ${rec.callType.displayLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            CloudBackupBadge(rec.backupStatus)
                        }
                        if (rec.backupStatus == CloudBackupStatus.UPLOADING) {
                            LinearProgressIndicator(
                                progress = { rec.backupProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (rec.backupStatus == CloudBackupStatus.FAILED && !rec.lastBackupError.isNullOrBlank()) {
                            Text(
                                text = rec.lastBackupError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Backup History
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Backup History",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (backupHistory.isEmpty()) {
            item {
                Text(
                    text = "No cloud backup events recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(backupHistory, key = { "hist_${it.id}" }) { entry ->
                Card(
                    shape = MaterialTheme.shapes.small,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${entry.recordingTitle} • ${entry.status.label}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.message} (${formatDateTime(entry.timestampMillis)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (entry.driveWebLink != null) {
                            val matchingRec = recordings.find { it.id == entry.recordingId }
                            if (matchingRec != null) {
                                IconButton(onClick = { onEmailDriveLink(matchingRec) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Email,
                                        contentDescription = "Email Google Drive link",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
