package com.all1eexxx.sensoratlas.data.collector

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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

class MotionAndPositionCollector(
    private val context: Context,
) {
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val valuesMap = ConcurrentHashMap<Int, FloatArray>()
            val triggerCounts = ConcurrentHashMap<Int, Int>()

            val listener =
                object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        valuesMap[event.sensor.type] = event.values.clone()
                        triggerCounts[event.sensor.type] = (triggerCounts[event.sensor.type] ?: 0) + 1
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor?,
                        accuracy: Int,
                    ) = Unit
                }

            val allSensors = manager.getSensorList(Sensor.TYPE_ALL)
            TRACKED_MOTION_TYPES.mapNotNull { manager.getDefaultSensor(it) }.forEach {
                manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
            }

            val job =
                launch {
                    while (isActive) {
                        trySend(buildAllMotionEntries(context, manager, allSensors, valuesMap, triggerCounts))
                        delay(180.milliseconds)
                    }
                }

            awaitClose {
                job.cancel()
                manager.unregisterListener(listener)
            }
        }.distinctUntilChanged()
}
