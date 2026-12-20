package com.all1eexxx.sensoratlas.data.collector

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.nfc.NfcManager
import android.os.Build
import android.os.PowerManager
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds

private const val CONN_TAG = "ConnSystemCollector"

private data class SystemSnapshot(
    val wifiText: String,
    val btAdapter: BluetoothAdapter?,
    val bleCount: Int,
    val nfcAdapter: NfcAdapter?,
    val irInfo: String?,
    val hapticsInfo: String,
    val hasVibrator: Boolean,
    val dndStatus: String,
    val powerManager: PowerManager,
)

class ConnectivityAndSystemCollector(
    private val context: Context,
    private val screenTracker: ScreenCaptureTracker,
) {
    @SuppressLint("MissingPermission")
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            val bleDevices = ConcurrentHashMap.newKeySet<String>()
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val btAdapter = btManager?.adapter
            val bleScanner = btAdapter?.bluetoothLeScanner

            val scanCallback =
                object : ScanCallback() {
                    override fun onScanResult(
                        callbackType: Int,
                        result: ScanResult,
                    ) {
                        result.device?.address?.let { bleDevices.add(it) }
                    }
                }
            try {
                bleScanner?.startScan(scanCallback)
            } catch (e: Exception) {
                Log.w(CONN_TAG, "BLE scan start skipped", e)
            }

            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val nfcAdapter = (context.getSystemService(Context.NFC_SERVICE) as? NfcManager)?.defaultAdapter
            val irManager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
            val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val vibrator = resolveVibrator()

            val irInfo = readIrInfo(irManager)
            val hapticsInfo = readHapticsInfo(vibrator)

            val job =
                launch {
                    while (isActive) {
                        val snap =
                            SystemSnapshot(
                                wifiText = readWifiInfo(wifiManager),
                                btAdapter = btAdapter,
                                bleCount = bleDevices.size,
                                nfcAdapter = nfcAdapter,
                                irInfo = irInfo,
                                hapticsInfo = hapticsInfo,
                                hasVibrator = vibrator.hasVibrator(),
                                dndStatus = readDndStatus(notifManager),
                                powerManager = powerManager,
                            )
                        trySend(buildEntries(snap))
                        delay(450.milliseconds)
                    }
                }

            awaitClose {
                job.cancel()
                try {
                    bleScanner?.stopScan(scanCallback)
                } catch (e: Exception) {
                    Log.w(CONN_TAG, "BLE scan stop skipped", e)
                }
            }
        }.distinctUntilChanged()

    private fun buildEntries(snap: SystemSnapshot): List<SensorEntry> {
        val onStr = context.getString(R.string.val_on)
        val offStr = context.getString(R.string.val_off)

        val btState =
            when {
                snap.btAdapter == null -> "-"
                snap.btAdapter.isEnabled -> context.getString(R.string.val_bt_on, snap.bleCount)
                else -> offStr
            }
        val nfcState =
            when {
                snap.nfcAdapter == null -> "-"
                snap.nfcAdapter.isEnabled -> "$onStr (HCE)"
                else -> offStr
            }
        val powerText =
            context.getString(
                R.string.val_power_fmt,
                if (snap.powerManager.isPowerSaveMode) onStr else offStr,
                if (snap.powerManager.isDeviceIdleMode) onStr else offStr,
            )
        val devOpts =
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val adbOn = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        val advText =
            "Dev: ${if (devOpts) onStr else offStr} • ADB: ${if (adbOn) onStr else offStr} • ${readAdvancedProtection()}"
        val pkgCount = readPackagesCount()
        val scrText =
            context.getString(
                R.string.val_scr_fmt,
                screenTracker.screenshotsCount.value,
                if (screenTracker.isScreenRecording.value) onStr else offStr,
            )

        return listOf(
            SensorEntry(
                "wl_wifi",
                15,
                SensorCategory.WIRELESS,
                R.string.s_wl_wifi,
                value = snap.wifiText,
                isSupported = true,
            ),
            SensorEntry(
                "wl_bt",
                16,
                SensorCategory.WIRELESS,
                R.string.s_wl_bt,
                value = btState,
                isSupported = snap.btAdapter != null,
            ),
            SensorEntry(
                "wl_nfc",
                17,
                SensorCategory.WIRELESS,
                R.string.s_wl_nfc,
                value = nfcState,
                isSupported = snap.nfcAdapter != null,
            ),
            SensorEntry(
                "wl_ir",
                18,
                SensorCategory.WIRELESS,
                R.string.s_wl_ir,
                value = snap.irInfo ?: "-",
                isSupported = snap.irInfo != null,
                actionLabelRes = if (snap.irInfo != null) R.string.action_test else null,
            ),
            SensorEntry(
                "sys_vib",
                103,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_vib,
                value = if (snap.hasVibrator) snap.hapticsInfo else "-",
                isSupported = snap.hasVibrator,
                actionLabelRes = if (snap.hasVibrator) R.string.action_test else null,
            ),
            SensorEntry(
                "sys_dnd",
                104,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_dnd,
                value = snap.dndStatus,
                isSupported = true,
            ),
            SensorEntry(
                "sys_power",
                105,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_power,
                value = powerText,
                isSupported = true,
            ),
            SensorEntry(
                "sys_adv",
                106,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_adv,
                value = advText,
                isSupported = true,
            ),
            SensorEntry(
                "sys_pkgs",
                107,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_pkgs,
                value = "$pkgCount",
                isSupported = true,
            ),
            SensorEntry(
                "sys_scr",
                108,
                SensorCategory.SYSTEM_SECURITY,
                R.string.s_sys_scr,
                value = scrText,
                isSupported = true,
            ),
        )
    }

    @Suppress("DEPRECATION")
    private fun readWifiInfo(wm: WifiManager): String {
        if (!wm.isWifiEnabled) return context.getString(R.string.val_off)
        val info: WifiInfo? = wm.connectionInfo
        val freq = info?.frequency ?: 0
        val speed = info?.linkSpeed ?: 0
        val rssi = info?.rssi ?: -127
        return if (freq > 0) {
            context.getString(R.string.val_wifi_fmt, freq, speed, rssi)
        } else {
            context.getString(R.string.val_on)
        }
    }

    private fun readIrInfo(ir: ConsumerIrManager?): String? {
        if (ir == null || !ir.hasIrEmitter()) return null
        val freqs =
            ir.carrierFrequencies?.joinToString(", ") {
                "${it.minFrequency / 1000}-${it.maxFrequency / 1000} kHz"
            }
        return freqs ?: context.getString(R.string.val_supported)
    }

    @Suppress("DEPRECATION")
    private fun resolveVibrator(): Vibrator =
        if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    private fun readHapticsInfo(vibrator: Vibrator): String {
        val resId = if (vibrator.hasAmplitudeControl()) R.string.hap_hd else R.string.hap_std
        return context.getString(resId)
    }

    private fun readDndStatus(nm: NotificationManager): String {
        val resId =
            when (nm.currentInterruptionFilter) {
                NotificationManager.INTERRUPTION_FILTER_ALL -> R.string.dnd_all
                NotificationManager.INTERRUPTION_FILTER_PRIORITY -> R.string.dnd_priority
                NotificationManager.INTERRUPTION_FILTER_NONE -> R.string.dnd_none
                NotificationManager.INTERRUPTION_FILTER_ALARMS -> R.string.dnd_alarms
                else -> return "-"
            }
        return context.getString(resId)
    }

    private fun readAdvancedProtection(): String {
        if (Build.VERSION.SDK_INT < 36) return "Android 16+"
        return try {
            val svc = context.getSystemService("advanced_protection")
            val enabled = svc?.javaClass?.getMethod("isAdvancedProtectionEnabled")?.invoke(svc) as? Boolean
            context.getString(if (enabled == true) R.string.val_on else R.string.val_off)
        } catch (_: Exception) {
            context.getString(R.string.val_off)
        }
    }

    @Suppress("DEPRECATION")
    private fun readPackagesCount(): Int =
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0)).size
            } else {
                context.packageManager.getInstalledPackages(0).size
            }
        } catch (_: Exception) {
            0
        }
}
