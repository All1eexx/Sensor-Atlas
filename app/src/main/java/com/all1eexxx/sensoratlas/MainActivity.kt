package com.all1eexxx.sensoratlas

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import com.all1eexxx.sensoratlas.data.tracker.ScreenCaptureTracker
import com.all1eexxx.sensoratlas.ui.atlas.SensorAtlasScreen
import com.all1eexxx.sensoratlas.ui.theme.ModernAppTheme
import java.util.function.Consumer

private const val TAG = "SensorAtlasMain"

class MainActivity : ComponentActivity() {
    private val screenTracker = ScreenCaptureTracker()
    private var captureHandle: Any? = null
    private var recordingHandle: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ModernAppTheme {
                SensorAtlasScreen(screenTracker = screenTracker)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (Build.VERSION.SDK_INT >= 34) {
            captureHandle = Api34CaptureHelper.register(this, screenTracker)
        }
        if (Build.VERSION.SDK_INT >= 35) {
            recordingHandle = Api35RecordingHelper.register(this, screenTracker)
        }
    }

    override fun onStop() {
        super.onStop()
        if (Build.VERSION.SDK_INT >= 34) {
            captureHandle?.let { Api34CaptureHelper.unregister(this, it) }
            captureHandle = null
        }
        if (Build.VERSION.SDK_INT >= 35) {
            recordingHandle?.let { Api35RecordingHelper.unregister(this, it) }
            recordingHandle = null
        }
    }
}

@RequiresApi(34)
private object Api34CaptureHelper {
    fun register(
        activity: Activity,
        tracker: ScreenCaptureTracker,
    ): Any {
        val cb = Activity.ScreenCaptureCallback { tracker.onScreenshotCaptured() }
        try {
            activity.registerScreenCaptureCallback(activity.mainExecutor, cb)
        } catch (e: Exception) {
            Log.w(TAG, "ScreenCaptureCallback register skipped", e)
        }
        return cb
    }

    fun unregister(
        activity: Activity,
        handle: Any,
    ) {
        val cb = handle as? Activity.ScreenCaptureCallback ?: return
        try {
            activity.unregisterScreenCaptureCallback(cb)
        } catch (e: Exception) {
            Log.w(TAG, "ScreenCaptureCallback unregister skipped", e)
        }
    }
}

@RequiresApi(35)
private object Api35RecordingHelper {
    fun register(
        activity: Activity,
        tracker: ScreenCaptureTracker,
    ): Any {
        val cb =
            Consumer<Int> { state ->
                tracker.onRecordingStateChanged(state == WindowManager.SCREEN_RECORDING_STATE_VISIBLE)
            }
        try {
            activity.windowManager.addScreenRecordingCallback(activity.mainExecutor, cb)
        } catch (e: Exception) {
            Log.w(TAG, "ScreenRecordingCallback register skipped", e)
        }
        return cb
    }

    fun unregister(
        activity: Activity,
        handle: Any,
    ) {
        @Suppress("UNCHECKED_CAST")
        val cb = handle as? Consumer<Int> ?: return
        try {
            activity.windowManager.removeScreenRecordingCallback(cb)
        } catch (e: Exception) {
            Log.w(TAG, "ScreenRecordingCallback unregister skipped", e)
        }
    }
}
