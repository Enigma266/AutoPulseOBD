package com.autopulse.obd.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autopulse.obd.R
import com.autopulse.obd.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.settings_header), style = MaterialTheme.typography.headlineSmall)
        state.status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_api_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.settings_api_body), style = MaterialTheme.typography.bodySmall)

                OutlinedTextField(
                    value = state.remoteConfigUrl,
                    onValueChange = vm::setRemoteConfigUrl,
                    label = { Text(stringResource(R.string.remote_config_url)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                if (state.config.aiProviders.isNotEmpty()) {
                    Text(stringResource(R.string.ai_provider), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.config.aiProviders.forEach { p ->
                            FilterChip(selected = state.selectedProviderId == p.id, onClick = { vm.selectProvider(p.id) }, label = { Text(p.displayName) })
                        }
                    }
                }

                val selected = state.config.aiProviders.firstOrNull { it.id == state.selectedProviderId }
                selected?.let {
                    Text("Endpoint: ${it.endpoint}", style = MaterialTheme.typography.bodySmall)
                    Text("Model: ${it.model}", style = MaterialTheme.typography.bodySmall)
                }

                OutlinedTextField(
                    value = state.apiKeyInput,
                    onValueChange = vm::setApiKeyInput,
                    label = { Text(stringResource(R.string.api_key)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::save) { Text(stringResource(R.string.save_settings)) }
                    OutlinedButton(onClick = vm::refresh) { Text(stringResource(R.string.refresh_devices)) }
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cache_title), style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.cache_enabled))
                    Switch(checked = state.cacheEnabled, onCheckedChange = vm::setCacheEnabled)
                }
                OutlinedButton(onClick = vm::clearCache) { Text(stringResource(R.string.clear_cache)) }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_lang_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.settings_lang_body), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LanguageChip("ar", "العربية", state.languageTag, vm::setLanguageTag)
                    LanguageChip("fr", "Français", state.languageTag, vm::setLanguageTag)
                    LanguageChip("en", "English", state.languageTag, vm::setLanguageTag)
                }
            }
        }
        Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.settings_privacy_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.settings_privacy_body), style = MaterialTheme.typography.bodyMedium)
        } }
    }
}

@Composable
private fun LanguageChip(tag: String, label: String, selectedTag: String, onSelect: (String) -> Unit) {
    androidx.compose.material3.FilterChip(
        selected = selectedTag == tag,
        onClick = {
            onSelect(tag)
            androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.forLanguageTags(tag)
            )
        },
        label = { Text(label) }
    )
}
