package com.autopulse.obd.ai.provider

import com.autopulse.obd.ai.AiProviderConfig
import com.autopulse.obd.ai.DiagnosisAnalysis
import com.autopulse.obd.ai.DiagnosisRequestPayload
import com.autopulse.obd.ai.RemoteConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject

class OpenAiCompatibleProvider @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json,
) : AiProvider {
    override suspend fun analyze(
        config: AiProviderConfig,
        apiKey: String,
        payload: DiagnosisRequestPayload,
        remoteConfig: RemoteConfig,
        language: String,
    ): DiagnosisAnalysis = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("model", config.model)
            put("temperature", 0.2)
            put("messages", buildJsonArray {
                add(buildJsonObject { put("role", "system"); put("content", systemPrompt(remoteConfig, language)) })
                add(buildJsonObject { put("role", "user"); put("content", userPrompt(payload, remoteConfig)) })
            })
        }
        val req = Request.Builder()
            .url(config.endpoint)
            .post(json.encodeToString(JsonObject.serializer(), body).toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("AI HTTP ${resp.code}: ${raw.take(300)}")
            val content = extractContent(raw)
            parseAnalysis(content)
        }
    }

    private fun extractContent(raw: String): String {
        val root = json.parseToJsonElement(raw).jsonObject
        val choices = root["choices"] as? JsonArray ?: error("Missing choices")
        val msg = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject
        return msg?.get("content")?.jsonPrimitive?.contentOrNull ?: error("Missing content")
    }

    internal fun systemPrompt(remoteConfig: RemoteConfig, language: String): String = buildString {
        append(remoteConfig.prompts.diagnosisSystem)
        append("\nRespond in language: ").append(language).append('.')
        append("\nReturn ONLY JSON with keys: summary, probableCauses, expectedSymptoms, verificationSteps, severity, drivingRecommendation, confidence, uncertainty.")
        append("\nprobableCauses/expectedSymptoms/verificationSteps must be arrays of strings.")
    }

    internal fun userPrompt(payload: DiagnosisRequestPayload, remoteConfig: RemoteConfig): String {
        val limited = payload.copy(liveData = payload.liveData.take(remoteConfig.rules.maxLivePidsPerRequest))
        return remoteConfig.prompts.diagnosisUserPrefix + "\n\n" + json.encodeToString(DiagnosisRequestPayload.serializer(), limited)
    }

    internal fun parseAnalysis(content: String): DiagnosisAnalysis {
        val cleaned = content.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return runCatching { json.decodeFromString(DiagnosisAnalysis.serializer(), cleaned) }
            .getOrElse {
                // Fallback: wrap plain text
                DiagnosisAnalysis(
                    summary = cleaned.take(1200),
                    probableCauses = emptyList(),
                    expectedSymptoms = emptyList(),
                    verificationSteps = emptyList(),
                    severity = "unknown",
                    drivingRecommendation = "unknown",
                    confidence = "low",
                    uncertainty = "Model did not return valid JSON schema."
                )
            }
    }
}
