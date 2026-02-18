package com.darmasr.charity.ui.custom_compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun CircularProgressBar(
    progress: Float,
    maxProgress: Float,
    color: Color = Color.Blue,
    modifier: Modifier = Modifier
) {
    val strokeWidth = 8.dp
    val backgroundColor = Color.LightGray

    Box(
        modifier = modifier.size(100.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Draw background circle
            drawArc(
                color = backgroundColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round),
                size = Size(size.width, size.height)
            )

            // Draw progress arc
            // sweepAngle = (progress / maxProgress) * 360f,
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = (maxProgress / maxProgress) * 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round),
                size = Size(size.width, size.height)
            )
        }

        // Display progress percentage
        Text(
            text = "${progress.toInt()}/${maxProgress.toInt()}",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black
        )
    }

}

@Composable
fun CircularBar(
    progress: Float,
    color: Color = Color.Blue,
    modifier: Modifier = Modifier
) {
    val strokeWidth = 8.dp
    val backgroundColor = Color.LightGray

    Box(
        modifier = modifier.size(100.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Draw background circle
            drawArc(
                color = backgroundColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round),
                size = Size(size.width, size.height)
            )

            // Draw progress arc
            // sweepAngle = (progress / maxProgress) * 360f,
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle =  360f,
                useCenter = false,
                style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round),
                size = Size(size.width, size.height)
            )
        }

        // Display progress percentage
        Text(
            text = "${progress.toInt()}",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
    }

}

@Preview
@Composable
fun CircularProgressExample() {
    var progress by remember { mutableStateOf(0f) }
    val maxProgress = 100f

    // Simulate progress over time
    LaunchedEffect(Unit) {
        while (progress < maxProgress) {
            delay(50) // Adjust delay for smoother/faster animation
            progress += 1f
        }
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressBar(50f, maxProgress, color = Color.Magenta)
        }
    }
}