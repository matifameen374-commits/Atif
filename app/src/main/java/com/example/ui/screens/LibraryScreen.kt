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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CloudBackupStatus
import com.example.data.local.LocalStorageStatus
import com.example.data.local.RecordingEntity
import com.example.domain.capability.DeviceCapabilityReport
import com.example.media.PlaybackState
import com.example.ui.LibraryFilter
import com.example.ui.components.CallTypePill
import com.example.ui.components.CloudBackupBadge
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDateOnly
import com.example.ui.components.formatDuration
import com.example.ui.components.formatTimeOnly

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    recordings: List<RecordingEntity>,
    searchQuery: String,
    selectedFilter: LibraryFilter,
    sortNewestFirst: Boolean,
    playbackState: PlaybackState,
    capability: DeviceCapabilityReport,
    onSearchChange: (String) -> Unit,
    onSelectFilter: (LibraryFilter) -> Unit,
    onToggleSort: () -> Unit,
    onPlayOrToggle: (RecordingEntity) -> Unit,
    onSeek: (Int) -> Unit,
    onStopPlayback: () -> Unit,
    onRename: (Long, String) -> Unit,
    onShare: (RecordingEntity) -> Unit,
    onExport: (RecordingEntity) -> Unit,
    onBackUpNow: (RecordingEntity) -> Unit,
    onDownloadFromCloud: (RecordingEntity) -> Unit,
    onEmailDriveLink: (RecordingEntity) -> Unit,
    onDeleteLocalOnly: (RecordingEntity) -> Unit,
    onDeleteCloudCopy: (RecordingEntity) -> Unit,
    onDeletePermanent: (RecordingEntity, Boolean) -> Unit,
    onImportWhatsAppAudio: () -> Unit,
    onOpenCapabilities: () -> Unit
) {
    var activeMenuRecording by remember { mutableStateOf<RecordingEntity?>(null) }
    var renameTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var deleteLocalTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var deleteCloudTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var deletePermanentTarget by remember { mutableStateOf<RecordingEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search + Sort Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search name, number, type…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .weight(1f)
                    .testTag("library_search_input")
            )
            FilledTonalSortButton(
                newestFirst = sortNewestFirst,
                onClick = onToggleSort
            )
        }

        // Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibraryFilter.entries) { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.label) },
                    leadingIcon = if (selectedFilter == filter) {
                        { Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                )
            }
        }

        // Contextual Capability / Import Notice for SIM & WhatsApp filters
        if (selectedFilter == LibraryFilter.WHATSAPP || selectedFilter == LibraryFilter.SIM) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "Compatibility info",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedFilter == LibraryFilter.WHATSAPP) {
                                capability.voipCapability.badge
                            } else {
                                capability.simCapability.badge
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Text(
                        text = if (selectedFilter == LibraryFilter.WHATSAPP) {
                            capability.voipExplanation
                        } else {
                            capability.simExplanation
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedFilter == LibraryFilter.WHATSAPP) {
                            Button(
                                onClick = onImportWhatsAppAudio,
                                modifier = Modifier.testTag("import_whatsapp_button")
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import Audio")
                            }
                        }
                        OutlinedButton(onClick = onOpenCapabilities) {
                            Text("Device Report")
                        }
                    }
                }
            }
        }

        // Recordings List or Empty State
        if (recordings.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LibraryMusic,
                    contentDescription = "No recordings",
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No recordings found",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Captures from permitted calls, microphone tests, or imported audio files will appear here encrypted with AES-256.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onImportWhatsAppAudio) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Audio File")
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(recordings, key = { it.id }) { rec ->
                    val isCurrent = playbackState.activeRecordingId == rec.id
                    val isPlaying = isCurrent && playbackState.isPlaying
                    RecordingCard(
                        recording = rec,
                        isPlaying = isPlaying,
                        onPlayToggle = { onPlayOrToggle(rec) },
                        onOpenMenu = { activeMenuRecording = rec }
                    )
                }
            }
        }

        // Docked Mini-Player
        if (playbackState.activeRecordingId != null) {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                recordings.find { it.id == playbackState.activeRecordingId }?.let(onPlayOrToggle)
                            },
                            modifier = Modifier.testTag("mini_player_toggle")
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) "Pause" else "Play"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playbackState.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = playbackState.error ?: "${formatDuration(playbackState.positionMillis.toLong())} / ${formatDuration(playbackState.durationMillis.toLong())}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (playbackState.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onStopPlayback) {
                            Icon(Icons.Filled.Close, contentDescription = "Close player")
                        }
                    }
                    if (playbackState.durationMillis > 0 && playbackState.error == null) {
                        Slider(
                            value = playbackState.positionMillis.toFloat().coerceIn(0f, playbackState.durationMillis.toFloat()),
                            onValueChange = { onSeek(it.toInt()) },
                            valueRange = 0f..playbackState.durationMillis.toFloat(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    // Recording Actions Bottom Sheet
    activeMenuRecording?.let { rec ->
        ModalBottomSheet(onDismissRequest = { activeMenuRecording = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(rec.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${rec.contactName ?: rec.phoneNumber ?: "Unknown Caller"} • ${formatDateOnly(rec.startedAtMillis)} at ${formatTimeOnly(rec.startedAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))

                if (rec.localStatus == LocalStorageStatus.AVAILABLE) {
                    SheetActionRow("Rename Recording", Icons.Filled.DriveFileRenameOutline) {
                        activeMenuRecording = null
                        renameTarget = rec
                    }
                    SheetActionRow("Share Audio", Icons.Filled.Share) {
                        activeMenuRecording = null
                        onShare(rec)
                    }
                    SheetActionRow("Export Unencrypted Copy", Icons.Filled.FileDownload) {
                        activeMenuRecording = null
                        onExport(rec)
                    }
                    if (rec.backupStatus != CloudBackupStatus.BACKED_UP) {
                        SheetActionRow("Back Up to Google Drive", Icons.Filled.CloudUpload) {
                            activeMenuRecording = null
                            onBackUpNow(rec)
                        }
                    }
                } else if (rec.driveFileId != null) {
                    SheetActionRow("Download from Google Drive", Icons.Filled.CloudDownload) {
                        activeMenuRecording = null
                        onDownloadFromCloud(rec)
                    }
                }

                if (rec.driveWebLink != null) {
                    SheetActionRow("Email Google Drive Link", Icons.Filled.Email) {
                        activeMenuRecording = null
                        onEmailDriveLink(rec)
                    }
                }

                if (rec.localStatus == LocalStorageStatus.AVAILABLE && rec.driveFileId != null) {
                    SheetActionRow("Delete Local File (Keep Cloud)", Icons.Filled.Delete) {
                        activeMenuRecording = null
                        deleteLocalTarget = rec
                    }
                }

                if (rec.driveFileId != null) {
                    SheetActionRow("Delete Cloud Copy from Drive", Icons.Filled.CloudDone, isDestructive = true) {
                        activeMenuRecording = null
                        deleteCloudTarget = rec
                    }
                }

                SheetActionRow("Delete Permanently", Icons.Filled.DeleteForever, isDestructive = true) {
                    activeMenuRecording = null
                    deletePermanentTarget = rec
                }
            }
        }
    }

    // Rename Dialog
    renameTarget?.let { rec ->
        var text by remember(rec.id) { mutableStateOf(rec.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Recording") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRename(rec.id, text)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Confirm Delete Local Only
    deleteLocalTarget?.let { rec ->
        AlertDialog(
            onDismissRequest = { deleteLocalTarget = null },
            title = { Text("Delete Local Copy?") },
            text = { Text("This removes the local encrypted audio file for \"${rec.title}\". Its Google Drive copy remains intact.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteLocalOnly(rec)
                    deleteLocalTarget = null
                }) { Text("Delete Local") }
            },
            dismissButton = {
                TextButton(onClick = { deleteLocalTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Confirm Delete Cloud Copy (Explicit Confirmation Required)
    deleteCloudTarget?.let { rec ->
        AlertDialog(
            onDismissRequest = { deleteCloudTarget = null },
            title = { Text("Delete Cloud Copy from Google Drive?") },
            text = { Text("This permanently deletes \"${rec.title}\" from your Google Drive folder (Pak Call Recorder / Recordings). This cannot be undone.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteCloudCopy(rec)
                        deleteCloudTarget = null
                    }
                ) { Text("Delete Cloud Copy") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCloudTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Confirm Permanent Delete
    deletePermanentTarget?.let { rec ->
        AlertDialog(
            onDismissRequest = { deletePermanentTarget = null },
            title = { Text("Permanently Delete Recording?") },
            text = {
                Text(
                    if (rec.driveFileId != null) {
                        "Delete \"${rec.title}\" locally and from Google Drive?"
                    } else {
                        "Permanently delete \"${rec.title}\" from encrypted local storage? This cannot be undone."
                    }
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeletePermanent(rec, rec.driveFileId != null)
                        deletePermanentTarget = null
                    }
                ) { Text("Delete Permanently") }
            },
            dismissButton = {
                TextButton(onClick = { deletePermanentTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FilledTonalSortButton(newestFirst: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        modifier = Modifier.testTag("library_sort_button")
    ) {
        Icon(Icons.Filled.Sort, contentDescription = "Sort by date", modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(if (newestFirst) "Newest" else "Oldest")
    }
}

@Composable
private fun RecordingCard(
    recording: RecordingEntity,
    isPlaying: Boolean,
    onPlayToggle: () -> Unit,
    onOpenMenu: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
                ) {
                    IconButton(
                        onClick = onPlayToggle,
                        enabled = recording.localStatus == LocalStorageStatus.AVAILABLE,
                        modifier = Modifier.testTag("play_button_${recording.id}")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = if (isPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = recording.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val party = recording.contactName ?: recording.phoneNumber ?: "Number unavailable"
                    Text(
                        text = "$party • ${formatDateOnly(recording.startedAtMillis)} • ${formatTimeOnly(recording.startedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onOpenMenu,
                    modifier = Modifier.testTag("recording_menu_${recording.id}")
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Recording options")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CallTypePill(recording.callType)
                Text(
                    text = "${formatDuration(recording.durationMillis)} • ${formatBytes(recording.fileSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = recording.localStatus.label,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = recording.localStatus.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CloudBackupBadge(recording.backupStatus)
            }

            if (recording.backupStatus == CloudBackupStatus.UPLOADING) {
                LinearProgressIndicator(
                    progress = { recording.backupProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (recording.backupStatus == CloudBackupStatus.FAILED && !recording.lastBackupError.isNullOrBlank()) {
                Text(
                    text = recording.lastBackupError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = tint)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(title, modifier = Modifier.weight(1f))
    }
}
