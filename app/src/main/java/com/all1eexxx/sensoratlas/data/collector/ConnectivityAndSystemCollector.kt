package com.all1eexxx.sensoratlas.data.collector

import android.app.WallpaperManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Build
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.data.tracker.ScreenCaptureTracker
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class ConnectivityAndSystemCollector(
    private val context: Context,
    private val screenTracker: ScreenCaptureTracker,
) {
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val irSummary = readIrSummary(context)

            var rawAcc = "-"
            var rawMag = "-"
            val rawListener =
                object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val formatted = event.values.take(3).joinToString(" | ") { "%.2f".format(it) }
                        when (event.sensor.type) {
                            Sensor.TYPE_ACCELEROMETER -> rawAcc = "$formatted m/s²"
                            Sensor.TYPE_MAGNETIC_FIELD -> rawMag = "$formatted µT"
                        }
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor?,
                        accuracy: Int,
                    ) = Unit
                }
            sm
                .getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                ?.let { sm.registerListener(rawListener, it, SensorManager.SENSOR_DELAY_UI) }
            sm
                .getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
                ?.let { sm.registerListener(rawListener, it, SensorManager.SENSOR_DELAY_UI) }

            val job =
                launch {
                    while (isActive) {
                        trySend(buildEntries(cm, wm, irSummary, rawAcc, rawMag))
                        delay(800.milliseconds)
                    }
                }
            awaitClose {
                job.cancel()
                sm.unregisterListener(rawListener)
            }
        }.distinctUntilChanged()

    private fun buildEntries(
        cm: ConnectivityManager,
        wm: WifiManager,
        ir: Pair<String, Boolean>,
        rawAcc: String,
        rawMag: String,
    ): List<SensorEntry> {
        val bt = readBluetoothSummary(context)
        val nfc = readNfcSummary(context)
        val vib = readVibrationSummary(context)
        val netDetail = readNetworkDetailsSummary(context, cm)
        val wallText = readWallpaperHex(context)
        val yesStr = context.getString(R.string.val_on)
        val noStr = context.getString(R.string.val_off)
        val scrText =
            context.getString(
                R.string.val_scr_fmt,
                screenTracker.screenshotsCount.value,
                if (screenTracker.isScreenRecording.value) yesStr else noStr,
            )

        return listOf(
            SensorEntry(
                "wl_wifi",
                100,
                SensorCategory.WIRELESS,
                R.string.s_wl_wifi,
                value = readWifiSummary(context, cm, wm),
                isSupported = true,
            ),
            SensorEntry(
                "wl_bt",
                101,
                SensorCategory.WIRELESS,
                R.string.s_wl_bt,
                value = bt.first,
                isSupported = bt.second,
            ),
            SensorEntry(
                "wl_nfc",
                102,
                SensorCategory.WIRELESS,
                R.string.s_wl_nfc,
                value = nfc.first,
                isSupported = nfc.second,
            ),
            SensorEntry(
                "wl_ir",
                103,
                SensorCategory.WIRELESS,
                R.string.s_wl_ir,
                value = ir.first,
                isSupported = ir.second,
                actionLabelRes = if (ir.second) R.string.action_signal else null,
            ),
            SensorEntry(
                "sys_vib",
                104,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_vib,
                value = vib.first,
                isSupported = vib.second,
                actionLabelRes = if (vib.second) R.string.action_vibrate else null,
            ),
            SensorEntry(
                "sys_dnd",
                105,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_dnd,
                value = readDndSummary(context),
                isSupported = true,
            ),
            SensorEntry(
                "sys_power",
                106,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_power,
                value = readPowerSummary(context),
                isSupported = true,
            ),
            SensorEntry(
                "sys_adv",
                107,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_adv,
                value = readDeveloperAndSecuritySummary(context),
                isSupported = true,
            ),
            SensorEntry(
                "sys_pkgs",
                108,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_pkgs,
                value = "${readVisiblePackagesCount(context)}",
                isSupported = true,
            ),
            SensorEntry(
                "sys_scr",
                112,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_scr,
                value = scrText,
                isSupported = true,
            ),
            SensorEntry(
                "conn_wall",
                113,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_deep_wall,
                value = wallText,
                isSupported = true,
            ),
            SensorEntry(
                "conn_net",
                15,
                SensorCategory.CELLULAR,
                R.string.s_deep_net,
                value = netDetail.first,
                isSupported = true,
            ),
            SensorEntry(
                "conn_speed",
                16,
                SensorCategory.CELLULAR,
                R.string.s_deep_speed,
                value = netDetail.second,
                isSupported = true,
            ),
            SensorEntry(
                "conn_comp",
                47,
                SensorCategory.MOTION,
                R.string.s_deep_comp,
                value = rawMag,
                isSupported = rawMag != "-",
            ),
            SensorEntry(
                "conn_acc",
                48,
                SensorCategory.MOTION,
                R.string.s_deep_acc,
                value = rawAcc,
                isSupported = rawAcc != "-",
            ),
        )
    }

    private fun readWallpaperHex(context: Context): String {
        if (Build.VERSION.SDK_INT < 27) return "-"
        return try {
            val wm = WallpaperManager.getInstance(context)
            val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            val argb = colors?.primaryColor?.toArgb()
            if (argb != null) "#%06X".format(0xFFFFFF and argb) else "-"
        } catch (_: Exception) {
            "-"
        }
    }
}
