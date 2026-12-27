package com.example.podsdroid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface ScanState {
    data object Idle : ScanState
    data object Scanning : ScanState
    data class Error(val message: String, val code: Int? = null) : ScanState
}

/**
 * Scans BLE for Apple's proximity-pairing manufacturer broadcast (0x004C, type 0x07).
 * Works without root whenever AirPods are out of the case or the case lid is open.
 */
class PodsScanner(context: Context) {
    private val bluetoothManager = context.getSystemService(BluetoothManager::class.java)

    private val _status = MutableStateFlow<PodsStatus?>(null)
    val status: StateFlow<PodsStatus?> = _status.asStateFlow()

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _packetsSeen = MutableStateFlow(0)
    val packetsSeen: StateFlow<Int> = _packetsSeen.asStateFlow()

    private var activeScanner: BluetoothLeScanner? = null
    private var isScanning = false
    private var lastAddress: String? = null

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val data = result.scanRecord?.getManufacturerSpecificData(PodsProtocol.APPLE_COMPANY_ID)
                ?: return
            if (data.isEmpty() || data[0] != PodsProtocol.PROXIMITY_PAIRING_TYPE) return
            if (result.rssi < PodsProtocol.MIN_RSSI) return

            val current = _status.value
            val now = System.currentTimeMillis()
            val isStale = current == null || (now - current.lastSeenMs) > STALE_RESET_MS
            val isSameDevice = lastAddress == result.device?.address

            if (!isStale && !isSameDevice && result.rssi < current.rssi - PodsProtocol.RSSI_HYSTERESIS_DB) {
                return
            }

            val parsed = PodsProtocol.parseProximityPairing(data, result.rssi, now) ?: return
            lastAddress = result.device?.address
            _packetsSeen.value += 1
            if (_packetsSeen.value <= 5 || _packetsSeen.value % 20 == 0) {
                Log.d("PodsDroid", "BLE #${_packetsSeen.value} rssi=${result.rssi} len=${data.size} L=${parsed.left} R=${parsed.right} C=${parsed.case} hex=${parsed.rawHex}")
            }
            // Preserve higher-precision values only when caller explicitly merges AAP data;
            // scanner emits fresh BLE status snapshots.
            _status.value = parsed
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            activeScanner = null
            _scanState.value = ScanState.Error(scanErrorMessage(errorCode), errorCode)
        }
    }

    private fun adapter(): BluetoothAdapter? = bluetoothManager?.adapter

    @SuppressLint("MissingPermission")
    fun start() {
        if (isScanning) return
        val btAdapter = adapter()
        if (btAdapter == null) {
            _scanState.value = ScanState.Error("Bluetooth is not supported on this device.")
            return
        }
        if (!btAdapter.isEnabled) {
            _scanState.value = ScanState.Error("Bluetooth is turned off.")
            return
        }
        val bleScanner = btAdapter.bluetoothLeScanner
        if (bleScanner == null) {
            _scanState.value = ScanState.Error("BLE scanner is unavailable.")
            return
        }
        val filter = ScanFilter.Builder()
            .setManufacturerData(
                PodsProtocol.APPLE_COMPANY_ID,
                byteArrayOf(PodsProtocol.PROXIMITY_PAIRING_TYPE),
                byteArrayOf(0xFF.toByte()),
            )
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0L)
            .build()
        try {
            bleScanner.startScan(listOf(filter), settings, callback)
            activeScanner = bleScanner
            isScanning = true
            _scanState.value = ScanState.Scanning
        } catch (t: SecurityException) {
            _scanState.value = ScanState.Error("Missing Bluetooth scan permission.")
        } catch (t: IllegalStateException) {
            _scanState.value = ScanState.Error("Bluetooth adapter is not ready.")
        } catch (t: Throwable) {
            _scanState.value = ScanState.Error(t.message ?: "Failed to start BLE scan.")
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        if (!isScanning) {
            if (_scanState.value !is ScanState.Error) _scanState.value = ScanState.Idle
            return
        }
        val bleScanner = activeScanner
        activeScanner = null
        isScanning = false
        try {
            bleScanner?.stopScan(callback)
        } catch (_: Throwable) {
            // Adapter may already be off or permission revoked.
        }
        _scanState.value = ScanState.Idle
    }

    fun restart() {
        stop()
        start()
    }

    fun clearStatus() {
        lastAddress = null
        _status.value = null
    }

    private fun scanErrorMessage(code: Int): String = when (code) {
        ScanCallback.SCAN_FAILED_ALREADY_STARTED -> "BLE scan is already running."
        ScanCallback.SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "Unable to register BLE scanner. Try toggling Bluetooth."
        ScanCallback.SCAN_FAILED_INTERNAL_ERROR -> "Internal Bluetooth scanner error."
        ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED -> "BLE filtered scanning is unsupported on this device."
        else -> "BLE scan failed (code $code)."
    }

    companion object {
        const val STALE_RESET_MS = 15_000L
    }
}
