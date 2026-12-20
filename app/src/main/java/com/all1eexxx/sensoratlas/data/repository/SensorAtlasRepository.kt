package com.all1eexxx.sensoratlas.data.repository

import android.content.Context
import com.all1eexxx.sensoratlas.data.collector.AdvancedHardwareSensorsCollector
import com.all1eexxx.sensoratlas.data.collector.ConnectivityAndSystemCollector
import com.all1eexxx.sensoratlas.data.collector.DeepSystemCollector
import com.all1eexxx.sensoratlas.data.collector.EnvironmentAndBioCollector
import com.all1eexxx.sensoratlas.data.collector.HardwareThermalAndSocCollector
import com.all1eexxx.sensoratlas.data.collector.MediaAndOpticsCollector
import com.all1eexxx.sensoratlas.data.collector.MotionAndPositionCollector
import com.all1eexxx.sensoratlas.data.collector.RadioAndPowerCollector
import com.all1eexxx.sensoratlas.data.collector.UserContentAndAlarmsCollector
import com.all1eexxx.sensoratlas.data.collector.VendorAndExoticCollector
import com.all1eexxx.sensoratlas.data.tracker.ScreenCaptureTracker
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

class SensorAtlasRepository(
    context: Context,
    screenTracker: ScreenCaptureTracker,
) {
    private val advancedHardware = AdvancedHardwareSensorsCollector(context)
    private val hardwareThermalAndSoc = HardwareThermalAndSocCollector(context)
    private val mediaAndOptics = MediaAndOpticsCollector(context)
    private val radioAndPower = RadioAndPowerCollector(context)
    private val motionAndPosition = MotionAndPositionCollector(context)
    private val environmentAndBio = EnvironmentAndBioCollector(context)
    private val connectivityAndSystem = ConnectivityAndSystemCollector(context, screenTracker)
    private val userContentAndAlarms = UserContentAndAlarmsCollector(context)
    private val deepSystem = DeepSystemCollector(context)
    private val vendorAndExotic = VendorAndExoticCollector(context)

    fun observeAllSensors(): Flow<List<SensorEntry>> =
        combine(
            combine(
                advancedHardware.observe().distinctUntilChanged(),
                hardwareThermalAndSoc.observe().distinctUntilChanged(),
                mediaAndOptics.observe().distinctUntilChanged(),
                radioAndPower.observe().distinctUntilChanged(),
                motionAndPosition.observe().distinctUntilChanged(),
            ) { adv, hw, a, b, c -> adv + hw + a + b + c },
            combine(
                environmentAndBio.observe().distinctUntilChanged(),
                connectivityAndSystem.observe().distinctUntilChanged(),
                userContentAndAlarms.observe().distinctUntilChanged(),
                deepSystem.observe().distinctUntilChanged(),
                vendorAndExotic.observe().distinctUntilChanged(),
            ) { d, e, f, g, h -> d + e + f + g + h },
        ) { part1, part2 ->
            (part1 + part2).sortedBy { it.order }
        }.flowOn(Dispatchers.Default)
            .conflate()
            .distinctUntilChanged()
}
