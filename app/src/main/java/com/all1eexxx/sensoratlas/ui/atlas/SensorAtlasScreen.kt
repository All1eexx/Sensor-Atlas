package com.all1eexxx.sensoratlas.ui.atlas

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.data.tracker.ActiveProbeTracker
import com.all1eexxx.sensoratlas.data.tracker.PinnedSensorsStore
import com.all1eexxx.sensoratlas.data.tracker.ScreenCaptureTracker
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import com.all1eexxx.sensoratlas.ui.atlas.components.AtlasHeaderAndFilters
import com.all1eexxx.sensoratlas.ui.atlas.components.AutoDiagnosticsWizardDialog
import com.all1eexxx.sensoratlas.ui.atlas.components.MultitouchTestDialog
import com.all1eexxx.sensoratlas.ui.atlas.components.OledBurnInTestDialog
import com.all1eexxx.sensoratlas.ui.atlas.components.SensorEntryCard
import com.all1eexxx.sensoratlas.ui.atlas.components.SensorLiveChartSheet

private const val SCREEN_TAG = "SensorAtlasScreen"
private val LOCATION_SENSOR_IDS = setOf("loc_gps", "adv_gnss_const", "adv_gnss_acc", "adv_cell_rf")

@Immutable
private data class StableSensorList(
    val entries: List<SensorEntry>,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun SensorAtlasScreen(
    screenTracker: ScreenCaptureTracker,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val atlasViewModel: SensorAtlasViewModel =
        viewModel(
            factory =
                remember(screenTracker) {
                    SensorAtlasViewModel.Factory(context.applicationContext as Application, screenTracker)
                },
        )
    val state by atlasViewModel.uiState.collectAsStateWithLifecycle()
    val pinnedIds by PinnedSensorsStore.pinnedIds.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val focusRequester = remember { FocusRequester() }
    var inspectedSensorId by remember { mutableStateOf<String?>(null) }
    var isTorchOn by remember { mutableStateOf(false) }
    var isScreenTestOpen by remember { mutableStateOf(false) }
    var isMultitouchTestOpen by remember { mutableStateOf(false) }
    var isWizardOpen by remember { mutableStateOf(false) }
    var onlyPinned by remember { mutableStateOf(false) }
    var pendingProbeId by remember { mutableStateOf<String?>(null) }

    val copiedToastText = stringResource(R.string.toast_report_copied)
    val fpTitle = stringResource(R.string.btn_test_fingerprint)

    val permLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { results ->
            val id = pendingProbeId
            pendingProbeId = null
            if (id != null && results.values.any { it }) {
                toggleOnDemandProbe(id)
            }
        }

    LaunchedEffect(Unit) {
        PinnedSensorsStore.init(context)
        try {
            focusRequester.requestFocus()
        } catch (e: Exception) {
            Log.w(SCREEN_TAG, "Focus request skipped", e)
        }
    }

    DisposableEffect(Unit) {
        onDispose { ActiveProbeTracker.stopAll() }
    }

    val requestOrToggleProbe: (String) -> Unit = { sensorId ->
        val missing = findMissingSensorPermissions(context, sensorId)
        if (missing.isNotEmpty()) {
            pendingProbeId = sensorId
            permLauncher.launch(missing)
        } else {
            toggleOnDemandProbe(sensorId)
        }
    }

    val triggerActionById: (String) -> Unit = { sensorId ->
        when (sensorId) {
            "disp_all" -> {
                isScreenTestOpen = true
            }

            "ts_screen" -> {
                isMultitouchTestOpen = true
            }

            "rot_xyz" -> {
                isWizardOpen = false
                inspectedSensorId = "rot_xyz"
            }

            "aud_spl", in LOCATION_SENSOR_IDS -> {
                requestOrToggleProbe(sensorId)
            }

            else -> {
                isTorchOn = HardwareTester.execute(context, sensorId, fpTitle, isTorchOn)
            }
        }
    }

    val stableItems =
        remember(state.items, pinnedIds, onlyPinned) {
            val base = if (onlyPinned) state.items.filter { it.id in pinnedIds } else state.items
            StableSensorList(base.sortedByDescending { it.id in pinnedIds })
        }
    val inspectedEntry =
        remember(state.items, inspectedSensorId) {
            state.items.firstOrNull { it.id == inspectedSensorId }
        }

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .focusRequester(focusRequester)
                .focusable()
                .onKeyEvent { event -> event.type == KeyEventType.KeyDown && atlasViewModel.onDpadKey(event.key) }
                .pointerInteropFilter { motionEvent ->
                    atlasViewModel.onPointerMotion(motionEvent)
                    false
                },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            AtlasTopBar(
                activeCount = state.activeCount,
                totalCount = state.totalCount,
                scrollBehavior = scrollBehavior,
                onAutoTestClick = { isWizardOpen = true },
                onCopyClick = { copyFullReport(context, atlasViewModel, copiedToastText) },
            )
        },
    ) { innerPadding ->
        AtlasBodyContent(
            state = state,
            stableItems = stableItems,
            onlyPinned = onlyPinned,
            pinnedCount = pinnedIds.size,
            onToggleOnlyPinned = { onlyPinned = !onlyPinned },
            atlasViewModel = atlasViewModel,
            modifier = Modifier.padding(innerPadding),
            onTestFingerprint = { HardwareTester.execute(context, "bio_fp", fpTitle, isTorchOn) },
            onTestVoiceAssist = { launchVoiceAssist(context, atlasViewModel) },
            onCardClick = { clicked ->
                inspectedSensorId = clicked.id
                if (clicked.id == "aud_spl" && !ActiveProbeTracker.micEnabled.value) requestOrToggleProbe(clicked.id)
                if (clicked.id in LOCATION_SENSOR_IDS &&
                    !ActiveProbeTracker.locationEnabled.value
                ) {
                    requestOrToggleProbe(
                        clicked.id,
                    )
                }
            },
            onActionClick = { clicked -> triggerActionById(clicked.id) },
        )

        if (inspectedEntry != null) {
            SensorLiveChartSheet(
                entry = inspectedEntry,
                onDismiss = {
                    inspectedSensorId = null
                    ActiveProbeTracker.stopAll()
                },
            )
        }
        if (isWizardOpen) {
            AutoDiagnosticsWizardDialog(
                onRunStepAction = triggerActionById,
                onDismiss = { isWizardOpen = false },
            )
        }
        if (isScreenTestOpen) OledBurnInTestDialog(onDismiss = { isScreenTestOpen = false })
        if (isMultitouchTestOpen) MultitouchTestDialog(onDismiss = { isMultitouchTestOpen = false })
    }
}

