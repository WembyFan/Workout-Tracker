@file:OptIn(ExperimentalMaterial3Api::class)

package com.trainlog.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val RPE_VALUES = listOf(6.0, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0)

private val RPE_COLORS = listOf(
    Color(0xFF34C759), Color(0xFF7CC243), Color(0xFFB5C21F), Color(0xFFE5C100),
    Color(0xFFF5A623), Color(0xFFF57C00), Color(0xFFF04E23), Color(0xFFE53935),
)

private val RPE_TEXT = listOf(
    "Moderate effort" to "Could do 4 or more reps",
    "Hard effort" to "Could do 3 more reps",
    "Hard effort" to "Could do 2, maybe 3 more reps",
    "Very hard effort" to "Could do 2 more reps",
    "Very hard effort" to "Could do 1, maybe 2 more reps",
    "Extremely hard effort" to "Could do 1 more rep",
    "Extremely hard effort" to "Could maybe do 1 more rep",
    "Maximum effort" to "Couldn't do another rep",
)

fun rpeIndex(v: Double?): Int =
    if (v == null) -1 else RPE_VALUES.indices.minByOrNull { kotlin.math.abs(RPE_VALUES[it] - v) } ?: -1

/** Slides up from the bottom: big value, description, colour slider, green tick to confirm. */
@Composable
fun RpeSheet(initial: Double?, onPick: (Double?) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var index by remember { mutableIntStateOf(rpeIndex(initial).takeIf { it >= 0 } ?: RPE_VALUES.indexOf(8.0)) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Palette.Card,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(fmtNum(RPE_VALUES[index]), fontSize = 64.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(RPE_TEXT[index].first, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(RPE_TEXT[index].second, fontSize = 17.sp, color = Palette.Grey, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(24.dp))
            RpeSlider(index) { index = it }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { onPick(RPE_VALUES[index]) },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Green),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { CheckMark(Color.White, Modifier.size(28.dp)) }
            if (initial != null) {
                TextButton(onClick = { onPick(null) }) { Text("Clear RPE", color = Palette.Grey) }
            }
        }
    }
}

@Composable
private fun RpeSlider(index: Int, onIndex: (Int) -> Unit) {
    val n = RPE_VALUES.size
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(index)
    val set by rememberUpdatedState { i: Int ->
        if (i != current) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onIndex(i)
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Palette.Raised)
            .pointerInput(Unit) {
                detectTapGestures { o -> set(((o.x / size.width) * n).toInt().coerceIn(0, n - 1)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    set(((change.position.x / size.width) * n).toInt().coerceIn(0, n - 1))
                }
            },
    ) {
        val slot = maxWidth / n
        val fullPx = with(LocalDensity.current) { maxWidth.toPx() }
        // Coloured fill up to the selected value; the gradient spans the full width so colours stay put.
        Box(
            Modifier
                .width(slot * index + slot / 2)
                .fillMaxHeight()
                .background(Brush.horizontalGradient(RPE_COLORS, startX = 0f, endX = fullPx)),
        )
        Row(Modifier.fillMaxSize()) {
            RPE_VALUES.forEachIndexed { i, v ->
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    if (i != index) {
                        Text(fmtNum(v), color = if (i < index) Color.White else Palette.Grey, fontSize = 15.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        val thumb = 50.dp
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = slot * index + (slot - thumb) / 2)
                .size(thumb)
                .background(RPE_COLORS[index], CircleShape)
                .border(4.dp, Palette.Card, CircleShape),
        )
    }
}

@Composable
fun CheckMark(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val p = Path().apply {
            moveTo(size.width * 0.2f, size.height * 0.52f)
            lineTo(size.width * 0.42f, size.height * 0.74f)
            lineTo(size.width * 0.82f, size.height * 0.3f)
        }
        drawPath(p, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Small speedometer icon for the empty RPE button. */
@Composable
fun GaugeIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
        val r = size.minDimension / 2 - stroke
        val c = Offset(size.width / 2, size.height * 0.6f)
        drawArc(
            color, startAngle = 200f, sweepAngle = 140f, useCenter = false,
            topLeft = Offset(c.x - r, c.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawCircle(color, radius = stroke * 1.3f, center = c, style = Stroke(width = stroke))
        drawLine(color, c + Offset(stroke, -stroke), Offset(c.x + r * 0.55f, c.y - r * 0.55f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}
