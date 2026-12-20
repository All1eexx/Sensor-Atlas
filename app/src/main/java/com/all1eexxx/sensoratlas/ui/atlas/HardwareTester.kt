package com.all1eexxx.sensoratlas.ui.atlas

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.ConsumerIrManager
import android.hardware.biometrics.BiometricPrompt
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.wifi.WifiManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.all1eexxx.sensoratlas.R

private const val TESTER_TAG = "HardwareTester"

object HardwareTester {
    fun resolveActionLabel(
        id: String,
        isSupported: Boolean,
        existingLabel: Int?,
    ): Int? {
        if (!isSupported) return null
        if (existingLabel != null) return existingLabel
        return when (id) {
            "disp_all", "ts_screen", "aud_vol", "aud_earpiece", "adv_audio_dac",
            "opt_cam", "adv_cam_matrix", "wl_wifi", "wl_bt", "adv_bio_spec", "env_metal",
            -> R.string.action_test

            "wl_nfc", "loc_gps", "disp_bright", "usr_alarm" -> R.string.action_open

            else -> null
        }
    }

    @SuppressLint("MissingPermission")
    fun execute(
        context: Context,
        sensorId: String,
        fpTitle: String,
        currentTorchState: Boolean,
    ): Boolean {
        when (sensorId) {
            "bio_fp", "adv_bio_spec" -> launchFingerprint(context, fpTitle)
            "sys_vib", "env_metal" -> triggerVibration(context)
            "wl_ir" -> triggerIrBlaster(context)
            "opt_torch", "opt_torch_lvl" -> return toggleTorch(context, currentTorchState)
            "aud_vol", "adv_audio_dac" -> playAudioTone(context)
            "aud_earpiece" -> playEarpieceTone(context)
            "opt_cam", "adv_cam_matrix" -> launchIntent(context, Intent(MediaStore.ACTION_IMAGE_CAPTURE))
            "usr_alarm" -> launchIntent(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))
            "disp_bright" -> launchIntent(context, Intent(Settings.ACTION_DISPLAY_SETTINGS))
            "loc_gps" -> launchIntent(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            "wl_nfc" -> launchIntent(context, Intent(Settings.ACTION_NFC_SETTINGS))
            "wl_wifi" -> triggerWifiScanOrPanel(context)
            "wl_bt" -> triggerBluetoothDiscovery(context)
        }
        return currentTorchState
    }

    private fun triggerVibration(context: Context) {
        @Suppress("DEPRECATION")
        val vib =
            if (Build.VERSION.SDK_INT >= 31) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
        vib.vibrate(VibrationEffect.createOneShot(220L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun triggerIrBlaster(context: Context) {
        val ir = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        try {
            ir?.transmit(38000, intArrayOf(9000, 4500, 560, 560))
            showFeedback(context)
        } catch (e: Exception) {
            Log.w(TESTER_TAG, "IR transmit failed", e)
        }
    }

    private fun toggleTorch(
        context: Context,
        currentState: Boolean,
    ): Boolean {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try {
            val flashId =
                cm.cameraIdList.firstOrNull { id ->
                    cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
            if (flashId != null) {
                val next = !currentState
                cm.setTorchMode(flashId, next)
                next
            } else {
                currentState
            }
        } catch (e: Exception) {
            Log.w(TESTER_TAG, "Torch toggle failed", e)
            currentState
        }
    }

    private fun playAudioTone(context: Context) {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 300)
            scheduleRelease(tg, 400L)
            showFeedback(context)
        } catch (e: Exception) {
            Log.w(TESTER_TAG, "Audio tone failed", e)
        }
    }

    private fun playEarpieceTone(context: Context) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = false
            val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 90)
            tg.startTone(ToneGenerator.TONE_DTMF_5, 450)
            scheduleRelease(tg, 550L)
            showFeedback(context)
        } catch (e: Exception) {
            Log.w(TESTER_TAG, "Earpiece tone failed", e)
        }
    }

    private fun scheduleRelease(
        tg: ToneGenerator,
        delayMs: Long,
    ) {
        Handler(Looper.getMainLooper()).postDelayed(
            {
                try {
                    tg.release()
                } catch (_: Exception) {
                }
            },
            delayMs,
        )
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun triggerWifiScanOrPanel(context: Context) {
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wm.startScan()
            showFeedback(context)
        } catch (_: Exception) {
            launchIntent(context, Intent(Settings.ACTION_WIFI_SETTINGS))
        }
    }

    @SuppressLint("MissingPermission")
    private fun triggerBluetoothDiscovery(context: Context) {
        try {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = bm?.adapter
            if (adapter != null && adapter.isEnabled) {
                adapter.cancelDiscovery()
                adapter.startDiscovery()
                showFeedback(context)
            } else {
                launchIntent(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
        } catch (_: Exception) {
            launchIntent(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    private fun launchFingerprint(
        context: Context,
        title: String,
    ) {
        if (Build.VERSION.SDK_INT >= 28) {
            val prompt =
                BiometricPrompt
                    .Builder(context)
                    .setTitle(title)
                    .setNegativeButton("OK", context.mainExecutor) { _, _ -> }
                    .build()
            prompt.authenticate(
                CancellationSignal(),
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {},
            )
        }
    }

    private fun launchIntent(
        context: Context,
        intent: Intent,
    ) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w(TESTER_TAG, "Intent launch skipped", e)
        }
    }

    private fun showFeedback(context: Context) {
        Toast.makeText(context, context.getString(R.string.toast_test_triggered), Toast.LENGTH_SHORT).show()
    }
}
