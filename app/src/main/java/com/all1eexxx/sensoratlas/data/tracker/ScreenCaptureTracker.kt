package com.all1eexxx.sensoratlas.data.tracker

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ScreenCaptureTracker {
    private val _screenshotsCount = MutableStateFlow(0)
    val screenshotsCount: StateFlow<Int> = _screenshotsCount.asStateFlow()

    private val _isScreenRecording = MutableStateFlow(false)
    val isScreenRecording: StateFlow<Boolean> = _isScreenRecording.asStateFlow()

    fun onScreenshotCaptured() {
        _screenshotsCount.update { it + 1 }
    }

    fun onRecordingStateChanged(isRecording: Boolean) {
        _isScreenRecording.value = isRecording
    }
}
