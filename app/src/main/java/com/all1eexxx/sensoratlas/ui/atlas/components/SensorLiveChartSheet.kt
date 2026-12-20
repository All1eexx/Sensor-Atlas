package com.all1eexxx.sensoratlas.ui.atlas.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.data.tracker.GnssSkyplotStore
import com.all1eexxx.sensoratlas.data.tracker.PinnedSensorsStore
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val NUMBER_REGEX = Regex("-?\\d+(?:[.,]\\d+)?")
private val LEVEL_SENSOR_IDS = setOf("move_xyz", "gravity", "adv_orient_3d", "rot_vec")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SensorLiveChartSheet(
    entry: SensorEntry,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val multiHistory = remember(entry.id) { mutableStateListOf<FloatArray>() }
    val eventLog = remember(entry.id) { mutableStateListOf<String>() }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()) }
    val csvCopiedToast = stringResource(R.string.toast_csv_copied)
    val currentSample = remember(entry.value, entry.axes) { extractSample(entry) }
    val pinnedIds by PinnedSensorsStore.pinnedIds.collectAsStateWithLifecycle()

    var liveRateHz by remember(entry.id) { mutableFloatStateOf(0f) }
    var lastSampleNs by remember(entry.id) { mutableLongStateOf(0L) }

    LaunchedEffect(entry.value, entry.axes) {
        val now = System.nanoTime()
        if (lastSampleNs > 0L) {
            val dtSec = (now - lastSampleNs) / 1_000_000_000f
            if (dtSec > 0.005f) liveRateHz = (1f / dtSec).coerceIn(0.1f, 1000f)
        }
        lastSampleNs = now
        recordSample(entry.value, currentSample, timeFmt, eventLog, multiHistory)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeaderRow(
                entry = entry,
                isPinned = entry.id in pinnedIds,
                canExport = multiHistory.isNotEmpty(),
                onTogglePin = { PinnedSensorsStore.togglePin(context, entry.id) },
                onExportCsv = {
                    copySensorCsvToClipboard(
                        context,
                        entry.id,
                        multiHistory.toTypedArray(),
                        csvCopiedToast,
                    )
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = entry.value,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (liveRateHz > 0f) {
                    Text(
                        text = "${stringResource(R.string.stat_live_hz)}: ${"%.1f".format(liveRateHz)} Hz",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            if (multiHistory.size > 1) {
                MultiAxisWaveformSection(samples = multiHistory.toTypedArray())
            } else {
                Text(
                    text = stringResource(R.string.sheet_hint_offline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val axes = entry.axes
            if (entry.id in LEVEL_SENSOR_IDS && axes != null && axes.size >= 2) {
                BubbleLevelWidget(axisX = axes[0], axisY = axes[1])
            }
            if (entry.id == "loc_gps" || entry.id == "adv_gnss_const") {
                val sats by GnssSkyplotStore.satellites.collectAsStateWithLifecycle()
                if (sats.isNotEmpty()) GnssSkyplotRadar(satellites = sats.toTypedArray())
            }
            entry.hardwareSpec?.let { HardwareSpecTable(spec = it) }
            SystemPassportCard(entry = entry, hasNumeric = currentSample != null)
            EventLogCard(entries = eventLog.toTypedArray())
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SheetHeaderRow(
    entry: SensorEntry,
    isPinned: Boolean,
    canExport: Boolean,
    onTogglePin: () -> Unit,
    onExportCsv: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text =
                if (entry.customName != null) {
                    stringResource(entry.nameRes, entry.customName)
                } else {
                    stringResource(
                        entry.nameRes,
                    )
                },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        FilledTonalButton(onClick = onTogglePin, shape = RoundedCornerShape(12.dp)) {
            Text(text = if (isPinned) "★" else "☆", style = MaterialTheme.typography.labelLarge)
        }
        if (canExport) {
            FilledTonalButton(onClick = onExportCsv, shape = RoundedCornerShape(12.dp)) {
                Text(text = stringResource(R.string.btn_export_csv), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

private fun extractSample(entry: SensorEntry): FloatArray? {
    val rawAxes = entry.axes
    if (!rawAxes.isNullOrEmpty()) return rawAxes.take(4).toFloatArray()
    val single =
        NUMBER_REGEX
            .find(entry.value)
            ?.value
            ?.replace(',', '.')
            ?.toFloatOrNull()
    return single?.let { floatArrayOf(it) }
}

private fun recordSample(
    rawValue: String,
    sample: FloatArray?,
    timeFmt: SimpleDateFormat,
    eventLog: SnapshotStateList<String>,
    history: SnapshotStateList<FloatArray>,
) {
    if (eventLog.firstOrNull()?.endsWith(rawValue) != true) {
        if (eventLog.size >= 6) eventLog.removeAt(eventLog.lastIndex)
        eventLog.add(0, "[${timeFmt.format(Date())}] $rawValue")
    }
    if (sample != null) {
        if (history.size >= 40) history.removeAt(0)
        history.add(sample)
    }
}

@Composable
private fun MultiAxisWaveformSection(
    samples: Array<FloatArray>,
    modifier: Modifier = Modifier,
) {
    val axisCount = remember(samples) { samples.maxOfOrNull { it.size }?.coerceAtMost(4) ?: 1 }
    var chartMode by remember { mutableIntStateOf(-1) }
    val axisLabels =
        arrayOf(
            stringResource(R.string.chart_axis_x),
            stringResource(R.string.chart_axis_y),
            stringResource(R.string.chart_axis_z),
            stringResource(R.string.chart_axis_w),
        )
    val activeIndices =
        remember(chartMode, axisCount) {
            if (chartMode in 0 until axisCount) intArrayOf(chartMode) else IntArray(axisCount) { it }
        }
    val stats = remember(samples, activeIndices) { computeChartStats(samples, activeIndices) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (axisCount > 1) {
            AxisSelectorRow(axisCount, chartMode, samples.lastOrNull(), axisLabels) { chartMode = it }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatChip(stringResource(R.string.stat_min), "%.2f".format(stats[0]), Modifier.weight(1f))
            StatChip(stringResource(R.string.stat_avg), "%.2f".format(stats[1]), Modifier.weight(1f))
            StatChip(stringResource(R.string.stat_max), "%.2f".format(stats[2]), Modifier.weight(1f))
            StatChip(stringResource(R.string.stat_delta), "%.2f".format(stats[3]), Modifier.weight(1f))
        }
        if (chartMode == -2 && axisCount > 1) {
            for (idx in 0 until axisCount) {
                Text(
                    text = axisLabels[idx],
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CHART_AXIS_COLORS[idx],
                )
                CoordinatePlotCanvas(samples = samples, axisIndices = intArrayOf(idx), heightDp = 125)
            }
        } else {
            CoordinatePlotCanvas(samples = samples, axisIndices = activeIndices, heightDp = 195)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AxisSelectorRow(
    axisCount: Int,
    chartMode: Int,
    lastSample: FloatArray?,
    axisLabels: Array<String>,
    onSelectMode: (Int) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
            selected = chartMode == -1,
            onClick = { onSelectMode(-1) },
            label = { Text(stringResource(R.string.chart_all_axes)) },
        )
        FilterChip(
            selected = chartMode == -2,
            onClick = { onSelectMode(-2) },
            label = { Text(stringResource(R.string.chart_split_axes)) },
        )
        for (idx in 0 until axisCount) {
            val lastVal = lastSample?.getOrNull(idx) ?: 0f
            FilterChip(
                selected = chartMode == idx,
                onClick = { onSelectMode(if (chartMode == idx) -1 else idx) },
                leadingIcon = {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(CHART_AXIS_COLORS[idx]))
                },
                label = { Text("${axisLabels[idx]}: ${"%.2f".format(lastVal)}") },
            )
        }
    }
}
