package com.autopulse.obd.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autopulse.obd.R
import com.autopulse.obd.bluetooth.ConnectionState
import com.autopulse.obd.ui.viewmodel.DiagnosticsViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun LiveDataScreen(vm: DiagnosticsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var polling by remember { mutableStateOf(false) }
    var pollJob by remember { mutableStateOf<Job?>(null) }
    val notReady = state.connectionState != ConnectionState.READY

    fun stopPolling() { polling = false; pollJob?.cancel(); pollJob = null }
    fun startPolling() {
        if (polling) return
        polling = true
        pollJob = scope.launch {
            while (isActive && polling) {
                vm.readLiveData()
                delay(1500)
            }
        }
    }

    DisposableEffect(Unit) { onDispose { stopPolling() } }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.live_header), style = MaterialTheme.typography.headlineSmall)
        if (notReady) Card { Text(stringResource(R.string.diag_not_connected), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.readLiveData() }, enabled = !state.isBusy && !notReady) { Text(stringResource(R.string.read_live)) }
                    if (polling) OutlinedButton(onClick = { stopPolling() }) { Text(stringResource(R.string.live_poll_stop)) }
                    else OutlinedButton(onClick = { startPolling() }, enabled = !notReady) { Text(stringResource(R.string.live_poll_start)) }
                }
                Text(if (polling) stringResource(R.string.live_polling_on) else stringResource(R.string.live_polling_off), style = MaterialTheme.typography.bodySmall)
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.live_pids_title), style = MaterialTheme.typography.titleMedium)
                if (state.liveData.isEmpty()) Text(stringResource(R.string.no_live_data))
                state.liveData.forEach { p -> Text("${p.label} (${p.pid}): ${p.value?.toString() ?: "-"} ${p.unit ?: ""}") }
            }
        }
        Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.live_anomaly_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.live_anomaly_body), style = MaterialTheme.typography.bodyMedium)
        } }
        Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.live_prepurchase_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.live_prepurchase_body), style = MaterialTheme.typography.bodyMedium)
        } }
    }
}
