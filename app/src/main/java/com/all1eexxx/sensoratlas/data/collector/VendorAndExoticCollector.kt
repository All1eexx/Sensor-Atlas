package com.all1eexxx.sensoratlas.data.collector

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds

private const val VENDOR_TAG = "VendorExoticCollector"
private const val TYPE_HINGE_ANGLE = 36
private const val TYPE_GYRO_LIMITED = 40
private const val TYPE_GYRO_LIMITED_UNCAL = 41
private const val TYPE_HEADING = 42

class VendorAndExoticCollector(
    private val context: Context,
) {
    @SuppressLint("MissingPermission")
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            val mainHandler = Handler(Looper.getMainLooper())
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val valuesMap = ConcurrentHashMap<String, FloatArray>()
            var dynamicSensorsCount = 0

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
            allSensors.forEach { sensor ->
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }

            val dynCallback =
                object : SensorManager.DynamicSensorCallback() {
                    override fun onDynamicSensorConnected(sensor: Sensor) {
                        dynamicSensorsCount++
                        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                    }

                    override fun onDynamicSensorDisconnected(sensor: Sensor) {
                        dynamicSensorsCount = (dynamicSensorsCount - 1).coerceAtLeast(0)
                        manager.unregisterListener(listener, sensor)
                    }
                }
            try {
                manager.registerDynamicSensorCallback(dynCallback, mainHandler)
            } catch (e: Exception) {
                Log.w(VENDOR_TAG, "DynamicSensorCallback register skipped", e)
            }

            val job =
                launch {
                    while (isActive) {
                        trySend(buildEntries(allSensors, valuesMap, dynamicSensorsCount))
                        delay(400.milliseconds)
                    }
                }

            awaitClose {
                job.cancel()
                manager.unregisterListener(listener)
                try {
                    manager.unregisterDynamicSensorCallback(dynCallback)
                } catch (e: Exception) {
                    Log.w(VENDOR_TAG, "DynamicSensorCallback unregister skipped", e)
                }
            }
        }.distinctUntilChanged()

    private fun buildEntries(
        allSensors: List<Sensor>,
        map: Map<String, FloatArray>,
        dynCount: Int,
    ): List<SensorEntry> {
        val waitingStr = context.getString(R.string.val_waiting)
        val dryStr = context.getString(R.string.val_dry)

        fun fmtSensor(s: Sensor?): String {
            if (s == null) return "-"
            val v = map["${s.type}_${s.name}"] ?: return "${s.name}: $waitingStr"
            return v.joinToString(" | ") { "%.2f".format(it) }
        }

        fun findByType(type: Int): Sensor? = allSensors.firstOrNull { it.type == type }

        fun findByKeys(keys: List<String>): Sensor? =
            allSensors.firstOrNull { s ->
                keys.any { k ->
                    s.name.contains(k, ignoreCase = true) || s.stringType.contains(k, ignoreCase = true)
                }
            }

        val hinges = allSensors.filter { it.type == TYPE_HINGE_ANGLE }
        val multiHingeText =
            if (hinges.isEmpty()) {
                "-"
            } else {
                hinges.mapIndexed { idx, s -> "#${idx + 1}: ${fmtSensor(s)}°" }.joinToString(" • ")
            }

        val heading = findByType(TYPE_HEADING)
        val gyroLim = findByType(TYPE_GYRO_LIMITED) ?: findByType(TYPE_GYRO_LIMITED_UNCAL)
        val moistureSensor = findByKeys(listOf("moisture", "liquid", "wet"))
        val grip = findByKeys(listOf("grip", "squeeze", "force", "edge"))
        val laser = findByKeys(listOf("laser", "af_tof", "autofocus"))
        val depth = findByKeys(listOf("depth", "water", "submerge"))
        val uv = findByKeys(listOf("uv", "ultraviolet"))
        val radiation = findByKeys(listOf("radiation", "dosimeter", "geiger"))
        val lid = findByKeys(listOf("lid", "cover", "flip", "folio"))

        val usbWetText = readUsbMoistureText(context, moistureSensor, fmtSensor(moistureSensor), dryStr)
        val satText = readSatelliteStatusText(context)
        val thermText = readThermalStatusText(context)
        val flirText = readThermalCameraStatusText(context)

        return buildList {
            add(
                SensorEntry(
                    "ex_hinges",
                    62,
                    SensorCategory.MOTION,
                    R.string.s_ex_hinges,
                    value = multiHingeText,
                    isSupported = hinges.isNotEmpty(),
                    hardwareSpec = hinges.firstOrNull()?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "ex_heading",
                    63,
                    SensorCategory.MOTION,
                    R.string.s_ex_heading,
                    value = fmtSensor(heading),
                    isSupported = heading != null,
                    hardwareSpec = heading?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "ex_gyrolim",
                    64,
                    SensorCategory.MOTION,
                    R.string.s_ex_gyrolim,
                    value = fmtSensor(gyroLim),
                    isSupported = gyroLim != null,
                    hardwareSpec = gyroLim?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "ex_dyn",
                    65,
                    SensorCategory.MOTION,
                    R.string.s_ex_dyn,
                    value = context.getString(R.string.val_connected_cnt, dynCount),
                    isSupported = true,
                ),
            )
            add(
                SensorEntry(
                    "ex_usb_wet",
                    116,
                    SensorCategory.SYSTEM_SECURITY,
                    R.string.s_ex_usb_wet,
                    value = usbWetText,
                    isSupported = true,
                    hardwareSpec = moistureSensor?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "ex_sat",
                    117,
                    SensorCategory.CELLULAR,
                    R.string.s_ex_sat,
                    value = satText,
                    isSupported = true,
                ),
            )
            add(
                SensorEntry(
                    "ex_therm",
                    118,
                    SensorCategory.SYSTEM_SECURITY,
                    R.string.s_ex_therm,
                    value = thermText,
                    isSupported = true,
                ),
            )
            add(
                SensorEntry(
                    "ex_grip",
                    86,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_ex_grip,
                    value = fmtSensor(grip),
                    isSupported = grip != null,
                    hardwareSpec = grip?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "ex_laser",
                    29,
                    SensorCategory.OPTICS,
                    R.string.s_ex_laser,
                    value = fmtSensor(laser),
                    isSupported = laser != null,
                    hardwareSpec = laser?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "ex_flir",
                    34,
                    SensorCategory.OPTICS,
                    R.string.s_ex_flir,
                    value = flirText,
                    isSupported = true,
                ),
            )
            add(
                SensorEntry(
                    "ex_depth",
                    87,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_ex_depth,
                    value = fmtSensor(depth),
                    isSupported = depth != null,
                    hardwareSpec = depth?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "ex_uv",
                    88,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_ex_uv,
                    value = fmtSensor(uv),
                    isSupported = uv != null,
                    hardwareSpec = uv?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "ex_rad",
                    89,
                    SensorCategory.ENVIRONMENT,
                    R.string.s_ex_rad,
                    value = fmtSensor(radiation),
                    isSupported = radiation != null,
                    hardwareSpec = radiation?.toVendorHardwareSpec(),
                ),
            )
            add(
                SensorEntry(
                    "ex_lid",
                    119,
                    SensorCategory.SYSTEM_SECURITY,
                    R.string.s_ex_lid,
                    value = fmtSensor(lid),
                    isSupported = lid != null,
                    hardwareSpec = lid?.toVendorHardwareSpec(),
                ),
            )

            allSensors
                .filter { it.type >= Sensor.TYPE_DEVICE_PRIVATE_BASE }
                .forEachIndexed { idx, s ->
                    add(
                        SensorEntry(
                            id = "priv_${s.type}_$idx",
                            order = 200 + idx,
                            category = SensorCategory.ENVIRONMENT,
                            nameRes = R.string.s_vendor_chip,
                            customName = s.name,
                            value = fmtSensor(s),
                            isSupported = true,
                            hardwareSpec = s.toVendorHardwareSpec(),
                        ),
                    )
                }
        }
    }
}
