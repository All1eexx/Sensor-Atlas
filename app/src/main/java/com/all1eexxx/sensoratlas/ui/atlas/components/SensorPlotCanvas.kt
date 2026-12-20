package com.all1eexxx.sensoratlas.ui.atlas.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val CHART_AXIS_COLORS =
    listOf(
        Color(0xFFFF5252),
        Color(0xFF4CAF50),
        Color(0xFF448AFF),
        Color(0xFFFFB300),
    )

private data class PlotBounds(
    val leftMargin: Float,
    val plotWidth: Float,
    val plotHeight: Float,
    val minVal: Float,
    val maxVal: Float,
    val range: Float,
    val sampleCount: Int,
)

fun computeChartStats(
    samples: Array<FloatArray>,
    activeIndices: IntArray,
): FloatArray {
    val flat = mutableListOf<Float>()
    for (arr in samples) {
        for (idx in activeIndices) {
            if (idx in arr.indices) flat.add(arr[idx])
        }
    }
    val min = flat.minOrNull() ?: 0f
    val max = flat.maxOrNull() ?: 1f
    val avg = if (flat.isNotEmpty()) flat.average().toFloat() else 0f
    return floatArrayOf(min, avg, max, max - min)
}

@Composable
fun CoordinatePlotCanvas(
    samples: Array<FloatArray>,
    axisIndices: IntArray,
    heightDp: Int,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val stats = remember(samples, axisIndices) { computeChartStats(samples, axisIndices) }
    val minVal = stats[0]
    val maxVal = stats[2]
    val deltaVal = stats[3]

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(heightDp.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(12.dp),
    ) {
        val leftMargin = 52.dp.toPx()
        val bottomMargin = 18.dp.toPx()
        val plotWidth = (size.width - leftMargin).coerceAtLeast(10f)
        val plotHeight = (size.height - bottomMargin).coerceAtLeast(10f)
        val range = deltaVal.coerceAtLeast(0.001f)

        drawGridAndAxes(
            textMeasurer = textMeasurer,
            gridColor = gridColor,
            labelColor = labelColor,
            bounds = PlotBounds(leftMargin, plotWidth, plotHeight, minVal, maxVal, range, samples.size),
        )

        val stepX = plotWidth / (samples.size - 1)
        for (axisIdx in axisIndices) {
            val color = CHART_AXIS_COLORS[axisIdx]
            val path = Path()
            val points = ArrayList<Offset>(samples.size)

            samples.forEachIndexed { ptIdx: Int, arr: FloatArray ->
                val v = arr.getOrElse(axisIdx) { arr.firstOrNull() ?: 0f }
                val pt = Offset(leftMargin + ptIdx * stepX, (1f - ((v - minVal) / range)) * plotHeight)
                points.add(pt)
                if (ptIdx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }

            if (axisIndices.size == 1 && points.isNotEmpty()) {
                val fillPath =
                    Path().apply {
                        addPath(path)
                        lineTo(points.last().x, plotHeight)
                        lineTo(leftMargin, plotHeight)
                        close()
                    }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), Color.Transparent)),
                )
            }

            drawPath(path = path, color = color, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
            points.forEach { pt: Offset ->
                drawCircle(color = color, radius = 2.5.dp.toPx(), center = pt)
            }
        }
    }
}

private fun DrawScope.drawGridAndAxes(
    textMeasurer: TextMeasurer,
    gridColor: Color,
    labelColor: Color,
    bounds: PlotBounds,
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
    val labelStyle = TextStyle(color = labelColor, fontSize = 9.sp)

    for (step in 0..3) {
        val frac = step / 3f
        val y = frac * bounds.plotHeight
        val tickVal = bounds.maxVal - frac * (bounds.maxVal - bounds.minVal)
        drawLine(
            color = gridColor.copy(alpha = 0.55f),
            start = Offset(bounds.leftMargin, y),
            end = Offset(bounds.leftMargin + bounds.plotWidth, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = if (step in 1..2) dash else null,
        )
        val layout = textMeasurer.measure(text = "%.2f".format(tickVal), style = labelStyle)
        drawText(
            layout,
            topLeft = Offset(0f, (y - layout.size.height / 2f).coerceIn(0f, bounds.plotHeight - layout.size.height)),
        )
    }

    if (bounds.minVal < 0f && bounds.maxVal > 0f) {
        val zeroY = (1f - ((0f - bounds.minVal) / bounds.range)) * bounds.plotHeight
        drawLine(
            color = labelColor.copy(alpha = 0.65f),
            start = Offset(bounds.leftMargin, zeroY),
            end = Offset(bounds.leftMargin + bounds.plotWidth, zeroY),
            strokeWidth = 1.4.dp.toPx(),
        )
    }

    listOf(0, bounds.sampleCount / 2, bounds.sampleCount - 1).forEachIndexed { i, idx ->
        val x = bounds.leftMargin + (idx.toFloat() / (bounds.sampleCount - 1).coerceAtLeast(1)) * bounds.plotWidth
        drawLine(
            color = gridColor.copy(alpha = 0.4f),
            start = Offset(x, 0f),
            end = Offset(x, bounds.plotHeight),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash,
        )
        val secLabel =
            when (i) {
                0 -> "-${(bounds.sampleCount * 0.2f).toInt()}s"
                1 -> "-${(bounds.sampleCount * 0.1f).toInt()}s"
                else -> "0s"
            }
        val layout = textMeasurer.measure(text = secLabel, style = labelStyle)
        drawText(
            layout,
            topLeft =
                Offset(
                    (x - layout.size.width / 2f).coerceIn(bounds.leftMargin, size.width - layout.size.width),
                    bounds.plotHeight + 3.dp.toPx(),
                ),
        )
    }
}
