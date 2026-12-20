package com.all1eexxx.sensoratlas.data.collector

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.SensorManager
import android.hardware.biometrics.BiometricManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.hardware.usb.UsbManager
import android.location.GnssStatus
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaCodecList
import android.media.MediaDrm
import android.media.midi.MidiManager
import android.os.Build
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import android.view.Display
import android.view.InputDevice
import androidx.core.content.ContextCompat
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.data.tracker.GnssSkyplotStore
import java.util.UUID
import kotlin.math.atan

private val WIDEVINE_UUID = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)

internal fun computeEulerAngles(
    acc: FloatArray,
    mag: FloatArray,
): Pair<String, List<Float>>? {
    val rMat = FloatArray(9)
    val iMat = FloatArray(9)
    if (!SensorManager.getRotationMatrix(rMat, iMat, acc, mag)) return null
    val orient = FloatArray(3)
    SensorManager.getOrientation(rMat, orient)
    val azimuth = ((Math.toDegrees(orient[0].toDouble()) + 360.0) % 360.0).toFloat()
    val pitch = Math.toDegrees(orient[1].toDouble()).toFloat()
    val roll = Math.toDegrees(orient[2].toDouble()).toFloat()
    val text = "Azimuth: ${"%.1f".format(azimuth)}° • Pitch: ${"%.1f".format(pitch)}° • Roll: ${"%.1f".format(roll)}°"
    return text to listOf(azimuth, pitch, roll)
}

internal fun readUsbBusDevices(context: Context): String =
    try {
        val um = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return "-"
        val list =
            um.deviceList.values.map { dev ->
                val vid = "%04X".format(dev.vendorId)
                val pid = "%04X".format(dev.productId)
                val name = dev.productName ?: dev.deviceName
                "$name ($vid:$pid)"
            }
        if (list.isNotEmpty()) list.joinToString(" • ") else context.getString(R.string.val_none)
    } catch (_: Exception) {
        "-"
    }

internal fun readDisplayRefreshRate(dm: DisplayManager): String {
    val display = dm.getDisplay(Display.DEFAULT_DISPLAY) ?: return "-"
    val curHz = "%.1f".format(display.refreshRate)
    val supportedRates =
        display.supportedModes
            .map { it.refreshRate.toInt() }
            .distinct()
            .sorted()
            .joinToString("/")
    val hdrCount =
        if (Build.VERSION.SDK_INT >= 34) {
            display.mode?.supportedHdrTypes?.size ?: 0
        } else {
            @Suppress("DEPRECATION")
            display.hdrCapabilities?.supportedHdrTypes?.size ?: 0
        }
    val hdrTag = if (hdrCount > 0) " • HDR ($hdrCount)" else ""
    return "$curHz Hz (Modes: $supportedRates Hz)$hdrTag"
}

internal fun readWidevineDrmInfo(): String =
    try {
        val drm = MediaDrm(WIDEVINE_UUID)
        val secLevel = drm.getPropertyString("securityLevel")
        val vendor = drm.getPropertyString(MediaDrm.PROPERTY_VENDOR)
        val version = drm.getPropertyString(MediaDrm.PROPERTY_VERSION)
        if (Build.VERSION.SDK_INT >= 28) {
            drm.close()
        } else {
            @Suppress("DEPRECATION")
            drm.release()
        }
        "Widevine $secLevel • $vendor (v$version)"
    } catch (_: Exception) {
        "-"
    }

internal fun readHardwareVideoCodecs(): String =
    try {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        val hwDecoders =
            list.filter { info ->
                !info.isEncoder &&
                    (
                        if (Build.VERSION.SDK_INT >=
                            29
                        ) {
                            info.isHardwareAccelerated
                        } else {
                            !info.name.startsWith("OMX.google.")
                        }
                    )
            }
        val targets =
            listOf("AV1" to "video/av01", "HEVC" to "video/hevc", "VP9" to "video/x-vnd.on2.vp9", "AVC" to "video/avc")
        val supported =
            targets.mapNotNull { (label, mime) ->
                if (hwDecoders.any { it.supportedTypes.any { t -> t.equals(mime, ignoreCase = true) } }) label else null
            }
        "HW Decoders: ${hwDecoders.size} • ${supported.joinToString(" / ")}"
    } catch (_: Exception) {
        "-"
    }

