package com.all1eexxx.sensoratlas.ui.atlas.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.hardware.Sensor
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import com.all1eexxx.sensoratlas.domain.model.SensorHardwareSpec

fun copySensorCsvToClipboard(
    context: Context,
    sensorId: String,
    samples: Array<FloatArray>,
    toastMsg: String,
) {
    val csv =
        buildString {
            appendLine("sample_index,axis_x,axis_y,axis_z,axis_w")
            samples.forEachIndexed { idx: Int, arr: FloatArray ->
                val cols = (0..3).joinToString(",") { axis: Int -> arr.getOrNull(axis)?.toString() ?: "" }
                appendLine("$idx,$cols")
            }
        }
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("SensorCSV_$sensorId", csv))
    Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
}

@Composable
fun HardwareSpecTable(
    spec: SensorHardwareSpec,
    modifier: Modifier = Modifier,
) {
    val wakeText = stringResource(if (spec.isWakeUp) R.string.val_on else R.string.val_off)
    val modeRes =
        when (spec.reportingMode) {
            Sensor.REPORTING_MODE_ON_CHANGE -> R.string.mode_on_change
            Sensor.REPORTING_MODE_ONE_SHOT -> R.string.mode_one_shot
            Sensor.REPORTING_MODE_SPECIAL_TRIGGER -> R.string.mode_special
            else -> R.string.mode_continuous
        }
    val modeText = stringResource(modeRes)

    val rows =
        listOf(
            stringResource(R.string.spec_vendor) to spec.vendor,
            stringResource(R.string.spec_model) to spec.chipName,
            stringResource(R.string.spec_hal_type) to spec.stringType,
            stringResource(R.string.spec_resolution) to "%.6f".format(spec.resolution),
            stringResource(R.string.spec_max_range) to "%.2f".format(spec.maxRange),
            stringResource(R.string.spec_power) to "${"%.3f".format(spec.powerMa)} mA",
            stringResource(R.string.spec_freq_label) to "${spec.maxFreqHz} Hz (v${spec.version})",
            stringResource(R.string.spec_delay_us) to "${spec.minDelayUs} / ${spec.maxDelayUs} µs",
            stringResource(R.string.spec_wakeup) to wakeText,
            stringResource(R.string.spec_fifo_label) to "${spec.fifoMaxEvents}",
            stringResource(R.string.spec_mode_label) to modeText,
        )

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.spec_section_info),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        rows.forEachIndexed { idx: Int, (label: String, value: String) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (idx < rows.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            }
        }
    }
}

@Composable
fun SystemPassportCard(
    entry: SensorEntry,
    hasNumeric: Boolean,
    modifier: Modifier = Modifier,
) {
    val statusText =
        stringResource(
            if (entry.isSupported) R.string.sheet_state_available else R.string.sheet_state_unavailable,
        )
    val streamText =
        stringResource(
            if (hasNumeric) R.string.sheet_stream_numeric else R.string.sheet_stream_event,
        )

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.sheet_sys_passport),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(stringResource(R.string.sheet_sensor_id), "${entry.id} (#${entry.order})", Modifier.weight(1f))
            StatChip(
                stringResource(R.string.sheet_category),
                stringResource(entry.category.titleRes),
                Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(stringResource(R.string.sheet_hw_status), statusText, Modifier.weight(1f))
            StatChip(stringResource(R.string.sheet_stream_type), streamText, Modifier.weight(1f))
        }
    }
}

@Composable
fun EventLogCard(
    entries: Array<String>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.sheet_log_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        entries.forEach { line: String ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun StatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
