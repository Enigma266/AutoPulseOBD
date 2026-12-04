package com.autopulse.obd.obd.protocol

import com.autopulse.obd.bluetooth.protocol.ElmResponseParser

object ObdResponseParser {
    fun lines(raw: String): List<String> = ElmResponseParser.normalize(raw)
        .lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    fun isNoData(raw: String): Boolean = lines(raw).any { it.equals("NO DATA", ignoreCase = true) }
    fun isError(raw: String): Boolean = ElmResponseParser.isError(raw)

    fun dataLines(raw: String): List<String> = lines(raw).filter { line ->
        val up = line.uppercase()
        !up.startsWith("SEARCHING") &&
            up != "OK" &&
            up != "NO DATA" &&
            up != "?" &&
            !up.startsWith("UNABLE") &&
            !up.startsWith("BUS INIT") &&
            !up.startsWith("STOPPED") &&
            !up.startsWith("CAN ERROR") &&
            !up.contains("ELM327")
    }

    /**
     * Converts one ELM327 response line into bytes.
     *
     * The ELM session is initialized with ATS0 (spaces off) and ATH0 (headers
     * off), so a response may look like "410C1AF8" or, for multi-frame replies,
     * "0:490201...". A leading frame index ("0:", "1:", ...) is stripped and any
     * non-hex characters are ignored; odd-length fragments (such as the standalone
     * byte-count line "014") are dropped to preserve byte alignment.
     */
    private fun lineHexBytes(line: String): List<Int> {
        var s = line.trim().replace(Regex("^\\d+\\s*:"), "")
        s = s.replace(Regex("[^0-9A-Fa-f]"), "")
        if (s.isEmpty() || s.length % 2 != 0) return emptyList()
        return s.chunked(2).map { it.toInt(16) }
    }

    /** Returns byte tokens (hex pairs) from all data lines, joined, ignoring framing artifacts. */
    fun bytes(raw: String): List<Int> = dataLines(raw).flatMap { lineHexBytes(it) }

    fun bytesByLine(raw: String): List<List<Int>> =
        dataLines(raw).map { lineHexBytes(it) }.filter { it.isNotEmpty() }

    fun hasPositiveResponse(raw: String, mode: Int): Boolean {
        val expected = (mode + 0x40) and 0xFF
        return bytesByLine(raw).any { it.firstOrNull() == expected } || bytes(raw).firstOrNull() == expected
    }

    fun extractPayload(raw: String, mode: Int, pid: Int? = null): List<Int>? {
        val expectedMode = (mode + 0x40) and 0xFF
        if (pid == null) {
            // Mode-only responses (e.g. Mode 03 DTCs) may span multiple ISO-TP
            // frames; use the flattened stream so all frames are included.
            val flat = bytes(raw)
            val idx = flat.indexOf(expectedMode)
            return if (idx >= 0 && flat.size > idx + 1) flat.drop(idx + 1) else null
        }
        for (lineBytes in bytesByLine(raw)) {
            if (lineBytes.isEmpty()) continue
            if (lineBytes[0] != expectedMode) continue
            if (lineBytes.getOrNull(1) == pid) return lineBytes.drop(2)
        }
        // Fallback: flattened stream.
        val flat = bytes(raw)
        val idx = flat.indexOf(expectedMode)
        if (idx >= 0 && flat.getOrNull(idx + 1) == pid) return flat.drop(idx + 2)
        return null
    }

    fun extractAllPidPayloads(raw: String, mode: Int): List<Pair<Int, List<Int>>> {
        val expectedMode = (mode + 0x40) and 0xFF
        val out = mutableListOf<Pair<Int, List<Int>>>()
        for (line in bytesByLine(raw)) {
            if (line.size >= 3 && line[0] == expectedMode) {
                out += line[1] to line.drop(2)
            }
        }
        return out
    }
}
