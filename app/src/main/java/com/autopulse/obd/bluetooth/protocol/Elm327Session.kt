package com.autopulse.obd.bluetooth.protocol

import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException

class Elm327Session(
    private val socket: BluetoothSocket,
    private val commandTimeoutMs: Long = 3_000L,
) {
    private val input = BufferedInputStream(socket.inputStream)
    private val output = BufferedOutputStream(socket.outputStream)

    suspend fun sendCommand(command: String, timeoutMs: Long = commandTimeoutMs): String = withContext(Dispatchers.IO) {
        write(command)
        readUntilPrompt(timeoutMs)
    }

    suspend fun initialize(): ElmInitResultData = withContext(Dispatchers.IO) {
        // Wake/reset sequence; some clones need a short pause after ATZ.
        val atz = runCatching { sendCommand("ATZ", 4_000L) }.getOrDefault("")
        delay(250)

        val steps = listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")
        for (cmd in steps) {
            val resp = sendCommand(cmd)
            if (ElmResponseParser.isError(resp) && !ElmResponseParser.isOk(resp)) {
                throw IOException("ELM init failed at $cmd: ${ElmResponseParser.cleanInline(resp)}")
            }
        }

        val voltage = runCatching { sendCommand("ATRV", 2_000L) }.getOrNull()
            ?.let { ElmResponseParser.firstDataLine(it) ?: ElmResponseParser.cleanInline(it) }
            ?.takeIf { it.isNotBlank() }
        val protocol = runCatching { sendCommand("ATDP", 2_000L) }.getOrNull()
            ?.let { ElmResponseParser.firstDataLine(it) ?: ElmResponseParser.cleanInline(it) }
            ?.takeIf { it.isNotBlank() }
        val adapterId = ElmResponseParser.firstDataLine(atz)?.takeIf { it.isNotBlank() }

        ElmInitResultData(
            adapterId = adapterId,
            protocol = protocol,
            voltage = voltage,
        )
    }

    private fun write(command: String) {
        val payload = if (command.endsWith("\r")) command else "$command\r"
        output.write(payload.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private suspend fun readUntilPrompt(timeoutMs: Long): String = withTimeout(timeoutMs) {
        val buffer = ByteArrayOutputStreamCompat()
        val tmp = ByteArray(256)
        while (true) {
            val available = input.available()
            if (available > 0) {
                val n = input.read(tmp, 0, minOf(tmp.size, available))
                if (n == -1) throw IOException("ELM stream closed")
                buffer.write(tmp, n)
                val text = buffer.toString(Charsets.US_ASCII)
                if (text.contains(">")) return@withTimeout text
            } else {
                delay(30)
            }
        }
        @Suppress("UNREACHABLE_CODE")
        ""
    }

    fun close() {
        runCatching { input.close() }
        runCatching { output.close() }
        runCatching { socket.close() }
    }
}

data class ElmInitResultData(
    val adapterId: String? = null,
    val protocol: String? = null,
    val voltage: String? = null,
)

/** Small local ByteArrayOutputStream to avoid extra deps; enough for ELM text responses. */
private class ByteArrayOutputStreamCompat {
    private var buf = ByteArray(512)
    private var count = 0
    fun write(b: ByteArray, n: Int) {
        if (count + n > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, count + n))
        System.arraycopy(b, 0, buf, count, n)
        count += n
    }
    fun toString(charset: java.nio.charset.Charset): String = String(buf, 0, count, charset)
}
