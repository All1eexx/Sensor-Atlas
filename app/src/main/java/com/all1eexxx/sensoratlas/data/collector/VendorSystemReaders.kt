package com.all1eexxx.sensoratlas.data.collector

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorDirectChannel
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.PowerManager
import android.telephony.TelephonyManager
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorHardwareSpec

internal fun readUsbMoistureText(
    context: Context,
    moistureSensor: Sensor?,
    moistureValue: String,
    dryStr: String,
): String {
    val usbDevicesCount =
        try {
            (context.getSystemService(Context.USB_SERVICE) as? UsbManager)?.deviceList?.size ?: 0
        } catch (_: Exception) {
            0
        }
    val statusText = if (moistureSensor != null) moistureValue else dryStr
    return context.getString(R.string.val_usb_fmt, statusText, usbDevicesCount)
}

@SuppressLint("MissingPermission")
internal fun readSatelliteStatusText(context: Context): String {
    if (Build.VERSION.SDK_INT < 35) return "Android 15+"
    return try {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        if (tm?.serviceState?.isUsingNonTerrestrialNetwork == true) {
            "NTN ON"
        } else {
            context.getString(R.string.val_idle)
        }
    } catch (_: Exception) {
        context.getString(R.string.val_idle)
    }
}

internal fun readThermalStatusText(context: Context): String {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    if (Build.VERSION.SDK_INT < 29) return "Android 10+"
    val statusName =
        when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "0/6"
            PowerManager.THERMAL_STATUS_LIGHT -> "1/6"
            PowerManager.THERMAL_STATUS_MODERATE -> "2/6"
            PowerManager.THERMAL_STATUS_SEVERE -> "3/6"
            PowerManager.THERMAL_STATUS_CRITICAL -> "4/6"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "5/6"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "6/6"
            else -> "-"
        }
    val headroom =
        if (Build.VERSION.SDK_INT >= 30) {
            val h = pm.getThermalHeadroom(10)
            if (h.isNaN()) "" else " • ${(h * 100).toInt()}%"
        } else {
            ""
        }
    return "$statusName$headroom"
}

internal fun readThermalCameraStatusText(context: Context): String {
    if (Build.VERSION.SDK_INT < 28) return "-"
    return try {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val monoCount =
            cm.cameraIdList.count { id ->
                val caps =
                    cm
                        .getCameraCharacteristics(id)
                        .get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MONOCHROME) == true
            }
        if (monoCount > 0) "IR/Mono: $monoCount" else context.getString(R.string.val_none)
    } catch (_: Exception) {
        "-"
    }
}

internal fun Sensor.buildDirectChannelLabel(): String {
    val mem = isDirectChannelTypeSupported(SensorDirectChannel.TYPE_MEMORY_FILE)
    val hw = isDirectChannelTypeSupported(SensorDirectChannel.TYPE_HARDWARE_BUFFER)
    val add = isAdditionalInfoSupported
    val flags =
        listOfNotNull(
            if (mem) "SharedMem" else null,
            if (hw) "HwBuf" else null,
            if (add) "AddInfo" else null,
        )
    return if (flags.isNotEmpty()) flags.joinToString(" + ") else "None"
}

internal fun Sensor.toVendorHardwareSpec(): SensorHardwareSpec =
    SensorHardwareSpec(
        chipName = name,
        vendor = vendor.ifBlank { "-" },
        version = version,
        powerMa = power,
        maxRange = maximumRange,
        resolution = resolution,
        maxFreqHz = if (minDelay > 0) (1_000_000 / minDelay) else 0,
        isWakeUp = isWakeUpSensor,
        fifoMaxEvents = fifoMaxEventCount,
        reportingMode = reportingMode,
        stringType = stringType.ifBlank { "-" },
        minDelayUs = minDelay,
        maxDelayUs = maxDelay,
        directChannelInfo = buildDirectChannelLabel(),
    )
