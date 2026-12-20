package com.all1eexxx.sensoratlas.widget

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.all1eexxx.sensoratlas.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal data class WidgetMetrics(
    val title: String,
    val refreshLabel: String,
    val battery: String,
    val network: String,
    val pressure: String,
    val sensors: String,
)

class SensorGlanceWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    @SuppressLint("MissingPermission")
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val metrics = collectMetrics(context)
        provideContent {
            GlanceTheme {
                WidgetContent(metrics = metrics)
            }
        }
    }

    private fun collectMetrics(context: Context): WidgetMetrics {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val hasBaro = sm.getDefaultSensor(Sensor.TYPE_PRESSURE) != null
        val baroVal = if (hasBaro) context.getString(R.string.val_ready) else "-"
        return WidgetMetrics(
            title = context.getString(R.string.app_name),
            refreshLabel = context.getString(R.string.widget_btn_refresh),
            battery = readBatteryLine(context),
            network = readNetworkLine(context),
            pressure = context.getString(R.string.widget_val_pressure, baroVal),
            sensors = context.getString(R.string.widget_val_sensors, sm.getSensorList(Sensor.TYPE_ALL).size),
        )
    }

    private fun readBatteryLine(context: Context): String {
        val batIntent =
            ContextCompat.registerReceiver(
                context,
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val tempTenths = batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) ?: 250
        return context.getString(R.string.widget_val_battery, level, "%.1f".format(tempTenths / 10f))
    }

    @Suppress("DEPRECATION")
    private fun readNetworkLine(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        return when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val info =
                    (if (Build.VERSION.SDK_INT >= 29) caps.transportInfo as? WifiInfo else null) ?: wm.connectionInfo
                if (info != null && info.frequency > 0) "Wi-Fi • ${info.frequency} MHz" else "Wi-Fi"
            }

            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> {
                context.getString(R.string.net_cellular)
            }

            else -> {
                context.getString(R.string.net_offline)
            }
        }
    }
}

@Composable
internal fun WidgetContent(metrics: WidgetMetrics) {
    val context = LocalContext.current
    val mainComponent = ComponentName(context.packageName, "${context.packageName}.MainActivity")
    val prefs = currentState<Preferences>()
    val lines =
        buildList {
            if (prefs[KEY_SHOW_BATTERY] ?: true) add(metrics.battery)
            if (prefs[KEY_SHOW_NETWORK] ?: true) add(metrics.network)
            if (prefs[KEY_SHOW_PRESSURE] == true) add(metrics.pressure)
            if (prefs[KEY_SHOW_SENSORS] == true) add(metrics.sensors)
            if (isEmpty()) add(metrics.battery)
        }

    Column(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .cornerRadius(24.dp)
                .background(GlanceTheme.colors.primaryContainer)
                .clickable(actionStartActivity(mainComponent))
                .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = metrics.title,
                style =
                    TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                text = metrics.refreshLabel,
                style =
                    TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                modifier =
                    GlanceModifier
                        .clickable(actionRunCallback<RefreshWidgetAction>())
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(modifier = GlanceModifier.height(4.dp))
        lines.forEach { line ->
            Text(
                text = line,
                style =
                    TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 12.sp,
                    ),
            )
        }
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        updateAppWidgetState(context, glanceId) { }
        SensorGlanceWidget().update(context, glanceId)
    }
}

class SensorWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SensorGlanceWidget()

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action ?: return
        super.onReceive(context, intent)
        if (action == Intent.ACTION_LOCALE_CHANGED) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    glanceAppWidget.updateAll(context)
                } finally {
                    pendingResult?.finish()
                }
            }
        }
    }
}