private fun findMissingSensorPermissions(
    context: Context,
    sensorId: String,
): Array<String> {
    val needed =
        when (sensorId) {
            "aud_spl" -> {
                listOf(Manifest.permission.RECORD_AUDIO)
            }

            in LOCATION_SENSOR_IDS -> {
                listOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            }

            "wl_bt" -> {
                if (Build.VERSION.SDK_INT >= 31) {
                    listOf(
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_CONNECT,
                    )
                } else {
                    emptyList()
                }
            }

            else -> {
                emptyList()
            }
        }
    return needed
        .filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
}

private fun toggleOnDemandProbe(sensorId: String) {
    when (sensorId) {
        "aud_spl" -> ActiveProbeTracker.toggleMic()
        in LOCATION_SENSOR_IDS -> ActiveProbeTracker.toggleLocation()
    }
}

private fun copyFullReport(
    context: Context,
    atlasViewModel: SensorAtlasViewModel,
    toastMsg: String,
) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("SensorAtlas", atlasViewModel.buildReportText()))
    Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
}

@Composable
private fun AtlasBodyContent(
    state: SensorAtlasUiState,
    stableItems: StableSensorList,
    onlyPinned: Boolean,
    pinnedCount: Int,
    onToggleOnlyPinned: () -> Unit,
    atlasViewModel: SensorAtlasViewModel,
    onTestFingerprint: () -> Unit,
    onTestVoiceAssist: () -> Unit,
    onCardClick: (SensorEntry) -> Unit,
    onActionClick: (SensorEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        AtlasHeaderAndFilters(
            query = state.query,
            onQueryChange = atlasViewModel::onQueryChange,
            selectedCategory = state.selectedCategory,
            onCategorySelect = atlasViewModel::onCategorySelect,
            onlyActive = state.onlyActive,
            onToggleOnlyActive = atlasViewModel::onToggleOnlyActive,
            onlyPinned = onlyPinned,
            pinnedCount = pinnedCount,
            onPinnedToggle = onToggleOnlyPinned,
            activeCount = state.activeCount,
            totalCount = state.totalCount,
            onTestFingerprint = onTestFingerprint,
            onTestVoiceAssist = onTestVoiceAssist,
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(stableItems.entries, key = { it.id }, contentType = { "sensor_entry" }) { entry ->
                SensorEntryCard(entry = entry, onCardClick = onCardClick, onActionClick = onActionClick)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AtlasTopBar(
    activeCount: Int,
    totalCount: Int,
    scrollBehavior: TopAppBarScrollBehavior,
    onAutoTestClick: () -> Unit,
    onCopyClick: () -> Unit,
) {
    LargeTopAppBar(
        title = {
            Text(
                text = stringResource(R.string.title_sensors_count, activeCount, totalCount),
                fontWeight = FontWeight.Normal,
            )
        },
        actions = {
            TextButton(onClick = onAutoTestClick) { Text(stringResource(R.string.action_auto_test)) }
            TextButton(onClick = onCopyClick) { Text(stringResource(R.string.action_copy)) }
        },
        scrollBehavior = scrollBehavior,
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
    )
}

private fun launchVoiceAssist(
    context: Context,
    atlasViewModel: SensorAtlasViewModel,
) {
    atlasViewModel.onVoiceAssistLaunched()
    try {
        context.startActivity(Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Log.w(SCREEN_TAG, "Voice assist unavailable", e)
    }
}
