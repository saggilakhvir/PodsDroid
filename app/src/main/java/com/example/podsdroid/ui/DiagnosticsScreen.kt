package com.example.podsdroid.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.podsdroid.PacketDirection
import com.example.podsdroid.PodsUiState
import com.example.podsdroid.ScanState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    state: PodsUiState,
    onClearLogs: () -> Unit,
    onRescan: () -> Unit,
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf<PacketDirection?>(null) }
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    val filteredLogs = remember(state.control.logs, filter) {
        if (filter == null) state.control.logs.asReversed()
        else state.control.logs.filter { it.direction == filter }.asReversed()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // System health summary
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Radio & Permissions", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onRescan) { Text("Rescan") }
                }
                KeyValueRow("Bluetooth permissions", if (state.permissionsGranted) "Granted" else "Missing")
                KeyValueRow("Bluetooth adapter", if (state.bluetoothEnabled) "Enabled" else if (state.bluetoothSupported) "Off" else "Unsupported")
                KeyValueRow(
                    "BLE scanner",
                    when (val s = state.scanState) {
                        ScanState.Scanning -> "Active"
                        ScanState.Idle -> "Paused"
                        is ScanState.Error -> "Error (${s.code ?: "?"})"
                    },
                )
                KeyValueRow("BLE packets parsed", state.blePacketsSeen.toString())
                KeyValueRow("Paired devices", state.bondedDevices.size.toString())
            }
        }

        // BLE raw packet breakdown
        val status = state.status
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("BLE Proximity Frame", style = MaterialTheme.typography.titleMedium)
                    if (status != null && status.rawHex.isNotBlank()) {
                        TextButton(onClick = { copyText(context, "BLE Hex", status.rawHex) }) {
                            Text("Copy")
                        }
                    }
                }
                if (status == null) {
                    Text(
                        text = "No Apple 0x004C / type 0x07 frame captured yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ) {
                        Text(
                            text = status.rawHex.ifBlank { "(no BLE frame — AAP source)" },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    KeyValueRow("Model ID", if (status.model.code >= 0) "0x%04X (${status.model.displayName})".format(status.model.code) else "Unknown")
                    if (status.rawHex.isNotBlank()) {
                        KeyValueRow("Color", "${status.color.label} (0x%02X)".format(status.color.code and 0xFF))
                        KeyValueRow("Flip bit", if (status.flipBit) "Flipped (0)" else "Normal (1)")
                        KeyValueRow("Lid counter", status.lidOpenCount?.toString() ?: "—")
                    }
                    KeyValueRow("RSSI", if (status.rssi != 0) "${status.rssi} dBm" else "—")
                    KeyValueRow("Battery source", if (status.isExactFromAap) "AAP (1% steps)" else "BLE (10% steps)")
                }
            }
        }

        // AAP packet log
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("AAP Packet Log", style = MaterialTheme.typography.titleMedium)
                    Row {
                        if (state.control.logs.isNotEmpty()) {
                            TextButton(onClick = {
                                val text = state.control.logs.joinToString("\n") { entry ->
                                    val ts = timeFormat.format(Date(entry.timestampMs))
                                    val det = entry.detail?.let { " | $it" } ?: ""
                                    "[$ts] ${entry.direction.tag}: ${entry.message}$det"
                                }
                                copyText(context, "PodsDroid AAP Log", text)
                            }) { Text("Copy") }
                            TextButton(onClick = onClearLogs) { Text("Clear") }
                        }
                    }
                }

                val chipColors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = filter == null,
                        onClick = { filter = null },
                        label = { Text("All ${state.control.logs.size}", maxLines = 1) },
                        colors = chipColors,
                    )
                    PacketDirection.entries.forEach { dir ->
                        val count = state.control.logs.count { it.direction == dir }
                        FilterChip(
                            selected = filter == dir,
                            onClick = { filter = if (filter == dir) null else dir },
                            label = { Text("${dir.tag} $count", maxLines = 1) },
                            colors = chipColors,
                        )
                    }
                }

                if (filteredLogs.isEmpty()) {
                    Text(
                        text = "No packets logged yet. Connect the control channel in Controls to capture L2CAP frames.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredLogs.take(60).forEachIndexed { idx, entry ->
                            val dirColor = when (entry.direction) {
                                PacketDirection.TX -> PodsColors.IndigoSoft
                                PacketDirection.RX -> PodsColors.Emerald
                                PacketDirection.INFO -> PodsColors.Slate
                                PacketDirection.ERROR -> PodsColors.Coral
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = entry.direction.tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = dirColor,
                                        )
                                        Text(
                                            text = entry.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Text(
                                        text = timeFormat.format(Date(entry.timestampMs)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                if (entry.detail != null) {
                                    Text(
                                        text = entry.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (idx == 59 && filteredLogs.size > 60) {
                                HorizontalDivider()
                                Text(
                                    text = "Showing latest 60 of ${filteredLogs.size} entries",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = Color.Unspecified,
        )
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cb = context.getSystemService(ClipboardManager::class.java)
    cb?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
}
