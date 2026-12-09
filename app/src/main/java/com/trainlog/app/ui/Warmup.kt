package com.trainlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor

data class WarmupSet(val weight: Double, val reps: Int, val isBar: Boolean = false)

/**
 * Ramp-up to [working] kg: empty bar × 10, then about 40% × 5, 60% × 3, 80% × 2,
 * rounded down to [step] kg. Steps that would be at or below the bar, or repeat a weight, are dropped.
 */
fun warmupSets(working: Double, bar: Double, step: Double = 2.5): List<WarmupSet> {
    if (working <= 0) return emptyList()
    val out = mutableListOf<WarmupSet>()
    if (bar > 0 && working > bar) out += WarmupSet(bar, 10, isBar = true)
    listOf(0.4 to 5, 0.6 to 3, 0.8 to 2).forEach { (pct, reps) ->
        val w = floor(working * pct / step) * step
        if (w > bar && w < working && out.none { it.weight == w }) out += WarmupSet(w, reps)
    }
    return out
}

/** Warm-up calculator. Just a guide: nothing here is saved to your log. */
@Composable
fun WarmupDialog(exercise: String, working: Double?, onDismiss: () -> Unit) {
    var target by remember { mutableStateOf(working?.takeIf { it > 0 }?.let { fmtNum(it) } ?: "") }
    var bar by remember { mutableStateOf("20") }
    val done = remember { mutableStateListOf<Int>() }
    val sets = warmupSets(target.toDoubleOrNull() ?: 0.0, bar.toDoubleOrNull() ?: 0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Warm-up")
                Text(exercise, color = Palette.Blue, fontSize = 15.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(target, { target = it; done.clear() }, Modifier.weight(1.4f), label = "Working kg")
                    NumberField(bar, { bar = it; done.clear() }, Modifier.weight(1f), label = "Bar kg")
                }
                if (sets.isEmpty()) {
                    Text("Enter your first working weight to see warm-up sets.", color = Palette.Grey)
                }
                sets.forEachIndexed { i, s ->
                    val ticked = i in done
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (ticked) Palette.DoneRow else Palette.Raised)
                            .clickable { if (ticked) done.remove(i) else done.add(i) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("W${i + 1}", Modifier.width(40.dp), color = Palette.Grey, fontWeight = FontWeight.Bold)
                        Text(
                            (if (s.isBar) "Bar " else "") + "${fmtNum(s.weight)} kg × ${s.reps}",
                            Modifier.weight(1f),
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(if (ticked) "✓" else "", color = Palette.Green, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (sets.isNotEmpty()) {
                    Text("Tap to tick off. Warm-ups aren't saved, so they won't affect your records.", color = Palette.Grey, fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
