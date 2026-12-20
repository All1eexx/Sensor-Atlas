package com.all1eexxx.sensoratlas.ui.atlas.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.data.tracker.SatellitePoint
import kotlin.math.cos
import kotlin.math.sin

private val FINGER_COLORS = listOf(
    Color(0xFFFF5252), Color(0xFF4CAF50), Color(0xFF448AFF), Color(0xFFFFB300), Color(0xFFE040FB),
    Color(0xFF00BCD4), Color(0xFFFF7043), Color(0xFF8BC34A), Color(0xFF7C4DFF), Color(0xFFFF4081),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MultitouchTestDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pointers = remember { mutableStateMapOf<Long, Offset>() }
    val activePositions by remember { derivedStateOf { pointers.values.toList() } }
    val textMeasurer = rememberTextMeasurer()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF101318))
                .combinedClickable(onClick = {}, onLongClick = onDismiss)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { change ->
                                if (change.pressed) {
                                    pointers[change.id.value] = change.position
                                } else {
                                    pointers.remove(change.id.value)
                                }
                            }
                        }
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                activePositions.forEachIndexed { idx, pos ->
                    val color = FINGER_COLORS[idx % FINGER_COLORS.size]
                    drawCircle(color = color.copy(alpha = 0.25f), radius = 64.dp.toPx(), center = pos)
                    drawCircle(color = color, radius = 48.dp.toPx(), center = pos, style = Stroke(width = 3.dp.toPx()))
                    drawLine(color.copy(alpha = 0.6f), Offset(0f, pos.y), Offset(size.width, pos.y), 1.dp.toPx())
                    drawLine(color.copy(alpha = 0.6f), Offset(pos.x, 0f), Offset(pos.x, size.height), 1.dp.toPx())
                    val label = "#${idx + 1} (${pos.x.toInt()}, ${pos.y.toInt()})"
                    val layout = textMeasurer.measure(label, TextStyle(color = Color.White, fontSize = 12.sp))
                    drawText(
                        layout,
                        topLeft = Offset(
                            (pos.x - layout.size.width / 2f).coerceIn(8f, size.width - layout.size.width - 8f),
                            (pos.y - 78.dp.toPx()).coerceAtLeast(16f),
                        ),
                    )
                }
            }

            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.72f),
            ) {
                Text(
                    text = "${activePositions.size} • ${stringResource(R.string.multitouch_test_hint)}",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
fun BubbleLevelWidget(
    axisX: Float,
    axisY: Float,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val normX = (axisX / 10f).coerceIn(-1f, 1f)
    val normY = (axisY / 10f).coerceIn(-1f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.level_bubble_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = primaryColor,
        )
        Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
            val maxR = (size.minDimension / 2f) - 8.dp.toPx()
            drawCircle(color = gridColor, radius = maxR, center = center, style = Stroke(width = 1.5.dp.toPx()))
            drawCircle(color = gridColor, radius = maxR * 0.5f, center = center, style = Stroke(width = 1.dp.toPx()))
            drawLine(gridColor, Offset(center.x - maxR, center.y), Offset(center.x + maxR, center.y), 1.dp.toPx())
            drawLine(gridColor, Offset(center.x, center.y - maxR), Offset(center.x, center.y + maxR), 1.dp.toPx())

            val bubbleOffset = Offset(
                x = center.x + normX * (maxR - 14.dp.toPx()),
                y = center.y + normY * (maxR - 14.dp.toPx()),
            )
            drawCircle(color = primaryColor.copy(alpha = 0.25f), radius = 18.dp.toPx(), center = bubbleOffset)
            drawCircle(color = primaryColor, radius = 12.dp.toPx(), center = bubbleOffset)
        }
    }
}

@Composable
fun GnssSkyplotRadar(
    satellites: Array<SatellitePoint>,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${stringResource(R.string.skyplot_title)} (${satellites.size})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = primaryColor,
        )
        Canvas(modifier = Modifier.fillMaxWidth().height(180.dp)) {
            val maxR = (size.minDimension / 2f) - 10.dp.toPx()
            drawCircle(gridColor, maxR, center, style = Stroke(1.5.dp.toPx()))
            drawCircle(gridColor, maxR * 0.66f, center, style = Stroke(1.dp.toPx()))
            drawCircle(gridColor, maxR * 0.33f, center, style = Stroke(1.dp.toPx()))
            drawLine(gridColor, Offset(center.x - maxR, center.y), Offset(center.x + maxR, center.y), 1.dp.toPx())
            drawLine(gridColor, Offset(center.x, center.y - maxR), Offset(center.x, center.y + maxR), 1.dp.toPx())

            satellites.forEach { sat ->
                val r = ((90f - sat.elevationDeg.coerceIn(0f, 90f)) / 90f) * maxR
                val rad = Math.toRadians((sat.azimuthDeg - 90f).toDouble())
                val pt = Offset(
                    x = center.x + (r * cos(rad)).toFloat(),
                    y = center.y + (r * sin(rad)).toFloat(),
                )
                val dotColor = if (sat.usedInFix) Color(0xFF4CAF50) else Color(0xFFFFB300)
                drawCircle(dotColor, radius = 5.dp.toPx(), center = pt)
            }
        }
    }
}
