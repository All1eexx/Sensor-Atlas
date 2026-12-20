package com.all1eexxx.sensoratlas.data.collector

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import kotlin.math.sqrt

internal fun findCustomSensor(
    allSensors: List<Sensor>,
    keywords: List<String>,
): Sensor? =
    allSensors.firstOrNull { s ->
        keywords.any { kw ->
            s.name.contains(kw, ignoreCase = true) || s.stringType.contains(kw, ignoreCase = true)
        }
    }

internal fun formatCustomSensor(
    s: Sensor?,
    map: Map<String, FloatArray>,
    waitingStr: String,
    unit: String = "",
    count: Int = 1,
): String {
    if (s == null) return "-"
    val v = map["${s.type}_${s.name}"] ?: return waitingStr
    val text = v.take(count).joinToString(" | ") { "%.2f".format(it) }
    return if (unit.isNotEmpty()) "$text $unit" else text
}

internal fun buildBaroAndMagEntries(
    context: Context,
    manager: SensorManager,
    map: Map<String, FloatArray>,
    waitingStr: String,
): List<SensorEntry> {
    val baro = manager.getDefaultSensor(Sensor.TYPE_PRESSURE)
    val baroVal = baro?.let { map["${it.type}_${it.name}"]?.firstOrNull() }
    val sealText =
        when {
            baro == null -> "-"
            baroVal != null -> "OK (${"%.1f".format(baroVal)} hPa)"
            else -> waitingStr
        }
    val altText =
        when {
            baro == null -> {
                "-"
            }

            baroVal != null -> {
                "${
                    "%.1f".format(
                        SensorManager.getAltitude(
                            SensorManager.PRESSURE_STANDARD_ATMOSPHERE,
                            baroVal,
                        ),
                    )
                } m"
            }

            else -> {
                waitingStr
            }
        }
    val magSensor = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    val magArr = magSensor?.let { map["${it.type}_${it.name}"]?.toList() }
    val magTotalText =
        when {
            magSensor == null -> "-"
            magArr == null || magArr.size < 3 -> waitingStr
            else -> "${"%.2f".format(sqrt(magArr[0] * magArr[0] + magArr[1] * magArr[1] + magArr[2] * magArr[2]))} µT"
        }
    val metalText =
        when {
            magSensor == null -> {
                "-"
            }

            magArr == null || magArr.size < 3 -> {
                waitingStr
            }

            else -> {
                val totalUt = sqrt(magArr[0] * magArr[0] + magArr[1] * magArr[1] + magArr[2] * magArr[2])
                if (totalUt > 80f) {
                    context.getString(R.string.metal_alert_on, totalUt)
                } else {
                    context.getString(R.string.metal_normal, totalUt)
                }
            }
        }

    return listOf(
        SensorEntry(
            "env_alt",
            72,
            SensorCategory.ENVIRONMENT,
            R.string.s_env_alt,
            value = altText,
            isSupported = baro != null,
            hardwareSpec = baro?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "env_seal",
            78,
            SensorCategory.ENVIRONMENT,
            R.string.s_env_seal,
            value = sealText,
            isSupported = baro != null,
            hardwareSpec = baro?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "env_mag_total",
            73,
            SensorCategory.ENVIRONMENT,
            R.string.s_env_mag_total,
            value = magTotalText,
            isSupported = magSensor != null,
            hardwareSpec = magSensor?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "env_metal",
            74,
            SensorCategory.ENVIRONMENT,
            R.string.s_env_metal,
            value = metalText,
            isSupported = magSensor != null,
            hardwareSpec = magSensor?.toVendorHardwareSpec(),
        ),
    )
}

internal fun buildBiometricEntries(
    context: Context,
    manager: SensorManager,
    allSensors: List<Sensor>,
    map: Map<String, FloatArray>,
): List<SensorEntry> {
    val waitingStr = context.getString(R.string.val_waiting)
    val spo2 = findCustomSensor(allSensors, listOf("spo2", "oximeter", "oxygen"))
    val ecg = findCustomSensor(allSensors, listOf("ecg", "ekg"))
    val skinTemp = findCustomSensor(allSensors, listOf("skin_temp", "wrist_temp"))
    val bodyTemp = findCustomSensor(allSensors, listOf("body_temp"))
    val bia = findCustomSensor(allSensors, listOf("bia", "impedance"))
    val eda = findCustomSensor(allSensors, listOf("eda", "ceda", "electrodermal"))

    fun fmtStd(
        type: Int,
        unit: String,
    ): String {
        val s = manager.getDefaultSensor(type) ?: return "-"
        val v = map["${s.type}_${s.name}"] ?: return waitingStr
        val text = v.take(1).joinToString(" | ") { "%.2f".format(it) }
        return if (unit.isNotEmpty()) "$text $unit" else text
    }

    return listOf(
        SensorEntry(
            "bio_heart",
            90,
            SensorCategory.BIOMETRICS,
            R.string.s_bio_heart,
            value = fmtStd(Sensor.TYPE_HEART_RATE, "bpm"),
            isSupported = manager.getDefaultSensor(Sensor.TYPE_HEART_RATE) != null,
            hardwareSpec = manager.getDefaultSensor(Sensor.TYPE_HEART_RATE)?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "bio_offbody",
            91,
            SensorCategory.BIOMETRICS,
            R.string.s_bio_offbody,
            value = fmtStd(Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT, ""),
            isSupported = manager.getDefaultSensor(Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT) != null,
            hardwareSpec = manager.getDefaultSensor(Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT)?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "bio_spo2",
            92,
            SensorCategory.BIOMETRICS,
            R.string.s_bio_spo2,
            value = formatCustomSensor(spo2, map, waitingStr, "%"),
            isSupported = spo2 != null,
            hardwareSpec = spo2?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "bio_ecg",
            93,
            SensorCategory.BIOMETRICS,
            R.string.s_bio_ecg,
            value = formatCustomSensor(ecg, map, waitingStr, "µV"),
            isSupported = ecg != null,
            hardwareSpec = ecg?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "bio_skin",
            94,
            SensorCategory.BIOMETRICS,
            R.string.s_bio_skin,
            value = formatCustomSensor(skinTemp, map, waitingStr, "°C"),
            isSupported = skinTemp != null,
            hardwareSpec = skinTemp?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "bio_body",
            95,
            SensorCategory.BIOMETRICS,
            R.string.s_bio_body,
            value = formatCustomSensor(bodyTemp, map, waitingStr, "°C"),
            isSupported = bodyTemp != null,
            hardwareSpec = bodyTemp?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "bio_bia",
            96,
            SensorCategory.BIOMETRICS,
            R.string.s_bio_bia,
            value = formatCustomSensor(bia, map, waitingStr, "Ω"),
            isSupported = bia != null,
            hardwareSpec = bia?.toVendorHardwareSpec(),
        ),
        SensorEntry(
            "bio_eda",
            97,
            SensorCategory.BIOMETRICS,
            R.string.s_bio_eda,
            value = formatCustomSensor(eda, map, waitingStr, "µS"),
            isSupported = eda != null,
            hardwareSpec = eda?.toVendorHardwareSpec(),
        ),
    )
}
