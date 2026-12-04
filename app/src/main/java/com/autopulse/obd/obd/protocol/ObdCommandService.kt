package com.autopulse.obd.obd.protocol

import com.autopulse.obd.bluetooth.Elm327Manager
import com.autopulse.obd.bluetooth.protocol.Elm327Session
import com.autopulse.obd.bluetooth.protocol.ElmResponseParser
import com.autopulse.obd.obd.DiagnosticTroubleCode
import com.autopulse.obd.obd.DtcType
import com.autopulse.obd.obd.FreezeFrameSnapshot
import com.autopulse.obd.obd.LivePidValue
import com.autopulse.obd.obd.ObdPidFormulas
import com.autopulse.obd.obd.VehicleProfile
import kotlinx.coroutines.delay
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ObdCommandService @Inject constructor(
    private val elm: Elm327Manager,
) {
    private val defaultLivePids = listOf("0C", "05", "06", "07", "0B", "10", "42", "0D")
    private val freezeFramePids = listOf("04", "05", "06", "07", "0B", "0C", "0D", "0F", "10", "11", "2F", "42")

    suspend fun readVin(): String? = elm.execute { session ->
        // Mode 09 PID 02 - VIN (ISO-TP multi-frame on most vehicles)
        val resp = send(session, "0902", 5000)
        if (ObdResponseParser.isNoData(resp)) return@execute null
        parseVin(resp)
    }

    /**
     * Parses a Mode 09 PID 02 (VIN) response. Handles both single-frame and
     * ISO-TP multi-frame output, with or without ELM327 frame indexes ("0:",
     * "1:", ...) and with spaces disabled (ATS0). The ELM session is
     * initialized with ATS0/ATH0, so responses are contiguous hex.
     */
    private fun parseVin(raw: String): String? {
        val bytes = mutableListOf<Int>()
        val lines = ElmResponseParser.normalize(raw)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { isElmStatusLine(it) }

        for (line in lines) {
            // Drop an optional frame index prefix such as "0:" or "2: ".
            var payload = line.replace(Regex("^\\d+\\s*:"), "")
            // Keep hex digits only (ATS0 removes spaces, ATH0 removes headers).
            payload = payload.replace(Regex("[^0-9A-Fa-f]"), "")
            // Ignore odd-length fragments (e.g. the standalone byte-count line "014").
            if (payload.isEmpty() || payload.length % 2 != 0) continue
            payload.chunked(2).forEach { bytes += it.toInt(16) }
        }

        if (bytes.isEmpty()) return null

        val marker = bytes.indices.firstOrNull { i ->
            bytes[i] == 0x49 && bytes.getOrNull(i + 1) == 0x02
        }

        val vin = if (marker != null) {
            var data = bytes.drop(marker + 2)
            // The first byte after "49 02" is the number of data items (usually 0x01).
            if (data.isNotEmpty() && data[0] in 0x01..0x0F) data = data.drop(1)
            data.toAsciiVin().take(17)
        } else {
            // Fallback: assume the tail of the payload is the VIN.
            bytes.toAsciiVin().takeLast(17)
        }

        return vin.takeIf { it.length == 17 }
    }

    private fun List<Int>.toAsciiVin(): String =
        map { it.toChar() }
            .filter { it in '0'..'9' || it in 'A'..'Z' || it in 'a'..'z' }
            .joinToString("")
            .uppercase()

    private fun isElmStatusLine(line: String): Boolean {
        val up = line.trim().uppercase()
        return up == "OK" || up == "NO DATA" || up == "?" ||
            up.startsWith("SEARCHING") || up.startsWith("UNABLE") ||
            up.startsWith("BUS INIT") || up.startsWith("STOPPED") ||
            up.startsWith("CAN ERROR") || up.contains("ELM327")
    }

    suspend fun readVehicleProfile(existing: VehicleProfile = VehicleProfile()): VehicleProfile {
        val vin = runCatching { readVin() }.getOrNull()
        return existing.copy(vin = vin ?: existing.vin)
    }

    suspend fun readDtcs(): List<DiagnosticTroubleCode> = elm.execute { session ->
        val out = mutableListOf<DiagnosticTroubleCode>()
        out += readDtcMode(session, "03", 0x03, DtcType.STORED)
        out += readDtcMode(session, "07", 0x07, DtcType.PENDING)
        out += readDtcMode(session, "0A", 0x0A, DtcType.PERMANENT)
        out.distinctBy { "${it.type}:${it.code}" }
    }

    private suspend fun readDtcMode(session: Elm327Session, cmd: String, mode: Int, type: DtcType): List<DiagnosticTroubleCode> {
        val resp = send(session, cmd, 4000)
        if (ObdResponseParser.isNoData(resp)) return emptyList()
        val payload = ObdResponseParser.extractPayload(resp, mode) ?: return emptyList()
        // Mode 03 has count byte in some implementations; keep robust by parsing all pairs.
        val bytes = payload.toMutableList()
        if (mode == 0x03 && bytes.isNotEmpty() && bytes.size % 2 == 1) bytes.removeAt(0)
        val dtcs = mutableListOf<DiagnosticTroubleCode>()
        for (i in bytes.indices step 2) {
            val a = bytes.getOrNull(i) ?: break
            val b = bytes.getOrNull(i + 1) ?: break
            if (a == 0 && b == 0) continue
            val code = decodeDtc(a, b) ?: continue
            dtcs += DiagnosticTroubleCode(code = code, type = type)
        }
        return dtcs
    }

    suspend fun clearDtcs(): Boolean = elm.execute { session ->
        val resp = send(session, "04", 5000)
        if (ObdResponseParser.isNoData(resp)) return@execute false
        // Mode 04 positive response is 44
        ObdResponseParser.hasPositiveResponse(resp, 0x04) || ElmResponseParser.isOk(resp)
    }

    suspend fun readFreezeFrame(): FreezeFrameSnapshot? = elm.execute { session ->
        // Mode 02 PID 02 -> the DTC that triggered the stored freeze frame.
        val dtcResp = send(session, "020200", 5000)
        if (ObdResponseParser.isNoData(dtcResp) || ObdResponseParser.isError(dtcResp)) return@execute null
        // Mode 02 responses are: 42 <PID> <frame number> <data...>. Drop the
        // frame byte so the remaining bytes are the actual PID payload.
        val rawDtc = ObdResponseParser.extractPayload(dtcResp, 0x02, 0x02).orEmpty()
        val dtcData = if (rawDtc.size >= 3) rawDtc.drop(1) else rawDtc
        val dtc = dtcData.takeIf { it.size >= 2 }?.let { decodeDtc(it[0], it[1]) }

        // Read the standard freeze-frame PIDs for frame 00 (Mode 02 mirrors Mode 01).
        val values = mutableListOf<LivePidValue>()
        for (pidHex in freezeFramePids) {
            val resp = send(session, "02${pidHex}00", 2500)
            if (ObdResponseParser.isNoData(resp) || ObdResponseParser.isError(resp)) continue
            val payload = ObdResponseParser.extractPayload(resp, 0x02, pidHex.toInt(16)) ?: continue
            // Mode 02: first payload byte is the freeze-frame number.
            val data = if (payload.size >= 2) payload.drop(1) else payload
            values += LivePidValue(
                pid = pidHex,
                label = ObdPidFormulas.label(pidHex),
                value = ObdPidFormulas.decode(pidHex, data),
                unit = ObdPidFormulas.unit(pidHex),
                rawHex = data.joinToString(" ") { it.toString(16).uppercase().padStart(2, '0') },
            )
            delay(40)
        }

        if (dtc == null && values.isEmpty()) null else FreezeFrameSnapshot(dtc = dtc, values = values)
    }

    suspend fun readLivePids(pids: List<String> = defaultLivePids): List<LivePidValue> = elm.execute { session ->
        val out = mutableListOf<LivePidValue>()
        for (pid in pids) {
            val normalized = pid.uppercase().padStart(2, '0')
            val resp = send(session, "01$normalized", 2500)
            if (ObdResponseParser.isNoData(resp) || ObdResponseParser.isError(resp)) {
                out += LivePidValue(pid = normalized, label = ObdPidFormulas.label(normalized), unit = ObdPidFormulas.unit(normalized))
                continue
            }
            val payload = ObdResponseParser.extractPayload(resp, 0x01, normalized.toInt(16))
            val value = payload?.let { ObdPidFormulas.decode(normalized, it) }
            out += LivePidValue(
                pid = normalized,
                label = ObdPidFormulas.label(normalized),
                value = value,
                unit = ObdPidFormulas.unit(normalized),
                rawHex = payload?.joinToString(" ") { it.toString(16).uppercase().padStart(2, '0') },
            )
            delay(40) // small pacing for adapter stability
        }
        out
    }

    suspend fun readReadinessAndDistance(): Pair<Map<String, String>, Int?> = elm.execute { session ->
        val readiness = mutableMapOf<String, String>()
        val pid01 = send(session, "0101", 3000)
        val p01 = ObdResponseParser.extractPayload(pid01, 0x01, 0x01)
        if (p01 != null && p01.size >= 4) {
            readiness["MIL"] = if ((p01[0] and 0x80) != 0) "ON" else "OFF"
            readiness["DTC_COUNT"] = (p01[0] and 0x7F).toString()
            readiness["B"] = p01[1].toString(16).uppercase().padStart(2, '0')
            readiness["C"] = p01[2].toString(16).uppercase().padStart(2, '0')
            readiness["D"] = p01[3].toString(16).uppercase().padStart(2, '0')
        }
        val pid31 = send(session, "0131", 3000)
        val p31 = ObdResponseParser.extractPayload(pid31, 0x01, 0x31)
        val distance = p31?.takeIf { it.size >= 2 }?.let { (it[0] * 256) + it[1] }
        readiness to distance
    }

    private suspend fun send(session: Elm327Session, cmd: String, timeoutMs: Long): String {
        val resp = session.sendCommand(cmd, timeoutMs)
        if (resp.isBlank()) throw IOException("empty_response:$cmd")
        return resp
    }

    private fun decodeDtc(a: Int, b: Int): String? {
        if (a == 0 && b == 0) return null
        val sys = when ((a shr 6) and 0x03) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            3 -> 'U'
            else -> 'P'
        }
        val d2 = (a shr 4) and 0x03
        val d3 = a and 0x0F
        val d4 = (b shr 4) and 0x0F
        val d5 = b and 0x0F
        return "%c%d%X%X%X".format(sys, d2, d3, d4, d5)
    }
}
