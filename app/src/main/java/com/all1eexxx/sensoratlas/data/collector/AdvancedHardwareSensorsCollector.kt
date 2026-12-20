package com.all1eexxx.sensoratlas.data.collector

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.GnssStatus
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.util.Log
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

private const val ADV_HW_TAG = "AdvHwCollector"

class AdvancedHardwareSensorsCollector(private val context: Context) {

    @SuppressLint("MissingPermission")
    fun observe(): Flow<List<SensorEntry>> = callbackFlow {
        val mainHandler = Handler(Looper.getMainLooper())
        val locManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

        val tapToTest = context.getString(R.string.val_tap_to_test)
        var gnssSummary = tapToTest
        var gpsAccSummary = tapToTest
        var locationRegistered = false

        val gnssCb = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                gnssSummary = formatGnssConstellations(status)
            }
        }
        val locListener = LocationListener { loc ->
            val hAcc = "%.1f".format(loc.accuracy)
            val vAcc = if (loc.hasVerticalAccuracy()) "%.1f".format(loc.verticalAccuracyMeters) else "-"
            val alt = if (loc.hasAltitude()) "${loc.altitude.toInt()} m" else "-"
            gpsAccSummary = "H: ±$hAcc m • V: ±$vAcc m • Alt: $alt"
        }

        var orientText = "-"
        var orientAxes: List<Float>? = null
        val unregisterEuler = registerEulerOrientation { text, axes ->
            orientText = text
            orientAxes = axes
        }

        val camMatrixInfo = readAllCameraMatrices(context)
        val camFovInfo = readCameraFovDegrees(context)
        val bioSpecInfo = readBiometricHardwareSpec(context)
        val drmInfo = readWidevineDrmInfo()
        val codecsInfo = readHardwareVideoCodecs()
        val featuresInfo = readSystemFeaturesSummary(context)

        val job = launch {
            while (isActive) {
                val wantLoc = ActiveProbeTracker.locationEnabled.value &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (wantLoc && !locationRegistered) {
                    try {
                        locManager.registerGnssStatusCallback(gnssCb, mainHandler)
                        locManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locListener, mainHandler.looper)
                        locationRegistered = true
                        gnssSummary = context.getString(R.string.val_waiting)
                        gpsAccSummary = context.getString(R.string.val_waiting)
                    } catch (e: Exception) {
                        Log.w(ADV_HW_TAG, "GNSS/Location listeners skipped", e)
                    }
                } else if (!wantLoc && locationRegistered) {
                    try {
                        locManager.unregisterGnssStatusCallback(gnssCb)
                        locManager.removeUpdates(locListener)
                    } catch (e: Exception) {
                        Log.w(ADV_HW_TAG, "GNSS/Location unregister skipped", e)
                    }
                    locationRegistered = false
                    gnssSummary = tapToTest
                    gpsAccSummary = tapToTest
                }

                val gamepad = readExternalControllers(context)
                val midi = readMidiControllers(context)
                val cellRf = if (wantLoc) readCellularRfTelemetry(context, telephony) else tapToTest
                val locBtnRes = if (locationRegistered) R.string.action_stop else R.string.action_test

                trySend(
                    listOf(
                        SensorEntry("adv_disp_hz", 2, SensorCategory.DISPLAYS, R.string.s_disp_hz, value = readDisplayRefreshRate(displayManager), isSupported = true),
                        SensorEntry("adv_cell_rf", 14, SensorCategory.CELLULAR, R.string.s_adv_cell_rf, value = cellRf, isSupported = true, actionLabelRes = locBtnRes),
                        SensorEntry("adv_gnss_const", 33, SensorCategory.LOCATION, R.string.s_adv_gnss_const, value = gnssSummary, isSupported = true, actionLabelRes = locBtnRes),
                        SensorEntry("adv_gnss_acc", 34, SensorCategory.LOCATION, R.string.s_adv_gnss_acc, value = gpsAccSummary, isSupported = true, actionLabelRes = locBtnRes),
                        SensorEntry("adv_cam_matrix", 28, SensorCategory.OPTICS, R.string.s_adv_cam_matrix, value = camMatrixInfo, isSupported = camMatrixInfo != "-"),
                        SensorEntry("adv_cam_fov", 29, SensorCategory.OPTICS, R.string.s_opt_fov, value = camFovInfo, isSupported = camFovInfo != "-"),
                        SensorEntry("adv_orient_3d", 43, SensorCategory.MOTION, R.string.s_mot_orientation_deg, value = orientText, isSupported = orientText != "-", axes = orientAxes),
                        SensorEntry("adv_gamepad", 123, SensorCategory.TOUCH_STYLUS, R.string.s_adv_gamepad, value = gamepad.first, isSupported = gamepad.second),
                        SensorEntry("adv_audio_dac", 39, SensorCategory.AUDIO_INPUT, R.string.s_adv_audio_dac, value = readAudioOutputsAndRates(context), isSupported = true),
                        SensorEntry("adv_midi", 40, SensorCategory.AUDIO_INPUT, R.string.s_adv_midi, value = midi.first, isSupported = midi.second),
                        SensorEntry("adv_bio_spec", 99, SensorCategory.BIOMETRICS, R.string.s_adv_bio_spec, value = bioSpecInfo, isSupported = bioSpecInfo != "-"),
                        SensorEntry("adv_drm", 109, SensorCategory.SYSTEM_SECURITY, R.string.s_sys_drm, value = drmInfo, isSupported = drmInfo != "-"),
                        SensorEntry("adv_codecs", 110, SensorCategory.SYSTEM_SECURITY, R.string.s_sys_codecs, value = codecsInfo, isSupported = true),
                        SensorEntry("adv_features", 111, SensorCategory.SYSTEM_SECURITY, R.string.s_sys_features, value = featuresInfo, isSupported = true),
                        SensorEntry("adv_usb_bus", 115, SensorCategory.SYSTEM_SECURITY, R.string.s_sys_usb_detail, value = readUsbBusDevices(context), isSupported = true),
                    ),
                )
                delay(500.milliseconds)
            }
        }

        awaitClose {
            job.cancel()
            if (locationRegistered) {
                try {
                    locManager.unregisterGnssStatusCallback(gnssCb)
                    locManager.removeUpdates(locListener)
                } catch (_: Exception) {
                }
            }
            unregisterEuler()
        }
    }.distinctUntilChanged()

    private fun registerEulerOrientation(onUpdate: (String, List<Float>) -> Unit): () -> Unit {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (acc == null || mag == null) return {}

        var lastAcc: FloatArray? = null
        var lastMag: FloatArray? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) lastAcc = event.values.clone()
                if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) lastMag = event.values.clone()
                val a = lastAcc ?: return
                val m = lastMag ?: return
                computeEulerAngles(a, m)?.let { (text, axes) -> onUpdate(text, axes) }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, acc, SensorManager.SENSOR_DELAY_UI)
        sm.registerListener(listener, mag, SensorManager.SENSOR_DELAY_UI)
        return { sm.unregisterListener(listener) }
    }
}
