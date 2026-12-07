package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.capability.DeviceCapabilityReport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapabilityInspectorSheet(
    report: DeviceCapabilityReport,
    onRequestPermissions: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Device Capability Inspector",
                    style = MaterialTheme.typography.headlineSmall
                )
                OutlinedButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh probe", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Probe")
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("${report.manufacturer} ${report.model}", style = MaterialTheme.typography.titleMedium)
                    Text(report.androidVersionLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Recommended Source: ${report.recommendedAudioSourceLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }

            Text("SIM Call Recording", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(report.simExplanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text("WhatsApp & VoIP Capture", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(report.voipExplanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text("Hardware & Permission Matrix", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            CapabilityRow("Microphone (RECORD_AUDIO)", report.permissions.recordAudio)
            CapabilityRow("Phone State (READ_PHONE_STATE)", report.permissions.readPhoneState)
            CapabilityRow("Call Log Number Lookup (Optional)", report.permissions.readCallLog)
            CapabilityRow("Contacts Name Lookup (Optional)", report.permissions.readContacts)
            CapabilityRow("Notifications (POST_NOTIFICATIONS)", report.permissions.postNotifications)
            CapabilityRow("AudioRecord MIC Probe", report.micProbePassed)
            CapabilityRow("AudioRecord VOICE_COMMUNICATION Probe", report.voiceCommunicationProbePassed)
            CapabilityRow("System CAPTURE_AUDIO_OUTPUT Privilege", report.hasCaptureAudioOutputPrivilege)
            CapabilityRow("WhatsApp / WhatsApp Business Installed", report.whatsappInstalled || report.whatsappBusinessInstalled)

            if (!report.permissions.coreSimRecordingReady || !report.permissions.postNotifications) {
                Button(
                    onClick = onRequestPermissions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_permissions_button")
                ) {
                    Text("Grant Required Permissions")
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Close")
            }
        }
    }
}

@Composable
private fun CapabilityRow(label: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = if (ok) "Available" else "Unavailable",
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}
