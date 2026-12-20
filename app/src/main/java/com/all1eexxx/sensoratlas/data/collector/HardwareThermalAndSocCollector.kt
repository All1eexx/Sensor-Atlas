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
import androidx.core.content.ContextCompat
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.io.File
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

class HardwareThermalAndSocCollector(
    private val context: Context,
) {
    fun observe(): Flow<List<SensorEntry>> =
        flow {
            val socModel = readSocModel()
            val gpuInfo = readGpuRenderer()
            val coreCount = Runtime.getRuntime().availableProcessors()

            while (true) {
                val zones = readThermalZones()
                val list = mutableListOf<SensorEntry>()
                list.add(buildTemperatureSummary(zones))
                list.add(
                    SensorEntry(
                        id = "soc_chip",
                        order = 300,
                        category = SensorCategory.SOC_THERMAL,
                        nameRes = R.string.s_soc_chip,
                        value = "$socModel • $coreCount cores (${Build.SUPPORTED_ABIS.firstOrNull() ?: "-"})",
                        isSupported = true,
                    ),
                )
                list.add(
                    SensorEntry(
                        id = "soc_cpu_freq",
                        order = 301,
                        category = SensorCategory.SOC_THERMAL,
                        nameRes = R.string.s_soc_cpu_cores,
                        value = readCpuFrequencies(coreCount),
                        isSupported = true,
                    ),
                )
                list.add(
                    SensorEntry(
                        id = "soc_gpu",
                        order = 302,
                        category = SensorCategory.SOC_THERMAL,
                        nameRes = R.string.s_soc_gpu,
                        value = gpuInfo,
                        isSupported = true,
                    ),
                )
                list.add(
                    SensorEntry(
                        id = "soc_bat_elec",
                        order = 303,
                        category = SensorCategory.SOC_THERMAL,
                        nameRes = R.string.s_bat_elec,
                        value = readBatteryElectric(),
                        isSupported = true,
                    ),
                )
                list.addAll(zones.map { it.first })
                emit(list)
                delay(800.milliseconds)
            }
        }.distinctUntilChanged()

    private fun buildTemperatureSummary(zones: List<Pair<SensorEntry, Pair<String, Float>>>): SensorEntry {
        fun findTemp(keys: List<String>): Float? =
            zones
                .filter { (_, meta) -> keys.any { k -> meta.first.contains(k, ignoreCase = true) } }
                .maxOfOrNull { it.second.second }

        val cpuTemp = findTemp(listOf("cpu", "tsens", "soc"))
        val gpuTemp = findTemp(listOf("gpu", "g3d"))
        val surfTemp = findTemp(listOf("skin", "quiet", "surf", "xo_therm", "therm_est"))
        val batIntent =
            ContextCompat.registerReceiver(
                context,
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        val batTemp = (batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f

        fun fmt(v: Float?): String = if (v != null) "${"%.1f".format(v)}°C" else "-"
        return SensorEntry(
            id = "soc_temp_summary",
            order = 299,
            category = SensorCategory.SOC_THERMAL,
            nameRes = R.string.s_soc_temp_summary,
            value = context.getString(R.string.temp_sum_fmt, fmt(cpuTemp), fmt(gpuTemp), fmt(batTemp), fmt(surfTemp)),
            isSupported = true,
        )
    }

    private fun readSocModel(): String {
        val hardware = Build.HARDWARE.uppercase()
        if (Build.VERSION.SDK_INT >= 31) {
            val man = Build.SOC_MANUFACTURER.takeIf { it != Build.UNKNOWN } ?: ""
            val mod = Build.SOC_MODEL.takeIf { it != Build.UNKNOWN } ?: ""
            val combined = "$man $mod".trim()
            if (combined.isNotEmpty()) return "$combined ($hardware)"
        }
        return hardware
    }

    private fun readCpuFrequencies(coreCount: Int): String {
        val parts =
            (0 until coreCount).mapNotNull { idx ->
                val raw =
                    readSysFile("/sys/devices/system/cpu/cpu$idx/cpufreq/scaling_cur_freq")
                        ?: readSysFile("/sys/devices/system/cpu/cpu$idx/cpufreq/cpuinfo_max_freq")
                val khz = raw?.toLongOrNull() ?: return@mapNotNull null
                "cpu$idx: ${khz / 1000} MHz"
            }
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else "Online: $coreCount"
    }

    private fun readGpuRenderer(): String {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val glVer = am.deviceConfigurationInfo.glEsVersion
        val eglName = queryEglGpuString()
        return if (eglName != null) "$eglName (OpenGL ES $glVer)" else "OpenGL ES $glVer"
    }

    private fun queryEglGpuString(): String? =
        try {
            val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val vers = IntArray(2)
            EGL14.eglInitialize(dpy, vers, 0, vers, 1)
            val cfgAttr =
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE,
                    EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE,
                    EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_NONE,
                )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numCfg = IntArray(1)
            EGL14.eglChooseConfig(dpy, cfgAttr, 0, configs, 0, 1, numCfg, 0)
            val surfAttr = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            val surf = EGL14.eglCreatePbufferSurface(dpy, configs[0], surfAttr, 0)
            val ctxAttr = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            val ctx = EGL14.eglCreateContext(dpy, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttr, 0)
            EGL14.eglMakeCurrent(dpy, surf, surf, ctx)
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: ""
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: ""
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(dpy, surf)
            EGL14.eglDestroyContext(dpy, ctx)
            EGL14.eglTerminate(dpy)
            "$vendor $renderer".trim().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }

    private fun readBatteryElectric(): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val intent =
            ContextCompat.registerReceiver(
                context,
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )

        val voltMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Li-ion"
        val currentUa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = if (abs(currentUa) > 10_000) currentUa / 1000 else currentUa
        return "$currentMa mA • $voltMv mV • ${"%.1f".format(tempTenths / 10f)} °C • $tech"
    }

    private fun readThermalZones(): List<Pair<SensorEntry, Pair<String, Float>>> =
        (0..80).mapNotNull { index ->
            val basePath = "/sys/class/thermal/thermal_zone$index"
            val typeRaw = readSysFile("$basePath/type") ?: return@mapNotNull null
            val tempRaw = readSysFile("$basePath/temp")?.toFloatOrNull() ?: return@mapNotNull null
            val tempC = if (abs(tempRaw) > 1000f) tempRaw / 1000f else tempRaw
            if (tempC < -40f || tempC > 160f) return@mapNotNull null

            val humanHint = resolveZoneDescription(typeRaw)
            val label = if (humanHint != null) "$typeRaw ($humanHint)" else typeRaw
            val entry =
                SensorEntry(
                    id = "tz_${index}_$typeRaw",
                    order = 310 + index,
                    category = SensorCategory.SOC_THERMAL,
                    nameRes = R.string.s_tz_item,
                    customName = label,
                    value = "${"%.1f".format(tempC)} °C",
                    isSupported = true,
                )
            entry to (typeRaw to tempC)
        }

    private fun resolveZoneDescription(raw: String): String? {
        val key = raw.lowercase()
        val resId =
            when {
                key.startsWith("pa") -> R.string.tz_pa
                key.startsWith("cpu") -> R.string.tz_cpu
                key.startsWith("gpu") -> R.string.tz_gpu
                key.startsWith("aoss") -> R.string.tz_aoss
                key.startsWith("nps") || key.startsWith("npu") -> R.string.tz_npu
                key.startsWith("mdm") || key.contains("modem") -> R.string.tz_modem
                key.contains("wifi") || key.contains("wlan") -> R.string.tz_wifi
                key.contains("cam") -> R.string.tz_camera
                key.contains("video") -> R.string.tz_video
                key.contains("ddr") -> R.string.tz_ddr
                key.contains("usb") -> R.string.tz_usb
                key.contains("bat") -> R.string.tz_bat
                key.contains("conn") -> R.string.tz_conn
                key.contains("flash") -> R.string.tz_flash
                key.startsWith("pm") -> R.string.tz_pmic
                else -> return null
            }
        return context.getString(resId)
    }

    private fun readSysFile(path: String): String? =
        try {
            File(path).takeIf { it.exists() && it.canRead() }?.readText()?.trim()
        } catch (_: Exception) {
            null
        }
}