internal fun readSystemFeaturesSummary(context: Context): String =
    try {
        val features = context.packageManager.systemAvailableFeatures
        val total = features.count { it.name != null }
        val hwFlags =
            features
                .mapNotNull { it.name }
                .filter { it.startsWith("android.hardware.") }
                .map { it.removePrefix("android.hardware.") }
                .take(8)
                .joinToString(", ")
        "Total: $total • $hwFlags…"
    } catch (_: Exception) {
        "-"
    }

@SuppressLint("MissingPermission")
internal fun readCellularRfTelemetry(
    context: Context,
    tm: TelephonyManager,
): String {
    val hasFine =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    if (!hasFine) return "-"
    return try {
        val primary = tm.allCellInfo?.firstOrNull { it.isRegistered } ?: return "-"
        if (Build.VERSION.SDK_INT >= 29 && primary is CellInfoNr) {
            val ss = primary.cellSignalStrength as? CellSignalStrengthNr
            "5G NR • RSRP: ${ss?.ssRsrp ?: 0} dBm • SINR: ${ss?.ssSinr ?: 0} dB"
        } else if (primary is CellInfoLte) {
            val ss: CellSignalStrengthLte = primary.cellSignalStrength
            val id = primary.cellIdentity
            "LTE • RSRP: ${ss.rsrp} dBm • RSRQ: ${ss.rsrq} dB • EARFCN: ${id.earfcn} • CID: ${id.ci}"
        } else {
            primary.javaClass.simpleName.removePrefix("CellInfo")
        }
    } catch (_: Exception) {
        "-"
    }
}

internal fun formatGnssConstellations(status: GnssStatus): String {
    GnssSkyplotStore.updateFromStatus(status)
    val count = status.satelliteCount
    if (count == 0) return "-"
    var used = 0
    var cn0Sum = 0f
    val types = linkedSetOf<String>()
    for (i in 0 until count) {
        if (status.usedInFix(i)) used++
        cn0Sum += status.getCn0DbHz(i)
        types.add(
            when (status.getConstellationType(i)) {
                GnssStatus.CONSTELLATION_GPS -> "GPS"
                GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
                GnssStatus.CONSTELLATION_GALILEO -> "Galileo"
                GnssStatus.CONSTELLATION_BEIDOU -> "BeiDou"
                GnssStatus.CONSTELLATION_QZSS -> "QZSS"
                GnssStatus.CONSTELLATION_IRNSS -> "NavIC"
                else -> "SBAS"
            },
        )
    }
    return "Fix: $used/$count • C/N0: ${"%.1f".format(cn0Sum / count)} dB-Hz • ${types.joinToString("/")}"
}

internal fun readAllCameraMatrices(context: Context): String =
    try {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val specs =
            cm.cameraIdList.mapNotNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val pixels = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE) ?: return@mapNotNull null
                val mp = (pixels.width.toLong() * pixels.height.toLong()) / 1_000_000.0
                val phys = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                val hasOis =
                    chars
                        .get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
                        ?.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
                val hasRaw =
                    chars
                        .get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                        ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
                val tags = listOfNotNull(if (hasOis) "OIS" else null, if (hasRaw) "RAW" else null).joinToString("+")
                val sizeStr = if (phys != null) "${"%.1f".format(phys.width)}x${"%.1f".format(phys.height)}mm" else ""
                val suffix = if (tags.isNotEmpty()) " [$tags]" else ""
                "#$id: ${"%.1f".format(mp)}MP ($sizeStr)$suffix"
            }
        if (specs.isNotEmpty()) specs.joinToString(" • ") else "-"
    } catch (_: Exception) {
        "-"
    }

