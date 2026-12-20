package com.all1eexxx.sensoratlas.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import com.all1eexxx.sensoratlas.R
import kotlinx.coroutines.launch

val KEY_SHOW_BATTERY = booleanPreferencesKey("show_battery")
val KEY_SHOW_NETWORK = booleanPreferencesKey("show_network")
val KEY_SHOW_PRESSURE = booleanPreferencesKey("show_pressure")
val KEY_SHOW_SENSORS = booleanPreferencesKey("show_sensors")

class SensorWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        val appWidgetId =
            intent?.extras?.getInt(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID,
            ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            val darkTheme = isSystemInDarkTheme()
            val context = LocalContext.current
            val colorScheme =
                when {
                    Build.VERSION.SDK_INT >= 31 && darkTheme -> dynamicDarkColorScheme(context)
                    Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
                    darkTheme -> darkColorScheme()
                    else -> lightColorScheme()
                }

            MaterialTheme(colorScheme = colorScheme) {
                WidgetConfigScreen(
                    onSave = { bat, net, press, sens ->
                        val manager = GlanceAppWidgetManager(this)
                        val glanceId = manager.getGlanceIdBy(appWidgetId)
                        updateAppWidgetState(this, glanceId) { prefs ->
                            prefs[KEY_SHOW_BATTERY] = bat
                            prefs[KEY_SHOW_NETWORK] = net
                            prefs[KEY_SHOW_PRESSURE] = press
                            prefs[KEY_SHOW_SENSORS] = sens
                        }
                        SensorGlanceWidget().update(this, glanceId)
                        val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        setResult(RESULT_OK, resultValue)
                        finish()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetConfigScreen(
    onSave: suspend (Boolean, Boolean, Boolean, Boolean) -> Unit,
) {
    var showBattery by remember { mutableStateOf(true) }
    var showNetwork by remember { mutableStateOf(true) }
    var showPressure by remember { mutableStateOf(false) }
    var showSensors by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.widget_config_title)) })
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.widget_config_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OptionRow(stringResource(R.string.widget_opt_battery), showBattery) { showBattery = it }
            OptionRow(stringResource(R.string.widget_opt_network), showNetwork) { showNetwork = it }
            OptionRow(stringResource(R.string.widget_opt_pressure), showPressure) { showPressure = it }
            OptionRow(stringResource(R.string.widget_opt_sensors), showSensors) { showSensors = it }

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = { scope.launch { onSave(showBattery, showNetwork, showPressure, showSensors) } },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(stringResource(R.string.widget_btn_save))
            }
        }
    }
}

@Composable
internal fun OptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onCheckedChange(!checked) }
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
