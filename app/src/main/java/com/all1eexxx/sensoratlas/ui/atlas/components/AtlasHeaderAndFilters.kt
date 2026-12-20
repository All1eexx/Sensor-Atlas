package com.all1eexxx.sensoratlas.ui.atlas.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorCategory

@Composable
fun AtlasHeaderAndFilters(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedCategory: SensorCategory?,
    onCategorySelect: (SensorCategory?) -> Unit,
    onlyActive: Boolean,
    onToggleOnlyActive: () -> Unit,
    onlyPinned: Boolean,
    pinnedCount: Int,
    onPinnedToggle: () -> Unit,
    activeCount: Int,
    totalCount: Int,
    onTestFingerprint: () -> Unit,
    onTestVoiceAssist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.hint_search)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            trailingIcon = {
                if (query.isNotEmpty()) {
                    TextButton(onClick = { onQueryChange("") }) {
                        Text(stringResource(R.string.btn_clear))
                    }
                }
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = onTestFingerprint,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.btn_test_fingerprint),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
            FilledTonalButton(
                onClick = onTestVoiceAssist,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.btn_test_voice),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 8.dp),
        ) {
            item {
                FilterChip(
                    selected = onlyPinned,
                    onClick = onPinnedToggle,
                    label = { Text(stringResource(R.string.filter_pinned, pinnedCount)) },
                )
            }
            item {
                FilterChip(
                    selected = onlyActive,
                    onClick = onToggleOnlyActive,
                    label = { Text(stringResource(R.string.chip_active_only, activeCount)) },
                )
            }
            item {
                FilterChip(
                    selected = selectedCategory == null && !onlyPinned,
                    onClick = {
                        if (onlyPinned) onPinnedToggle()
                        onCategorySelect(null)
                    },
                    label = { Text(stringResource(R.string.chip_all, totalCount)) },
                )
            }
            items(SensorCategory.entries, key = { it.name }) { cat ->
                FilterChip(
                    selected = selectedCategory == cat && !onlyPinned,
                    onClick = {
                        if (onlyPinned) onPinnedToggle()
                        onCategorySelect(if (selectedCategory == cat) null else cat)
                    },
                    label = { Text(stringResource(cat.titleRes)) },
                )
            }
        }
    }
}
