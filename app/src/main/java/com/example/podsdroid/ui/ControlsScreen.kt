package com.example.podsdroid.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.podsdroid.AapConnectionState
import com.example.podsdroid.NoiseMode
import com.example.podsdroid.PodsUiState
import kotlin.math.roundToInt

@Composable
fun ControlsScreen(
    state: PodsUiState,
    onSelectDevice: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSelectNoiseMode: (NoiseMode) -> Unit,
    onConversationAwareness: (Boolean) -> Unit,
    onAdaptiveNoiseLevel: (Int) -> Unit,
    onPersonalizedVolume: (Boolean) -> Unit,
    onOneBudAnc: (Boolean) -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenSoundSettings: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val haptics = LocalHapticFeedback.current
    val connState = state.control.connectionState
    val isConnected = connState is AapConnectionState.Connected
    val caps = state.capabilities

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Connection status card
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
                    Text("Control Channel (AAP)", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        text = when (connState) {
                            is AapConnectionState.Connected -> if (state.settings.demoMode) "Demo" else "Connected"
                            AapConnectionState.Connecting -> "Connecting"
                            is AapConnectionState.Failed -> "Failed"
                            AapConnectionState.Disconnected -> "Offline"
                        },
                        color = when (connState) {
                            is AapConnectionState.Connected -> if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark
                            AapConnectionState.Connecting -> PodsColors.Amber
                            is AapConnectionState.Failed -> PodsColors.Coral
                            AapConnectionState.Disconnected -> PodsColors.Slate
                        },
                    )
                }

                Text(
                    text = when (connState) {
                        is AapConnectionState.Connected -> "Connected to ${connState.deviceName} (${connState.deviceAddress}) over L2CAP PSM 0x1001."
                        AapConnectionState.Connecting -> "Opening classic L2CAP socket on PSM 0x1001…"
                        is AapConnectionState.Failed -> connState.message
                        AapConnectionState.Disconnected -> "Uses Apple Accessory Protocol over classic L2CAP PSM 0x1001 for noise control and 1% battery reporting."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (connState is AapConnectionState.Failed) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (connState.detail != null) {
                                Text(
                                    text = connState.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            if (connState.likelyStackBug) {
                                Text(
                                    text = "Stock Android's Bluetooth stack often rejects PSM 0x1001 (FCR negotiation bug) unless the OS includes the fix (e.g. Android 16 QPR3+ on supported phones) or is patched. BLE battery scanning still works without it.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isConnected) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            enabled = !state.settings.demoMode,
                        ) {
                            Text("Disconnect")
                        }
                    } else {
                        Button(
                            onClick = onConnect,
                            enabled = connState !is AapConnectionState.Connecting && state.selectedDevice != null,
                        ) {
                            Text(if (connState is AapConnectionState.Connecting) "Connecting…" else "Connect")
                        }
                        FilledTonalButton(
                            onClick = onOpenBluetoothSettings,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        ) {
                            Text("BT Settings")
                        }
                    }
                }
            }
        }

        // Paired device picker
        if (!state.settings.demoMode) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Target Device", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (state.settings.showAllBondedDevices) "All paired" else "AirPods only",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenSettings)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }

                    val devices = state.visibleBondedDevices
                    if (devices.isEmpty()) {
                        Text(
                            text = "No paired AirPods detected. Pair them in Bluetooth settings, or toggle 'Show all paired devices' in Settings if you renamed them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val selectedAddr = state.selectedDevice?.address
                        devices.forEachIndexed { index, device ->
                            val selected = device.address == selectedAddr
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectDevice(device.address) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSelectDevice(device.address) },
                                )
                                Column(modifier = Modifier.padding(start = 6.dp)) {
                                    Text(device.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = device.address,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (index < devices.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }

        // Noise control selector cards (only modes supported by this model)
        if (caps.supportsNoiseControl) {
            val modes = if (caps.supportsAdaptiveAudio) NoiseMode.entries
            else NoiseMode.entries.filter { it != NoiseMode.ADAPTIVE }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Listening Modes", style = MaterialTheme.typography.titleMedium)
                    modes.forEach { mode ->
                        val locked = state.isOnePodAncLocked && (mode == NoiseMode.ANC || mode == NoiseMode.ADAPTIVE)
                        val rowEnabled = isConnected && !locked
                        val selected = state.activeNoiseMode == mode
                        val accent = noiseModeAccent(mode, isDark)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(enabled = rowEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectNoiseMode(mode)
                                },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) accent.copy(alpha = if (isDark) 0.22f else 0.14f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (selected) BorderStroke(1.5.dp, accent) else null,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                NoiseModeGlyph(
                                    mode = mode,
                                    color = if (selected) accent
                                    else if (rowEnabled) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.size(26.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) accent
                                        else if (rowEnabled) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                    )
                                    Text(
                                        text = if (locked) "Enable 'Noise Cancellation with One AirPod' below" else mode.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = if (rowEnabled) 1f else 0.5f,
                                        ),
                                    )
                                }
                                if (selected) {
                                    StatusPill(text = "Active", color = accent)
                                } else if (locked) {
                                    StatusPill(text = "1 pod", color = PodsColors.Slate)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Extended AAP controls (dynamically shown based on model/AAP capabilities)
        val hasAdvancedControls = caps.supportsConversationAwareness ||
            caps.supportsPersonalizedVolume ||
            caps.supportsOneBudAnc ||
            caps.supportsAdaptiveAudio
        if (hasAdvancedControls) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column {
                        Text("Advanced Audio", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Supported features for ${state.status?.model?.displayName ?: "this device"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    var hasPrevRow = false
                    if (caps.supportsConversationAwareness) {
                        hasPrevRow = true
                        ToggleRow(
                            title = "Conversation Awareness",
                            subtitle = "Lowers volume and enables Transparency when you speak",
                            checked = state.control.conversationAwareness ?: false,
                            enabled = isConnected,
                            onCheckedChange = onConversationAwareness,
                        )
                    }
                    if (caps.supportsPersonalizedVolume) {
                        if (hasPrevRow) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        hasPrevRow = true
                        ToggleRow(
                            title = "Personalized Volume",
                            subtitle = "Adapts media volume based on your environment",
                            checked = state.control.personalizedVolume ?: false,
                            enabled = isConnected,
                            onCheckedChange = onPersonalizedVolume,
                        )
                    }
                    if (caps.supportsOneBudAnc) {
                        if (hasPrevRow) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        hasPrevRow = true
                        ToggleRow(
                            title = "Noise Cancellation with One AirPod",
                            subtitle = "Allow ANC while only a single earbud is worn",
                            checked = state.control.oneBudAnc ?: false,
                            enabled = isConnected,
                            onCheckedChange = onOneBudAnc,
                        )
                    }

                    if (caps.supportsAdaptiveAudio) {
                        if (hasPrevRow) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val remoteLevel = state.control.adaptiveNoiseLevel ?: 50
                        var sliderValue by remember(remoteLevel) { mutableFloatStateOf(remoteLevel.toFloat()) }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Adaptive Audio Level",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isConnected) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                )
                                Text(
                                    text = "${sliderValue.roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (isConnected) 1f else 0.45f),
                                )
                            }
                            Slider(
                                value = sliderValue,
                                onValueChange = { sliderValue = it },
                                onValueChangeFinished = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAdaptiveNoiseLevel(sliderValue.roundToInt())
                                },
                                valueRange = 0f..100f,
                                enabled = isConnected,
                                colors = SliderDefaults.colors(
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("More Transparency", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("More ANC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Dynamic Model Capabilities Card (works for any AirPods model or non-Apple Bluetooth brand)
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
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Model Capabilities", style = MaterialTheme.typography.titleMedium)
                        val infoParts = listOfNotNull(
                            state.status?.model?.displayName?.takeIf { state.status.model.code >= 0 },
                            state.control.modelNumber,
                            state.control.manufacturer,
                        )
                        Text(
                            text = if (infoParts.isNotEmpty()) infoParts.joinToString(" • ")
                            else state.selectedDevice?.name ?: "No device selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusPill(
                        text = caps.protocolLabel,
                        color = if (caps.isAppleProtocol) {
                            if (isDark) PodsColors.IndigoSoft else PodsColors.Indigo
                        } else PodsColors.Slate,
                    )
                }

                caps.entries.forEachIndexed { idx, entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (entry.supported) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            )
                            Text(
                                text = entry.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                    alpha = if (entry.supported) 1f else 0.6f,
                                ),
                            )
                        }
                        val pillColor = when (entry.source) {
                            com.example.podsdroid.CapabilitySource.AAP_LIVE -> if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark
                            com.example.podsdroid.CapabilitySource.MODEL_SPEC -> if (isDark) PodsColors.IndigoSoft else PodsColors.Indigo
                            com.example.podsdroid.CapabilitySource.STANDARD_BT -> PodsColors.Amber
                            com.example.podsdroid.CapabilitySource.UNAVAILABLE -> PodsColors.Slate
                        }
                        StatusPill(text = entry.source.label, color = pillColor)
                    }
                    if (idx < caps.entries.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }

        // Live System Audio (Spatial Audio, Head Tracking & Dolby Atmos status from the phone)
        val sysAudio = state.systemAudio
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
                    Text("Spatial & Dolby Audio", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        text = if (sysAudio.spatialEnabled || sysAudio.dolbyState == true) "Active" else "Off",
                        color = if (sysAudio.spatialEnabled || sysAudio.dolbyState == true) {
                            if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark
                        } else PodsColors.Slate,
                    )
                }

                // Live Spatial Audio row
                AudioStatusRow(
                    title = "Spatial Audio (OS)",
                    subtitle = when {
                        sysAudio.spatialEnabled -> sysAudio.spatialLevelLabel ?: "Enabled for Bluetooth audio"
                        sysAudio.spatialAvailable -> "Available on this device (currently off)"
                        else -> "Not supported by this Android device"
                    },
                    pillText = when {
                        sysAudio.spatialEnabled -> "On"
                        sysAudio.spatialAvailable -> "Off"
                        else -> "N/A"
                    },
                    pillColor = when {
                        sysAudio.spatialEnabled -> if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark
                        else -> PodsColors.Slate
                    },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                AudioStatusRow(
                    title = "Head Tracking (OS)",
                    subtitle = if (sysAudio.headTrackerAvailable) {
                        "Hardware head tracker detected"
                    } else {
                        "AirPods IMU isn't bound to Android's system Spatializer"
                    },
                    pillText = if (sysAudio.headTrackerAvailable) "Ready" else "Unavailable",
                    pillColor = if (sysAudio.headTrackerAvailable) {
                        if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark
                    } else PodsColors.Slate,
                )

                if (sysAudio.dolbyState != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    AudioStatusRow(
                        title = "Dolby Atmos",
                        subtitle = if (sysAudio.dolbyState) "Enabled in phone Sound settings"
                        else "Turn on in phone Sound settings for Dolby effect",
                        pillText = if (sysAudio.dolbyState) "On" else "Off",
                        pillColor = if (sysAudio.dolbyState) {
                            if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark
                        } else PodsColors.Slate,
                    )
                }

                if (sysAudio.diracState != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    AudioStatusRow(
                        title = "OReality / Dirac Audio",
                        subtitle = if (sysAudio.diracState) "Active in OxygenOS audio pipeline"
                        else "Disabled in OxygenOS settings",
                        pillText = if (sysAudio.diracState) "On" else "Off",
                        pillColor = if (sysAudio.diracState) {
                            if (isDark) PodsColors.IndigoSoft else PodsColors.Indigo
                        } else PodsColors.Slate,
                    )
                }

                FilledTonalButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSoundSettings()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Text("Configure Dolby & Spatial Settings")
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AudioStatusRow(
    title: String,
    subtitle: String,
    pillText: String,
    pillColor: androidx.compose.ui.graphics.Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StatusPill(text = pillText, color = pillColor)
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
