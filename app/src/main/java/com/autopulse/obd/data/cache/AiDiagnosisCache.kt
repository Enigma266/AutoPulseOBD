package com.autopulse.obd.data.cache

import android.content.Context
import com.autopulse.obd.ai.DiagnosisAnalysis
import com.autopulse.obd.ai.DiagnosisRequestPayload
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiDiagnosisCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val file: File get() = File(context.filesDir, "ai_diagnosis_cache.json")
    private val maxEntries = 50

    @Synchronized
    fun get(payload: DiagnosisRequestPayload): DiagnosisAnalysis? {
        val map = readAll()
        return map[hash(payload)]?.analysis
    }

    @Synchronized
    fun put(payload: DiagnosisRequestPayload, analysis: DiagnosisAnalysis) {
        val map = readAll().toMutableMap()
        map[hash(payload)] = CacheEntry(System.currentTimeMillis(), analysis)
        val trimmed = map.entries.sortedByDescending { it.value.ts }.take(maxEntries).associate { it.key to it.value }
        runCatching { file.writeText(json.encodeToString(trimmed)) }
    }

    @Synchronized
    fun clear() { runCatching { if (file.exists()) file.delete() } }

    fun hash(payload: DiagnosisRequestPayload): String {
        // Cache key: vehicle identity + DTCs + readiness/distance. Live/freeze excluded by caller when appropriate.
        val key = buildString {
            append(payload.vehicle.vin ?: "")
            append('|'); append(payload.vehicle.make ?: ""); append('|'); append(payload.vehicle.model ?: ""); append('|'); append(payload.vehicle.year ?: "")
            append('|'); append(payload.dtcs.sortedBy { it.code + it.type.name }.joinToString(",") { it.type.name + ":" + it.code })
            append('|'); append(payload.readiness.toSortedMap().entries.joinToString(",") { "${it.key}=${it.value}" })
            append('|'); append(payload.distanceSinceClearKm ?: "")
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun readAll(): Map<String, CacheEntry> {
        if (!file.exists()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, CacheEntry>>(file.readText()) }.getOrElse { emptyMap() }
    }

    @Serializable
    private data class CacheEntry(val ts: Long, val analysis: DiagnosisAnalysis)
}
