package com.all1eexxx.sensoratlas.data.collector

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.annotation.RequiresApi
import com.all1eexxx.sensoratlas.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val RADIO_TAG = "RadioPowerCollector"

internal class RadioPowerSnapshot(
    context: Context,
) {
    var netType = "5G"
    var voiceStatus = context.getString(R.string.tel_home)
    var dataStatus = context.getString(R.string.tel_home)
    var meterStatus = context.getString(R.string.net_temp_not_metered)
    var signalStrength = "${context.getString(R.string.sig_great)} (4/4)"
    var callStatus = context.getString(R.string.val_idle)
    var lastSms = context.getString(R.string.tel_no_sms)
    var chargeLevel = 100
    var batteryHealth = context.getString(R.string.bat_good)
    var chargerConn = context.getString(R.string.val_none)
    var batteryStatus = context.getString(R.string.bat_discharging)
    var gpsEnabled = false
    var coords = "0.0000, 0.0000"
    var satellites = 0
    var playbackPoints = 0
}

internal inline fun safeRadioRun(
    label: String,
    block: () -> Unit,
) {
    try {
        block()
    } catch (e: Exception) {
        Log.w(RADIO_TAG, "$label skipped", e)
    }
}

internal fun parseBatteryIntent(
    context: Context,
    snap: RadioPowerSnapshot,
    intent: Intent,
) {
    val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    if (lvl >= 0) snap.chargeLevel = (lvl * 100) / scale
    snap.chargerConn =
        when (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> context.getString(R.string.bat_ac)
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> context.getString(R.string.bat_wireless)
            else -> context.getString(R.string.val_none)
        }
    snap.batteryHealth =
        when (intent.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> context.getString(R.string.bat_good)
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> context.getString(R.string.bat_failed)
            BatteryManager.BATTERY_HEALTH_DEAD -> context.getString(R.string.bat_dead)
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> context.getString(R.string.bat_overvoltage)
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> context.getString(R.string.bat_overheated)
            else -> "-"
        }
    snap.batteryStatus =
        when (intent.getIntExtra(BatteryManager.EXTRA_STATUS, 0)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> context.getString(R.string.bat_charging)
            BatteryManager.BATTERY_STATUS_DISCHARGING -> context.getString(R.string.bat_discharging)
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> context.getString(R.string.bat_not_charging)
            BatteryManager.BATTERY_STATUS_FULL -> context.getString(R.string.bat_full)
            else -> "-"
        }
}

@RequiresApi(31)
internal object Api31TelephonyHelper {
    @SuppressLint("MissingPermission")
    fun createCallback(
        context: Context,
        telephony: TelephonyManager,
        snap: RadioPowerSnapshot,
    ): TelephonyCallback =
        object :
            TelephonyCallback(),
            TelephonyCallback.SignalStrengthsListener,
            TelephonyCallback.ServiceStateListener,
            TelephonyCallback.CallStateListener,
            TelephonyCallback.DataConnectionStateListener {
            override fun onSignalStrengthsChanged(ss: SignalStrength) {
                snap.signalStrength = formatSignal(context, ss.level)
            }

            override fun onServiceStateChanged(ss: ServiceState) {
                snap.voiceStatus = formatServiceState(context, ss)
                snap.netType = mapNetType(telephony.dataNetworkType)
            }

            override fun onCallStateChanged(state: Int) {
                snap.callStatus = formatCallState(context, state)
            }

            override fun onDataConnectionStateChanged(
                state: Int,
                networkType: Int,
            ) {
                snap.netType = mapNetType(networkType)
                snap.dataStatus = formatDataState(context, state, telephony.isNetworkRoaming)
            }
        }
}

