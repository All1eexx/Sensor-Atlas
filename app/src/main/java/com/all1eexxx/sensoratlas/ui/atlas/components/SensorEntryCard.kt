package com.all1eexxx.sensoratlas.ui.atlas.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import com.all1eexxx.sensoratlas.ui.atlas.HardwareTester

@Composable
fun SensorEntryCard(
    entry: SensorEntry,
    onCardClick: (SensorEntry) -> Unit,
    onActionClick: (SensorEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleText =
        if (entry.customName != null) {
            stringResource(entry.nameRes, entry.customName)
        } else {
            stringResource(entry.nameRes)
        }
    val actionRes =
        HardwareTester.resolveActionLabel(
            id = entry.id,
            isSupported = entry.isSupported,
            existingLabel = entry.actionLabelRes,
        )

    Surface(
        onClick = { onCardClick(entry) },
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color =
            if (entry.isSupported) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
        tonalElevation = if (entry.isSupported) 1.dp else 0.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(entry.category.titleRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color =
                        if (entry.isSupported) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
                Text(
                    text = entry.value,
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        if (entry.isSupported) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                )
            }

            EntryTrailingAction(
                isSupported = entry.isSupported,
                actionRes = actionRes,
                onActionClick = { onActionClick(entry) },
            )
        }
    }
}

@Composable
private fun EntryTrailingAction(
    isSupported: Boolean,
    @StringRes actionRes: Int?,
    onActionClick: () -> Unit,
) {
    if (actionRes != null) {
        FilledTonalButton(
            onClick = onActionClick,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(
                text = stringResource(actionRes),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    } else {
        val statusBadge = stringResource(if (isSupported) R.string.badge_active else R.string.badge_none)
        Surface(
            shape = RoundedCornerShape(10.dp),
            color =
                if (isSupported) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
        ) {
            Text(
                text = statusBadge,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (isSupported) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}