internal fun readCameraFovDegrees(context: Context): String =
    try {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val fovs =
            cm.cameraIdList.mapNotNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return@mapNotNull null
                val focal =
                    chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
                        ?: return@mapNotNull null
                if (focal <= 0f) return@mapNotNull null
                val hFov = Math.toDegrees(2.0 * atan((sensorSize.width / (2.0 * focal))))
                val vFov = Math.toDegrees(2.0 * atan((sensorSize.height / (2.0 * focal))))
                "#$id: ${"%.0f".format(hFov)}°×${"%.0f".format(vFov)}°"
            }
        if (fovs.isNotEmpty()) fovs.joinToString(" • ") else "-"
    } catch (_: Exception) {
        "-"
    }

internal fun readExternalControllers(context: Context): Pair<String, Boolean> {
    val im = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    val gamepads = mutableListOf<String>()
    for (devId in im.inputDeviceIds) {
        val dev = im.getInputDevice(devId) ?: continue
        val isPad =
            (dev.sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (dev.sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (!isPad || dev.isVirtual) continue
        val batPct =
            if (Build.VERSION.SDK_INT >= 31 &&
                dev.batteryState.isPresent
            ) {
                " • Bat: ${(dev.batteryState.capacity * 100).toInt()}%"
            } else {
                ""
            }
        gamepads.add("${dev.name} (${dev.motionRanges.size} axes$batPct)")
    }
    return if (gamepads.isNotEmpty()) {
        gamepads.joinToString(" | ") to true
    } else {
        context.getString(R.string.val_none) to
            false
    }
}

internal fun readAudioOutputsAndRates(context: Context): String {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val hasUsbDac =
        outs.any { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
    val hasHdmi = outs.any { it.type == AudioDeviceInfo.TYPE_HDMI || it.type == AudioDeviceInfo.TYPE_HDMI_ARC }
    val maxRateKhz = outs.flatMap { it.sampleRates.toList() }.maxOrNull()?.div(1000) ?: 48
    val extras = listOfNotNull(if (hasUsbDac) "USB-DAC" else null, if (hasHdmi) "HDMI" else null).joinToString("+")
    val prefix = if (extras.isNotEmpty()) "$extras • " else ""
    return "${prefix}Outputs: ${outs.size} • Max: $maxRateKhz kHz"
}

@Suppress("DEPRECATION")
internal fun readMidiControllers(context: Context): Pair<String, Boolean> {
    val mm =
        context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
            ?: return context.getString(R.string.val_not_supported) to false
    return try {
        val devices = mm.devices
        if (devices.isNotEmpty()) {
            "${devices.size} (${devices.first().properties.getString("name") ?: "MIDI"})" to true
        } else {
            context.getString(R.string.val_none) to true
        }
    } catch (_: Exception) {
        context.getString(R.string.val_none) to false
    }
}

internal fun readBiometricHardwareSpec(context: Context): String {
    val pm = context.packageManager
    val features =
        listOfNotNull(
            if (pm.hasSystemFeature(
                    PackageManager.FEATURE_FINGERPRINT,
                )
            ) {
                context.getString(R.string.bio_mod_fp)
            } else {
                null
            },
            if (Build.VERSION.SDK_INT >= 29 &&
                pm.hasSystemFeature(PackageManager.FEATURE_FACE)
            ) {
                context.getString(R.string.bio_mod_face)
            } else {
                null
            },
            if (Build.VERSION.SDK_INT >= 29 &&
                pm.hasSystemFeature(PackageManager.FEATURE_IRIS)
            ) {
                context.getString(R.string.bio_mod_iris)
            } else {
                null
            },
        )
    if (features.isEmpty()) return "-"
    val level =
        if (Build.VERSION.SDK_INT < 30) {
            "Hardware"
        } else {
            val bm = context.getSystemService(Context.BIOMETRIC_SERVICE) as? BiometricManager
            if (bm?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS
            ) {
                "Class 3 (Strong)"
            } else {
                "Class 2 (Weak)"
            }
        }
    return "${features.joinToString(" + ")} • $level"
}