@Suppress("DEPRECATION")
internal object LegacyTelephonyHelper {
    @SuppressLint("MissingPermission")
    suspend fun register(
        context: Context,
        telephony: TelephonyManager,
        snap: RadioPowerSnapshot,
    ): () -> Unit {
        val listener =
            withContext(Dispatchers.Main) {
                object : android.telephony.PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onSignalStrengthsChanged(ss: SignalStrength?) {
                        val lvl = if (Build.VERSION.SDK_INT >= 28) (ss?.level ?: 0) else 3
                        snap.signalStrength = formatSignal(context, lvl)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(
                        state: Int,
                        phoneNumber: String?,
                    ) {
                        snap.callStatus = formatCallState(context, state)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onServiceStateChanged(ss: ServiceState?) {
                        if (ss == null) return
                        snap.voiceStatus = formatServiceState(context, ss)
                        snap.netType = mapNetType(telephony.dataNetworkType)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onDataConnectionStateChanged(
                        state: Int,
                        networkType: Int,
                    ) {
                        snap.netType = mapNetType(networkType)
                        snap.dataStatus = formatDataState(context, state, telephony.isNetworkRoaming)
                    }
                }
            }
        safeRadioRun("Legacy PhoneStateListener register") {
            telephony.listen(
                listener,
                android.telephony.PhoneStateListener.LISTEN_SIGNAL_STRENGTHS or
                    android.telephony.PhoneStateListener.LISTEN_SERVICE_STATE or
                    android.telephony.PhoneStateListener.LISTEN_DATA_CONNECTION_STATE or
                    android.telephony.PhoneStateListener.LISTEN_CALL_STATE,
            )
        }
        return {
            safeRadioRun("Legacy PhoneStateListener unregister") {
                telephony.listen(listener, android.telephony.PhoneStateListener.LISTEN_NONE)
            }
        }
    }
}

internal fun formatSignal(
    context: Context,
    level: Int,
): String {
    val resIds =
        listOf(R.string.sig_none, R.string.sig_poor, R.string.sig_moderate, R.string.sig_good, R.string.sig_great)
    val label = context.getString(resIds.getOrElse(level) { R.string.sig_none })
    return "$label ($level/4)"
}

internal fun formatCallState(
    context: Context,
    state: Int,
): String =
    when (state) {
        TelephonyManager.CALL_STATE_RINGING -> context.getString(R.string.tel_ringing)
        TelephonyManager.CALL_STATE_OFFHOOK -> context.getString(R.string.tel_offhook)
        else -> context.getString(R.string.val_idle)
    }

internal fun formatServiceState(
    context: Context,
    ss: ServiceState,
): String =
    when (ss.state) {
        ServiceState.STATE_IN_SERVICE -> context.getString(if (ss.roaming) R.string.tel_roaming else R.string.tel_home)
        ServiceState.STATE_OUT_OF_SERVICE -> context.getString(R.string.tel_searching)
        ServiceState.STATE_EMERGENCY_ONLY -> context.getString(R.string.tel_denied_sos)
        ServiceState.STATE_POWER_OFF -> context.getString(R.string.tel_unregistered)
        else -> "-"
    }

internal fun formatDataState(
    context: Context,
    state: Int,
    isRoaming: Boolean,
): String =
    when (state) {
        TelephonyManager.DATA_CONNECTED -> context.getString(if (isRoaming) R.string.tel_roaming else R.string.tel_home)
        TelephonyManager.DATA_CONNECTING -> context.getString(R.string.tel_searching)
        TelephonyManager.DATA_SUSPENDED -> context.getString(R.string.tel_denied)
        else -> context.getString(R.string.tel_unregistered)
    }

internal fun mapNetType(type: Int): String =
    when (type) {
        TelephonyManager.NETWORK_TYPE_GSM -> "GSM"

        TelephonyManager.NETWORK_TYPE_GPRS -> "GPRS"

        TelephonyManager.NETWORK_TYPE_EDGE -> "EDGE"

        TelephonyManager.NETWORK_TYPE_UMTS -> "UMTS"

        TelephonyManager.NETWORK_TYPE_HSDPA -> "HSDPA"

        TelephonyManager.NETWORK_TYPE_HSPA,
        TelephonyManager.NETWORK_TYPE_HSPAP,
        -> "HSCSD / HSPA"

        TelephonyManager.NETWORK_TYPE_LTE -> "LTE"

        TelephonyManager.NETWORK_TYPE_NR -> "5G"

        else -> "Full"
    }
