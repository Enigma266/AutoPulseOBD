package com.autopulse.obd.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autopulse.obd.bluetooth.ConnectionUiState
import com.autopulse.obd.bluetooth.Elm327Manager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ConnectionViewModel @Inject constructor(
    private val elm327Manager: Elm327Manager,
) : ViewModel() {

    val uiState: StateFlow<ConnectionUiState> = elm327Manager.uiState

    fun refresh() = elm327Manager.refresh()
    fun loadBondedDevices() = elm327Manager.loadBondedDevices()
    fun selectDevice(address: String) = elm327Manager.selectDevice(address)

    fun connect(address: String) {
        viewModelScope.launch { elm327Manager.connect(address) }
    }

    fun disconnect() {
        viewModelScope.launch { elm327Manager.disconnect() }
    }
}
