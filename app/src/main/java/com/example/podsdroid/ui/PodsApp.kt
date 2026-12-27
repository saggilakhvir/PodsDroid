package com.example.podsdroid.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.podsdroid.PodsUiState
import com.example.podsdroid.PodsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodsApp(
    state: PodsUiState,
    viewModel: PodsViewModel,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenSoundSettings: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val tabs = listOf("Overview", "Controls")
    val safeTab = selectedTab.coerceIn(0, tabs.lastIndex)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    if (state.permissionsGranted && state.bluetoothEnabled && !state.settings.demoMode) {
                        IconButton(onClick = viewModel::rescan) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan")
                        }
                    }
                },
                title = {
                    if (safeTab == 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "PodsDroid",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            if (state.settings.demoMode) {
                                StatusPill(text = "DEMO", color = PodsColors.Amber)
                            }
                        }
                    } else {
                        Text(
                            text = tabs[safeTab],
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                tabs.forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = safeTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            NavIconGlyph(
                                tabIndex = index,
                                color = if (safeTab == index) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        label = { Text(title) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                !state.settings.demoMode && !state.bluetoothSupported -> {
                    BlockingStateCard(
                        title = "Bluetooth unavailable",
                        body = "This device does not report a Bluetooth adapter. You can still preview the app in Demo mode.",
                        primaryLabel = "Try demo",
                        onPrimary = { viewModel.updateDemoMode(true) },
                    )
                }
                !state.settings.demoMode && !state.permissionsGranted -> {
                    BlockingStateCard(
                        title = "Bluetooth permission needed",
                        body = "PodsDroid needs Nearby devices (Bluetooth scan & connect) permission to detect AirPods battery levels and connect the control channel.",
                        primaryLabel = "Grant permissions",
                        onPrimary = onRequestPermissions,
                        secondaryLabel = "App settings",
                        onSecondary = onOpenAppSettings,
                        tertiaryLabel = "Try demo mode",
                        onTertiary = { viewModel.updateDemoMode(true) },
                    )
                }
                !state.settings.demoMode && !state.bluetoothEnabled -> {
                    BlockingStateCard(
                        title = "Bluetooth is off",
                        body = "Turn on Bluetooth to detect nearby AirPods battery broadcasts and access noise control.",
                        primaryLabel = "Open Bluetooth settings",
                        onPrimary = onOpenBluetoothSettings,
                        secondaryLabel = "Try demo",
                        onSecondary = { viewModel.updateDemoMode(true) },
                    )
                }
                else -> when (safeTab) {
                    0 -> OverviewScreen(
                        state = state,
                        onRescan = viewModel::rescan,
                        onConnectControl = viewModel::connectControlChannel,
                        onSelectNoiseMode = viewModel::setNoiseMode,
                        onSetVolumePercent = viewModel::setMediaVolumePercent,
                        onEnableOneBudAnc = { viewModel.setOneBudAnc(true) },
                        onEnableDemo = { viewModel.updateDemoMode(true) },
                        onOpenControls = { selectedTab = 1 },
                    )
                    else -> ControlsScreen(
                        state = state,
                        onSelectDevice = viewModel::selectDevice,
                        onConnect = viewModel::connectControlChannel,
                        onDisconnect = { viewModel.disconnectControlChannel(manual = true) },
                        onSelectNoiseMode = viewModel::setNoiseMode,
                        onConversationAwareness = viewModel::setConversationAwareness,
                        onAdaptiveNoiseLevel = viewModel::setAdaptiveNoiseLevel,
                        onPersonalizedVolume = viewModel::setPersonalizedVolume,
                        onOneBudAnc = viewModel::setOneBudAnc,
                        onOpenBluetoothSettings = onOpenBluetoothSettings,
                        onOpenSoundSettings = onOpenSoundSettings,
                        onOpenSettings = { showSettings = true },
                    )
                }
            }
        }
    }

    if (showSettings) {
        SettingsSheet(
            settings = state.settings,
            onDismiss = { showSettings = false },
            onThemeModeChange = viewModel::updateThemeMode,
            onAutoConnectChange = viewModel::updateAutoConnect,
            onAutoPlayPauseChange = viewModel::updateAutoPlayPause,
            onShowAllBondedChange = viewModel::updateShowAllBonded,
            onLowBatteryThresholdChange = viewModel::updateLowBatteryThreshold,
            onDemoModeChange = viewModel::updateDemoMode,
        )
    }
}

@Composable
private fun BlockingStateCard(
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    tertiaryLabel: String? = null,
    onTertiary: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RadarPulse(
                    color = MaterialTheme.colorScheme.primary,
                    isActive = false,
                    modifier = Modifier.size(110.dp),
                )
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Button(onClick = onPrimary, modifier = Modifier.fillMaxWidth()) {
                    Text(primaryLabel)
                }
                if (secondaryLabel != null && onSecondary != null) {
                    FilledTonalButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth()) {
                        Text(secondaryLabel)
                    }
                }
                if (tertiaryLabel != null && onTertiary != null) {
                    androidx.compose.material3.TextButton(onClick = onTertiary) {
                        Text(tertiaryLabel)
                    }
                }
            }
        }
    }
}
