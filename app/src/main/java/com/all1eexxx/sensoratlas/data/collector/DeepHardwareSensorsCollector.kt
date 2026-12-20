package com.all1eexxx.sensoratlas.data.collector

import android.app.WallpaperManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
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
import java.net.Inet4Address
import kotlin.time.Duration.Companion.milliseconds

class DeepHardwareSensorsCollector(
    private val context: Context,
) {
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

            var rawAcc = "-"
            var rawMag = "-"
            val listener =
                object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val text = event.values.take(3).joinToString(" | ") { "%.2f".format(it) }
                        when (event.sensor.type) {
                            Sensor.TYPE_ACCELEROMETER -> rawAcc = "$text m/s²"
                            Sensor.TYPE_MAGNETIC_FIELD -> rawMag = "$text µT"
                        }
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor?,
                        accuracy: Int,
                    ) = Unit
                }
            sm
                .getDefaultSensor(
                    Sensor.TYPE_ACCELEROMETER,
                )?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let {
                sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
            }

            val job =
                launch {
                    while (isActive) {
                        val netInfo = readSafeNetworkInfo(cm)
                        trySend(
                            listOf(
                                SensorEntry(
                                    "deep_wall",
                                    113,
                                    SensorCategory.SYSTEM_SECURITY,
                                    R.string.s_deep_wall,
                                    value = readWallpaperColor(),
                                    isSupported = true,
                                ),
                                SensorEntry(
                                    "deep_net",
                                    15,
                                    SensorCategory.CELLULAR,
                                    R.string.s_deep_net,
                                    value = netInfo.first,
                                    isSupported = true,
                                ),
                                SensorEntry(
                                    "deep_speed",
                                    16,
                                    SensorCategory.CELLULAR,
                                    R.string.s_deep_speed,
                                    value = netInfo.second,
                                    isSupported = true,
                                ),
                                SensorEntry(
                                    "deep_comp",
                                    47,
                                    SensorCategory.MOTION,
                                    R.string.s_deep_comp,
                                    value = rawMag,
                                    isSupported =
                                        rawMag != "-",
                                ),
                                SensorEntry(
                                    "deep_acc",
                                    48,
                                    SensorCategory.MOTION,
                                    R.string.s_deep_acc,
                                    value = rawAcc,
                                    isSupported =
                                        rawAcc != "-",
                                ),
                            ),
                        )
                        delay(1000.milliseconds)
                    }
                }
            awaitClose {
                job.cancel()
                sm.unregisterListener(listener)
            }
        }.distinctUntilChanged()

    private fun readSafeNetworkInfo(cm: ConnectivityManager): Pair<String, String> {
        val active = cm.activeNetwork
        val caps = if (active != null) cm.getNetworkCapabilities(active) else null
        val transport =
            when {
                caps == null -> context.getString(R.string.net_offline)
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> context.getString(R.string.net_cellular)
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> "Other"
            }
        val linkProps = if (active != null) cm.getLinkProperties(active) else null
        val ipv4 =
            linkProps
                ?.linkAddresses
                ?.map { it.address }
                ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress ?: "-"
        val down = (caps?.linkDownstreamBandwidthKbps ?: 0) / 1000
        val up = (caps?.linkUpstreamBandwidthKbps ?: 0) / 1000
        return context.getString(R.string.val_net_fmt, transport, ipv4) to "↓ $down Mbps / ↑ $up Mbps"
    }

    private fun readWallpaperColor(): String {
        if (Build.VERSION.SDK_INT < 27) return "-"
        return try {
            val argb =
                WallpaperManager
                    .getInstance(context)
                    .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                    ?.primaryColor
                    ?.toArgb()
            if (argb != null) "#%06X".format(0xFFFFFF and argb) else "-"
        } catch (_: Exception) {
            "-"
        }
    }
}
