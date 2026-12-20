package com.all1eexxx.sensoratlas.data.tracker

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object PinnedSensorsStore {
    private const val PREFS_NAME = "sensor_atlas_pins"
    private const val KEY_IDS = "pinned_ids"

    private val _pinnedIds = MutableStateFlow<Set<String>>(emptySet())
    val pinnedIds: StateFlow<Set<String>> = _pinnedIds.asStateFlow()

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _pinnedIds.value = prefs.getStringSet(KEY_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun togglePin(
        context: Context,
        sensorId: String,
    ) {
        _pinnedIds.update { current ->
            val next = if (sensorId in current) current - sensorId else current + sensorId
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit { putStringSet(KEY_IDS, next) }
            next
        }
    }
}
