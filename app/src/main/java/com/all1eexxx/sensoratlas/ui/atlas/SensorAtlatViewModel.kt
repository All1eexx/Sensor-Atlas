package com.all1eexxx.sensoratlas.ui.atlas

import android.app.Application
import android.view.MotionEvent
import androidx.compose.runtime.Immutable
import androidx.compose.ui.input.key.Key
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.data.repository.SensorAtlasRepository
import com.all1eexxx.sensoratlas.data.tracker.ScreenCaptureTracker
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@Immutable
data class SensorAtlasUiState(
    val items: List<SensorEntry> = emptyList(),
    val totalCount: Int = 0,
    val activeCount: Int = 0,
    val query: String = "",
    val selectedCategory: SensorCategory? = null,
    val onlyActive: Boolean = false,
)

class SensorAtlasViewModel(
    application: Application,
    screenTracker: ScreenCaptureTracker,
) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = SensorAtlasRepository(appContext, screenTracker)

    private val queryFlow = MutableStateFlow("")
    private val categoryFlow = MutableStateFlow<SensorCategory?>(null)
    private val onlyActiveFlow = MutableStateFlow(false)
    private val dpadState = MutableStateFlow(appContext.getString(R.string.val_idle))
    private val voiceAssistState = MutableStateFlow(appContext.getString(R.string.val_ready))
    private val screenTouchState = MutableStateFlow(appContext.getString(R.string.val_waiting))
    private val touchscreenState = MutableStateFlow(appContext.getString(R.string.val_waiting))
    private val stylusState = MutableStateFlow(appContext.getString(R.string.val_none))

    val uiState: StateFlow<SensorAtlasUiState> =
        combine(
            repository.observeAllSensors(),
            queryFlow,
            categoryFlow,
            onlyActiveFlow,
            combine(dpadState, voiceAssistState, screenTouchState, touchscreenState, stylusState) {
                dpad,
                voice,
                touch,
                multi,
                stylus,
                ->
                listOf(
                    SensorEntry(
                        "in_dpad",
                        38,
                        SensorCategory.AUDIO_INPUT,
                        R.string.s_in_dpad,
                        value = dpad,
                        isSupported = true,
                    ),
                    SensorEntry(
                        "in_voice",
                        39,
                        SensorCategory.AUDIO_INPUT,
                        R.string.s_in_voice,
                        value = voice,
                        isSupported = true,
                    ),
                    SensorEntry(
                        "ts_touch",
                        100,
                        SensorCategory.TOUCH_STYLUS,
                        R.string.s_ts_touch,
                        value = touch,
                        isSupported = true,
                    ),
                    SensorEntry(
                        "ts_screen",
                        101,
                        SensorCategory.TOUCH_STYLUS,
                        R.string.s_ts_screen,
                        value = multi,
                        isSupported = true,
                    ),
                    SensorEntry(
                        "ts_stylus",
                        102,
                        SensorCategory.TOUCH_STYLUS,
                        R.string.s_ts_stylus,
                        value = stylus,
                        isSupported = true,
                    ),
                )
            },
        ) { repoItems, query, category, onlyActive, interactiveItems ->
            val all = (repoItems + interactiveItems).sortedBy { it.order }
            val filtered =
                all.filter { entry ->
                    val matchCat = category == null || entry.category == category
                    val matchActive = !onlyActive || entry.isSupported
                    val resolvedName = resolveTitle(entry)
                    val matchQuery =
                        query.isBlank() ||
                            resolvedName.contains(query, ignoreCase = true) ||
                            entry.value.contains(query, ignoreCase = true)
                    matchCat && matchActive && matchQuery
                }
            SensorAtlasUiState(
                items = filtered,
                totalCount = all.size,
                activeCount = all.count { it.isSupported },
                query = query,
                selectedCategory = category,
                onlyActive = onlyActive,
            )
        }.flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = SensorAtlasUiState(),
            )

    private fun resolveTitle(entry: SensorEntry): String =
        if (entry.customName != null) {
            appContext.getString(entry.nameRes, entry.customName)
        } else {
            appContext.getString(entry.nameRes)
        }

    fun buildReportText(): String =
        uiState.value.items.joinToString("\n") { entry ->
            "${resolveTitle(entry)}: ${entry.value}"
        }

    fun onQueryChange(newQuery: String) {
        queryFlow.value = newQuery
    }

    fun onCategorySelect(category: SensorCategory?) {
        categoryFlow.update { current -> if (current == category) null else category }
    }

    fun onToggleOnlyActive() {
        onlyActiveFlow.update { !it }
    }

    fun onVoiceAssistLaunched() {
        voiceAssistState.value = appContext.getString(R.string.val_launched)
    }

    fun onDpadKey(key: Key): Boolean {
        val label =
            when (key) {
                Key.DirectionUp -> "UP"
                Key.DirectionDown -> "DOWN"
                Key.DirectionLeft -> "LEFT"
                Key.DirectionRight -> "RIGHT"
                Key.DirectionCenter -> "CENTER"
                else -> return false
            }
        dpadState.value = label
        return true
    }

    fun onPointerMotion(event: MotionEvent) {
        val actionRes =
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> R.string.touch_down
                MotionEvent.ACTION_MOVE -> R.string.touch_move
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> R.string.touch_up
                MotionEvent.ACTION_HOVER_MOVE -> R.string.touch_hover
                else -> R.string.touch_event
            }
        val actionName = appContext.getString(actionRes)
        val toolType = event.getToolType(0)
        val x = event.x.toInt()
        val y = event.y.toInt()
        val pressure = "%.2f".format(event.pressure)
        val size = "%.2f".format(event.size)

        screenTouchState.value = appContext.getString(R.string.val_touch_fmt, actionName, x, y)
        touchscreenState.value = appContext.getString(R.string.val_multi_fmt, event.pointerCount, pressure, size)

        if (toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER) {
            val tiltDeg = Math.toDegrees(event.getAxisValue(MotionEvent.AXIS_TILT).toDouble()).toInt()
            val orientDeg = Math.toDegrees(event.orientation.toDouble()).toInt()
            val modeRes = if (toolType == MotionEvent.TOOL_TYPE_ERASER) R.string.stylus_eraser else R.string.stylus_pen
            stylusState.value =
                appContext.getString(
                    R.string.val_stylus_fmt,
                    appContext.getString(modeRes),
                    pressure,
                    tiltDeg,
                    orientDeg,
                )
        }
    }

    class Factory(
        private val application: Application,
        private val screenTracker: ScreenCaptureTracker,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SensorAtlasViewModel(application, screenTracker) as T
    }
}
