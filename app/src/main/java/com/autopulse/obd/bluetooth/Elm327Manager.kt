package com.autopulse.obd.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import com.autopulse.obd.bluetooth.protocol.Elm327Session
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Elm327Manager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val mutex = Mutex()
    private var socket: BluetoothSocket? = null
    private var session: Elm327Session? = null

    private val _uiState = MutableStateFlow(ConnectionUiState())
    val uiState: StateFlow<ConnectionUiState> = _uiState.asStateFlow()

    private fun adapter(): BluetoothAdapter? {
        val mgr = context.getSystemService(BluetoothManager::class.java)
        return mgr?.adapter
    }

    fun refresh() {
        val hasPerm = BluetoothPermissionHelper.hasRequiredPermissions(context)
        val bt = adapter()
        val enabled = bt?.isEnabled == true
        _uiState.update {
            it.copy(
                hasPermissions = hasPerm,
                bluetoothEnabled = enabled,
                statusMessage = when {
                    !hasPerm -> "missing_permissions"
                    bt == null -> "bluetooth_unavailable"
                    !enabled -> "bluetooth_disabled"
                    else -> it.statusMessage
                },
            )
        }
        if (hasPerm && enabled) loadBondedDevices()
    }

    @SuppressLint("MissingPermission") // guarded by refresh/permission checks
    fun loadBondedDevices() {
        if (!BluetoothPermissionHelper.hasRequiredPermissions(context)) {
            _uiState.update { it.copy(hasPermissions = false, statusMessage = "missing_permissions") }
            return
        }
        val bt = adapter()
        if (bt == null || !bt.isEnabled) {
            _uiState.update { it.copy(bluetoothEnabled = false, statusMessage = "bluetooth_disabled") }
            return
        }
        val devices = bt.bondedDevices.orEmpty()
            .sortedBy { it.name ?: it.address }
            .map { BluetoothDeviceUi(name = it.name ?: "ELM327", address = it.address, bonded = true) }
        _uiState.update { it.copy(devices = devices, hasPermissions = true, bluetoothEnabled = true) }
    }

    fun selectDevice(address: String) {
        _uiState.update { it.copy(selectedAddress = address) }
    }

    @SuppressLint("MissingPermission")
    suspend fun connect(address: String) {
        mutex.withLock {
            if (!BluetoothPermissionHelper.hasRequiredPermissions(context)) {
                _uiState.update { it.copy(state = ConnectionState.ERROR, statusMessage = "missing_permissions") }
                return
            }
            val bt = adapter() ?: run {
                _uiState.update { it.copy(state = ConnectionState.ERROR, statusMessage = "bluetooth_unavailable") }
                return
            }
            if (!bt.isEnabled) {
                _uiState.update { it.copy(state = ConnectionState.ERROR, statusMessage = "bluetooth_disabled") }
                return
            }
            val device = runCatching { bt.getRemoteDevice(address) }.getOrNull() ?: run {
                _uiState.update { it.copy(state = ConnectionState.ERROR, statusMessage = "device_not_found") }
                return
            }

            closeInternal()
            _uiState.update {
                it.copy(
                    state = ConnectionState.CONNECTING,
                    isBusy = true,
                    selectedAddress = address,
                    statusMessage = "connecting",
                    lastInit = null,
                )
            }

            try {
                withContext(Dispatchers.IO) {
                    // Best-effort cancel discovery to avoid SPP instability.
                    runCatching { if (bt.isDiscovering) bt.cancelDiscovery() }
                    val sock = createSocket(device)
                    sock.connect()
                    socket = sock
                    val elm = Elm327Session(sock)
                    session = elm
                    _uiState.update { it.copy(state = ConnectionState.INITIALIZING, statusMessage = "initializing") }
                    val init = elm.initialize()
                    _uiState.update {
                        it.copy(
                            state = ConnectionState.READY,
                            isBusy = false,
                            statusMessage = "ready",
                            lastInit = ElmInitResult(
                                ok = true,
                                deviceAddress = address,
                                protocol = init.protocol,
                                adapterId = init.adapterId,
                                voltage = init.voltage,
                            ),
                        )
                    }
                }
            } catch (e: Exception) {
                closeInternal()
                _uiState.update {
                    it.copy(
                        state = ConnectionState.ERROR,
                        isBusy = false,
                        statusMessage = e.message ?: "connection_failed",
                        lastInit = ElmInitResult(ok = false, deviceAddress = address, error = e.message),
                    )
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createSocket(device: android.bluetooth.BluetoothDevice): BluetoothSocket {
        return try {
            device.createRfcommSocketToServiceRecord(sppUuid)
        } catch (se: SecurityException) {
            throw se
        } catch (_: Exception) {
            // Fallback for some ELM327 clones.
            val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            method.invoke(device, 1) as BluetoothSocket
        }
    }

    suspend fun disconnect() {
        mutex.withLock {
            closeInternal()
            _uiState.update { it.copy(state = ConnectionState.DISCONNECTED, isBusy = false, statusMessage = "disconnected") }
        }
    }

    suspend fun <T> execute(commandTimeoutMs: Long = 3_000L, block: suspend (Elm327Session) -> T): T {
        return mutex.withLock {
            val s = session ?: throw IOException("not_connected")
            if (_uiState.value.state != ConnectionState.READY) throw IOException("not_ready")
            block(s)
        }
    }

    fun isReady(): Boolean = _uiState.value.state == ConnectionState.READY && session != null

    private fun closeInternal() {
        runCatching { session?.close() }
        runCatching { socket?.close() }
        session = null
        socket = null
    }

    fun statusHintFor(code: String?): String {
        return when (code) {
            "missing_permissions" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Bluetooth permissions required" else "Location permission required for Bluetooth scan on Android 8.1"
            "bluetooth_unavailable" -> "Bluetooth unavailable"
            "bluetooth_disabled" -> "Bluetooth is disabled"
            "device_not_found" -> "Device not found"
            "connecting" -> "Connecting..."
            "initializing" -> "Initializing ELM327..."
            "ready" -> "Ready"
            "disconnected" -> "Disconnected"
            else -> code.orEmpty()
        }
    }
}
