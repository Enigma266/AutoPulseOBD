package com.autopulse.obd.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autopulse.obd.ai.AiProviderConfig
import com.autopulse.obd.ai.RemoteConfig
import com.autopulse.obd.data.cache.AiDiagnosisCache
import com.autopulse.obd.data.remote.RemoteConfigRepository
import com.autopulse.obd.data.settings.SecureSettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val isBusy: Boolean = false,
    val status: String? = null,
    val remoteConfigUrl: String = "",
    val config: RemoteConfig = RemoteConfig(),
    val selectedProviderId: String = "",
    val apiKeyInput: String = "",
    val cacheEnabled: Boolean = true,
    val languageTag: String = "ar",
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SecureSettingsStore,
    private val remote: RemoteConfigRepository,
    private val cache: AiDiagnosisCache,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, status = "loading_config") }
            val url = store.getRemoteConfigUrl()
            val cfg = remote.load(url.ifBlank { null })
            val providers = cfg.aiProviders
            val selected = store.getSelectedProviderId(providers.firstOrNull()?.id.orEmpty()).ifBlank { providers.firstOrNull()?.id.orEmpty() }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    status = null,
                    remoteConfigUrl = url,
                    config = cfg,
                    selectedProviderId = selected,
                    apiKeyInput = store.getApiKey(selected),
                    cacheEnabled = store.isCacheEnabled(),
                    languageTag = store.getLanguageTag(),
                )
            }
        }
    }

    fun setRemoteConfigUrl(v: String) { _uiState.update { it.copy(remoteConfigUrl = v) } }
    fun setApiKeyInput(v: String) { _uiState.update { it.copy(apiKeyInput = v) } }

    fun selectProvider(id: String) {
        store.setSelectedProviderId(id)
        _uiState.update { it.copy(selectedProviderId = id, apiKeyInput = store.getApiKey(id), status = "provider_selected") }
    }

    fun save() {
        val s = _uiState.value
        store.setRemoteConfigUrl(s.remoteConfigUrl)
        store.setCacheEnabled(s.cacheEnabled)
        if (s.selectedProviderId.isNotBlank()) {
            store.setSelectedProviderId(s.selectedProviderId)
            store.setApiKey(s.selectedProviderId, s.apiKeyInput)
        }
        _uiState.update { it.copy(status = "saved") }
        refresh()
    }

    fun setCacheEnabled(enabled: Boolean) {
        store.setCacheEnabled(enabled)
        _uiState.update { it.copy(cacheEnabled = enabled) }
    }

    fun setLanguageTag(tag: String) {
        store.setLanguageTag(tag)
        _uiState.update { it.copy(languageTag = tag, status = "language_saved") }
    }

    fun clearCache() {
        cache.clear()
        _uiState.update { it.copy(status = "cache_cleared") }
    }

    fun selectedProvider(): AiProviderConfig? = _uiState.value.config.aiProviders.firstOrNull { it.id == _uiState.value.selectedProviderId }
}

