package com.all1eexxx.sensoratlas.data.collector

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import com.all1eexxx.sensoratlas.domain.model.SensorHardwareSpec
import kotlin.math.sqrt

internal val TRACKED_MOTION_TYPES =
    listOf(
        Sensor.TYPE_GYROSCOPE,
        Sensor.TYPE_ACCELEROMETER,
        Sensor.TYPE_GRAVITY,
        Sensor.TYPE_LINEAR_ACCELERATION,
        Sensor.TYPE_ROTATION_VECTOR,
        Sensor.TYPE_GAME_ROTATION_VECTOR,
        Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR,
        Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
        Sensor.TYPE_SIGNIFICANT_MOTION,
        Sensor.TYPE_STATIONARY_DETECT,
        Sensor.TYPE_MOTION_DETECT,
        Sensor.TYPE_STEP_COUNTER,
        Sensor.TYPE_STEP_DETECTOR,
        36,
        Sensor.TYPE_POSE_6DOF,
        22,
        23,
        25,
        26,
        27,
        31,
        37,
        35,
    )

internal fun buildAllMotionEntries(
    context: Context,
    manager: SensorManager,
    allSensors: List<Sensor>,
    map: Map<Int, FloatArray>,
    triggers: Map<Int, Int>,
): List<SensorEntry> {
    val waitingStr = context.getString(R.string.val_waiting)
    val stepTexts = formatMotionSteps(context, manager, map, triggers, waitingStr)

    fun has(type: Int): Boolean = manager.getDefaultSensor(type) != null

    fun spec(type: Int): SensorHardwareSpec? = manager.getDefaultSensor(type)?.toMotionSpec()

    fun axesOf(type: Int): List<Float>? = map[type]?.toList()

    fun fmt(
        type: Int,
        unit: String = "",
        count: Int = 3,
    ): String = formatMotionVector(manager, map, type, unit, count, waitingStr)

    fun fmtEvent(type: Int): String = formatMotionTrigger(context, manager, triggers, type, waitingStr)

    return buildList {
        add(
            SensorEntry(
                "rot_xyz",
                40,
                SensorCategory.MOTION,
                R.string.s_rot_xyz,
                value = fmt(Sensor.TYPE_GYROSCOPE, "rad/s"),
                isSupported = has(Sensor.TYPE_GYROSCOPE),
                hardwareSpec = spec(Sensor.TYPE_GYROSCOPE),
                axes = axesOf(Sensor.TYPE_GYROSCOPE),
            ),
        )
        add(
            SensorEntry(
                "move_xyz",
                41,
                SensorCategory.MOTION,
                R.string.s_move_xyz,
                value = fmt(Sensor.TYPE_ACCELEROMETER, "m/s²"),
                isSupported = has(Sensor.TYPE_ACCELEROMETER),
                hardwareSpec = spec(Sensor.TYPE_ACCELEROMETER),
                axes = axesOf(Sensor.TYPE_ACCELEROMETER),
            ),
        )
        add(
            SensorEntry(
                "mot_gforce",
                41,
                SensorCategory.MOTION,
                R.string.s_mot_gforce,
                value = formatMotionGForce(has(Sensor.TYPE_ACCELEROMETER), map[Sensor.TYPE_ACCELEROMETER], waitingStr),
                isSupported = has(Sensor.TYPE_ACCELEROMETER),
                hardwareSpec = spec(Sensor.TYPE_ACCELEROMETER),
            ),
        )
        add(
            SensorEntry(
                "gravity",
                42,
                SensorCategory.MOTION,
                R.string.s_gravity,
                value = fmt(Sensor.TYPE_GRAVITY, "m/s²"),
                isSupported = has(Sensor.TYPE_GRAVITY),
                hardwareSpec = spec(Sensor.TYPE_GRAVITY),
                axes = axesOf(Sensor.TYPE_GRAVITY),
            ),
        )
        add(
            SensorEntry(
                "linear_acc",
                43,
                SensorCategory.MOTION,
                R.string.s_linear_acc,
                value = fmt(Sensor.TYPE_LINEAR_ACCELERATION, "m/s²"),
                isSupported = has(Sensor.TYPE_LINEAR_ACCELERATION),
                hardwareSpec = spec(Sensor.TYPE_LINEAR_ACCELERATION),
                axes = axesOf(Sensor.TYPE_LINEAR_ACCELERATION),
            ),
        )
        add(
            SensorEntry(
                "rot_vec",
                44,
                SensorCategory.MOTION,
                R.string.s_rot_vec,
                value = fmt(Sensor.TYPE_ROTATION_VECTOR, count = 4),
                isSupported = has(Sensor.TYPE_ROTATION_VECTOR),
                hardwareSpec = spec(Sensor.TYPE_ROTATION_VECTOR),
                axes = axesOf(Sensor.TYPE_ROTATION_VECTOR),
            ),
        )
        add(
            SensorEntry(
                "game_rot",
                45,
                SensorCategory.MOTION,
                R.string.s_game_rot,
                value = fmt(Sensor.TYPE_GAME_ROTATION_VECTOR, count = 4),
                isSupported = has(Sensor.TYPE_GAME_ROTATION_VECTOR),
                hardwareSpec = spec(Sensor.TYPE_GAME_ROTATION_VECTOR),
                axes = axesOf(Sensor.TYPE_GAME_ROTATION_VECTOR),
            ),
        )
        add(
            SensorEntry(
                "geomag_rot",
                46,
                SensorCategory.MOTION,
                R.string.s_geomag_rot,
                value = fmt(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR, count = 4),
                isSupported = has(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR),
                hardwareSpec = spec(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR),
                axes = axesOf(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR),
            ),
        )
        add(
            SensorEntry(
                "raw_drift",
                47,
                SensorCategory.MOTION,
                R.string.s_raw_drift,
                value =
                    formatMotionDrift(
                        context,
                        has(Sensor.TYPE_GYROSCOPE_UNCALIBRATED),
                        map[Sensor.TYPE_GYROSCOPE_UNCALIBRATED],
                        waitingStr,
                    ),
                isSupported = has(Sensor.TYPE_GYROSCOPE_UNCALIBRATED),
                hardwareSpec = spec(Sensor.TYPE_GYROSCOPE_UNCALIBRATED),
                axes = axesOf(Sensor.TYPE_GYROSCOPE_UNCALIBRATED),
            ),
        )
        add(
            SensorEntry(
                "sig_motion",
                48,
                SensorCategory.MOTION,
                R.string.s_sig_motion,
                value = fmtEvent(Sensor.TYPE_SIGNIFICANT_MOTION),
                isSupported = has(Sensor.TYPE_SIGNIFICANT_MOTION),
                hardwareSpec = spec(Sensor.TYPE_SIGNIFICANT_MOTION),
            ),
        )
        add(
            SensorEntry(
                "stat_motion",
                49,
                SensorCategory.MOTION,
                R.string.s_stat_motion,
                value = formatMotionStationary(context, manager, map, waitingStr),
                isSupported =
                    has(Sensor.TYPE_STATIONARY_DETECT) || has(Sensor.TYPE_MOTION_DETECT),
                hardwareSpec =
                    spec(Sensor.TYPE_STATIONARY_DETECT) ?: spec(Sensor.TYPE_MOTION_DETECT),
            ),
        )
        add(
            SensorEntry(
                "step_cnt",
                50,
                SensorCategory.MOTION,
                R.string.s_step_cnt,
                value = stepTexts.first,
                isSupported = has(Sensor.TYPE_STEP_COUNTER),
                hardwareSpec = spec(Sensor.TYPE_STEP_COUNTER),
            ),
        )
        add(
            SensorEntry(
                "step_det",
                51,
                SensorCategory.MOTION,
                R.string.s_step_det,
                value = stepTexts.second,
                isSupported = has(Sensor.TYPE_STEP_DETECTOR),
                hardwareSpec = spec(Sensor.TYPE_STEP_DETECTOR),
            ),
        )
        addAll(buildGestureAndPoseEntries(context, manager, allSensors, map, triggers, waitingStr))
    }
}

