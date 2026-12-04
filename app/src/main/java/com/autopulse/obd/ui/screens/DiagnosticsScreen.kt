package com.autopulse.obd.ui.screens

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autopulse.obd.R
import com.autopulse.obd.bluetooth.ConnectionState
import com.autopulse.obd.ui.viewmodel.DiagnosticsViewModel

@Composable
fun DiagnosticsScreen(vm: DiagnosticsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var showClearConfirm by remember { mutableStateOf(false) }
    val notReady = state.connectionState != ConnectionState.READY

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.diagnostics_header), style = MaterialTheme.typography.headlineSmall)
        if (notReady) {
            Card { Text(stringResource(R.string.diag_not_connected), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        }
        if (state.isBusy) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(strokeWidth = 2.dp)
                Text(statusText(state.statusMessage))
            }
        } else state.statusMessage?.let { Text(statusText(it), style = MaterialTheme.typography.bodySmall) }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.vehicle_title), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = state.vehicle.vin ?: "", onValueChange = { vm.updateVehicle(state.vehicle.copy(vin = it.ifBlank { null })) }, label = { Text("VIN") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = state.vehicle.make ?: "", onValueChange = { vm.updateVehicle(state.vehicle.copy(make = it.ifBlank { null })) }, label = { Text(stringResource(R.string.make)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = state.vehicle.model ?: "", onValueChange = { vm.updateVehicle(state.vehicle.copy(model = it.ifBlank { null })) }, label = { Text(stringResource(R.string.model)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = state.vehicle.year?.toString() ?: "", onValueChange = { vm.updateVehicle(state.vehicle.copy(year = it.toIntOrNull())) }, label = { Text(stringResource(R.string.year)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.readVin() }, enabled = !state.isBusy && !notReady) { Text(stringResource(R.string.read_vin)) }
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.diag_dtcs_title), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.readDtcs() }, enabled = !state.isBusy && !notReady) { Text(stringResource(R.string.read_dtcs)) }
                    OutlinedButton(onClick = { showClearConfirm = true }, enabled = !state.isBusy && !notReady) { Text(stringResource(R.string.clear_dtcs)) }
                }
                if (state.dtcs.isEmpty()) Text(stringResource(R.string.no_dtcs))
                state.dtcs.forEach { dtc -> Text("${dtc.type}: ${dtc.code}") }
                Text(stringResource(R.string.clear_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.diag_freeze_title), style = MaterialTheme.typography.titleMedium)
                Button(onClick = { vm.readFreezeFrame() }, enabled = !state.isBusy && !notReady) { Text(stringResource(R.string.read_freeze)) }
                val ff = state.freezeFrame
                if (ff == null) Text(stringResource(R.string.no_freeze)) else {
                    Text("DTC: ${ff.dtc ?: "-"}")
                    ff.values.forEach { v -> Text("${v.label}: ${v.value?.toString() ?: "-"} ${v.unit ?: ""}") }
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.guided_title), style = MaterialTheme.typography.titleMedium)
                state.guidedQuestion?.let { Text(stringResource(R.string.guided_question) + ": " + it, style = MaterialTheme.typography.bodyMedium) }
                OutlinedTextField(value = state.guidedAnswer, onValueChange = vm::setGuidedAnswer, label = { Text(stringResource(R.string.guided_answer_label)) }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { vm.runGuidedDiagnosis() }, enabled = !state.aiBusy) { Text(stringResource(R.string.guided_run)) }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.comparison_title), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.saveBeforeSnapshot() }) { Text(stringResource(R.string.save_before)) }
                    OutlinedButton(onClick = { vm.saveAfterSnapshot() }) { Text(stringResource(R.string.save_after)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.computeComparison() }) { Text(stringResource(R.string.compare_snapshots)) }
                    Button(onClick = { vm.runComparisonAnalysis() }, enabled = !state.aiBusy) { Text("AI") }
                }
                Text(state.comparisonSummary ?: stringResource(R.string.no_comparison), style = MaterialTheme.typography.bodySmall)
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.anomaly_title), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.detectAnomalies() }) { Text(stringResource(R.string.run_anomaly_check)) }
                    Button(onClick = { vm.runAnomalyAnalysis() }, enabled = !state.aiBusy) { Text("AI") }
                }
                if (state.anomalyFindings.isEmpty()) Text(stringResource(R.string.no_anomalies), style = MaterialTheme.typography.bodySmall)
                state.anomalyFindings.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.prepurchase_title), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.runPrePurchaseCheck() }, enabled = !state.isBusy && !notReady) { Text(stringResource(R.string.run_prepurchase)) }
                    Button(onClick = { vm.runPrePurchaseAnalysis() }, enabled = !state.aiBusy) { Text("AI") }
                }
                state.prePurchaseSummary?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.live_header), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.readLiveData() }, enabled = !state.isBusy && !notReady) { Text(stringResource(R.string.read_live)) }
                    OutlinedButton(onClick = { vm.readReadiness() }, enabled = !state.isBusy && !notReady) { Text(stringResource(R.string.read_readiness)) }
                }
                if (state.liveData.isEmpty()) Text(stringResource(R.string.no_live_data))
                state.liveData.forEach { p -> Text("${p.label} (${p.pid}): ${p.value?.toString() ?: "-"} ${p.unit ?: ""}") }
                if (state.readiness.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.readiness_title), style = MaterialTheme.typography.titleSmall)
                    state.readiness.forEach { (k, v) -> Text("$k: $v") }
                    state.distanceSinceClearKm?.let { Text("${stringResource(R.string.distance_since_clear)}: $it km") }
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.ai_analysis_title), style = MaterialTheme.typography.titleMedium)
                Button(onClick = { vm.runAiAnalysis() }, enabled = !state.aiBusy) { Text(stringResource(R.string.run_ai_analysis)) }
                if (state.aiBusy) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { CircularProgressIndicator(strokeWidth = 2.dp); Text(stringResource(R.string.ai_status_loading)) }
                } else {
                    val st = when (state.aiStatus) {
                        "missing_api_key" -> stringResource(R.string.ai_missing_key)
                        "ai_loading" -> stringResource(R.string.ai_status_loading)
                        "ai_ok" -> if (state.aiFromCache) stringResource(R.string.ai_from_cache) else stringResource(R.string.ai_status_idle)
                        null, "" -> stringResource(R.string.ai_status_idle)
                        else -> state.aiStatus
                    }
                    if (st != null) Text(st, style = MaterialTheme.typography.bodySmall)
                }
                state.aiAnalysis?.let { a ->
                    AiSection(stringResource(R.string.ai_summary), listOf(a.summary))
                    AiSection(stringResource(R.string.ai_causes), a.probableCauses)
                    AiSection(stringResource(R.string.ai_symptoms), a.expectedSymptoms)
                    AiSection(stringResource(R.string.ai_steps), a.verificationSteps)
                    AiSection(stringResource(R.string.ai_severity), listOf(a.severity, a.drivingRecommendation))
                    AiSection(stringResource(R.string.ai_confidence), listOfNotNull(a.confidence, a.uncertainty))
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.clear_dtcs)) },
            text = { Text(stringResource(R.string.clear_confirm_body)) },
            confirmButton = {
                TextButton(onClick = { showClearConfirm = false; vm.clearDtcs() }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun statusText(code: String?): String = when (code) {
    "reading_vin" -> stringResource(R.string.reading_vin)
    "reading_dtcs" -> stringResource(R.string.reading_dtcs)
    "clearing_dtcs" -> stringResource(R.string.clearing_dtcs)
    "reading_freeze" -> stringResource(R.string.reading_freeze)
    "reading_live" -> stringResource(R.string.reading_live)
    "reading_readiness" -> stringResource(R.string.reading_readiness)
    "vin_ok" -> stringResource(R.string.vin_ok)
    "vin_not_available" -> stringResource(R.string.vin_not_available)
    "no_dtcs" -> stringResource(R.string.no_dtcs)
    "dtcs_loaded" -> stringResource(R.string.dtcs_loaded)
    "dtcs_cleared" -> stringResource(R.string.dtcs_cleared)
    "clear_failed" -> stringResource(R.string.clear_failed)
    "freeze_unavailable" -> stringResource(R.string.no_freeze)
    "freeze_loaded" -> stringResource(R.string.freeze_loaded)
    "live_loaded" -> stringResource(R.string.live_loaded)
    "readiness_loaded" -> stringResource(R.string.readiness_loaded)
    "snapshot_before_saved" -> stringResource(R.string.snapshot_before_saved)
    "snapshot_after_saved" -> stringResource(R.string.snapshot_after_saved)
    "no_anomalies" -> stringResource(R.string.no_anomalies)
    "anomalies_found" -> stringResource(R.string.anomalies_found)
    "prepurchase_ready" -> stringResource(R.string.prepurchase_ready)
    "not_connected" -> stringResource(R.string.diag_not_connected)
    null, "" -> ""
    else -> code
}

@Composable
private fun AiSection(title: String, items: List<String>) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        items.filter { it.isNotBlank() }.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
    }
}




