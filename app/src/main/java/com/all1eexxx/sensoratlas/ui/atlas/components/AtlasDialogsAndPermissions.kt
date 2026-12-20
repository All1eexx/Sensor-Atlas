package com.all1eexxx.sensoratlas.ui.atlas.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.all1eexxx.sensoratlas.R

private val OLED_TEST_COLORS =
    listOf(
        Color.Red,
        Color.Green,
        Color.Blue,
        Color.White,
        Color.Black,
        Color.Gray,
    )

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OledBurnInTestDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var colorIndex by remember { mutableIntStateOf(0) }
    val bgColor = OLED_TEST_COLORS[colorIndex % OLED_TEST_COLORS.size]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .combinedClickable(
                        onClick = { colorIndex = (colorIndex + 1) % OLED_TEST_COLORS.size },
                        onLongClick = onDismiss,
                    ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier.padding(24.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.65f),
            ) {
                Text(
                    text = stringResource(R.string.oled_test_hint),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            }
        }
    }
}
