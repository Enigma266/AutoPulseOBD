package com.autopulse.obd.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autopulse.obd.ai.AiDiagnosisService
import com.autopulse.obd.ai.DiagnosisAnalysis
import com.autopulse.obd.ai.DiagnosisRequestPayload
import com.autopulse.obd.ai.DiagnosticSnapshotPayload
import com.autopulse.obd.bluetooth.ConnectionState
import com.autopulse.obd.bluetooth.Elm327Manager
import com.autopulse.obd.data.local.DiagnosticSnapshot
import com.autopulse.obd.data.snapshots.SnapshotStore
import com.autopulse.obd.obd.DiagnosticTroubleCode
import com.autopulse.obd.obd.FreezeFrameSnapshot
import com.autopulse.obd.obd.LivePidValue
import com.autopulse.obd.obd.VehicleProfile
import com.autopulse.obd.obd.protocol.ObdCommandService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DiagnosticsUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val vehicle: VehicleProfile = VehicleProfile(),
    val dtcs: List<DiagnosticTroubleCode> = emptyList(),
    val freezeFrame: FreezeFrameSnapshot? = null,
    val liveData: List<LivePidValue> = emptyList(),
    val readiness: Map<String, String> = emptyMap(),
    val distanceSinceClearKm: Int? = null,
    val aiBusy: Boolean = false,
    val aiStatus: String? = null,
    val aiAnalysis: DiagnosisAnalysis? = null,
    val aiFromCache: Boolean = false,
    val beforeSnapshot: DiagnosticSnapshot? = null,
    val afterSnapshot: DiagnosticSnapshot? = null,
    val comparisonSummary: String? = null,
    val anomalyFindings: List<String> = emptyList(),
    val prePurchaseSummary: String? = null,
    val guidedQuestion: String? = null,
    val guidedAnswer: String = "",
)

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val elm: Elm327Manager,
    private val obd: ObdCommandService,
    private val ai: AiDiagnosisService,
    private val snapshots: SnapshotStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiagnosticsUiState())
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            elm.uiState.collect { conn ->
                _uiState.update { it.copy(connectionState = conn.state) }
            }
        }
        _uiState.update {
            it.copy(
                beforeSnapshot = snapshots.getByLabel("before_fix"),
                afterSnapshot = snapshots.getByLabel("after_fix"),
            )
        }
    }

    fun readVin() = runAction("reading_vin") {
        val profile = obd.readVehicleProfile(_uiState.value.vehicle)
        _uiState.update { it.copy(vehicle = profile, statusMessage = if (profile.vin != null) "vin_ok" else "vin_not_available") }
    }

    fun readDtcs() = runAction("reading_dtcs") {
        val dtcs = obd.readDtcs()
        _uiState.update { it.copy(dtcs = dtcs, statusMessage = if (dtcs.isEmpty()) "no_dtcs" else "dtcs_loaded") }
    }

    fun clearDtcs() = runAction("clearing_dtcs") {
        val ok = obd.clearDtcs()
        _uiState.update { it.copy(statusMessage = if (ok) "dtcs_cleared" else "clear_failed", dtcs = if (ok) emptyList() else it.dtcs) }
    }

    fun readFreezeFrame() = runAction("reading_freeze") {
        val ff = obd.readFreezeFrame()
        _uiState.update { it.copy(freezeFrame = ff, statusMessage = if (ff == null) "freeze_unavailable" else "freeze_loaded") }
    }

    fun readLiveData() = runAction("reading_live") {
        val live = obd.readLivePids()
        _uiState.update { it.copy(liveData = live, statusMessage = "live_loaded") }
    }

    fun readReadiness() = runAction("reading_readiness") {
        val (readiness, distance) = obd.readReadinessAndDistance()
        _uiState.update { it.copy(readiness = readiness, distanceSinceClearKm = distance, statusMessage = "readiness_loaded") }
    }

    fun updateVehicle(vehicle: VehicleProfile) {
        _uiState.update { it.copy(vehicle = vehicle) }
    }

    fun setGuidedAnswer(answer: String) { _uiState.update { it.copy(guidedAnswer = answer) } }

    fun saveBeforeSnapshot() = saveSnapshot("before_fix")
    fun saveAfterSnapshot() = saveSnapshot("after_fix")

    private fun saveSnapshot(label: String) {
        val s = _uiState.value
        val snap = DiagnosticSnapshot(
            id = "${label}_${System.currentTimeMillis()}",
            label = label,
            createdAtMs = System.currentTimeMillis(),
            vehicle = s.vehicle,
            dtcs = s.dtcs,
            freezeFrame = s.freezeFrame,
            liveData = s.liveData,
            readiness = s.readiness,
            distanceSinceClearKm = s.distanceSinceClearKm,
        )
        snapshots.save(snap)
        _uiState.update {
            when (label) {
                "before_fix" -> it.copy(beforeSnapshot = snap, statusMessage = "snapshot_before_saved")
                "after_fix" -> it.copy(afterSnapshot = snap, statusMessage = "snapshot_after_saved")
                else -> it
            }
        }
        computeComparison()
    }

    fun computeComparison() {
        val b = _uiState.value.beforeSnapshot
        val a = _uiState.value.afterSnapshot
        if (b == null || a == null) { _uiState.update { it.copy(comparisonSummary = null) }; return }
        val lines = mutableListOf<String>()
        lines += "DTCs: ${b.dtcs.size} -> ${a.dtcs.size}"
        val pids = (b.liveData.map { it.pid } + a.liveData.map { it.pid }).distinct()
        for (pid in pids) {
            val bv = b.liveData.firstOrNull { it.pid == pid }?.value
            val av = a.liveData.firstOrNull { it.pid == pid }?.value
            if (bv != null && av != null) {
                val delta = av - bv
                lines += "${pid}: ${"%.2f".format(bv)} -> ${"%.2f".format(av)} (Δ ${"%.2f".format(delta)})"
            }
        }
        _uiState.update { it.copy(comparisonSummary = lines.joinToString("\n")) }
    }

    fun detectAnomalies() {
        val findings = mutableListOf<String>()
        val s = _uiState.value
        val byPid = s.liveData.associateBy { it.pid.uppercase() }
        fun v(pid: String) = byPid[pid]?.value
        v("05")?.let { if (it > 105) findings += "Coolant temp high: ${it}°C" }
        v("42")?.let { if (it < 12.0 || it > 15.0) findings += "Battery voltage abnormal: ${it}V" }
        v("06")?.let { if (kotlin.math.abs(it) > 10) findings += "STFT B1 out of typical range: ${it}%" }
        v("07")?.let { if (kotlin.math.abs(it) > 10) findings += "LTFT B1 out of typical range: ${it}%" }
        if (s.dtcs.isEmpty() && findings.isNotEmpty()) findings += "No DTCs reported but live data shows deviations."
        _uiState.update { it.copy(anomalyFindings = findings, statusMessage = if (findings.isEmpty()) "no_anomalies" else "anomalies_found") }
    }

    fun runPrePurchaseCheck() = runAction("reading_readiness") {
        val (readiness, distance) = obd.readReadinessAndDistance()
        val milOn = readiness["MIL"] == "ON"
        val clearedRecently = (distance ?: Int.MAX_VALUE) < 50
        val summary = buildString {
            append("MIL=${readiness["MIL"] ?: "-"}; ")
            append("DistanceSinceClear=${distance ?: "-"}km; ")
            if (clearedRecently) append("Warning: codes may have been cleared recently. ")
            if (milOn) append("MIL is ON. ")
        }
        _uiState.update { it.copy(readiness = readiness, distanceSinceClearKm = distance, prePurchaseSummary = summary, statusMessage = "prepurchase_ready") }
    }

    fun runGuidedDiagnosis() = runAiAnalysis(inspectionMode = "guided")
    fun runComparisonAnalysis() = runAiAnalysis(inspectionMode = "comparison")
    fun runPrePurchaseAnalysis() = runAiAnalysis(inspectionMode = "pre_purchase")
    fun runAnomalyAnalysis() = runAiAnalysis(inspectionMode = "anomaly")

    fun runAiAnalysis(inspectionMode: String? = null) {
        viewModelScope.launch {
            val s = _uiState.value
            _uiState.update { it.copy(aiBusy = true, aiStatus = "ai_loading", aiFromCache = false) }
            try {
                val notes = buildString {
                    if (s.guidedAnswer.isNotBlank()) append("User answer: ").append(s.guidedAnswer).append('\n')
                    if (s.anomalyFindings.isNotEmpty()) append("Anomaly findings: ").append(s.anomalyFindings.joinToString("; ")).append('\n')
                    if (!s.comparisonSummary.isNullOrBlank()) append("Comparison: ").append(s.comparisonSummary).append('\n')
                    if (!s.prePurchaseSummary.isNullOrBlank()) append("Pre-purchase: ").append(s.prePurchaseSummary)
                }.ifBlank { null }
                val payload = DiagnosisRequestPayload(
                    vehicle = s.vehicle,
                    dtcs = s.dtcs,
                    freezeFrame = s.freezeFrame,
                    liveData = s.liveData,
                    readiness = s.readiness,
                    distanceSinceClearKm = s.distanceSinceClearKm,
                    beforeSnapshotId = s.beforeSnapshot?.id,
                    afterSnapshotId = s.afterSnapshot?.id,
                    beforeSnapshot = s.beforeSnapshot?.toPayload(),
                    afterSnapshot = s.afterSnapshot?.toPayload(),
                    inspectionMode = inspectionMode,
                    userNotes = notes,
                )
                val result = ai.analyze(payload, forceRefresh = inspectionMode != null)
                val analysis = if (inspectionMode == "guided") {
                    result.analysis.copy(summary = result.analysis.summary) // keep structure; question shown separately
                } else result.analysis
                _uiState.update {
                    it.copy(
                        aiAnalysis = analysis,
                        aiFromCache = result.fromCache,
                        aiStatus = "ai_ok",
                        guidedQuestion = if (inspectionMode == "guided") analysis.verificationSteps.firstOrNull() ?: analysis.summary else it.guidedQuestion,
                    )
                }
            } catch (e: Exception) {
                val msg = when {
                    e.message?.contains("missing_api_key") == true -> "missing_api_key"
                    else -> e.message ?: "ai_error"
                }
                _uiState.update { it.copy(aiStatus = msg) }
            } finally {
                _uiState.update { it.copy(aiBusy = false) }
            }
        }
    }

    private fun DiagnosticSnapshot.toPayload() = DiagnosticSnapshotPayload(
        id = id, label = label, createdAtMs = createdAtMs, vehicle = vehicle, dtcs = dtcs,
        freezeFrame = freezeFrame, liveData = liveData, readiness = readiness, distanceSinceClearKm = distanceSinceClearKm
    )

    private fun runAction(busyCode: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            if (_uiState.value.connectionState != ConnectionState.READY) {
                _uiState.update { it.copy(statusMessage = "not_connected") }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true, statusMessage = busyCode) }
            try {
                block()
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = e.message ?: "error") }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }
}

