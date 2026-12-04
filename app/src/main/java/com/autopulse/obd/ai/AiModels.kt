package com.autopulse.obd.ai

import com.autopulse.obd.obd.DiagnosticTroubleCode
import com.autopulse.obd.obd.FreezeFrameSnapshot
import com.autopulse.obd.obd.LivePidValue
import com.autopulse.obd.obd.VehicleProfile
import kotlinx.serialization.Serializable

enum class AiProviderType { OPENAI_COMPATIBLE, GEMINI }

@Serializable
data class AiProviderConfig(
    val id: String,
    val type: AiProviderType,
    val displayName: String,
    val endpoint: String,
    val model: String,
    val enabled: Boolean = true,
    val isCustom: Boolean = false,
    val note: String? = null,
)

@Serializable
data class DiagnosisRequestPayload(
    val vehicle: VehicleProfile,
    val dtcs: List<DiagnosticTroubleCode> = emptyList(),
    val freezeFrame: FreezeFrameSnapshot? = null,
    val liveData: List<LivePidValue> = emptyList(),
    val readiness: Map<String, String> = emptyMap(),
    val distanceSinceClearKm: Int? = null,
    val beforeSnapshotId: String? = null,
    val afterSnapshotId: String? = null,
    val beforeSnapshot: DiagnosticSnapshotPayload? = null,
    val afterSnapshot: DiagnosticSnapshotPayload? = null,
    val inspectionMode: String? = null, // pre_purchase, anomaly, comparison, guided
    val userNotes: String? = null,
)

@Serializable
data class DiagnosticSnapshotPayload(
    val id: String,
    val label: String,
    val createdAtMs: Long,
    val vehicle: VehicleProfile,
    val dtcs: List<DiagnosticTroubleCode> = emptyList(),
    val freezeFrame: FreezeFrameSnapshot? = null,
    val liveData: List<LivePidValue> = emptyList(),
    val readiness: Map<String, String> = emptyMap(),
    val distanceSinceClearKm: Int? = null,
)

@Serializable
data class DiagnosisAnalysis(
    val summary: String,
    val probableCauses: List<String> = emptyList(),
    val expectedSymptoms: List<String> = emptyList(),
    val verificationSteps: List<String> = emptyList(),
    val severity: String = "unknown",
    val drivingRecommendation: String = "unknown",
    val confidence: String = "low",
    val uncertainty: String? = null,
)

@Serializable
data class AiTestResult(
    val ok: Boolean,
    val providerId: String = "",
    val providerName: String = "",
    val endpoint: String = "",
    val model: String = "",
    val httpCode: Int? = null,
    val latencyMs: Long? = null,
    val message: String? = null,
    val testedAtMs: Long = System.currentTimeMillis(),
)

object AiProviderPresets {
    fun defaults(): List<AiProviderConfig> = listOf(
        AiProviderConfig(
            id = "gemini",
            type = AiProviderType.GEMINI,
            displayName = "Gemini (Google AI Studio)",
            endpoint = "https://generativelanguage.googleapis.com",
            model = "gemini-1.5-flash",
            note = "Free tier available with API key from Google AI Studio",
        ),
        AiProviderConfig(
            id = "groq",
            type = AiProviderType.OPENAI_COMPATIBLE,
            displayName = "Groq (OpenAI-compatible)",
            endpoint = "https://api.groq.com/openai/v1/chat/completions",
            model = "llama-3.1-8b-instant",
            note = "Free tier available; use Groq API key",
        ),
        AiProviderConfig(
            id = "openrouter",
            type = AiProviderType.OPENAI_COMPATIBLE,
            displayName = "OpenRouter (OpenAI-compatible)",
            endpoint = "https://openrouter.ai/api/v1/chat/completions",
            model = "meta-llama/llama-3.1-8b-instruct:free",
            note = "Some free models available; model availability may change",
        ),
        AiProviderConfig(
            id = "openai",
            type = AiProviderType.OPENAI_COMPATIBLE,
            displayName = "OpenAI (Chat Completions)",
            endpoint = "https://api.openai.com/v1/chat/completions",
            model = "gpt-4o-mini",
            note = "Use your OpenAI API key",
        ),
        AiProviderConfig(
            id = "ollama-local",
            type = AiProviderType.OPENAI_COMPATIBLE,
            displayName = "Ollama / Local (OpenAI-compatible)",
            endpoint = "http://127.0.0.1:11434/v1/chat/completions",
            model = "llama3.1",
            note = "For local/self-hosted OpenAI-compatible server; key may be optional",
        ),
        AiProviderConfig(
            id = "custom-openai",
            type = AiProviderType.OPENAI_COMPATIBLE,
            displayName = "Custom OpenAI-compatible",
            endpoint = "https://example.com/v1/chat/completions",
            model = "your-model-id",
            isCustom = true,
            note = "Any OpenAI-compatible Chat Completions endpoint",
        ),
        AiProviderConfig(
            id = "custom-gemini",
            type = AiProviderType.GEMINI,
            displayName = "Custom Gemini",
            endpoint = "https://generativelanguage.googleapis.com",
            model = "gemini-1.5-flash",
            isCustom = true,
            note = "Gemini generateContent endpoint/model",
        ),
    )
}
