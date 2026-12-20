package com.all1eexxx.sensoratlas.data.collector

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.all1eexxx.sensoratlas.R
import kotlin.math.log10
import kotlin.math.sqrt

internal const val MEDIA_TAG = "MediaOpticsCollector"

@SuppressLint("MissingPermission")
internal fun createStartedAudioRecorder(minBuf: Int): AudioRecord? =
    try {
        AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            16000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf,
        ).takeIf { it.state == AudioRecord.STATE_INITIALIZED }?.apply { startRecording() }
    } catch (e: Exception) {
        Log.w(MEDIA_TAG, "AudioRecord init skipped", e)
        null
    }

internal fun readAudioRmsDb(
    recorder: AudioRecord,
    buffer: ShortArray,
): Float? {
    val read = recorder.read(buffer, 0, buffer.size)
    if (read <= 0) return null
    var sum = 0.0
    for (i in 0 until read) {
        val s = buffer[i].toDouble()
        sum += s * s
    }
    val rms = sqrt(sum / read)
    val dbFs = if (rms > 1.0) 20.0 * log10(rms / 32767.0) else -90.0
    return (dbFs + 90.0).toFloat().coerceIn(0f, 120f)
}

internal fun releaseAudioRecorder(recorder: AudioRecord?) {
    try {
        recorder?.stop()
        recorder?.release()
    } catch (e: Exception) {
        Log.w(MEDIA_TAG, "AudioRecord release skipped", e)
    }
}

internal fun readSystemScreenBrightness(context: Context): Int =
    try {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    } catch (_: Exception) {
        128
    }

internal fun readCameraOpticsInfo(camManager: CameraManager): Pair<String, String> =
    try {
        val firstId = camManager.cameraIdList.firstOrNull() ?: return "-" to "-"
        val chars = camManager.getCameraCharacteristics(firstId)
        val focals =
            chars
                .get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                ?.joinToString(", ") { "${"%.2f".format(it)} mm" } ?: "-"
        val apertures =
            chars
                .get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
                ?.joinToString(", ") { "f/${"%.1f".format(it)}" } ?: "-"
        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        focals to "$apertures (${"%.2f".format(minFocus)} dpt)"
    } catch (_: Exception) {
        "-" to "-"
    }

internal fun readCameraTorchStrength(
    context: Context,
    camManager: CameraManager,
): Pair<String, Boolean> =
    try {
        val flashId =
            camManager.cameraIdList.firstOrNull {
                camManager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "-" to false

        if (Build.VERSION.SDK_INT >= 33) {
            val chars = camManager.getCameraCharacteristics(flashId)
            val maxLvl = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
            val defLvl = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1
            context.getString(R.string.torch_lvl_fmt, maxLvl, defLvl) to true
        } else {
            context.getString(R.string.val_supported) to true
        }
    } catch (_: Exception) {
        "-" to false
    }
