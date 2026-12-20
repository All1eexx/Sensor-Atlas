package com.all1eexxx.sensoratlas.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class SensorHardwareSpec(
    val chipName: String,
    val vendor: String,
    val version: Int,
    val powerMa: Float,
    val maxRange: Float,
    val resolution: Float,
    val maxFreqHz: Int,
    val isWakeUp: Boolean,
    val fifoMaxEvents: Int,
    val reportingMode: Int,
    val stringType: String = "-",
    val minDelayUs: Int = 0,
    val maxDelayUs: Int = 0,
    val directChannelInfo: String = "-",
)
