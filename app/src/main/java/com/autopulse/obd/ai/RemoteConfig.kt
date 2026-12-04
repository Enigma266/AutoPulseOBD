package com.autopulse.obd.ai

import kotlinx.serialization.Serializable

@Serializable
data class RemoteConfig(
    val version: Int = 1,
    val updatedAt: String? = null,
    val aiProviders: List<AiProviderConfig> = emptyList(),
    val prompts: PromptConfig = PromptConfig(),
    val rules: RuleConfig = RuleConfig(),
)

@Serializable
data class PromptConfig(
    val diagnosisSystem: String = "You are an automotive diagnostics assistant. Use only provided data. Do not invent facts. Return structured JSON analysis.",
    val diagnosisUserPrefix: String = "Analyze this OBD diagnostic payload and return the required JSON schema.",
)

@Serializable
data class RuleConfig(
    val cacheCommonDtcs: Boolean = true,
    val maxLivePidsPerRequest: Int = 12,
)
