package com.autopulse.obd.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.autopulse.obd.ai.AiProviderConfig
import com.autopulse.obd.ai.AiProviderPresets
import com.autopulse.obd.ai.AiTestResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecureSettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "autopulse_secure_settings",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun getApiKey(providerId: String): String = prefs.getString(apiKeyKey(providerId), "") ?: ""
    fun setApiKey(providerId: String, value: String) { prefs.edit().putString(apiKeyKey(providerId), value.trim()).apply() }
    fun hasApiKey(providerId: String): Boolean = getApiKey(providerId).isNotBlank()

    fun getSelectedProviderId(defaultId: String): String = prefs.getString(KEY_SELECTED_PROVIDER, defaultId) ?: defaultId
    fun setSelectedProviderId(id: String) { prefs.edit().putString(KEY_SELECTED_PROVIDER, id).apply() }

    fun getRemoteConfigUrl(): String = prefs.getString(KEY_REMOTE_CONFIG_URL, "") ?: ""
    fun setRemoteConfigUrl(url: String) { prefs.edit().putString(KEY_REMOTE_CONFIG_URL, url.trim()).apply() }

    fun isCacheEnabled(): Boolean = prefs.getBoolean(KEY_CACHE_ENABLED, true)
    fun setCacheEnabled(enabled: Boolean) { prefs.edit().putBoolean(KEY_CACHE_ENABLED, enabled).apply() }

    fun getLanguageTag(): String = prefs.getString(KEY_LANGUAGE_TAG, "ar") ?: "ar"
    fun setLanguageTag(tag: String) { prefs.edit().putString(KEY_LANGUAGE_TAG, tag).apply() }

    fun getProviders(): List<AiProviderConfig> {
        val raw = prefs.getString(KEY_PROVIDERS_JSON, null) ?: return AiProviderPresets.defaults()
        return runCatching { json.decodeFromString<List<AiProviderConfig>>(raw) }
            .getOrElse { AiProviderPresets.defaults() }
            .ifEmpty { AiProviderPresets.defaults() }
    }

    fun saveProviders(providers: List<AiProviderConfig>) {
        prefs.edit().putString(KEY_PROVIDERS_JSON, json.encodeToString(providers)).apply()
    }

    fun upsertProvider(provider: AiProviderConfig) {
        val current = getProviders().toMutableList()
        val idx = current.indexOfFirst { it.id == provider.id }
        if (idx >= 0) current[idx] = provider else current.add(provider)
        saveProviders(current)
    }

    fun deleteProvider(providerId: String) {
        val remaining = getProviders().filterNot { it.id == providerId }
        saveProviders(if (remaining.isEmpty()) AiProviderPresets.defaults() else remaining)
        if (getSelectedProviderId("") == providerId) {
            setSelectedProviderId(remaining.firstOrNull()?.id ?: AiProviderPresets.defaults().first().id)
        }
    }

    fun getLastTestResult(): AiTestResult? {
        val raw = prefs.getString(KEY_LAST_TEST_JSON, null) ?: return null
        return runCatching { json.decodeFromString(AiTestResult.serializer(), raw) }.getOrNull()
    }

    fun setLastTestResult(result: AiTestResult) {
        prefs.edit().putString(KEY_LAST_TEST_JSON, json.encodeToString(AiTestResult.serializer(), result)).apply()
    }

    private fun apiKeyKey(providerId: String) = "api_key_$providerId"

    companion object {
        private const val KEY_SELECTED_PROVIDER = "selected_provider"
        private const val KEY_REMOTE_CONFIG_URL = "remote_config_url"
        private const val KEY_CACHE_ENABLED = "cache_enabled"
        private const val KEY_LANGUAGE_TAG = "language_tag"
        private const val KEY_PROVIDERS_JSON = "ai_providers_json"
        private const val KEY_LAST_TEST_JSON = "ai_last_test_json"
    }
}
