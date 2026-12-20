package com.all1eexxx.sensoratlas.data.collector

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import com.all1eexxx.sensoratlas.domain.model.SensorHardwareSpec
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds

class EnvironmentAndBioCollector(
    private val context: Context,
) {
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val valuesMap = ConcurrentHashMap<String, FloatArray>()

            val listener =
                object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        valuesMap["${event.sensor.type}_${event.sensor.name}"] = event.values.clone()
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor?,
                        accuracy: Int,
                    ) = Unit
                }

            val allSensors = manager.getSensorList(Sensor.TYPE_ALL)
            val envTypes =
                listOf(
                    Sensor.TYPE_AMBIENT_TEMPERATURE,
                    Sensor.TYPE_PROXIMITY,
                    Sensor.TYPE_PRESSURE,
                    Sensor.TYPE_MAGNETIC_FIELD,
                    Sensor.TYPE_LIGHT,
                    Sensor.TYPE_RELATIVE_HUMIDITY,
                    Sensor.TYPE_HEART_RATE,
                    Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT,
                )
            envTypes
                .mapNotNull { manager.getDefaultSensor(it) }
                .forEach { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            allSensors
                .filter { it.type >= Sensor.TYPE_DEVICE_PRIVATE_BASE }
                .forEach { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }

            val job =
                launch {
                    while (isActive) {
                        trySend(buildEntries(manager, allSensors, valuesMap))
                        delay(500.milliseconds)
                    }
                }
            awaitClose {
                job.cancel()
                manager.unregisterListener(listener)
            }
        }.distinctUntilChanged()

    private fun buildEntries(
        manager: SensorManager,
        allSensors: List<Sensor>,
        map: Map<String, FloatArray>,
    ): List<SensorEntry> {
        val waitingStr = context.getString(R.string.val_waiting)

        fun fmtStd(
            type: Int,
            unit: String,
            count: Int = 1,
        ): String {
            val s = manager.getDefaultSensor(type) ?: return "-"
            val v = map["${s.type}_${s.name}"] ?: return waitingStr
            val text = v.take(count).joinToString(" | ") { "%.2f".format(it) }
            return if (unit.isNotEmpty()) "$text $unit" else text
        }

        fun specStd(type: Int): SensorHardwareSpec? = manager.getDefaultSensor(type)?.toVendorHardwareSpec()

        fun axesStd(type: Int): List<Float>? =
            manager.getDefaultSensor(type)?.let { map["${it.type}_${it.name}"]?.toList() }

        val ultra = findCustomSensor(allSensors, listOf("ultrasonic", "ultrasound"))
        val color = findCustomSensor(allSensors, listOf("color", "rgb"))
        val flicker = findCustomSensor(allSensors, listOf("flicker"))
        val ir = findCustomSensor(allSensors, listOf("infrared", "ir_"))
        val lidar = findCustomSensor(allSensors, listOf("lidar", "tof", "depth"))
        val spectro = findCustomSensor(allSensors, listOf("spectro"))
        val cct = findCustomSensor(allSensors, listOf("cct", "color_temp"))
        val hall = findCustomSensor(allSensors, listOf("hall", "flip", "cover"))
        val gas = findCustomSensor(allSensors, listOf("gas", "voc", "air_quality", "co2"))

        return buildList {
            add(
                SensorEntry(
                    "env_temp",
                    70,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_temp,
                    value = fmtStd(Sensor.TYPE_AMBIENT_TEMPERATURE, "°C"),
                    isSupported = manager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) != null,
                    hardwareSpec = specStd(Sensor.TYPE_AMBIENT_TEMPERATURE),
                ),
            )
            add(
                SensorEntry(
                    "env_prox",
                    71,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_prox,
                    value = fmtStd(Sensor.TYPE_PROXIMITY, "cm"),
                    isSupported = manager.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null,
                    hardwareSpec = specStd(Sensor.TYPE_PROXIMITY),
                ),
            )
            add(
                SensorEntry(
                    "env_press",
                    72,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_press,
                    value = fmtStd(Sensor.TYPE_PRESSURE, "hPa"),
                    isSupported = manager.getDefaultSensor(Sensor.TYPE_PRESSURE) != null,
                    hardwareSpec = specStd(Sensor.TYPE_PRESSURE),
                ),
            )
            add(
                SensorEntry(
                    "env_mag",
                    73,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_mag,
                    value = fmtStd(Sensor.TYPE_MAGNETIC_FIELD, "µT", 3),
                    isSupported = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null,
                    hardwareSpec = specStd(Sensor.TYPE_MAGNETIC_FIELD),
                    axes = axesStd(Sensor.TYPE_MAGNETIC_FIELD),
                ),
            )
            add(
                SensorEntry(
                    "env_light",
                    74,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_light,
                    value = fmtStd(Sensor.TYPE_LIGHT, "lux"),
                    isSupported = manager.getDefaultSensor(Sensor.TYPE_LIGHT) != null,
                    hardwareSpec = specStd(Sensor.TYPE_LIGHT),
                ),
            )
            add(
                SensorEntry(
                    "env_hum",
                    75,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_hum,
                    value = fmtStd(Sensor.TYPE_RELATIVE_HUMIDITY, "%"),
                    isSupported = manager.getDefaultSensor(Sensor.TYPE_RELATIVE_HUMIDITY) != null,
                    hardwareSpec = specStd(Sensor.TYPE_RELATIVE_HUMIDITY),
                ),
            )
            add(
                SensorEntry(
                    "env_ultra",
                    76,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_ultra,
                    value = formatCustomSensor(ultra, map, waitingStr),
                    isSupported = ultra != null,
                    hardwareSpec = ultra?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "env_color",
                    77,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_color,
                    value = formatCustomSensor(color, map, waitingStr, "RGB", 3),
                    isSupported = color != null,
                    hardwareSpec = color?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "env_flicker",
                    79,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_flicker,
                    value = formatCustomSensor(flicker, map, waitingStr, "Hz"),
                    isSupported = flicker != null,
                    hardwareSpec = flicker?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "env_ir",
                    80,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_ir,
                    value = formatCustomSensor(ir, map, waitingStr),
                    isSupported = ir != null,
                    hardwareSpec = ir?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "env_lidar",
                    81,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_lidar,
                    value = formatCustomSensor(lidar, map, waitingStr, "mm"),
                    isSupported = lidar != null,
                    hardwareSpec = lidar?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "env_spectro",
                    82,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_spectro,
                    value = formatCustomSensor(spectro, map, waitingStr),
                    isSupported = spectro != null,
                    hardwareSpec = spectro?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "env_cct",
                    83,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_cct,
                    value = formatCustomSensor(cct, map, waitingStr, "K"),
                    isSupported = cct != null,
                    hardwareSpec = cct?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "env_hall",
                    84,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_hall,
                    value = formatCustomSensor(hall, map, waitingStr),
                    isSupported = hall != null,
                    hardwareSpec = hall?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "env_gas",
                    85,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_env_gas,
                    value = formatCustomSensor(gas, map, waitingStr, "ppm"),
                    isSupported = gas != null,
                    hardwareSpec = gas?.toVendorHardwareSpec(),
                ),
            )
            addAll(buildBaroAndMagEntries(context, manager, map, waitingStr))
            addAll(buildBiometricEntries(context, manager, allSensors, map))
        }
    }
}
