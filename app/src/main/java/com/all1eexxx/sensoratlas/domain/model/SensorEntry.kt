package com.all1eexxx.sensoratlas.domain.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable

@Immutable
data class SensorEntry(
    val id: String,
    val order: Int,
    val category: SensorCategory,
    @param:StringRes val nameRes: Int,
    val customName: String? = null,
    val value: String,
    val isSupported: Boolean,
    @param:StringRes val actionLabelRes: Int? = null,
    val hardwareSpec: SensorHardwareSpec? = null,
    val axes: List<Float>? = null,
)
