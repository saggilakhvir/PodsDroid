package com.example.podsdroid

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.Spatializer
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BondedDeviceItem(
    val name: String,
    val address: String,
    val looksLikeAirPods: Boolean,
    val device: BluetoothDevice,
)

data class SystemAudioStatus(
    val spatialAvailable: Boolean = false,
    val spatialEnabled: Boolean = false,
    val spatialLevelLabel: String? = null,
    val headTrackerAvailable: Boolean = false,
    val dolbyState: Boolean? = null, // null = not present/unknown on this phone
    val diracState: Boolean? = null,
)

data class ControlUiState(
    val connectionState: AapConnectionState = AapConnectionState.Disconnected,
    val noiseMode: NoiseMode? = null,
    val conversationAwareness: Boolean? = null,
    val adaptiveNoiseLevel: Int? = null,
    val personalizedVolume: Boolean? = null,
    val oneBudAnc: Boolean? = null,
    val reportedSettings: Set<Byte> = emptySet(),
    val modelNumber: String? = null,
    val manufacturer: String? = null,
    val isSpeakingDucked: Boolean = false,
    val mediaVolumePercent: Int = 0,
    val volumeBeforeDuckPercent: Int? = null,
    val logs: List<PacketLogEntry> = emptyList(),
)

data class PodsUiState(
    val permissionsGranted: Boolean = false,
    val bluetoothSupported: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val isForeground: Boolean = false,
    val scanState: ScanState = ScanState.Idle,
    val blePacketsSeen: Int = 0,
    val status: PodsStatus? = null,
    val nowMs: Long = System.currentTimeMillis(),
    val bondedDevices: List<BondedDeviceItem> = emptyList(),
    val settings: UserSettings = UserSettings(),
    val control: ControlUiState = ControlUiState(),
    val systemAudio: SystemAudioStatus = SystemAudioStatus(),
) {
    val visibleBondedDevices: List<BondedDeviceItem>
        get() = if (settings.showAllBondedDevices) bondedDevices
        else bondedDevices.filter { it.looksLikeAirPods }

    val selectedDevice: BondedDeviceItem?
        get() {
            val saved = settings.selectedDeviceAddress
            return bondedDevices.firstOrNull { it.address == saved }
                ?: bondedDevices.firstOrNull { it.looksLikeAirPods }
                ?: bondedDevices.firstOrNull()
        }

    val capabilities: DeviceCapabilities
        get() = DeviceCapabilities.resolve(
            model = status?.model ?: AirPodsModel.UNKNOWN,
            isAppleDevice = selectedDevice?.looksLikeAirPods == true || status?.model?.code?.let { it >= 0 } == true,
            aapConnected = control.connectionState is AapConnectionState.Connected,
            reportedSettings = control.reportedSettings,
            isDemo = settings.demoMode,
        )

    val isStatusStale: Boolean
        get() {
            val s = status ?: return false
            if (s.isDemo || s.isExactFromAap) return false
            return (nowMs - s.lastSeenMs) > PodsScanner.STALE_RESET_MS
        }

    val isSinglePodInEar: Boolean
        get() {
            val s = status ?: return false
            val leftWorn = s.leftInEar && s.leftLive
            val rightWorn = s.rightInEar && s.rightLive
            return leftWorn xor rightWorn
        }

    val isOnePodAncLocked: Boolean
        get() = isSinglePodInEar &&
            capabilities.supportsOneBudAnc &&
            control.oneBudAnc != true

    val activeNoiseMode: NoiseMode?
        get() = if (settings.demoMode) control.noiseMode ?: NoiseMode.ANC else control.noiseMode
}

class PodsViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = PodsPreferences(app)
    private val bluetoothManager = app.getSystemService(BluetoothManager::class.java)
    private val audioManager = app.getSystemService(AudioManager::class.java)
    private val powerManager = app.getSystemService(PowerManager::class.java)
    private val scanner = PodsScanner(app)
    private val duckLock = Any()
    @Volatile private var savedVolumeBeforeDuck: Int? = null
    private var duckFadeJob: Job? = null
    private var duckSafetyJob: Job? = null
    private var duckWakeLock: PowerManager.WakeLock? = null
    @Volatile private var duckStartedElapsedMs: Long = 0L
    private var prevInEarCount: Int? = null
    private var pausedByEarDetection = false

    private val _permissionsGranted = MutableStateFlow(false)
    private val _bluetoothEnabled = MutableStateFlow(bluetoothManager?.adapter?.isEnabled == true)
    private val _isForeground = MutableStateFlow(false)
    private val _bondedDevices = MutableStateFlow<List<BondedDeviceItem>>(emptyList())
    private val _settings = MutableStateFlow(prefs.load())
    private val _aapOverlayStatus = MutableStateFlow<PodsStatus?>(null)
    private val _nowMs = MutableStateFlow(System.currentTimeMillis())
    private val _control = MutableStateFlow(ControlUiState())
    private val _systemAudio = MutableStateFlow(SystemAudioStatus())
    private val _demoNoiseMode = MutableStateFlow(NoiseMode.ANC)
    private val _demoConversationAwareness = MutableStateFlow(true)
    private val _demoAdaptiveLevel = MutableStateFlow(60)
    private val _demoPersonalizedVolume = MutableStateFlow(true)
    private val _demoOneBudAnc = MutableStateFlow(false)

    private var aapConnection: AapConnection? = null
    private var aapObserverJob: Job? = null
    private var reconnectJob: Job? = null
    private var manuallyDisconnected = false
    private var autoRetryUsed = false
    private var cachedBattery: CachedBattery = prefs.loadCachedBattery()
    private var lastPodOrder: List<BatteryComponent> = listOf(BatteryComponent.LEFT, BatteryComponent.RIGHT)

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = state == BluetoothAdapter.STATE_ON
                    _bluetoothEnabled.value = enabled
                    if (enabled) {
                        manuallyDisconnected = false
                        refreshBondedDevices()
                        updateScannerState()
                        scheduleAutoReconnect(delayMs = 1_500L)
                    } else {
                        reconnectJob?.cancel()
                        scanner.stop()
                        disconnectControlChannel(manual = false)
                    }
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    refreshBondedDevices()
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val targetAddr = uiState.value.selectedDevice?.address
                    if (dev != null && (targetAddr == null || dev.address == targetAddr)) {
                        manuallyDisconnected = false
                        refreshBondedDevices()
                        scheduleAutoReconnect(delayMs = 1_200L)
                    }
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val targetAddr = aapConnection?.device?.address ?: uiState.value.selectedDevice?.address
                    if (dev != null && dev.address == targetAddr) {
                        disconnectControlChannel(manual = false)
                    }
                }
                VOLUME_CHANGED_ACTION -> {
                    val stream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
                    if (stream == AudioManager.STREAM_MUSIC) {
                        refreshMediaVolumeState()
                    }
                }
            }
        }
    }

    private data class DemoState(
        val noiseMode: NoiseMode,
        val convAwareness: Boolean,
        val adaptiveLevel: Int,
        val personalizedVol: Boolean,
        val oneBudAnc: Boolean,
    )

    private val demoFlow = combine(
        _demoNoiseMode,
        _demoConversationAwareness,
        _demoAdaptiveLevel,
        _demoPersonalizedVolume,
        _demoOneBudAnc,
    ) { mode, conv, adaptive, vol, oneBud ->
        DemoState(mode, conv, adaptive, vol, oneBud)
    }

    private val coreFlow = combine(
        _permissionsGranted,
        _bluetoothEnabled,
        _isForeground,
        scanner.scanState,
        scanner.packetsSeen,
    ) { perms, btOn, fg, scanState, seen ->
        CoreState(perms, btOn, fg, scanState, seen)
    }

    private val deviceFlow = combine(
        scanner.status,
        _aapOverlayStatus,
        _bondedDevices,
        _settings,
        _nowMs,
    ) { ble, aap, devices, settings, now ->
        DeviceState(ble, aap, devices, settings, now)
    }

    private data class CoreState(
        val perms: Boolean,
        val btOn: Boolean,
        val fg: Boolean,
        val scanState: ScanState,
        val seen: Int,
    )

    private data class DeviceState(
        val ble: PodsStatus?,
        val aap: PodsStatus?,
        val devices: List<BondedDeviceItem>,
        val settings: UserSettings,
        val now: Long,
    )

    val uiState: StateFlow<PodsUiState> = combine(
        coreFlow,
        deviceFlow,
        _control,
        demoFlow,
        _systemAudio,
    ) { core, dev, control, demo, sysAudio ->
        val settings = dev.settings
        val effectiveStatus = if (settings.demoMode) {
            demoStatus(dev.now)
        } else {
            mergeStatus(dev.ble, dev.aap)
        }
        val effectiveControl = if (settings.demoMode) {
            control.copy(
                connectionState = AapConnectionState.Connected(
                    deviceName = "AirPods Pro 2 (Demo)",
                    deviceAddress = "DE:MO:00:00:00:02",
                ),
                noiseMode = demo.noiseMode,
                conversationAwareness = demo.convAwareness,
                adaptiveNoiseLevel = demo.adaptiveLevel,
                personalizedVolume = demo.personalizedVol,
                oneBudAnc = demo.oneBudAnc,
                reportedSettings = setOf(
                    DeviceCapabilities.SETTING_NOISE_MODE,
                    DeviceCapabilities.SETTING_ONE_BUD_ANC,
                    DeviceCapabilities.SETTING_PERSONALIZED_VOLUME,
                    DeviceCapabilities.SETTING_CONVERSATION_AWARENESS,
                    DeviceCapabilities.SETTING_ADAPTIVE_NOISE_LEVEL,
                ),
                modelNumber = "A3048",
                manufacturer = "Apple Inc.",
                logs = demoLogs(dev.now, demo.noiseMode),
            )
        } else {
            control
        }

        PodsUiState(
            permissionsGranted = core.perms,
            bluetoothSupported = bluetoothManager?.adapter != null,
            bluetoothEnabled = core.btOn,
            isForeground = core.fg,
            scanState = core.scanState,
            blePacketsSeen = core.seen,
            status = effectiveStatus,
            nowMs = dev.now,
            bondedDevices = dev.devices,
            settings = settings,
            control = effectiveControl,
            systemAudio = sysAudio,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PodsUiState(
            bluetoothSupported = bluetoothManager?.adapter != null,
            bluetoothEnabled = bluetoothManager?.adapter?.isEnabled == true,
            settings = _settings.value,
        ),
    )

    init {
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(VOLUME_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            app.registerReceiver(bluetoothReceiver, filter)
        }

        refreshSystemAudioStatus()
        refreshMediaVolumeState()
        registerSpatializerListener()

        // Immediately hydrate UI from last-known cached battery so frame 1 shows saved stats.
        if (cachedBattery.left != null || cachedBattery.right != null || cachedBattery.case != null) {
            _aapOverlayStatus.value = PodsStatus(
                model = cachedBattery.modelNumber?.let(AirPodsModel::fromModelNumber) ?: AirPodsModel.UNKNOWN,
                left = cachedBattery.left,
                right = cachedBattery.right,
                case = cachedBattery.case,
                leftLive = false,
                rightLive = false,
                caseLive = false,
                lastSeenMs = cachedBattery.updatedAtMs,
            )
            _control.update {
                it.copy(
                    modelNumber = cachedBattery.modelNumber ?: it.modelNumber,
                )
            }
        }

        // Keep "last updated X seconds ago" fresh while UI is active.
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                _nowMs.value = System.currentTimeMillis()
            }
        }

        // Cache BLE battery readings too (e.g. case battery when lid is popped open).
        viewModelScope.launch {
            scanner.status.collect { ble ->
                if (ble != null && (ble.left != null || ble.right != null || ble.case != null)) {
                    persistCache(ble)
                }
            }
        }
    }

    fun onPermissionsResult(granted: Boolean) {
        _permissionsGranted.value = granted
        _bluetoothEnabled.value = bluetoothManager?.adapter?.isEnabled == true
        if (granted) {
            refreshBondedDevices()
            updateScannerState()
            scheduleAutoReconnect(delayMs = 200L)
        } else {
            scanner.stop()
        }
    }

    private var spatializerListener: Any? = null

    private fun registerSpatializerListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val sp = audioManager?.spatializer ?: return
        val listener = object : Spatializer.OnSpatializerStateChangedListener {
            override fun onSpatializerEnabledChanged(spat: Spatializer, enabled: Boolean) {
                refreshSystemAudioStatus()
            }
            override fun onSpatializerAvailableChanged(spat: Spatializer, available: Boolean) {
                refreshSystemAudioStatus()
            }
        }
        runCatching {
            sp.addOnSpatializerStateChangedListener(getApplication<Application>().mainExecutor, listener)
            spatializerListener = listener
        }
    }

    fun refreshSystemAudioStatus() {
        val app = getApplication<Application>()
        val cr = app.contentResolver
        var spatialAvailable = false
        var spatialEnabled = false
        var spatialLevelLabel: String? = null
        var headTrackerAvailable = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sp = audioManager?.spatializer
            if (sp != null) {
                spatialAvailable = sp.isAvailable
                spatialEnabled = sp.isEnabled
                headTrackerAvailable = sp.isHeadTrackerAvailable
                spatialLevelLabel = when (sp.immersiveAudioLevel) {
                    Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL -> "Multichannel Binaural"
                    Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE -> null
                    else -> "Immersive"
                }
            }
        }

        val dolbyRaw = runCatching { Settings.System.getInt(cr, "system_dolby", -1) }.getOrDefault(-1)
        val diracRaw = runCatching { Settings.System.getInt(cr, "oplus_customize_dirac_sound_effect", -1) }.getOrDefault(-1)
        _systemAudio.value = SystemAudioStatus(
            spatialAvailable = spatialAvailable,
            spatialEnabled = spatialEnabled,
            spatialLevelLabel = spatialLevelLabel,
            headTrackerAvailable = headTrackerAvailable,
            dolbyState = dolbyRaw.takeIf { it == 0 || it == 1 }?.let { it == 1 },
            diracState = diracRaw.takeIf { it == 0 || it == 1 }?.let { it == 1 },
        )
    }

    fun onForegroundChanged(isForeground: Boolean) {
        _isForeground.value = isForeground
        _bluetoothEnabled.value = bluetoothManager?.adapter?.isEnabled == true
        if (isForeground) {
            refreshSystemAudioStatus()
            refreshMediaVolumeState()
            if (savedVolumeBeforeDuck != null &&
                duckStartedElapsedMs > 0L &&
                SystemClock.elapsedRealtime() - duckStartedElapsedMs >= 2_000L
            ) {
                restoreDuckedVolume()
            }
            if (_permissionsGranted.value) {
                refreshBondedDevices()
                scheduleAutoReconnect(delayMs = 300L)
            }
        }
        updateScannerState()
    }

    private fun scheduleAutoReconnect(delayMs: Long) {
        if (!_settings.value.autoConnectControlChannel || _settings.value.demoMode) return
        if (manuallyDisconnected || !_permissionsGranted.value || !_bluetoothEnabled.value) return
        val cur = _control.value.connectionState
        if (cur is AapConnectionState.Connected || cur is AapConnectionState.Connecting) return
        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch {
            delay(delayMs)
            val state = _control.value.connectionState
            if (!manuallyDisconnected &&
                _settings.value.autoConnectControlChannel &&
                !_settings.value.demoMode &&
                _permissionsGranted.value &&
                _bluetoothEnabled.value &&
                state !is AapConnectionState.Connected &&
                state !is AapConnectionState.Connecting
            ) {
                connectControlChannel()
            }
        }
    }

    fun rescan() {
        _bluetoothEnabled.value = bluetoothManager?.adapter?.isEnabled == true
        if (_permissionsGranted.value && _bluetoothEnabled.value && !_settings.value.demoMode) {
            scanner.restart()
        }
    }

    private fun updateScannerState() {
        val shouldScan = _isForeground.value &&
            _permissionsGranted.value &&
            _bluetoothEnabled.value &&
            !_settings.value.demoMode
        if (shouldScan) {
            scanner.start()
        } else {
            scanner.stop()
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshBondedDevices() {
        if (!_permissionsGranted.value) return
        val btAdapter = bluetoothManager?.adapter ?: return
        if (!btAdapter.isEnabled) {
            _bondedDevices.value = emptyList()
            return
        }
        val items = try {
            btAdapter.bondedDevices.orEmpty().map { dev ->
                val name = dev.name?.trim()?.takeIf { it.isNotBlank() } ?: "Unknown device"
                val addr = dev.address ?: ""
                val lower = name.lowercase()
                val looksLikePods = "airpods" in lower || "beats" in lower || "powerbeats" in lower
                BondedDeviceItem(name, addr, looksLikePods, dev)
            }.sortedWith(compareByDescending<BondedDeviceItem> { it.looksLikeAirPods }.thenBy { it.name })
        } catch (_: SecurityException) {
            emptyList()
        }
        _bondedDevices.value = items
    }

    private fun selectStandardBattery(device: BluetoothDevice): Int? {
        return try {
            org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("Landroid/bluetooth/BluetoothDevice;")
            val m = BluetoothDevice::class.java.getMethod("getBatteryLevel")
            val level = m.invoke(device) as? Int ?: -1
            level.takeIf { it in 0..100 }
        } catch (_: Throwable) {
            null
        }
    }

    private fun refreshStandardBatteryForNonApple() {
        val target = uiState.value.selectedDevice ?: return
        if (target.looksLikeAirPods) return
        val level = selectStandardBattery(target.device) ?: return
        _aapOverlayStatus.value = PodsStatus(
            model = AirPodsModel.UNKNOWN.copy(
                displayName = target.name,
                formFactor = AirPodsFormFactor.MAX,
                hasCase = false,
            ),
            left = level,
            leftLive = true,
            rightLive = false,
            caseLive = false,
            lastSeenMs = System.currentTimeMillis(),
            isExactFromAap = false,
        )
    }

    fun selectDevice(address: String) {
        updateSettings { it.copy(selectedDeviceAddress = address) }
        if (_control.value.connectionState is AapConnectionState.Connected) {
            disconnectControlChannel()
        }
        refreshStandardBatteryForNonApple()
    }

    fun connectControlChannel() {
        if (_settings.value.demoMode) return
        if (!_permissionsGranted.value || !_bluetoothEnabled.value) return
        manuallyDisconnected = false
        autoRetryUsed = false
        reconnectJob?.cancel()
        val target = uiState.value.selectedDevice ?: run {
            _control.update {
                it.copy(
                    connectionState = AapConnectionState.Failed(
                        message = "No paired AirPods found.",
                        detail = "Pair your AirPods in Android Bluetooth settings first, or enable 'Show all paired devices' in Settings if renamed.",
                    ),
                )
            }
            return
        }
        disconnectControlChannel(manual = false)
        val conn = AapConnection(target.device, bluetoothManager?.adapter, viewModelScope, onEvent = ::handleAapEvent)
        aapConnection = conn
        aapObserverJob = viewModelScope.launch {
            launch {
                conn.state.collect { s ->
                    _control.update { it.copy(connectionState = s) }
                    when (s) {
                        is AapConnectionState.Connected -> {
                            autoRetryUsed = false
                            updateMonitorNotification(s.deviceName)
                        }
                        is AapConnectionState.Failed -> {
                            PodsMonitorService.stop(getApplication())
                            // Retry once after a short delay if initial auto-connect raced with ACL setup.
                            if (!manuallyDisconnected &&
                                _settings.value.autoConnectControlChannel && !autoRetryUsed
                            ) {
                                autoRetryUsed = true
                                scheduleAutoReconnect(delayMs = 2_000L)
                            }
                        }
                        AapConnectionState.Disconnected -> {
                            PodsMonitorService.stop(getApplication())
                        }
                        AapConnectionState.Connecting -> Unit
                    }
                }
            }
            launch { conn.noiseMode.collect { m -> _control.update { it.copy(noiseMode = m) } } }
            launch { conn.conversationAwareness.collect { v -> _control.update { it.copy(conversationAwareness = v) } } }
            launch { conn.adaptiveNoiseLevel.collect { v -> _control.update { it.copy(adaptiveNoiseLevel = v) } } }
            launch { conn.personalizedVolume.collect { v -> _control.update { it.copy(personalizedVolume = v) } } }
            launch { conn.oneBudAnc.collect { v -> _control.update { it.copy(oneBudAnc = v) } } }
            launch { conn.reportedSettings.collect { s -> _control.update { it.copy(reportedSettings = s) } } }
            launch { conn.logs.collect { l -> _control.update { it.copy(logs = l) } } }
        }
        conn.connect()
    }

    private fun updateMonitorNotification(deviceName: String? = null) {
        val cs = _control.value.connectionState as? AapConnectionState.Connected ?: return
        val name = deviceName ?: cs.deviceName
        val s = _aapOverlayStatus.value ?: scanner.status.value
        val parts = mutableListOf<String>()
        s?.left?.let { parts += "L $it%" }
        s?.right?.let { parts += "R $it%" }
        s?.case?.let { parts += "Case $it%" }
        _control.value.noiseMode?.let { parts += it.shortLabel }
        val summary = if (parts.isNotEmpty()) parts.joinToString(" • ") else "Connected • monitoring active"
        PodsMonitorService.startOrUpdate(getApplication(), name, summary)
    }

    fun disconnectControlChannel(manual: Boolean = true) {
        if (manual) manuallyDisconnected = true
        reconnectJob?.cancel()
        restoreDuckedVolume()
        PodsMonitorService.stop(getApplication())
        prevInEarCount = null
        pausedByEarDetection = false
        aapObserverJob?.cancel()
        aapObserverJob = null
        aapConnection?.close()
        aapConnection = null
        // Mark cached readings as offline/last-seen instead of wiping them from Overview.
        _aapOverlayStatus.update { cur ->
            cur?.copy(
                leftCharging = false,
                rightCharging = false,
                caseCharging = false,
                leftLive = false,
                rightLive = false,
                caseLive = false,
                leftInEar = false,
                rightInEar = false,
            )
        }
        _control.update {
            it.copy(
                connectionState = AapConnectionState.Disconnected,
                noiseMode = null,
                reportedSettings = emptySet(),
            )
        }
    }

    private fun mergeStatus(ble: PodsStatus?, aap: PodsStatus?): PodsStatus? {
        if (ble == null) return aap
        if (aap == null) return ble
        // Prefer live AAP 1% readings; fall back to BLE or cached last-known percentages so
        // sleeping case/pods keep showing their last-seen level instead of blanking to "—".
        val useAapLeft = aap.isExactFromAap && aap.leftLive && aap.left != null
        val useAapRight = aap.isExactFromAap && aap.rightLive && aap.right != null
        val useAapCase = aap.isExactFromAap && aap.caseLive && aap.case != null
        return ble.copy(
            model = if (aap.model.code >= 0) aap.model else ble.model,
            left = when {
                useAapLeft -> aap.left
                ble.left != null -> ble.left
                else -> aap.left
            },
            right = when {
                useAapRight -> aap.right
                ble.right != null -> ble.right
                else -> aap.right
            },
            case = when {
                useAapCase -> aap.case
                ble.case != null -> ble.case
                else -> aap.case
            },
            leftCharging = if (useAapLeft) aap.leftCharging else if (ble.left != null) ble.leftCharging else false,
            rightCharging = if (useAapRight) aap.rightCharging else if (ble.right != null) ble.rightCharging else false,
            caseCharging = if (useAapCase) aap.caseCharging else if (ble.case != null) ble.caseCharging else false,
            leftInEar = if (aap.isExactFromAap) aap.leftInEar else ble.leftInEar,
            rightInEar = if (aap.isExactFromAap) aap.rightInEar else ble.rightInEar,
            leftInCase = aap.leftInCase,
            rightInCase = aap.rightInCase,
            leftLive = useAapLeft || ble.leftLive,
            rightLive = useAapRight || ble.rightLive,
            caseLive = useAapCase || ble.caseLive,
            lastSeenMs = maxOf(ble.lastSeenMs, aap.lastSeenMs),
            isExactFromAap = aap.isExactFromAap,
        )
    }

    private fun seedBaseStatus(): PodsStatus {
        val existing = _aapOverlayStatus.value ?: scanner.status.value
        if (existing != null) return existing
        val cache = cachedBattery
        val selectedAddr = uiState.value.selectedDevice?.address
        val sameDevice = cache.deviceAddress == null || selectedAddr == null || cache.deviceAddress == selectedAddr
        return if (sameDevice) {
            PodsStatus(
                model = cache.modelNumber?.let(AirPodsModel::fromModelNumber) ?: AirPodsModel.UNKNOWN,
                left = cache.left,
                right = cache.right,
                case = cache.case,
                leftLive = false,
                rightLive = false,
                caseLive = false,
                lastSeenMs = cache.updatedAtMs,
            )
        } else {
            PodsStatus()
        }
    }

    private fun persistCache(
        status: PodsStatus,
        modelNumber: String? = cachedBattery.modelNumber,
        noiseModeLabel: String? = cachedBattery.noiseModeLabel,
    ) {
        val addr = aapConnection?.device?.address ?: uiState.value.selectedDevice?.address
        val name = when (val cs = _control.value.connectionState) {
            is AapConnectionState.Connected -> cs.deviceName
            else -> uiState.value.selectedDevice?.name
        } ?: cachedBattery.displayName
        val next = CachedBattery(
            deviceAddress = addr,
            displayName = name,
            left = status.left ?: cachedBattery.left,
            right = status.right ?: cachedBattery.right,
            case = status.case ?: cachedBattery.case,
            leftCharging = if (status.leftLive && status.left != null) status.leftCharging else false,
            rightCharging = if (status.rightLive && status.right != null) status.rightCharging else false,
            caseCharging = if (status.caseLive && status.case != null) status.caseCharging else false,
            noiseModeLabel = noiseModeLabel,
            modelNumber = modelNumber,
            updatedAtMs = System.currentTimeMillis(),
        )
        if (next != cachedBattery) {
            cachedBattery = next
            prefs.saveCachedBattery(next)
            PodsWidgetProvider.updateAll(getApplication())
            updateMonitorNotification(name)
        }
    }

    private fun toVolumePercent(raw: Int): Int {
        val max = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1
        return ((raw.toFloat() / max.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }

    private fun refreshMediaVolumeState() {
        val am = audioManager ?: return
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        _control.update {
            it.copy(
                mediaVolumePercent = toVolumePercent(cur),
                volumeBeforeDuckPercent = savedVolumeBeforeDuck?.let(::toVolumePercent),
            )
        }
    }

    private fun acquireDuckWakeLock() {
        val pm = powerManager ?: return
        runCatching {
            val wl = duckWakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PodsDroid:ConvAwareness")
                .also { it.setReferenceCounted(false); duckWakeLock = it }
            // Keep CPU awake briefly so the 2s restore fires reliably even when screen is locked.
            wl.acquire(5_000L)
        }
    }

    private fun releaseDuckWakeLock() {
        runCatching {
            if (duckWakeLock?.isHeld == true) duckWakeLock?.release()
        }
    }

    private fun fadeStreamVolumeTo(target: Int, durationMs: Long, steps: Int = 8) {
        val am = audioManager ?: run {
            releaseDuckWakeLock()
            return
        }
        duckFadeJob?.cancel()
        val start = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (start == target) {
            refreshMediaVolumeState()
            releaseDuckWakeLock()
            return
        }
        duckFadeJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val stepDelay = (durationMs / steps).coerceAtLeast(16L)
                for (i in 1..steps) {
                    val next = start + ((target - start) * i / steps)
                    runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0) }
                    refreshMediaVolumeState()
                    delay(stepDelay)
                }
                // Guarantee exact target value on the final step.
                runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
                refreshMediaVolumeState()
                android.util.Log.d("PodsDroid", "CA fade complete: $start -> $target")
            } finally {
                releaseDuckWakeLock()
            }
        }
    }

    private fun refreshDuckSafetyTimer() {
        duckStartedElapsedMs = SystemClock.elapsedRealtime()
        acquireDuckWakeLock()
        duckSafetyJob?.cancel()
        duckSafetyJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            delay(2_000L)
            restoreDuckedVolume(fromSafetyTimer = true)
        }
    }

    private fun duckMediaVolume() {
        val am = audioManager ?: return
        val ducked: Int
        val original: Int
        var newlyDucked = false
        synchronized(duckLock) {
            duckFadeJob?.cancel()
            if (savedVolumeBeforeDuck == null) {
                val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (current <= 1) return
                savedVolumeBeforeDuck = current
                original = current
                ducked = (current * 0.15f).toInt().coerceAtLeast(1)
                newlyDucked = true
            } else {
                original = savedVolumeBeforeDuck ?: return
                ducked = (original * 0.15f).toInt().coerceAtLeast(1)
            }
            refreshDuckSafetyTimer()
        }
        if (newlyDucked) {
            // Instant 0 ms drop when speech is detected (works identically when locked).
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            android.util.Log.d("PodsDroid", "CA duck: $original -> $ducked (max=$maxVol)")
            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, ducked, 0) }
            _control.update {
                it.copy(
                    isSpeakingDucked = true,
                    mediaVolumePercent = toVolumePercent(ducked),
                    volumeBeforeDuckPercent = toVolumePercent(original),
                )
            }
        }
    }

    private fun restoreDuckedVolume(fromSafetyTimer: Boolean = false) {
        val saved: Int?
        synchronized(duckLock) {
            // Never cancel duckSafetyJob from within itself; just clear the reference.
            if (!fromSafetyTimer) {
                duckSafetyJob?.cancel()
            }
            duckSafetyJob = null
            saved = savedVolumeBeforeDuck
            savedVolumeBeforeDuck = null
            duckStartedElapsedMs = 0L
        }
        if (saved == null) {
            releaseDuckWakeLock()
            return
        }
        val interactive = powerManager?.isInteractive != false
        android.util.Log.d("PodsDroid", "CA restore: -> $saved (fromTimer=$fromSafetyTimer, interactive=$interactive)")
        _control.update {
            it.copy(
                isSpeakingDucked = false,
                volumeBeforeDuckPercent = null,
            )
        }
        // When screen is locked/off, restore immediately in one call so OEM Doze can never stall a fade.
        if (!interactive) {
            duckFadeJob?.cancel()
            runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, saved, 0) }
            refreshMediaVolumeState()
            releaseDuckWakeLock()
        } else {
            // WakeLock is released in fadeStreamVolumeTo's finally block once the fade finishes.
            fadeStreamVolumeTo(saved, durationMs = 420L, steps = 10)
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val am = audioManager ?: return
        val now = SystemClock.uptimeMillis()
        runCatching {
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }

    private fun handleEarPlayPause(inEarCount: Int) {
        val prev = prevInEarCount
        prevInEarCount = inEarCount
        if (prev == null || !_settings.value.autoPlayPauseEarDetection || _settings.value.demoMode) return
        val am = audioManager ?: return

        when {
            // Only pause when ALL pods are out of ears (keep playing when switching to 1 pod).
            inEarCount == 0 && prev > 0 -> {
                if (am.isMusicActive) {
                    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
                    pausedByEarDetection = true
                }
            }
            // Pod inserted when none were worn (0->1 or 0->2): resume if ear removal paused playback.
            prev == 0 && inEarCount > 0 && pausedByEarDetection -> {
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
                pausedByEarDetection = false
            }
        }
    }

    private fun handleAapEvent(event: AapEvent) {
        when (event) {
            is AapEvent.ConversationAwarenessSpeaking -> {
                when (event.stateCode) {
                    1, 2 -> duckMediaVolume()
                    3 -> restoreDuckedVolume()
                    4, 5, 6, 7 -> if (savedVolumeBeforeDuck != null) refreshDuckSafetyTimer()
                    8, 9 -> restoreDuckedVolume()
                }
            }
            is AapEvent.ConversationAwarenessChanged -> {
                if (!event.enabled) restoreDuckedVolume()
            }
            is AapEvent.BatteryUpdated -> {
                val base = seedBaseStatus()
                var left = base.left
                var right = base.right
                var case = base.case
                var leftChg = base.leftCharging
                var rightChg = base.rightCharging
                var caseChg = base.caseCharging
                var leftLive = base.leftLive
                var rightLive = base.rightLive
                var caseLive = base.caseLive

                val podOrder = event.items
                    .map { it.component }
                    .filter { it == BatteryComponent.LEFT || it == BatteryComponent.RIGHT }
                if (podOrder.isNotEmpty()) {
                    lastPodOrder = podOrder
                }

                event.items.forEach { item ->
                    when (item.component) {
                        BatteryComponent.LEFT, BatteryComponent.SINGLE -> {
                            leftLive = !item.disconnected && item.level != null
                            if (leftLive) {
                                left = item.level
                                leftChg = item.charging
                            } else {
                                leftChg = false
                            }
                        }
                        BatteryComponent.RIGHT -> {
                            rightLive = !item.disconnected && item.level != null
                            if (rightLive) {
                                right = item.level
                                rightChg = item.charging
                            } else {
                                rightChg = false
                            }
                        }
                        BatteryComponent.CASE -> {
                            caseLive = !item.disconnected && item.level != null
                            if (caseLive) {
                                case = item.level
                                caseChg = item.charging
                            } else {
                                caseChg = false
                            }
                        }
                    }
                }
                val updated = base.copy(
                    left = left,
                    right = right,
                    case = case,
                    leftCharging = leftChg,
                    rightCharging = rightChg,
                    caseCharging = caseChg,
                    leftLive = leftLive,
                    rightLive = rightLive,
                    caseLive = caseLive,
                    lastSeenMs = System.currentTimeMillis(),
                    isExactFromAap = true,
                )
                _aapOverlayStatus.value = updated
                persistCache(updated)
            }
            is AapEvent.EarDetectionChanged -> {
                val base = seedBaseStatus()
                // Map AAP's primary/secondary ear states using the component order reported by 0x04.
                val first = lastPodOrder.getOrNull(0) ?: BatteryComponent.LEFT
                val second = lastPodOrder.getOrNull(1)
                    ?: if (first == BatteryComponent.LEFT) BatteryComponent.RIGHT else BatteryComponent.LEFT
                var leftInEar = base.leftInEar
                var rightInEar = base.rightInEar
                var leftInCase = base.leftInCase
                var rightInCase = base.rightInCase

                fun apply(comp: BatteryComponent, state: EarState?) {
                    if (state == null) return
                    when (comp) {
                        BatteryComponent.LEFT -> {
                            leftInEar = state == EarState.IN_EAR
                            leftInCase = state == EarState.IN_CASE
                        }
                        BatteryComponent.RIGHT -> {
                            rightInEar = state == EarState.IN_EAR
                            rightInCase = state == EarState.IN_CASE
                        }
                        else -> Unit
                    }
                }
                apply(first, event.primary)
                apply(second, event.secondary)

                if (!leftInEar && !rightInEar) restoreDuckedVolume()
                val newInEarCount = (if (leftInEar) 1 else 0) + (if (rightInEar) 1 else 0)
                handleEarPlayPause(newInEarCount)

                _aapOverlayStatus.value = base.copy(
                    leftInEar = leftInEar,
                    rightInEar = rightInEar,
                    leftInCase = leftInCase,
                    rightInCase = rightInCase,
                    lastSeenMs = System.currentTimeMillis(),
                    isExactFromAap = true,
                )
            }
            is AapEvent.NoiseModeChanged -> {
                val base = seedBaseStatus()
                persistCache(base, noiseModeLabel = event.mode.shortLabel)
            }
            is AapEvent.DeviceInfoReceived -> {
                _control.update {
                    it.copy(
                        modelNumber = event.modelNumber ?: it.modelNumber,
                        manufacturer = event.manufacturer ?: it.manufacturer,
                    )
                }
                val decoded = event.modelNumber?.let(AirPodsModel::fromModelNumber) ?: return
                val base = seedBaseStatus()
                val updated = base.copy(
                    model = decoded,
                    lastSeenMs = System.currentTimeMillis(),
                )
                _aapOverlayStatus.value = updated
                persistCache(updated, modelNumber = event.modelNumber)
            }
            else -> Unit
        }
    }

    fun setMediaVolumePercent(percent: Int) {
        val am = audioManager ?: return
        val clamped = percent.coerceIn(0, 100)
        // User explicitly took control of volume — cancel any pending duck restore.
        synchronized(duckLock) {
            duckFadeJob?.cancel()
            duckSafetyJob?.cancel()
            duckSafetyJob = null
            savedVolumeBeforeDuck = null
            duckStartedElapsedMs = 0L
        }
        releaseDuckWakeLock()
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val raw = ((clamped / 100f) * max).toInt().coerceIn(0, max)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, raw, 0) }
        _control.update {
            it.copy(
                isSpeakingDucked = false,
                mediaVolumePercent = clamped,
                volumeBeforeDuckPercent = null,
            )
        }
    }

    fun setNoiseMode(mode: NoiseMode) {
        if (_settings.value.demoMode) {
            _demoNoiseMode.value = mode
            return
        }
        aapConnection?.setNoiseMode(mode)
        persistCache(seedBaseStatus(), noiseModeLabel = mode.shortLabel)
    }

    fun setConversationAwareness(enabled: Boolean) {
        if (!enabled) restoreDuckedVolume()
        if (_settings.value.demoMode) {
            _demoConversationAwareness.value = enabled
            return
        }
        aapConnection?.setConversationAwareness(enabled)
    }

    fun setAdaptiveNoiseLevel(level: Int) {
        val clamped = level.coerceIn(0, 100)
        if (_settings.value.demoMode) {
            _demoAdaptiveLevel.value = clamped
            return
        }
        aapConnection?.setAdaptiveNoiseLevel(clamped)
    }

    fun setPersonalizedVolume(enabled: Boolean) {
        if (_settings.value.demoMode) {
            _demoPersonalizedVolume.value = enabled
            return
        }
        aapConnection?.setPersonalizedVolume(enabled)
    }

    fun setOneBudAnc(enabled: Boolean) {
        if (_settings.value.demoMode) {
            _demoOneBudAnc.value = enabled
            return
        }
        aapConnection?.setOneBudAnc(enabled)
    }

    fun clearLogs() {
        aapConnection?.clearLogs()
        _control.update { it.copy(logs = emptyList()) }
    }

    fun updateThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }
    fun updateAutoConnect(enabled: Boolean) = updateSettings { it.copy(autoConnectControlChannel = enabled) }
    fun updateAutoPlayPause(enabled: Boolean) = updateSettings {
        if (!enabled) pausedByEarDetection = false
        it.copy(autoPlayPauseEarDetection = enabled)
    }
    fun updateShowAllBonded(enabled: Boolean) = updateSettings { it.copy(showAllBondedDevices = enabled) }
    fun updateLowBatteryThreshold(value: Int) = updateSettings { it.copy(lowBatteryThreshold = value.coerceIn(10, 40)) }
    fun updateDemoMode(enabled: Boolean) {
        updateSettings { it.copy(demoMode = enabled) }
        updateScannerState()
    }

    private fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.save(next)
    }

    private fun demoStatus(nowMs: Long): PodsStatus = PodsStatus(
        model = AirPodsModel.fromBytes(0x24, 0x20),
        color = PodsColor.WHITE,
        left = 84,
        right = 79,
        case = 62,
        leftCharging = false,
        rightCharging = false,
        caseCharging = true,
        leftInEar = true,
        rightInEar = true,
        flipBit = true,
        lidOpenCount = 14,
        rssi = -48,
        lastSeenMs = nowMs,
        rawHex = "07 19 01 24 20 7a 88 46 0e 00 10 02 04",
        isExactFromAap = true,
        isDemo = true,
    )

    private fun demoLogs(nowMs: Long, mode: NoiseMode): List<PacketLogEntry> = listOf(
        PacketLogEntry(nowMs - 14_000, PacketDirection.INFO, "Demo mode active — simulated AAP session."),
        PacketLogEntry(nowMs - 12_000, PacketDirection.TX, "Handshake", AapPackets.handshake().toHexString()),
        PacketLogEntry(nowMs - 11_500, PacketDirection.TX, "Enable features", AapPackets.enableFeatures().toHexString()),
        PacketLogEntry(nowMs - 11_000, PacketDirection.TX, "Subscribe notifications", AapPackets.subscribeNotifications().toHexString()),
        PacketLogEntry(nowMs - 8_000, PacketDirection.RX, "Battery update (3 components)", "04 00 04 00 04 00 03 04 01 54 02 01 02 01 4f 02 01 08 01 3e 01 01"),
        PacketLogEntry(nowMs - 4_000, PacketDirection.RX, "Noise mode → ${mode.label}", AapPackets.setNoiseMode(mode).toHexString()),
    )

    override fun onCleared() {
        duckFadeJob?.cancel()
        duckSafetyJob?.cancel()
        savedVolumeBeforeDuck?.let { saved ->
            savedVolumeBeforeDuck = null
            runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, saved, 0) }
        }
        releaseDuckWakeLock()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            (spatializerListener as? Spatializer.OnSpatializerStateChangedListener)?.let { listener ->
                runCatching { audioManager?.spatializer?.removeOnSpatializerStateChangedListener(listener) }
            }
        }
        runCatching { getApplication<Application>().unregisterReceiver(bluetoothReceiver) }
        scanner.stop()
        disconnectControlChannel()
        super.onCleared()
    }

    companion object {
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }
}
