package com.all1eexxx.sensoratlas.data.tracker

import android.location.GnssStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SatellitePoint(
    val azimuthDeg: Float,
    val elevationDeg: Float,
    val cn0DbHz: Float,
    val usedInFix: Boolean,
)

object GnssSkyplotStore {
    private val _satellites = MutableStateFlow<List<SatellitePoint>>(emptyList())
    val satellites: StateFlow<List<SatellitePoint>> = _satellites.asStateFlow()

    fun updateFromStatus(status: GnssStatus) {
        val list = ArrayList<SatellitePoint>(status.satelliteCount)
        for (i in 0 until status.satelliteCount) {
            list.add(
                SatellitePoint(
                    azimuthDeg = status.getAzimuthDegrees(i),
                    elevationDeg = status.getElevationDegrees(i),
                    cn0DbHz = status.getCn0DbHz(i),
                    usedInFix = status.usedInFix(i),
                ),
            )
        }
        _satellites.value = list
    }
}
