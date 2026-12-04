package com.autopulse.obd.ai

import com.autopulse.obd.ai.provider.GeminiProvider
import com.autopulse.obd.ai.provider.OpenAiCompatibleProvider
import com.autopulse.obd.data.cache.AiDiagnosisCache
import com.autopulse.obd.data.remote.RemoteConfigRepository
import com.autopulse.obd.data.settings.SecureSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiDiagnosisService @Inject constructor(
    private val settings: SecureSettingsStore,
    private val remoteConfigRepository: RemoteConfigRepository,
    private val cache: AiDiagnosisCache,
    private val openAi: OpenAiCompatibleProvider,
    private val gemini: GeminiProvider,
) {
    suspend fun getRemoteConfig(): RemoteConfig = remoteConfigRepository.load(settings.getRemoteConfigUrl().ifBlank { null })

    suspend fun analyze(payload: DiagnosisRequestPayload, forceRefresh: Boolean = false): DiagnosisResult = withContext(Dispatchers.IO) {
        val config = getRemoteConfig()
        val providers = config.aiProviders.ifEmpty { RemoteConfig().aiProviders }
        val selectedId = settings.getSelectedProviderId(providers.firstOrNull()?.id.orEmpty())
        val provider = providers.firstOrNull { it.id == selectedId } ?: providers.firstOrNull()
            ?: error("no_ai_provider")
        val apiKey = settings.getApiKey(provider.id)
        if (apiKey.isBlank()) error("missing_api_key")

        val cacheEnabled = settings.isCacheEnabled() && config.rules.cacheCommonDtcs
        val cacheable = isCacheable(payload)
        if (!forceRefresh && cacheEnabled && cacheable) {
            cache.get(payload)?.let { return@withContext DiagnosisResult(it, fromCache = true, provider = provider) }
        }

        val language = responseLanguage()
        val analysis = when (provider.type) {
            AiProviderType.OPENAI_COMPATIBLE -> openAi.analyze(provider, apiKey, payload, config, language)
            AiProviderType.GEMINI -> gemini.analyze(provider, apiKey, payload, config, language)
        }
        if (cacheEnabled && cacheable) cache.put(payload, analysis)
        DiagnosisResult(analysis, fromCache = false, provider = provider)
    }

    fun isCacheable(payload: DiagnosisRequestPayload): Boolean {
        // Cache only common/static cases; avoid caching when live/freeze/snapshots/user notes/special modes present.
        return payload.liveData.isEmpty() && payload.freezeFrame == null &&
            payload.beforeSnapshotId == null && payload.afterSnapshotId == null &&
            payload.beforeSnapshot == null && payload.afterSnapshot == null &&
            payload.inspectionMode.isNullOrBlank() && payload.userNotes.isNullOrBlank()
    }

    private fun responseLanguage(): String = when (Locale.getDefault().language.lowercase()) {
        "fr" -> "French"
        "en" -> "English"
        else -> "Arabic"
    }
}

data class DiagnosisResult(
    val analysis: DiagnosisAnalysis,
    val fromCache: Boolean,
    val provider: AiProviderConfig,
)
