package com.example.podsdroid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.IOException

sealed interface AapConnectionState {
    data object Disconnected : AapConnectionState
    data object Connecting : AapConnectionState
    data class Connected(val deviceName: String, val deviceAddress: String) : AapConnectionState
    data class Failed(
        val message: String,
        val detail: String? = null,
        val likelyStackBug: Boolean = false,
    ) : AapConnectionState
}

/**
 * Apple Accessory Protocol (AAP) control channel over classic L2CAP PSM 0x1001.
 *
 * All socket I/O (including outbound commands) runs on [Dispatchers.IO] behind a
 * [Mutex] so the UI thread is never blocked.
 *
 * Note: Stock Android Bluetooth stacks frequently reject classic L2CAP PSM 0x1001
 * due to an FCR negotiation bug unless the OS carries the fix (Android 16 QPR3+ on
 * some devices) or is patched. When that happens, [AapConnectionState.Failed] sets
 * `likelyStackBug = true` so the UI can explain it clearly while BLE scanning continues.
 */
class AapConnection(
    val device: BluetoothDevice,
    private val adapter: BluetoothAdapter?,
    private val scope: CoroutineScope,
    private val onEvent: (AapEvent) -> Unit = {},
) {
    private val _state = MutableStateFlow<AapConnectionState>(AapConnectionState.Disconnected)
    val state: StateFlow<AapConnectionState> = _state.asStateFlow()

    private val _noiseMode = MutableStateFlow<NoiseMode?>(null)
    val noiseMode: StateFlow<NoiseMode?> = _noiseMode.asStateFlow()

    private val _conversationAwareness = MutableStateFlow<Boolean?>(null)
    val conversationAwareness: StateFlow<Boolean?> = _conversationAwareness.asStateFlow()

    private val _adaptiveNoiseLevel = MutableStateFlow<Int?>(null)
    val adaptiveNoiseLevel: StateFlow<Int?> = _adaptiveNoiseLevel.asStateFlow()

    private val _personalizedVolume = MutableStateFlow<Boolean?>(null)
    val personalizedVolume: StateFlow<Boolean?> = _personalizedVolume.asStateFlow()

    private val _oneBudAnc = MutableStateFlow<Boolean?>(null)
    val oneBudAnc: StateFlow<Boolean?> = _oneBudAnc.asStateFlow()

    private val _reportedSettings = MutableStateFlow<Set<Byte>>(emptySet())
    val reportedSettings: StateFlow<Set<Byte>> = _reportedSettings.asStateFlow()

    private val _logs = MutableStateFlow<List<PacketLogEntry>>(emptyList())
    val logs: StateFlow<List<PacketLogEntry>> = _logs.asStateFlow()

    private val writeMutex = Mutex()
    @Volatile private var socket: BluetoothSocket? = null
    private var readerJob: Job? = null

    @SuppressLint("MissingPermission")
    private val displayName: String = device.name?.trim()?.takeIf { it.isNotBlank() } ?: "AirPods"
    private val address: String = device.address ?: "unknown"

    private fun appendLog(direction: PacketDirection, message: String, detail: String? = null) {
        val logLine = if (detail != null) "${direction.tag}: $message | $detail" else "${direction.tag}: $message"
        if (direction == PacketDirection.ERROR) Log.e(LOG_TAG, logLine) else Log.d(LOG_TAG, logLine)
        val entry = PacketLogEntry(System.currentTimeMillis(), direction, message, detail)
        _logs.value = (_logs.value + entry).takeLast(MAX_LOG_ENTRIES)
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    @SuppressLint("MissingPermission", "PrivateApi")
    private fun openL2capSocket(): BluetoothSocket {
        ensureHiddenApiBypass()
        val cls = BluetoothSocket::class.java
        val ctors = cls.declaredConstructors

        // 1. Android 17 (API 37+): (BluetoothAdapter, BluetoothDevice, int type, boolean auth, boolean encrypt, int port, ParcelUuid)
        ctors.firstOrNull { c ->
            val p = c.parameterTypes
            p.size == 7 &&
                p[0] == BluetoothAdapter::class.java &&
                p[1] == BluetoothDevice::class.java &&
                p[2] == Int::class.javaPrimitiveType &&
                p[3] == Boolean::class.javaPrimitiveType &&
                p[4] == Boolean::class.javaPrimitiveType &&
                p[5] == Int::class.javaPrimitiveType &&
                p[6] == ParcelUuid::class.java
        }?.let { ctor ->
            val btAdapter = adapter ?: throw IllegalStateException("BluetoothAdapter unavailable.")
            appendLog(PacketDirection.INFO, "Using API 37+ BluetoothSocket(adapter, device, type, …) ctor")
            ctor.isAccessible = true
            return ctor.newInstance(
                btAdapter,
                device,
                TYPE_L2CAP,
                true,
                true,
                AapPackets.L2CAP_PSM,
                null as ParcelUuid?,
            ) as BluetoothSocket
        }

        // 2. Android 10–16 (API 29–36): (int type, int fd, boolean auth, boolean encrypt, BluetoothDevice, int port, ParcelUuid)
        ctors.firstOrNull { c ->
            val p = c.parameterTypes
            p.size == 7 &&
                p[0] == Int::class.javaPrimitiveType &&
                p[1] == Int::class.javaPrimitiveType &&
                p[2] == Boolean::class.javaPrimitiveType &&
                p[3] == Boolean::class.javaPrimitiveType &&
                p[4] == BluetoothDevice::class.java &&
                p[5] == Int::class.javaPrimitiveType &&
                p[6] == ParcelUuid::class.java
        }?.let { ctor ->
            appendLog(PacketDirection.INFO, "Using legacy BluetoothSocket(type, fd, …) ctor")
            ctor.isAccessible = true
            return ctor.newInstance(
                TYPE_L2CAP,
                -1,
                true,
                true,
                device,
                AapPackets.L2CAP_PSM,
                null as ParcelUuid?,
            ) as BluetoothSocket
        }

        // 3. Variant with BluetoothAdapter + type + fd (8 args)
        ctors.firstOrNull { c ->
            val p = c.parameterTypes
            p.size == 8 &&
                p[0] == BluetoothAdapter::class.java &&
                p[1] == Int::class.javaPrimitiveType &&
                p[2] == Int::class.javaPrimitiveType &&
                p[3] == Boolean::class.javaPrimitiveType &&
                p[4] == Boolean::class.javaPrimitiveType &&
                p[5] == BluetoothDevice::class.java &&
                p[6] == Int::class.javaPrimitiveType &&
                p[7] == ParcelUuid::class.java
        }?.let { ctor ->
            val btAdapter = adapter ?: throw IllegalStateException("BluetoothAdapter unavailable.")
            appendLog(PacketDirection.INFO, "Using 8-arg BluetoothSocket(adapter, type, fd, …) ctor")
            ctor.isAccessible = true
            return ctor.newInstance(
                btAdapter,
                TYPE_L2CAP,
                -1,
                true,
                true,
                device,
                AapPackets.L2CAP_PSM,
                null as ParcelUuid?,
            ) as BluetoothSocket
        }

        val sigs = ctors.joinToString("; ") { c ->
            "(" + c.parameterTypes.joinToString(",") { it.simpleName } + ")"
        }
        throw IllegalStateException("No compatible BluetoothSocket constructor. Found: $sigs")
    }

    @SuppressLint("MissingPermission")
    fun connect() {
        if (_state.value is AapConnectionState.Connecting || _state.value is AapConnectionState.Connected) return
        _state.value = AapConnectionState.Connecting
        appendLog(PacketDirection.INFO, "Opening L2CAP PSM 0x1001 to $displayName ($address)…")

        readerJob = scope.launch(Dispatchers.IO) {
            try {
                val btSocket = openL2capSocket().also { socket = it }
                btSocket.connect()
                _state.value = AapConnectionState.Connected(displayName, address)
                appendLog(PacketDirection.INFO, "L2CAP control channel connected.")

                sendInternal(btSocket, AapPackets.handshake(), "Handshake")
                delay(180)
                sendInternal(btSocket, AapPackets.enableFeatures(), "Enable features")
                delay(180)
                sendInternal(btSocket, AapPackets.subscribeNotifications(), "Subscribe notifications")

                val buffer = ByteArray(1024)
                val input = btSocket.inputStream
                while (isActive) {
                    val count = input.read(buffer)
                    if (count < 0) {
                        appendLog(PacketDirection.INFO, "Remote closed L2CAP stream.")
                        break
                    }
                    if (count == 0) continue
                    val packet = buffer.copyOf(count)
                    if (count >= 7 &&
                        packet[0] == 0x04.toByte() && packet[1] == 0x00.toByte() &&
                        packet[2] == 0x04.toByte() && packet[3] == 0x00.toByte() &&
                        packet[4] == 0x09.toByte()
                    ) {
                        val settingId = packet[6]
                        if (settingId !in _reportedSettings.value) {
                            _reportedSettings.value = _reportedSettings.value + settingId
                        }
                    }
                    val event = AapPackets.parse(packet)
                    appendLog(
                        PacketDirection.RX,
                        event?.let(::describeEvent) ?: "Frame ($count B)",
                        packet.toHexString(),
                    )
                    if (event != null) {
                        applyEvent(event)
                        onEvent(event)
                    }
                }
                if (_state.value is AapConnectionState.Connected) {
                    _state.value = AapConnectionState.Disconnected
                }
            } catch (t: kotlinx.coroutines.CancellationException) {
                throw t
            } catch (t: Throwable) {
                val msg = t.message ?: t.javaClass.simpleName
                val likelyBug = isLikelyL2capStackBug(t, msg)
                appendLog(PacketDirection.ERROR, "Connection failed: ${t.javaClass.simpleName}", msg)
                _state.value = AapConnectionState.Failed(
                    message = if (likelyBug) {
                        "Android's Bluetooth stack rejected L2CAP PSM 0x1001."
                    } else {
                        "Could not connect control channel."
                    },
                    detail = "${t.javaClass.simpleName}: $msg",
                    likelyStackBug = likelyBug,
                )
            } finally {
                runCatching { socket?.close() }
                socket = null
            }
        }
    }

    private fun applyEvent(event: AapEvent) {
        when (event) {
            is AapEvent.NoiseModeChanged -> _noiseMode.value = event.mode
            is AapEvent.ConversationAwarenessChanged -> _conversationAwareness.value = event.enabled
            is AapEvent.AdaptiveNoiseLevelChanged -> _adaptiveNoiseLevel.value = event.level
            is AapEvent.PersonalizedVolumeChanged -> _personalizedVolume.value = event.enabled
            is AapEvent.OneBudAncChanged -> _oneBudAnc.value = event.enabled
            is AapEvent.BatteryUpdated,
            is AapEvent.EarDetectionChanged,
            is AapEvent.DeviceInfoReceived,
            is AapEvent.ConversationAwarenessSpeaking,
            -> Unit
        }
    }

    private fun describeEvent(event: AapEvent): String = when (event) {
        is AapEvent.NoiseModeChanged -> "Noise mode → ${event.mode.label}"
        is AapEvent.BatteryUpdated -> "Battery update (${event.items.size} components)"
        is AapEvent.EarDetectionChanged -> "Ear detection: ${event.primary?.name ?: "?"} / ${event.secondary?.name ?: "?"}"
        is AapEvent.ConversationAwarenessChanged -> "Conversation awareness → ${if (event.enabled) "On" else "Off"}"
        is AapEvent.ConversationAwarenessSpeaking -> when (event.stateCode) {
            1, 2 -> "Speech detected (duck volume)"
            8, 9 -> "Speech ended (restore volume)"
            else -> "Conversation awareness state 0x%02x".format(event.stateCode)
        }
        is AapEvent.AdaptiveNoiseLevelChanged -> "Adaptive noise level → ${event.level}%"
        is AapEvent.PersonalizedVolumeChanged -> "Personalized volume → ${if (event.enabled) "On" else "Off"}"
        is AapEvent.OneBudAncChanged -> "One-bud ANC → ${if (event.enabled) "On" else "Off"}"
        is AapEvent.DeviceInfoReceived -> "Device info: ${event.name ?: "?"} (${event.modelNumber ?: "?"})"
    }

    private fun isLikelyL2capStackBug(t: Throwable, message: String): Boolean {
        if (t !is IOException) return false
        val lower = message.lowercase()
        return "read failed" in lower ||
            "refused" in lower ||
            "fcr" in lower ||
            "socket might closed" in lower ||
            "timeout" in lower ||
            "connection reset" in lower
    }

    private suspend fun sendInternal(btSocket: BluetoothSocket, payload: ByteArray, label: String): Boolean {
        return writeMutex.withLock {
            try {
                btSocket.outputStream.apply {
                    write(payload)
                    flush()
                }
                appendLog(PacketDirection.TX, label, payload.toHexString())
                true
            } catch (t: Throwable) {
                appendLog(PacketDirection.ERROR, "Send failed ($label)", t.message ?: t.javaClass.simpleName)
                false
            }
        }
    }

    private fun sendCommand(payload: ByteArray, label: String, onSuccess: () -> Unit = {}) {
        val btSocket = socket
        if (btSocket == null || _state.value !is AapConnectionState.Connected) {
            appendLog(PacketDirection.ERROR, "Ignored $label: not connected.")
            return
        }
        scope.launch(Dispatchers.IO) {
            if (sendInternal(btSocket, payload, label)) {
                onSuccess()
            }
        }
    }

    fun setNoiseMode(mode: NoiseMode) {
        sendCommand(AapPackets.setNoiseMode(mode), "Set noise mode: ${mode.label}") {
            _noiseMode.value = mode
        }
    }

    fun setConversationAwareness(enabled: Boolean) {
        sendCommand(
            AapPackets.setConversationAwareness(enabled),
            "Conversation awareness: ${if (enabled) "On" else "Off"}",
        ) {
            _conversationAwareness.value = enabled
        }
    }

    fun setAdaptiveNoiseLevel(level: Int) {
        val clamped = level.coerceIn(0, 100)
        sendCommand(
            AapPackets.setAdaptiveNoiseLevel(clamped),
            "Adaptive noise level: $clamped%",
        ) {
            _adaptiveNoiseLevel.value = clamped
        }
    }

    fun setPersonalizedVolume(enabled: Boolean) {
        sendCommand(
            AapPackets.setPersonalizedVolume(enabled),
            "Personalized volume: ${if (enabled) "On" else "Off"}",
        ) {
            _personalizedVolume.value = enabled
        }
    }

    fun setOneBudAnc(enabled: Boolean) {
        sendCommand(
            AapPackets.setOneBudAnc(enabled),
            "One-bud ANC: ${if (enabled) "On" else "Off"}",
        ) {
            _oneBudAnc.value = enabled
        }
    }

    fun disconnect() {
        readerJob?.cancel()
        readerJob = null
        val s = socket
        socket = null
        runCatching { s?.close() }
        if (_state.value !is AapConnectionState.Disconnected) {
            appendLog(PacketDirection.INFO, "Disconnected.")
            _state.value = AapConnectionState.Disconnected
        }
    }

    fun close() = disconnect()

    companion object {
        private const val LOG_TAG = "PodsDroid"
        private const val TYPE_L2CAP = 3
        private const val MAX_LOG_ENTRIES = 120
        @Volatile private var hiddenApiBypassed = false

        private fun ensureHiddenApiBypass() {
            if (!hiddenApiBypassed) {
                synchronized(this) {
                    if (!hiddenApiBypassed) {
                        HiddenApiBypass.addHiddenApiExemptions("Landroid/bluetooth/BluetoothSocket;")
                        hiddenApiBypassed = true
                    }
                }
            }
        }
    }
}
