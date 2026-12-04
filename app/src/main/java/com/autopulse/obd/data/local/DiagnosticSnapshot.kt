package com.autopulse.obd.data.local

import com.autopulse.obd.obd.DiagnosticTroubleCode
import com.autopulse.obd.obd.FreezeFrameSnapshot
import com.autopulse.obd.obd.LivePidValue
import com.autopulse.obd.obd.VehicleProfile
import kotlinx.serialization.Serializable

@Serializable
data class DiagnosticSnapshot(
    val id: String,
    val label: String, // e.g. "before_fix" / "after_fix"
    val createdAtMs: Long,
    val vehicle: VehicleProfile,
    val dtcs: List<DiagnosticTroubleCode> = emptyList(),
    val freezeFrame: FreezeFrameSnapshot? = null,
    val liveData: List<LivePidValue> = emptyList(),
    val readiness: Map<String, String> = emptyMap(),
    val distanceSinceClearKm: Int? = null,
)
