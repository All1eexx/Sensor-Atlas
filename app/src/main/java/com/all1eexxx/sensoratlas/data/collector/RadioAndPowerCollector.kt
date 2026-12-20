package com.all1eexxx.sensoratlas.data.collector

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.location.GnssStatus
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.data.tracker.ActiveProbeTracker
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

class RadioAndPowerCollector(
    private val context: Context,
) {
    @SuppressLint("MissingPermission")
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            val snap = RadioPowerSnapshot(context)
            val locManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val mainHandler = Handler(Looper.getMainLooper())
            snap.gpsEnabled = locManager.isProviderEnabled(LocationManager.GPS_PROVIDER)

            val receiver = createSystemReceiver(snap)
            registerCompatReceiver(receiver)

            val connManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val netCb = createNetworkCallback(snap)
            safeRadioRun("DefaultNetworkCallback register") { connManager.registerDefaultNetworkCallback(netCb) }

            val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            val unregisterTelephony = registerTelephonyObserver(telephony, snap)

            val locListener =
                LocationListener { loc ->
                    snap.coords = "${"%.5f".format(loc.latitude)}, ${"%.5f".format(loc.longitude)}"
                    snap.playbackPoints++
                }
            val gnssCb =
                object : GnssStatus.Callback() {
                    override fun onSatelliteStatusChanged(status: GnssStatus) {
                        snap.satellites = status.satelliteCount
                    }
                }
            var locationRegistered = false

            val hasUwb =
                Build.VERSION.SDK_INT >= 34 && context.packageManager.hasSystemFeature(PackageManager.FEATURE_UWB)
            val hasRtt =
                Build.VERSION.SDK_INT >= 28 && context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
            val bioReady = checkBiometricAvailable()

            val job =
                launch {
                    while (isActive) {
                        val wantLoc =
                            ActiveProbeTracker.locationEnabled.value &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                ) == PackageManager.PERMISSION_GRANTED
                        if (wantLoc && !locationRegistered) {
                            safeRadioRun("GPS/GNSS registration") {
                                locManager.requestLocationUpdates(
                                    LocationManager.GPS_PROVIDER,
                                    500L,
                                    0f,
                                    locListener,
                                    mainHandler.looper,
                                )
                                locManager.registerGnssStatusCallback(gnssCb, mainHandler)
                                locationRegistered = true
                            }
                        } else if (!wantLoc && locationRegistered) {
                            safeRadioRun("GPS/GNSS unregister") {
                                locManager.removeUpdates(locListener)
                                locManager.unregisterGnssStatusCallback(gnssCb)
                                locationRegistered = false
                            }
                        }
                        trySend(buildEntries(snap, hasUwb, hasRtt, bioReady, locationRegistered))
                        delay(300.milliseconds)
                    }
                }

            awaitClose {
                job.cancel()
                safeRadioRun("Receiver unregister") { context.unregisterReceiver(receiver) }
                safeRadioRun("NetworkCallback unregister") { connManager.unregisterNetworkCallback(netCb) }
                unregisterTelephony()
                if (locationRegistered) {
                    safeRadioRun("GPS/GNSS close") {
                        locManager.removeUpdates(locListener)
                        locManager.unregisterGnssStatusCallback(gnssCb)
                    }
                }
            }
        }.distinctUntilChanged()

    @SuppressLint("MissingPermission")
    private suspend fun registerTelephonyObserver(
        telephony: TelephonyManager,
        snap: RadioPowerSnapshot,
    ): () -> Unit {
        if (Build.VERSION.SDK_INT >= 31) {
            val cb = Api31TelephonyHelper.createCallback(context, telephony, snap)
            safeRadioRun("TelephonyCallback register") { telephony.registerTelephonyCallback(context.mainExecutor, cb) }
            return { safeRadioRun("TelephonyCallback unregister") { telephony.unregisterTelephonyCallback(cb) } }
        }
        return LegacyTelephonyHelper.register(context, telephony, snap)
    }

    private fun registerCompatReceiver(receiver: BroadcastReceiver) {
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction("android.provider.Telephony.SMS_RECEIVED")
                addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    private fun createSystemReceiver(snap: RadioPowerSnapshot) =
        object : BroadcastReceiver() {
            override fun onReceive(
                ctx: Context,
                intent: Intent,
            ) {
                when (intent.action ?: return) {
                    Intent.ACTION_BATTERY_CHANGED -> {
                        parseBatteryIntent(context, snap, intent)
                    }

                    "android.provider.Telephony.SMS_RECEIVED" -> {
                        snap.lastSms = context.getString(R.string.tel_sms_received)
                    }

                    LocationManager.PROVIDERS_CHANGED_ACTION -> {
                        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                        snap.gpsEnabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    }
                }
            }
        }

    private fun createNetworkCallback(snap: RadioPowerSnapshot) =
        object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(
                network: Network,
                caps: NetworkCapabilities,
            ) {
                val tempNotMetered =
                    Build.VERSION.SDK_INT >= 30 &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)
                snap.meterStatus =
                    when {
                        tempNotMetered -> context.getString(R.string.net_temp_not_metered)

                        caps.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_NOT_METERED,
                        ) -> context.getString(R.string.net_not_metered)

                        else -> context.getString(R.string.net_metered)
                    }
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) snap.netType = "Full (Wi-Fi)"
            }
        }

    private fun buildEntries(
        snap: RadioPowerSnapshot,
        hasUwb: Boolean,
        hasRtt: Boolean,
        bioReady: Boolean,
        locationRegistered: Boolean,
    ): List<SensorEntry> {
        val gpsFlag = context.getString(if (snap.gpsEnabled) R.string.val_on else R.string.val_off)
        val uwbText = context.getString(if (hasUwb) R.string.val_supported else R.string.val_not_supported)
        val rttText = context.getString(if (hasRtt) R.string.val_supported else R.string.val_not_supported)
        val bioText = context.getString(if (bioReady) R.string.val_ready else R.string.val_not_enrolled)
        val gpsText =
            if (locationRegistered) {
                context.getString(R.string.val_gps_fmt, gpsFlag, snap.coords, snap.playbackPoints, snap.satellites)
            } else {
                "$gpsFlag • ${context.getString(R.string.val_tap_to_test)}"
            }
        return listOf(
            SensorEntry(
                "net_type",
                10,
                SensorCategory.CELLULAR,
                R.string.s_net_type,
                value = snap.netType,
                isSupported = true,
            ),
            SensorEntry(
                "voice_stat",
                11,
                SensorCategory.CELLULAR,
                R.string.s_voice_stat,
                value = snap.voiceStatus,
                isSupported = true,
            ),
            SensorEntry(
                "meter_stat",
                12,
                SensorCategory.CELLULAR,
                R.string.s_meter_stat,
                value = snap.meterStatus,
                isSupported = true,
            ),
            SensorEntry(
                "sig_str",
                13,
                SensorCategory.CELLULAR,
                R.string.s_sig_str,
                value = snap.signalStrength,
                isSupported = true,
            ),
            SensorEntry(
                "data_stat",
                14,
                SensorCategory.CELLULAR,
                R.string.s_data_stat,
                value = snap.dataStatus,
                isSupported = true,
            ),
            SensorEntry(
                "bat_lvl",
                20,
                SensorCategory.BATTERY,
                R.string.s_bat_lvl,
                value = "${snap.chargeLevel}%",
                isSupported = true,
            ),
            SensorEntry(
                "bat_health",
                21,
                SensorCategory.BATTERY,
                R.string.s_bat_health,
                value = snap.batteryHealth,
                isSupported = true,
            ),
            SensorEntry(
                "bat_conn",
                22,
                SensorCategory.BATTERY,
                R.string.s_bat_conn,
                value = snap.chargerConn,
                isSupported = true,
            ),
            SensorEntry(
                "bat_stat",
                23,
                SensorCategory.BATTERY,
                R.string.s_bat_stat,
                value = snap.batteryStatus,
                isSupported = true,
            ),
            SensorEntry(
                "loc_gps",
                30,
                SensorCategory.LOCATION,
                R.string.s_loc_gps,
                value = gpsText,
                isSupported = true,
                actionLabelRes = if (locationRegistered) R.string.action_stop else R.string.action_test,
            ),
            SensorEntry(
                "loc_uwb",
                31,
                SensorCategory.LOCATION,
                R.string.s_loc_uwb,
                value = uwbText,
                isSupported = hasUwb,
            ),
            SensorEntry(
                "loc_rtt",
                32,
                SensorCategory.LOCATION,
                R.string.s_loc_rtt,
                value = rttText,
                isSupported = hasRtt,
            ),
            SensorEntry(
                "phone_call",
                35,
                SensorCategory.AUDIO_INPUT,
                R.string.s_phone_call,
                value = "${snap.callStatus} • ${snap.lastSms}",
                isSupported = true,
            ),
            SensorEntry(
                "bio_fp",
                98,
                SensorCategory.BIOMETRICS,
                R.string.s_bio_fp,
                value = bioText,
                isSupported = bioReady,
                actionLabelRes = R.string.action_test,
            ),
        )
    }

    private fun checkBiometricAvailable(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) {
            val bm = context.getSystemService(Context.BIOMETRIC_SERVICE) as? BiometricManager
            bm?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        }
}
