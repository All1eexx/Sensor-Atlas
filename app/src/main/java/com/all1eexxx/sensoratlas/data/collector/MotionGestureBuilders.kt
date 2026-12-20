package com.all1eexxx.sensoratlas.data.collector

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import com.all1eexxx.sensoratlas.domain.model.SensorHardwareSpec

private val OEM_MOTION_KEYWORDS =
    listOf(
        "motion",
        "flip",
        "tap",
        "shake",
        "wrist",
        "amd",
        "rmd",
        "pedometer",
    )

internal fun buildGestureAndPoseEntries(
    context: Context,
    manager: SensorManager,
    allSensors: List<Sensor>,
    map: Map<Int, FloatArray>,
    triggers: Map<Int, Int>,
    waitingStr: String,
): List<SensorEntry> {
    val headSensor = if (Build.VERSION.SDK_INT >= 33) manager.getDefaultSensor(37) else null
    val accLimSensor = if (Build.VERSION.SDK_INT >= 33) manager.getDefaultSensor(35) else null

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
                "hinge",
                52,
                SensorCategory.MOTION,
                R.string.s_hinge,
                value = fmt(36, "°", 1),
                isSupported = has(36),
                hardwareSpec = spec(36),
            ),
        )
        add(
            SensorEntry(
                "pose_6dof",
                53,
                SensorCategory.MOTION,
                R.string.s_pose_6dof,
                value = fmt(Sensor.TYPE_POSE_6DOF, count = 4),
                isSupported = has(Sensor.TYPE_POSE_6DOF),
                hardwareSpec = spec(Sensor.TYPE_POSE_6DOF),
                axes = axesOf(Sensor.TYPE_POSE_6DOF),
            ),
        )
        add(
            SensorEntry(
                "tilt",
                54,
                SensorCategory.MOTION,
                R.string.s_tilt,
                value = fmtEvent(22),
                isSupported = has(22),
                hardwareSpec = spec(22),
            ),
        )
        add(
            SensorEntry(
                "wake_gest",
                55,
                SensorCategory.MOTION,
                R.string.s_wake_gest,
                value = fmtEvent(23),
                isSupported = has(23),
                hardwareSpec = spec(23),
            ),
        )
        add(
            SensorEntry(
                "pickup_gest",
                56,
                SensorCategory.MOTION,
                R.string.s_pickup_gest,
                value = fmtEvent(25),
                isSupported = has(25),
                hardwareSpec = spec(25),
            ),
        )
        add(
            SensorEntry(
                "glance_gest",
                57,
                SensorCategory.MOTION,
                R.string.s_glance_gest,
                value = fmtEvent(26),
                isSupported = has(26),
                hardwareSpec = spec(26),
            ),
        )
        add(
            SensorEntry(
                "dev_orient",
                58,
                SensorCategory.MOTION,
                R.string.s_dev_orient,
                value = fmt(27),
                isSupported = has(27),
                hardwareSpec = spec(27),
                axes = axesOf(27),
            ),
        )
        add(
            SensorEntry(
                "low_power_rest",
                59,
                SensorCategory.MOTION,
                R.string.s_low_power_rest,
                value = fmtEvent(31),
                isSupported = has(31),
                hardwareSpec = spec(31),
            ),
        )
        add(
            SensorEntry(
                "head_rot",
                60,
                SensorCategory.MOTION,
                R.string.s_head_rot,
                value =
                    if (headSensor !=
                        null
                    ) {
                        fmt(37, "rad")
                    } else {
                        "-"
                    },
                isSupported = headSensor != null,
                hardwareSpec = headSensor?.toMotionSpec(),
                axes = axesOf(37),
            ),
        )
        add(
            SensorEntry(
                "acc_limited",
                61,
                SensorCategory.MOTION,
                R.string.s_acc_limited,
                value =
                    if (accLimSensor !=
                        null
                    ) {
                        fmt(35, "m/s²")
                    } else {
                        "-"
                    },
                isSupported = accLimSensor != null,
                hardwareSpec = accLimSensor?.toMotionSpec(),
                axes = axesOf(35),
            ),
        )
        addAll(collectOemMotionSensors(allSensors))
    }
}

private fun collectOemMotionSensors(allSensors: List<Sensor>): List<SensorEntry> =
    allSensors
        .filter { s: Sensor ->
            s.type >= Sensor.TYPE_DEVICE_PRIVATE_BASE &&
                OEM_MOTION_KEYWORDS.any {
                    s.name.contains(it, ignoreCase = true) || s.stringType.contains(it, ignoreCase = true)
                }
        }.mapIndexed { idx: Int, s: Sensor ->
            SensorEntry(
                id = "oem_mot_$idx",
                order = 66 + idx,
                category = SensorCategory.MOTION,
                nameRes = R.string.s_vendor_chip,
                customName = s.name,
                value = "Type ${s.type} • ${s.vendor}",
                isSupported = true,
                hardwareSpec = s.toMotionSpec(),
            )
        }
