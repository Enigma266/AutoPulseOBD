package com.autopulse.obd.bluetooth

enum class ConnectionState {
    DISCONNECTED, CONNECTING, INITIALIZING, READY, ERROR
}

data class BluetoothDeviceUi(
    val name: String,
    val address: String,
    val bonded: Boolean = true,
)

data class ElmInitResult(
    val ok: Boolean,
    val deviceAddress: String? = null,
    val protocol: String? = null,
    val adapterId: String? = null,
    val voltage: String? = null,
    val error: String? = null,
)

data class ConnectionUiState(
    val hasPermissions: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val state: ConnectionState = ConnectionState.DISCONNECTED,
    val devices: List<BluetoothDeviceUi> = emptyList(),
    val selectedAddress: String? = null,
    val statusMessage: String? = null,
    val lastInit: ElmInitResult? = null,
    val isBusy: Boolean = false,
)
