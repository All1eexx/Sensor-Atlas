package com.all1eexxx.sensoratlas.data.collector

import android.Manifest
import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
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
import java.net.NetworkInterface
import kotlin.time.Duration.Companion.milliseconds

private const val DEEP_TAG = "DeepSystemCollector"

class DeepSystemCollector(
    private val context: Context,
) {
    @SuppressLint("MissingPermission")
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            var speedKmh = 0f
            var bearingDeg = 0f
            val unregisterGps =
                registerGpsSpeedObserver { speed, bearing ->
                    speedKmh = speed
                    bearingDeg = bearing
                }

            val mcastState = readMulticastSupportState()
            val job =
                launch {
                    while (isActive) {
                        trySend(buildEntries(speedKmh, bearingDeg, mcastState))
                        delay(800.milliseconds)
                    }
                }

            awaitClose {
                job.cancel()
                unregisterGps()
            }
        }.distinctUntilChanged()

    @SuppressLint("MissingPermission")
    private fun registerGpsSpeedObserver(onSpeedUpdate: (Float, Float) -> Unit): () -> Unit {
        val mainHandler = Handler(Looper.getMainLooper())
        val locManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val locListener =
            LocationListener { loc ->
                onSpeedUpdate(loc.speed * 3.6f, loc.bearing)
            }
        try {
            locManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                500L,
                0f,
                locListener,
                mainHandler.looper,
            )
        } catch (e: Exception) {
            Log.w(DEEP_TAG, "GPS speed updates skipped", e)
        }
        return {
            try {
                locManager.removeUpdates(locListener)
            } catch (e: Exception) {
                Log.w(DEEP_TAG, "GPS removeUpdates skipped", e)
            }
        }
    }

    private fun readMulticastSupportState(): String {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock =
            try {
                wifiManager.createMulticastLock("SensorAtlasLock")
            } catch (_: Exception) {
                null
            }
        return context.getString(if (lock != null) R.string.val_ready else R.string.val_none)
    }

    private fun buildEntries(
        speedKmh: Float,
        bearingDeg: Float,
        mcastState: String,
    ): List<SensorEntry> =
        listOf(
            SensorEntry(
                id = "deep_speed",
                order = 33,
                category = SensorCategory.LOCATION,
                nameRes = R.string.s_deep_speed,
                value = "${"%.1f".format(speedKmh)} km/h • ${bearingDeg.toInt()}°",
                isSupported = true,
            ),
            SensorEntry(
                id = "deep_comp",
                order = 114,
                category = SensorCategory.SYSTEM_SECURITY,
                nameRes = R.string.s_deep_comp,
                value = readCompanionDevices(),
                isSupported = true,
            ),
            SensorEntry(
                id = "deep_net",
                order = 19,
                category = SensorCategory.WIRELESS,
                nameRes = R.string.s_deep_net,
                value = context.getString(R.string.val_net_fmt, readLocalIp(), mcastState),
                isSupported = true,
            ),
            SensorEntry(
                id = "deep_wall",
                order = 3,
                category = SensorCategory.DISPLAYS,
                nameRes = R.string.s_deep_wall,
                value = readWallpaperHints(),
                isSupported = true,
            ),
            SensorEntry(
                id = "deep_acc",
                order = 115,
                category = SensorCategory.USER_DATA,
                nameRes = R.string.s_deep_acc,
                value = readAccountsSummary(),
                isSupported = true,
            ),
        )

    @Suppress("DEPRECATION")
    private fun readCompanionDevices(): String {
        val cdm =
            context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager
                ?: return "-"
        return try {
            val count = if (Build.VERSION.SDK_INT >= 33) cdm.myAssociations.size else cdm.associations.size
            context.getString(R.string.val_connected_cnt, count)
        } catch (_: Exception) {
            "0"
        }
    }

    private fun readLocalIp(): String =
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val linkProps = cm.activeNetwork?.let { cm.getLinkProperties(it) }
            linkProps
                ?.linkAddresses
                ?.map { it.address }
                ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress ?: "-"
        } catch (_: Exception) {
            "-"
        }

    private fun readWallpaperHints(): String {
        if (Build.VERSION.SDK_INT < 27) return "Android 8.1+"
        return try {
            val wm = WallpaperManager.getInstance(context)
            val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            if (colors != null) {
                String.format("#%06X", 0xFFFFFF and colors.primaryColor.toArgb())
            } else {
                context.getString(R.string.val_none)
            }
        } catch (_: Exception) {
            "-"
        }
    }

    private fun readAccountsSummary(): String {
        val granted =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.GET_ACCOUNTS,
            ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return "-"
        return try {
            val accounts = AccountManager.get(context).accounts
            context.getString(R.string.val_acc_fmt, accounts.size, accounts.map { it.type }.distinct().size)
        } catch (_: Exception) {
            "0"
        }
    }
}
