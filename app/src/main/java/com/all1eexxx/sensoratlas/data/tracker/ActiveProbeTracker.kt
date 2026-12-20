package com.all1eexxx.sensoratlas.data.tracker

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object ActiveProbeTracker {
    private val _micEnabled = MutableStateFlow(false)
    val micEnabled: StateFlow<Boolean> = _micEnabled.asStateFlow()

    private val _locationEnabled = MutableStateFlow(false)
    val locationEnabled: StateFlow<Boolean> = _locationEnabled.asStateFlow()

    fun toggleMic() {
        _micEnabled.update { !it }
    }

    fun toggleLocation() {
        _locationEnabled.update { !it }
    }

    fun stopAll() {
        _micEnabled.value = false
        _locationEnabled.value = false
    }
}
