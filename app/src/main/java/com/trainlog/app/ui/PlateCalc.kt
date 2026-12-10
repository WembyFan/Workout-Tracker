package com.trainlog.app.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToLong

/** Plate sizes (kg), heaviest first, with standard competition colours. */
private val PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
private val BARS = listOf(20.0, 15.0, 10.0, 0.0)

private fun plateColor(kg: Double): Color = when (kg) {
    25.0 -> Color(0xFFE53935)
    20.0 -> Color(0xFF1E88E5)
    15.0 -> Color(0xFFFDD835)
    10.0 -> Color(0xFF43A047)
    5.0 -> Color(0xFFF5F5F5)
    2.5 -> Color(0xFFC62828)
    else -> Color(0xFFB0B0B0)
}

/** Plate height relative to a 25 kg plate, and thickness in dp. */
private fun plateShape(kg: Double): Pair<Float, Float> = when (kg) {
    25.0, 20.0 -> 1f to 14f
    15.0 -> 0.9f to 12f
    10.0 -> 0.78f to 10f
    5.0 -> 0.6f to 8f
    2.5 -> 0.47f to 6f
    else -> 0.38f to 5f
}

/** Remembers bar and which plates you have between uses. */
private class PlatePrefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("plates", Context.MODE_PRIVATE)
    var bar: Double
        get() = p.getFloat("bar", 20f).toDouble()
        set(v) { p.edit().putFloat("bar", v.toFloat()).apply() }
    var owned: Set<Double>
        get() = p.getStringSet("owned", null)?.mapNotNull { it.toDoubleOrNull() }?.toSet() ?: PLATES.toSet()
        set(v) { p.edit().putStringSet("owned", v.map { it.toString() }.toSet()).apply() }
}

/** Greedy plate split for one side. Returns the plates and whatever couldn't be loaded. */
fun platesPerSide(total: Double, bar: Double, owned: Collection<Double>): Pair<List<Double>, Double> {
    var side = (total - bar) / 2
    if (side <= 0) return emptyList<Double>() to 0.0
    val out = mutableListOf<Double>()
    for (p in owned.sortedDescending()) {
        while (side >= p - 1e-6) { out += p; side -= p }
    }
    return out to (side * 2).let { if (abs(it) < 1e-6) 0.0 else it }
}

private fun kg(v: Double) = fmtNum((v * 100).roundToLong() / 100.0)

/**
 * Plate calculator. Shows how to load [initial] kg on the bar. The plate buttons are the
 * plates you're using: tap one to grey it out and the bar is worked out again without it.
 * [onUse] sends the total back if it had to change.
 */
@Composable
fun PlateDialog(initial: Double?, onUse: ((Double) -> Unit)?, onDismiss: () -> Unit) {
    val prefs = PlatePrefs(LocalContext.current)
    var bar by remember { mutableDoubleStateOf(prefs.bar) }
    var owned by remember { mutableStateOf(prefs.owned) }
    val target = initial ?: 0.0

    val (plates, leftover) = platesPerSide(target, bar, owned)
    val total = bar + plates.sum() * 2

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plate calculator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(kg(total), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(" kg", fontSize = 18.sp, color = Palette.Grey, modifier = Modifier.padding(bottom = 5.dp))
                }
                if (leftover > 0) {
                    Text("Can't make ${kg(target)} kg exactly with these plates. Closest is ${kg(total)} kg.",
                        color = Color(0xFFFF9F0A), fontSize = 13.sp)
                }

                Barbell(plates, Modifier.fillMaxWidth().height(110.dp))
                Text(
                    if (plates.isEmpty()) (if (bar > 0) "Just the bar" else "Nothing loaded")
                    else "Each side: " + plates.joinToString("  +  ") { kg(it) },
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                )

                // Plates in use: tap to switch one off (greyed) or back on.
                Text("Plates you're using · tap one to leave it out", color = Palette.Grey, fontSize = 12.sp)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PLATES.forEach { p ->
                        val on = p in owned
                        Surface(
                            onClick = {
                                owned = if (on) owned - p else owned + p
                                prefs.owned = owned
                            },
                            shape = CircleShape,
                            color = if (on) plateColor(p) else Color(0xFF2C2C2E),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    kg(p), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    color = when {
                                        !on -> Color(0xFF5A5A5E)
                                        p == 5.0 || p == 15.0 || p == 1.25 -> Color.Black
                                        else -> Color.White
                                    },
                                    textDecoration = if (on) null else androidx.compose.ui.text.style.TextDecoration.LineThrough,
                                )
                            }
                        }
                    }
                }

                // Bar choice.
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Bar", color = Palette.Grey, fontSize = 13.sp, modifier = Modifier.width(34.dp))
                    BARS.forEach { b ->
                        FilterChip(
                            selected = bar == b,
                            onClick = { bar = b; prefs.bar = b },
                            label = { Text(if (b == 0.0) "None" else kg(b)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (onUse != null && abs(total - target) > 1e-6) {
                TextButton(onClick = { onUse(total); onDismiss() }) { Text("Use ${kg(total)} kg") }
            } else {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        },
        dismissButton = {
            if (onUse != null && abs(total - target) > 1e-6) TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/** Side-on barbell: plates on both sleeves, heaviest nearest the middle. */
@Composable
private fun Barbell(plates: List<Double>, modifier: Modifier) {
    Canvas(modifier) {
        val cy = size.height / 2
        val maxH = size.height * 0.95f
        val barColor = Color(0xFF9A9AA0)
        val sleeveStart = size.width * 0.34f   // inner collar on the left
        // Bar shaft and sleeves.
        drawRoundRect(barColor, Offset(0f, cy - 3.dp.toPx()), Size(size.width, 6.dp.toPx()), CornerRadius(3.dp.toPx()))
        val collarW = 6.dp.toPx(); val collarH = 26.dp.toPx()
        listOf(sleeveStart, size.width - sleeveStart - collarW).forEach { x ->
            drawRoundRect(Color(0xFFBDBDC2), Offset(x, cy - collarH / 2), Size(collarW, collarH), CornerRadius(2.dp.toPx()))
        }
        // Plates, working outwards from each collar.
        var left = sleeveStart
        var right = size.width - sleeveStart
        val gap = 1.5.dp.toPx()
        plates.forEach { p ->
            val (rel, thick) = plateShape(p)
            val h = maxH * rel
            val w = thick.dp.toPx()
            left -= w + gap
            drawRoundRect(plateColor(p), Offset(left, cy - h / 2), Size(w, h), CornerRadius(2.dp.toPx()))
            drawRoundRect(plateColor(p), Offset(right + gap, cy - h / 2), Size(w, h), CornerRadius(2.dp.toPx()))
            right += w + gap
        }
    }
}
