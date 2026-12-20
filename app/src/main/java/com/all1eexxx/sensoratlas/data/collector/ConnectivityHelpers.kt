package com.all1eexxx.sensoratlas.data.collector

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.security.advancedprotection.AdvancedProtectionManager
import com.all1eexxx.sensoratlas.R
import java.net.Inet4Address

internal fun readWifiSummary(
    context: Context,
    cm: ConnectivityManager,
    wm: WifiManager,
): String {
    val active = cm.activeNetwork
    val caps = if (active != null) cm.getNetworkCapabilities(active) else null
    if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) {
        return context.getString(R.string.val_off)
    }
    val info =
        if (Build.VERSION.SDK_INT >= 29) {
            caps.transportInfo as? WifiInfo
        } else {
            @Suppress("DEPRECATION")
            wm.connectionInfo
        }
    val rssi = info?.rssi ?: -127
    val freq = info?.frequency ?: 0
    val standard =
        if (Build.VERSION.SDK_INT >= 30) {
            when (info?.wifiStandard) {
                6 -> "Wi-Fi 6 (802.11ax)"
                7 -> "Wi-Fi 7 (802.11be)"
                5 -> "Wi-Fi 5 (802.11ac)"
                4 -> "Wi-Fi 4 (802.11n)"
                else -> "Wi-Fi"
            }
        } else {
            "Wi-Fi"
        }
    return context.getString(R.string.val_wifi_fmt, standard, freq, rssi)
}

internal fun readBluetoothSummary(context: Context): Pair<String, Boolean> {
    val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter = bm?.adapter ?: return context.getString(R.string.val_not_supported) to false
    return if (adapter.isEnabled) {
        context.getString(R.string.val_bt_on) to true
    } else {
        context.getString(R.string.val_off) to true
    }
}

internal fun readNfcSummary(context: Context): Pair<String, Boolean> {
    val adapter =
        NfcAdapter.getDefaultAdapter(context)
            ?: return context.getString(R.string.val_not_supported) to false
    val hce = context.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
    val state = context.getString(if (adapter.isEnabled) R.string.val_on else R.string.val_off)
    return if (hce) "$state (HCE)" to true else state to true
}

internal fun readIrSummary(context: Context): Pair<String, Boolean> {
    val ir = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
    val hasIr = ir?.hasIrEmitter() == true
    return context.getString(if (hasIr) R.string.val_supported else R.string.val_not_supported) to hasIr
}

internal fun readVibrationSummary(context: Context): Pair<String, Boolean> {
    @Suppress("DEPRECATION")
    val vib =
        if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    if (!vib.hasVibrator()) return context.getString(R.string.val_not_supported) to false
    val isHd =
        Build.VERSION.SDK_INT >= 30 &&
            vib.hasAmplitudeControl() &&
            vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
    return context.getString(if (isHd) R.string.hap_hd else R.string.hap_std) to true
}

internal fun readDndSummary(context: Context): String {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return when (nm.currentInterruptionFilter) {
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> context.getString(R.string.dnd_priority)
        NotificationManager.INTERRUPTION_FILTER_NONE -> context.getString(R.string.dnd_none)
        NotificationManager.INTERRUPTION_FILTER_ALARMS -> context.getString(R.string.dnd_alarms)
        else -> context.getString(R.string.dnd_all)
    }
}

internal fun readPowerSummary(context: Context): String {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val save = context.getString(if (pm.isPowerSaveMode) R.string.val_on else R.string.val_off)
    val screen = context.getString(if (pm.isInteractive) R.string.val_on else R.string.val_off)
    return context.getString(R.string.val_power_fmt, save, screen)
}

@SuppressLint("WrongConstant")
internal fun readDeveloperAndSecuritySummary(context: Context): String {
    val adb = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
    val dev = Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    val advProtect =
        if (Build.VERSION.SDK_INT >= 36) {
            try {
                val apm = context.getSystemService("advanced_protection") as? AdvancedProtectionManager
                if (apm?.isAdvancedProtectionEnabled == true) " • AdvProtect: ON" else ""
            } catch (_: Exception) {
                ""
            }
        } else {
            ""
        }
    return "Dev: ${if (dev) "ON" else "OFF"} • ADB: ${if (adb) "ON" else "OFF"}$advProtect"
}

internal fun readNetworkDetailsSummary(
    context: Context,
    cm: ConnectivityManager,
): Pair<String, String> {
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
    val downMbps = (caps?.linkDownstreamBandwidthKbps ?: 0) / 1000
    val upMbps = (caps?.linkUpstreamBandwidthKbps ?: 0) / 1000
    return context.getString(R.string.val_net_fmt, transport, ipv4) to "↓ $downMbps Mbps / ↑ $upMbps Mbps"
}

internal fun readVisiblePackagesCount(context: Context): Int =
    try {
        if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0)).size
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstalledPackages(0).size
        }
    } catch (_: Exception) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.runningAppProcesses?.size ?: 1
    }