internal fun formatMotionVector(
    manager: SensorManager,
    map: Map<Int, FloatArray>,
    type: Int,
    unit: String,
    count: Int,
    waitingStr: String,
): String {
    if (manager.getDefaultSensor(type) == null) return "-"
    val v = map[type] ?: return waitingStr
    val joined = v.take(count).joinToString(" | ") { "%.2f".format(it) }
    return if (unit.isNotEmpty()) "$joined $unit" else joined
}

internal fun formatMotionTrigger(
    context: Context,
    manager: SensorManager,
    triggers: Map<Int, Int>,
    type: Int,
    waitingStr: String,
): String {
    if (manager.getDefaultSensor(type) == null) return "-"
    val c = triggers[type] ?: 0
    return if (c > 0) context.getString(R.string.mot_triggered, c) else waitingStr
}

private fun formatMotionSteps(
    context: Context,
    manager: SensorManager,
    map: Map<Int, FloatArray>,
    triggers: Map<Int, Int>,
    waitingStr: String,
): Pair<String, String> {
    val steps = map[Sensor.TYPE_STEP_COUNTER]?.firstOrNull()?.toInt()
    val counterText =
        when {
            manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) == null -> "-"
            steps != null -> "$steps"
            else -> waitingStr
        }
    val detText =
        if (manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) ==
            null
        ) {
            "-"
        } else {
            context.getString(R.string.mot_events, triggers[Sensor.TYPE_STEP_DETECTOR] ?: 0)
        }
    return counterText to detText
}

private fun formatMotionGForce(
    supported: Boolean,
    accArr: FloatArray?,
    waitingStr: String,
): String {
    if (!supported) return "-"
    if (accArr == null || accArr.size < 3) return waitingStr
    val mag = sqrt(accArr[0] * accArr[0] + accArr[1] * accArr[1] + accArr[2] * accArr[2])
    return "${"%.3f".format(mag / SensorManager.STANDARD_GRAVITY)} g (${"%.2f".format(mag)} m/s²)"
}

private fun formatMotionDrift(
    context: Context,
    supported: Boolean,
    uncal: FloatArray?,
    waitingStr: String,
): String {
    if (!supported) return "-"
    if (uncal == null || uncal.size < 6) return waitingStr
    return context.getString(
        R.string.mot_drift,
        "${"%.3f".format(uncal[3])}, ${"%.3f".format(uncal[4])}, ${"%.3f".format(uncal[5])}",
    )
}

private fun formatMotionStationary(
    context: Context,
    manager: SensorManager,
    map: Map<Int, FloatArray>,
    waitingStr: String,
): String {
    val hasAny =
        manager.getDefaultSensor(Sensor.TYPE_STATIONARY_DETECT) != null ||
            manager.getDefaultSensor(Sensor.TYPE_MOTION_DETECT) != null
    return when {
        map[Sensor.TYPE_STATIONARY_DETECT]?.firstOrNull() == 1f -> context.getString(R.string.mot_stationary)
        map[Sensor.TYPE_MOTION_DETECT]?.firstOrNull() == 1f -> context.getString(R.string.mot_moving)
        hasAny -> waitingStr
        else -> "-"
    }
}

internal fun Sensor.toMotionSpec(): SensorHardwareSpec =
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
