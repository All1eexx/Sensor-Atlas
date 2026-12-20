package com.all1eexxx.sensoratlas.data.collector

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.BatteryManager
import android.os.Build
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

class HardwareThermalAndSocCollector(
    private val context: Context,
) {
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            val socInfo = readSocHardwareInfo()
            val gpuInfo = readGpuRendererInfo()
            val cpuCount = Runtime.getRuntime().availableProcessors()
            val readableZones = scanReadableThermalZones()

            val job =
                launch {
                    while (isActive) {
                        trySend(buildEntries(socInfo, gpuInfo, cpuCount, readableZones))
                        delay(1500.milliseconds)
                    }
                }
            awaitClose { job.cancel() }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)

    private fun buildEntries(
        socInfo: String,
        gpuInfo: String,
        cpuCount: Int,
        readableZones: List<Pair<Int, String>>,
    ): List<SensorEntry> {
        val cpuFreqs = readCpuCoreFrequencies(cpuCount)
        val batElec = readBatteryElectricalMetrics()
        val zones = readThermalZoneValues(readableZones)

        return buildList {
            add(
                SensorEntry(
                    "soc_chip",
                    130,
                    SensorCategory.SOC_THERMAL,
                    R.string.s_soc_chip,
                    value = socInfo,
                    isSupported = true,
                ),
            )
            add(
                SensorEntry(
                    "soc_cpu_cores",
                    131,
                    SensorCategory.SOC_THERMAL,
                    R.string.s_soc_cpu_cores,
                    value = cpuFreqs,
                    isSupported = true,
                ),
            )
            add(
                SensorEntry(
                    "soc_gpu",
                    132,
                    SensorCategory.SOC_THERMAL,
                    R.string.s_soc_gpu,
                    value = gpuInfo,
                    isSupported = gpuInfo != "-",
                ),
            )
            add(
                SensorEntry(
                    "bat_elec",
                    24,
                    SensorCategory.BATTERY,
                    R.string.s_bat_elec,
                    value = batElec,
                    isSupported = true,
                ),
            )
            add(
                SensorEntry(
                    "soc_temp_sum",
                    133,
                    SensorCategory.SOC_THERMAL,
                    R.string.s_soc_temp_summary,
                    value = buildTemperatureSummary(zones),
                    isSupported = zones.isNotEmpty(),
                ),
            )
            zones.forEachIndexed { idx, (label, tempC) ->
                add(
                    SensorEntry(
                        id = "tz_zone_$idx",
                        order = 135 + idx,
                        category = SensorCategory.SOC_THERMAL,
                        nameRes = R.string.s_tz_item,
                        customName = label,
                        value = "${"%.1f".format(tempC)} °C",
                        isSupported = true,
                        axes = listOf(tempC),
                    ),
                )
            }
        }
    }

    private fun readSocHardwareInfo(): String {
        val arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "-"
        return if (Build.VERSION.SDK_INT >= 31) {
            "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL} ($arch)"
        } else {
            "${Build.HARDWARE} ($arch)"
        }
    }

    private fun readCpuCoreFrequencies(coreCount: Int): String {
        val freqs =
            (0 until coreCount).mapNotNull { idx ->
                try {
                    val f = File("/sys/devices/system/cpu/cpu$idx/cpufreq/scaling_cur_freq")
                    if (f.canRead()) "${f.readText().trim().toLong() / 1000} MHz" else null
                } catch (_: Exception) {
                    null
                }
            }
        return if (freqs.isNotEmpty()) "$coreCount cores • ${freqs.joinToString(" / ")}" else "$coreCount cores"
    }

    private fun readGpuRendererInfo(): String =
        try {
            val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val vers = IntArray(2)
            EGL14.eglInitialize(dpy, vers, 0, vers, 1)
            val configAttr = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE)
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            EGL14.eglChooseConfig(dpy, configAttr, 0, configs, 0, 1, numConfig, 0)
            val surfAttr = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            val surf = EGL14.eglCreatePbufferSurface(dpy, configs[0], surfAttr, 0)
            val ctxAttr = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            val ctx = EGL14.eglCreateContext(dpy, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttr, 0)
            EGL14.eglMakeCurrent(dpy, surf, surf, ctx)
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "-"
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: ""
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(dpy, surf)
            EGL14.eglDestroyContext(dpy, ctx)
            EGL14.eglTerminate(dpy)
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val ramGb = "%.1f".format(mi.totalMem / (1024.0 * 1024.0 * 1024.0))
            "$vendor $renderer • RAM: $ramGb GB".trim()
        } catch (_: Exception) {
            "-"
        }

    private fun readBatteryElectricalMetrics(): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val currentUa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = currentUa / 1000
        val watts = (voltageMv / 1000.0) * (kotlin.math.abs(currentMa) / 1000.0)
        val tempC = tempTenths / 10.0
        return "${"%.2f".format(voltageMv / 1000.0)} V • $currentMa mA (${"%.1f".format(watts)} W) • ${
            "%.1f".format(
                tempC,
            )
        }°C"
    }

    private fun scanReadableThermalZones(): List<Pair<Int, String>> {
        val zones = mutableListOf<Pair<Int, String>>()
        for (i in 0..80) {
            val tempFile = File("/sys/class/thermal/thermal_zone$i/temp")
            val typeFile = File("/sys/class/thermal/thermal_zone$i/type")
            try {
                if (!tempFile.exists() || !tempFile.canRead()) continue
                val testVal = tempFile.readText().trim().toFloatOrNull() ?: continue
                if (testVal <= 0f) continue
                val rawName = if (typeFile.canRead()) typeFile.readText().trim() else "zone_$i"
                zones.add(i to mapThermalZoneName(rawName))
            } catch (_: Exception) {
            }
        }
        return zones
    }

    private fun readThermalZoneValues(readableZones: List<Pair<Int, String>>): List<Pair<String, Float>> {
        val result = mutableListOf<Pair<String, Float>>()
        for ((idx, label) in readableZones) {
            try {
                val raw = File("/sys/class/thermal/thermal_zone$idx/temp").readText().trim().toFloatOrNull() ?: continue
                val tempC = if (raw > 1000f) raw / 1000f else raw
                if (tempC in 5f..130f) {
                    result.add(label to tempC)
                }
            } catch (_: Exception) {
            }
        }
        return result
    }

    private fun mapThermalZoneName(raw: String): String {
        val low = raw.lowercase()
        return when {
            "cpu" in low -> "${context.getString(R.string.tz_cpu)} ($raw)"
            "gpu" in low -> "${context.getString(R.string.tz_gpu)} ($raw)"
            "npu" in low || "nsp" in low -> "${context.getString(R.string.tz_npu)} ($raw)"
            "ddr" in low -> "${context.getString(R.string.tz_ddr)} ($raw)"
            "bat" in low -> "${context.getString(R.string.tz_bat)} ($raw)"
            "pmic" in low || "pm8" in low -> "${context.getString(R.string.tz_pmic)} ($raw)"
            "modem" in low || "mdm" in low -> "${context.getString(R.string.tz_modem)} ($raw)"
            "wifi" in low || "wlan" in low -> "${context.getString(R.string.tz_wifi)} ($raw)"
            "cam" in low -> "${context.getString(R.string.tz_camera)} ($raw)"
            "usb" in low -> "${context.getString(R.string.tz_usb)} ($raw)"
            else -> raw
        }
    }

    private fun buildTemperatureSummary(zones: List<Pair<String, Float>>): String {
        if (zones.isEmpty()) return "-"
        val minT = "%.1f".format(zones.minOf { it.second })
        val avgT = "%.1f".format(zones.map { it.second }.average())
        val maxT = "%.1f".format(zones.maxOf { it.second })
        return context.getString(R.string.temp_sum_fmt, minT, avgT, maxT)
    }
}
