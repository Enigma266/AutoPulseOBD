package com.autopulse.obd.bluetooth.protocol

object ElmResponseParser {
    private val promptRegex = Regex(">")
    private val whitespaceRegex = Regex("\\s+")

    fun normalize(raw: String): String = raw
        .replace("\r", "\n")
        .replace(promptRegex, "")
        .lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n")

    fun isOk(raw: String): Boolean = normalize(raw)
        .lineSequence()
        .any { it.equals("OK", ignoreCase = true) }

    fun isError(raw: String): Boolean {
        val n = normalize(raw).uppercase()
        return n.contains("?") ||
            n.contains("UNABLE TO CONNECT") ||
            n.contains("BUS INIT") && n.contains("ERROR") ||
            n.contains("NO DATA") ||
            n.contains("BUFFER FULL") ||
            n.contains("CAN ERROR") ||
            n.contains("STOPPED") ||
            n.contains("ERROR")
    }

    fun firstDataLine(raw: String): String? = normalize(raw)
        .lineSequence()
        .map { it.trim() }
        .firstOrNull { line ->
            line.isNotEmpty() &&
                !line.equals("OK", ignoreCase = true) &&
                !line.equals("ELM327", ignoreCase = true) &&
                !line.startsWith("SEARCHING", ignoreCase = true) &&
                !line.startsWith("AT", ignoreCase = true)
        }

    fun cleanInline(raw: String): String = normalize(raw).replace(whitespaceRegex, " ").trim()
}
