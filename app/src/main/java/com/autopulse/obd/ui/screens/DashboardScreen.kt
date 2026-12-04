package com.autopulse.obd.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autopulse.obd.R
import com.autopulse.obd.bluetooth.BluetoothPermissionHelper
import com.autopulse.obd.bluetooth.ConnectionState
import com.autopulse.obd.ui.viewmodel.ConnectionViewModel

@Composable
fun DashboardScreen(vm: ConnectionViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.refresh() }
    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { vm.refresh() }

    LaunchedEffect(Unit) { vm.refresh() }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) vm.refresh() }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.dashboard_subtitle), style = MaterialTheme.typography.bodyLarge)

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.status_connection_title), style = MaterialTheme.typography.titleMedium)
                Text(connectionStatusText(state.state, state.statusMessage), style = MaterialTheme.typography.bodyMedium)

                if (!state.hasPermissions) {
                    Button(onClick = { permissionLauncher.launch(BluetoothPermissionHelper.requiredPermissions()) }) {
                        Text(stringResource(R.string.grant_bluetooth_permissions))
                    }
                } else if (!state.bluetoothEnabled) {
                    Button(onClick = { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }) {
                        Text(stringResource(R.string.enable_bluetooth))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.refresh() }, enabled = !state.isBusy) { Text(stringResource(R.string.refresh_devices)) }
                    if (state.state == ConnectionState.READY || state.state == ConnectionState.CONNECTING || state.state == ConnectionState.INITIALIZING) {
                        OutlinedButton(onClick = { vm.disconnect() }, enabled = !state.isBusy) { Text(stringResource(R.string.disconnect)) }
                    }
                }

                if (state.isBusy) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                        Text(stringResource(R.string.working))
                    }
                }

                state.lastInit?.let { init ->
                    if (init.ok) {
                        Text("ELM: ${init.adapterId ?: "-"}")
                        Text("Protocol: ${init.protocol ?: "-"}")
                        Text("Voltage: ${init.voltage ?: "-"}")
                    } else if (!init.error.isNullOrBlank()) {
                        Text("Error: ${init.error}", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.paired_devices_title), style = MaterialTheme.typography.titleMedium)
                if (state.devices.isEmpty()) {
                    Text(stringResource(R.string.no_paired_devices), style = MaterialTheme.typography.bodyMedium)
                } else {
                    state.devices.forEach { device ->
                        val selected = state.selectedAddress == device.address
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text("${device.name} (${device.address})", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { vm.selectDevice(device.address) }, enabled = !state.isBusy) {
                                    Text(if (selected) stringResource(R.string.selected) else stringResource(R.string.select))
                                }
                                Button(
                                    onClick = { vm.connect(device.address) },
                                    enabled = !state.isBusy && state.hasPermissions && state.bluetoothEnabled,
                                ) { Text(stringResource(R.string.connect)) }
                            }
                        }
                    }
                }
            }
        }

        StatusCard(stringResource(R.string.status_vehicle_title), stringResource(R.string.status_vehicle_body))
        StatusCard(stringResource(R.string.status_safety_title), stringResource(R.string.status_safety_body))
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun connectionStatusText(state: ConnectionState, raw: String?): String {
    val base = when (state) {
        ConnectionState.DISCONNECTED -> stringResource(R.string.state_disconnected)
        ConnectionState.CONNECTING -> stringResource(R.string.state_connecting)
        ConnectionState.INITIALIZING -> stringResource(R.string.state_initializing)
        ConnectionState.READY -> stringResource(R.string.state_ready)
        ConnectionState.ERROR -> stringResource(R.string.state_error)
    }
    val detail = when (raw) {
        "missing_permissions" -> stringResource(R.string.err_missing_permissions)
        "bluetooth_unavailable" -> stringResource(R.string.err_bt_unavailable)
        "bluetooth_disabled" -> stringResource(R.string.err_bt_disabled)
        "device_not_found" -> stringResource(R.string.err_device_not_found)
        "connecting" -> stringResource(R.string.state_connecting)
        "initializing" -> stringResource(R.string.state_initializing)
        "ready" -> stringResource(R.string.state_ready)
        "disconnected" -> stringResource(R.string.state_disconnected)
        null, "" -> null
        else -> raw
    }
    return if (detail == null) base else "$base — $detail"
}

@Composable
private fun StatusCard(title: String, body: String) {
    Card {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}


