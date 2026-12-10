package com.trainlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

/** Workout clock: m:ss under an hour, h:mm:ss after. */
fun fmtElapsed(totalSec: Long): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}

/**
 * Hours + minutes scroll wheels. [initialMin] is the starting duration in minutes;
 * [onSave] gets the new duration in minutes.
 */
@Composable
fun DurationDialog(
    title: String,
    initialMin: Int,
    note: String? = null,
    confirm: String = "Save",
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val start = initialMin.coerceIn(0, MAX_HOURS * 60 + 59)
    var hours by remember { mutableIntStateOf(start / 60) }
    var minutes by remember { mutableIntStateOf(start % 60) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(contentAlignment = Alignment.Center) {
                    // Highlight band behind the selected row.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(ROW_H)
                            .background(Palette.Raised, RoundedCornerShape(12.dp)),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Wheel(count = MAX_HOURS + 1, initial = hours, onChange = { hours = it })
                        Text("h", color = Palette.Grey, fontSize = 18.sp, modifier = Modifier.padding(end = 20.dp))
                        Wheel(count = 60, initial = minutes, onChange = { minutes = it }, twoDigits = true)
                        Text("min", color = Palette.Grey, fontSize = 18.sp)
                    }
                }
                if (note != null) {
                    Text(note, color = Palette.Grey, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(hours * 60 + minutes) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private const val MAX_HOURS = 9
private val ROW_H = 48.dp
private const val VISIBLE = 5 // rows shown; the middle one is selected

@Composable
private fun Wheel(count: Int, initial: Int, onChange: (Int) -> Unit, twoDigits: Boolean = false) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = initial)
    val fling = rememberSnapFlingBehavior(state, SnapPosition.Center)
    // The row nearest the middle of the wheel is the selected value.
    val selected by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index ?: initial
        }
    }
    LaunchedEffect(selected) { onChange(selected) }
    LazyColumn(
        state = state,
        flingBehavior = fling,
        contentPadding = PaddingValues(vertical = ROW_H * (VISIBLE / 2)),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(72.dp).height(ROW_H * VISIBLE),
    ) {
        items(count) { i ->
            val dist = abs(i - selected)
            Box(Modifier.height(ROW_H).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    if (twoDigits) String.format(Locale.US, "%02d", i) else "$i",
                    color = if (dist == 0) Color.White else Palette.Grey,
                    fontSize = if (dist == 0) 28.sp else 22.sp,
                    fontWeight = if (dist == 0) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.alpha(if (dist >= 2) 0.4f else 1f),
                )
            }
        }
    }
}
