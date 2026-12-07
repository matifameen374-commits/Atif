package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.preferences.AppSettings
import com.example.domain.capability.DeviceCapabilityReport
import com.example.domain.capability.SimCaptureCapability
import com.example.recording.ActiveRecordingState
import com.example.ui.DashboardStats
import com.example.ui.LibraryFilter
import com.example.ui.components.MetricTile
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatDuration
import com.example.ui.theme.RecordPulseRed

@Composable
fun DashboardScreen(
    stats: DashboardStats,
    settings: AppSettings,
    capability: DeviceCapabilityReport,
    activeRecording: ActiveRecordingState,
    onOpenLibrary: (LibraryFilter) -> Unit,
    onOpenCloudBackup: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCapabilities: () -> Unit,
    onStartManualTest: () -> Unit,
    onStopRecording: () -> Unit,
    onImportAudio: () -> Unit,
    onRequestConsent: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Branded Hero Banner with Live Recording Service Status
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1611)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_waveform),
                        contentDescription = "Pak Call Recorder acoustic waveform",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0.38f)
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xCC070D0A),
                                        Color(0xEA08120E)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.pak_recorder_icon_1796678865599),
                                    contentDescription = "Pak Call Recorder logo",
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Column {
                                    Text(
                                        text = "Pak Call Recorder",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Encrypted Local • Drive Sync",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9CB0A6)
                                    )
                                }
                            }

                            // Recording Service Status Pill
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (activeRecording.isRecording) {
                                    RecordPulseRed.copy(alpha = 0.2f)
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (activeRecording.isRecording) RecordPulseRed else MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .alpha(if (activeRecording.isRecording) pulseAlpha else 1f)
                                            .clip(CircleShape)
                                            .background(
                                                if (activeRecording.isRecording) RecordPulseRed
                                                else MaterialTheme.colorScheme.primary
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (activeRecording.isRecording) "LIVE" else settings.recordingServiceStatus,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        // Active recording telemetry or capture CTA
                        if (activeRecording.isRecording) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = Color(0x66000000),
                                border = BorderStroke(1.dp, RecordPulseRed.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Recording (${activeRecording.captureSourceLabel})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White
                                        )
                                        Text(
                                            text = formatDuration(activeRecording.elapsedMillis),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color(0xFF34D399)
                                        )
                                    }
                                    val normalizedAmp = (activeRecording.currentAmplitude / 18000f).coerceIn(0.05f, 1f)
                                    LinearProgressIndicator(
                                        progress = { normalizedAmp },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50)),
                                        color = Color(0xFF10B981),
                                        trackColor = Color(0x33FFFFFF)
                                    )
                                    Button(
                                        onClick = onStopRecording,
                                        colors = ButtonDefaults.buttonColors(containerColor = RecordPulseRed),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("stop_recording_button")
                                    ) {
                                        Icon(Icons.Filled.Stop, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Stop & Encrypt Recording")
                                    }
                                }
                            }
                        } else {
                            val activeError = activeRecording.lastError ?: settings.lastRecordingError
                            AnimatedVisibility(visible = !activeError.isNullOrBlank()) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = activeError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFFCA5A5),
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (!settings.consentAccepted) onRequestConsent() else onStartManualTest()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("test_capture_button")
                                ) {
                                    Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (settings.consentAccepted) "Test Mic Capture" else "Enable & Consent")
                                }
                                OutlinedButton(
                                    onClick = onImportAudio,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dashboard_import_button")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Import Audio")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Device Capability Summary Strip
        item {
            Card(
                onClick = onOpenCapabilities,
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("capability_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhoneAndroid,
                            contentDescription = "Device capabilities",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${capability.manufacturer} ${capability.model} • ${capability.androidVersionLabel}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        val simLabel = when (capability.simCapability) {
                            SimCaptureCapability.SYSTEM_VOICE_CALL -> "SIM: Two-way VOICE_CALL ready"
                            SimCaptureCapability.LOCAL_MIC_ONLY -> "SIM: Local mic capture only (OS downlink restricted)"
                            SimCaptureCapability.MISSING_PERMISSIONS -> "SIM: Grant Microphone & Phone permissions"
                            SimCaptureCapability.UNAVAILABLE -> "SIM: Unavailable on this device"
                        }
                        Text(
                            text = "$simLabel • WhatsApp: Import & local mic",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Inspect capabilities",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2x2 Metrics Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricTile(
                        title = "Total Recordings",
                        value = stats.totalCount.toString(),
                        subtitle = "${stats.backedUpCount} backed up",
                        icon = Icons.Filled.LibraryMusic,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenLibrary(LibraryFilter.ALL) }
                    )
                    MetricTile(
                        title = "SIM Recordings",
                        value = stats.simCount.toString(),
                        subtitle = if (settings.autoRecordEnabled) "Auto-monitor ON" else "Auto-monitor OFF",
                        icon = Icons.Filled.Call,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenLibrary(LibraryFilter.SIM) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricTile(
                        title = "WhatsApp Calls",
                        value = stats.whatsappCount.toString(),
                        subtitle = if (capability.whatsappInstalled || capability.whatsappBusinessInstalled) {
                            "Manual import ready"
                        } else "Not installed",
                        icon = Icons.Filled.Chat,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenLibrary(LibraryFilter.WHATSAPP) }
                    )
                    MetricTile(
                        title = "Encrypted Storage",
                        value = formatBytes(stats.totalStorageBytes),
                        subtitle = "AES-256-GCM local",
                        icon = Icons.Filled.Lock,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenSettings
                    )
                }
            }
        }

        // Cloud Backup Status Card
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = "Cloud backup status",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Google Drive Backup",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = if (settings.driveScopeGranted && settings.connectedEmail != null) {
                                "Connected"
                            } else "Not Connected",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (settings.driveScopeGranted && settings.connectedEmail != null) {
                                MaterialTheme.colorScheme.primary
                            } else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = settings.connectedEmail?.let {
                            "Account: $it • Folder: Pak Call Recorder / Recordings"
                        } ?: "Sign in with Google to back up encrypted recordings to Google Drive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Last backup: ${formatDateTime(stats.lastBackupMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = onOpenCloudBackup,
                            modifier = Modifier.testTag("dashboard_cloud_button")
                        ) {
                            Text(if (settings.driveScopeGranted) "Manage Backup" else "Connect Drive")
                        }
                    }
                }
            }
        }

        // Requested Quick Navigation Buttons
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Quick Actions",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        label = "All Recordings",
                        icon = Icons.Filled.FolderOpen,
                        onClick = { onOpenLibrary(LibraryFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_all_recordings")
                    )
                    QuickActionButton(
                        label = "SIM Calls",
                        icon = Icons.Filled.Call,
                        onClick = { onOpenLibrary(LibraryFilter.SIM) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_sim_calls")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        label = "WhatsApp Calls",
                        icon = Icons.Filled.GraphicEq,
                        onClick = { onOpenLibrary(LibraryFilter.WHATSAPP) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_whatsapp_calls")
                    )
                    QuickActionButton(
                        label = "Cloud Backup",
                        icon = Icons.Filled.CloudUpload,
                        onClick = onOpenCloudBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_cloud_backup")
                    )
                }
                QuickActionButton(
                    label = "Settings & Privacy",
                    icon = Icons.Filled.Settings,
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_settings")
                )
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        modifier = modifier
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, maxLines = 1)
    }
}
