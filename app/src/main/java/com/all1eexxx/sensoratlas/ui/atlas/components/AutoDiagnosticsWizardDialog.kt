package com.all1eexxx.sensoratlas.ui.atlas.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.all1eexxx.sensoratlas.R

private data class DiagStep(
    val id: String,
    @param:StringRes val titleRes: Int,
)

private val WIZARD_STEPS =
    listOf(
        DiagStep("disp_all", R.string.step_screen),
        DiagStep("ts_screen", R.string.step_touch),
        DiagStep("aud_earpiece", R.string.step_earpiece),
        DiagStep("aud_vol", R.string.step_speaker),
        DiagStep("aud_spl", R.string.step_mic),
        DiagStep("opt_cam", R.string.step_cam),
        DiagStep("opt_torch", R.string.step_torch),
        DiagStep("sys_vib", R.string.step_vib),
        DiagStep("bio_fp", R.string.step_bio),
        DiagStep("loc_gps", R.string.step_gps),
        DiagStep("wl_wifi", R.string.step_wifi),
        DiagStep("wl_bt", R.string.step_bt),
        DiagStep("wl_nfc", R.string.step_nfc),
        DiagStep("wl_ir", R.string.step_ir),
        DiagStep("rot_xyz", R.string.step_gyro),
        DiagStep("env_metal", R.string.step_mag),
    )

@Composable
fun AutoDiagnosticsWizardDialog(
    onRunStepAction: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var stepIndex by remember { mutableIntStateOf(0) }
    val results = remember { mutableStateMapOf<String, Boolean>() }
    val isFinished = stepIndex >= WIZARD_STEPS.size
    val copiedMsg = stringResource(R.string.toast_diag_copied)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.auto_test_title),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            if (!isFinished) {
                val current = WIZARD_STEPS[stepIndex]
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinearProgressIndicator(
                        progress = { (stepIndex + 1).toFloat() / WIZARD_STEPS.size },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.auto_test_step,
                                stepIndex + 1,
                                WIZARD_STEPS.size,
                                stringResource(current.titleRes),
                            ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FilledTonalButton(
                        onClick = { onRunStepAction(current.id) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.btn_run_step))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                results[current.id] = false
                                stepIndex++
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.btn_fail))
                        }
                        Button(
                            onClick = {
                                results[current.id] = true
                                stepIndex++
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.btn_pass))
                        }
                    }
                }
            } else {
                val passedCount = remember(results.size) { results.values.count { it } }
                val stepTitles =
                    WIZARD_STEPS.map { it.id to stringResource(it.titleRes) }.let { list ->
                        remember(list) { list }
                    }

                Column(
                    modifier = Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.auto_test_summary, passedCount, WIZARD_STEPS.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    stepTitles.forEachIndexed { idx, (id, label) ->
                        val ok = results[id] == true
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (ok) "OK" else "FAIL",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                        }
                        if (idx < stepTitles.lastIndex) HorizontalDivider()
                    }
                    FilledTonalButton(
                        onClick = {
                            val report =
                                buildString {
                                    appendLine("Sensor Atlas Diagnostics ($passedCount/${WIZARD_STEPS.size}):")
                                    stepTitles.forEach { (id, label) ->
                                        appendLine("- $label: ${if (results[id] == true) "OK" else "FAIL"}")
                                    }
                                }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("DiagnosticsReport", report))
                            Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.btn_copy_diag))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        },
    )
}
