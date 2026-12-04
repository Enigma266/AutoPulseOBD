package com.autopulse.obd.obd

import kotlinx.serialization.Serializable

@Serializable
enum class DtcType { STORED, PENDING, PERMANENT }

@Serializable
data class VehicleProfile(
    val vin: String? = null,
    val make: String? = null,
    val model: String? = null,
    val year: Int? = null,
    val engine: String? = null,
    val fuelType: String? = null,
)

@Serializable
data class DiagnosticTroubleCode(
    val code: String,
    val type: DtcType,
    val description: String? = null,
    val source: String = "local-db",
)

@Serializable
data class PidDefinition(
    val mode: String,
    val pid: String,
    val label: String,
    val unit: String? = null,
    val formula: String? = null,
    val min: Double? = null,
    val max: Double? = null,
)

@Serializable
data class LivePidValue(
    val pid: String,
    val label: String,
    val value: Double? = null,
    val unit: String? = null,
    val rawHex: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Serializable
data class FreezeFrameSnapshot(
    val dtc: String? = null,
    val values: List<LivePidValue> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis(),
)
