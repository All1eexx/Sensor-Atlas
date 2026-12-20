package com.all1eexxx.sensoratlas.data.collector

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import androidx.core.content.ContextCompat
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.data.tracker.ActiveProbeTracker
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class MediaAndOpticsCollector(
    private val context: Context,
) {
    @SuppressLint("MissingPermission")
    fun observe(): Flow<List<SensorEntry>> =
        callbackFlow {
            val mainHandler = Handler(Looper.getMainLooper())
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

            var torchEnabled = false
            var latestDb: Float? = null
            val torchCb =
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(
                        cameraId: String,
                        enabled: Boolean,
                    ) {
                        torchEnabled = enabled
                    }
                }
            try {
                camManager.registerTorchCallback(torchCb, mainHandler)
            } catch (e: Exception) {
                Log.w(MEDIA_TAG, "TorchCallback register skipped", e)
            }

            val opticsInfo = readCameraOpticsInfo(camManager)
            val torchLevels = readCameraTorchStrength(context, camManager)
            val camCount =
                try {
                    camManager.cameraIdList.size
                } catch (_: Exception) {
                    0
                }
            val audioJob = launch { observeMicDecibels().collect { latestDb = it } }

            val job =
                launch {
                    while (isActive) {
                        trySend(
                            buildMediaEntries(
                                displayManager = displayManager,
                                audioManager = audioManager,
                                camCount = camCount,
                                opticsInfo = opticsInfo,
                                torchLevels = torchLevels,
                                torchEnabled = torchEnabled,
                                latestDb = latestDb,
                            ),
                        )
                        delay(250.milliseconds)
                    }
                }
            awaitClose {
                job.cancel()
                audioJob.cancel()
                try {
                    camManager.unregisterTorchCallback(torchCb)
                } catch (e: Exception) {
                    Log.w(MEDIA_TAG, "TorchCallback unregister skipped", e)
                }
            }
        }.distinctUntilChanged()

    @SuppressLint("MissingPermission")
    private fun observeMicDecibels(): Flow<Float?> =
        flow {
            val minBuf =
                AudioRecord.getMinBufferSize(
                    16000,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
            if (minBuf <= 0) return@flow
            val buffer = ShortArray(minBuf)
            var recorder: AudioRecord? = null
            try {
                while (true) {
                    val active = ActiveProbeTracker.micEnabled.value
                    val granted =
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                    if (!active || !granted) {
                        if (recorder != null) {
                            releaseAudioRecorder(recorder)
                            recorder = null
                        }
                        emit(null)
                        delay(350.milliseconds)
                        continue
                    }
                    if (recorder == null) recorder = createStartedAudioRecorder(minBuf)
                    emit(recorder?.let { readAudioRmsDb(it, buffer) })
                    delay(200.milliseconds)
                }
            } finally {
                releaseAudioRecorder(recorder)
            }
        }.flowOn(Dispatchers.IO)

    private fun buildMediaEntries(
        displayManager: DisplayManager,
        audioManager: AudioManager,
        camCount: Int,
        opticsInfo: Pair<String, String>,
        torchLevels: Pair<String, Boolean>,
        torchEnabled: Boolean,
        latestDb: Float?,
    ): List<SensorEntry> {
        val displays = displayManager.displays
        val primary = displays.firstOrNull { it.displayId == Display.DEFAULT_DISPLAY }
        val secondary = displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
        val brightness = readSystemScreenBrightness(context)
        val vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val hasBuiltinMic = inputs.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
        val hasHeadsetMic =
            inputs.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
        val hasEarpiece = outputs.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        val yesStr = context.getString(R.string.val_on)
        val noStr = context.getString(R.string.val_off)
        val micActive = ActiveProbeTracker.micEnabled.value
        val splText =
            when {
                !micActive -> context.getString(R.string.val_tap_to_test)
                latestDb != null -> "${"%.1f".format(latestDb)} dB"
                else -> context.getString(R.string.val_waiting)
            }

        return listOf(
            SensorEntry(
                "disp_all",
                1,
                SensorCategory.DISPLAYS,
                R.string.s_disp_all,
                value =
                    context.getString(
                        R.string.val_disp_fmt,
                        displays.size,
                        primary?.name ?: "-",
                        secondary?.name ?: context.getString(R.string.val_none),
                    ),
                isSupported = true,
            ),
            SensorEntry(
                "disp_bright",
                2,
                SensorCategory.DISPLAYS,
                R.string.s_disp_bright,
                value = "${(brightness * 100) / 255}% ($brightness / 255)",
                isSupported = true,
            ),
            SensorEntry(
                "opt_cam",
                25,
                SensorCategory.OPTICS,
                R.string.s_opt_cam,
                value = context.getString(R.string.val_cam_cnt, camCount),
                isSupported = camCount > 0,
            ),
            SensorEntry(
                "opt_focal",
                26,
                SensorCategory.OPTICS,
                R.string.s_opt_focal,
                value = opticsInfo.first,
                isSupported = camCount > 0,
            ),
            SensorEntry(
                "opt_dof",
                27,
                SensorCategory.OPTICS,
                R.string.s_opt_dof,
                value = opticsInfo.second,
                isSupported = camCount > 0,
            ),
            SensorEntry(
                "opt_torch",
                28,
                SensorCategory.OPTICS,
                R.string.s_opt_torch,
                value = if (torchEnabled) yesStr else noStr,
                isSupported = torchLevels.second,
                actionLabelRes = if (torchLevels.second) R.string.action_torch_toggle else null,
            ),
            SensorEntry(
                "opt_torch_lvl",
                29,
                SensorCategory.OPTICS,
                R.string.s_opt_torch_lvl,
                value = torchLevels.first,
                isSupported = torchLevels.second,
            ),
            SensorEntry(
                "aud_vol",
                36,
                SensorCategory.AUDIO_INPUT,
                R.string.s_aud_vol,
                value = context.getString(R.string.val_vol_fmt, (vol * 100) / maxVol, vol, maxVol),
                isSupported = true,
            ),
            SensorEntry(
                "aud_mic",
                37,
                SensorCategory.AUDIO_INPUT,
                R.string.s_aud_mic,
                value =
                    context.getString(
                        R.string.val_mic_fmt,
                        if (hasBuiltinMic) yesStr else noStr,
                        if (hasHeadsetMic) yesStr else noStr,
                    ),
                isSupported = hasBuiltinMic,
            ),
            SensorEntry(
                "aud_spl",
                38,
                SensorCategory.AUDIO_INPUT,
                R.string.s_aud_spl,
                value = splText,
                isSupported = hasBuiltinMic,
                actionLabelRes = if (micActive) R.string.action_stop else R.string.action_test,
            ),
            SensorEntry(
                "aud_earpiece",
                39,
                SensorCategory.AUDIO_INPUT,
                R.string.s_aud_earpiece,
                value = if (hasEarpiece) yesStr else "-",
                isSupported = hasEarpiece,
            ),
        )
    }
}
