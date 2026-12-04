package com.autopulse.obd.ai.provider

import com.autopulse.obd.ai.AiProviderConfig
import com.autopulse.obd.ai.DiagnosisAnalysis
import com.autopulse.obd.ai.DiagnosisRequestPayload
import com.autopulse.obd.ai.RemoteConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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

class GeminiProvider @Inject constructor(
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
        val endpoint = buildEndpoint(config.endpoint, config.model, apiKey)
        val prompt = buildString {
            append(systemPrompt(remoteConfig, language))
            append("\n\n")
            append(userPrompt(payload, remoteConfig))
        }
        val body = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", prompt) }) })
                })
            })
            put("generationConfig", buildJsonObject { put("temperature", 0.2) })
        }
        val req = Request.Builder()
            .url(endpoint)
            .post(json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), body).toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Gemini HTTP ${resp.code}: ${raw.take(300)}")
            parseAnalysis(extractContent(raw))
        }
    }

    private fun buildEndpoint(endpoint: String, model: String, apiKey: String): String {
        val trimmed = endpoint.trim()
        return if (trimmed.contains(":generateContent")) {
            if (trimmed.contains("key=")) trimmed else "$trimmed?key=$apiKey"
        } else {
            val base = trimmed.trimEnd('/')
            "$base/v1beta/models/$model:generateContent?key=$apiKey"
        }
    }

    private fun extractContent(raw: String): String {
        val root = json.parseToJsonElement(raw).jsonObject
        val candidates = root["candidates"] as? JsonArray ?: error("Missing candidates")
        val parts = candidates.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts") as? JsonArray
        val text = parts?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
        return text ?: error("Missing text")
    }

    internal fun systemPrompt(remoteConfig: RemoteConfig, language: String): String = buildString {
        append(remoteConfig.prompts.diagnosisSystem)
        append("\nRespond in language: ").append(language).append('.')
        append("\nReturn ONLY JSON with keys: summary, probableCauses, expectedSymptoms, verificationSteps, severity, drivingRecommendation, confidence, uncertainty.")
    }

    internal fun userPrompt(payload: DiagnosisRequestPayload, remoteConfig: RemoteConfig): String {
        val limited = payload.copy(liveData = payload.liveData.take(remoteConfig.rules.maxLivePidsPerRequest))
        return remoteConfig.prompts.diagnosisUserPrefix + "\n\n" + json.encodeToString(DiagnosisRequestPayload.serializer(), limited)
    }

    internal fun parseAnalysis(content: String): DiagnosisAnalysis {
        val cleaned = content.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return runCatching { json.decodeFromString(DiagnosisAnalysis.serializer(), cleaned) }
            .getOrElse {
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
