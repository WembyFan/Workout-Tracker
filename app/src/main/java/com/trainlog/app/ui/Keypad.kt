package com.trainlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.data.Store
import kotlin.math.max

enum class KField { KG, REPS }

data class KTarget(val exId: Long, val setId: Long, val field: KField)

/**
 * In-app number pad for the KG / REPS boxes in a workout.
 * The first key after a box is selected replaces its value; − / + step 2.5 kg or 1 rep.
 */
object Keypad {
    var target by mutableStateOf<KTarget?>(null)
        private set
    /** What the selected box shows while editing (keeps a trailing "." while typing). */
    var text by mutableStateOf("")
        private set
    private var fresh = true

    fun open(t: KTarget) {
        val s = set(t) ?: return
        target = t
        text = when (t.field) {
            KField.KG -> s.weight?.let { fmtNum(it) } ?: ""
            KField.REPS -> s.reps?.toString() ?: ""
        }
        fresh = true
    }

    fun close() { target = null; platesOpen = false }

    /** Plate calculator shown over the pad (KG boxes only). */
    var platesOpen by mutableStateOf(false)

    /** The weight in the selected KG box: typed value, else last time's grey value. */
    fun currentWeight(): Double? {
        val t = target ?: return null
        return text.toDoubleOrNull() ?: set(t)?.hintWeight
    }

    fun setWeight(v: Double) {
        val t = target ?: return
        if (t.field != KField.KG) return
        text = fmtNum(v)
        fresh = true
        commit()
    }

    private fun set(t: KTarget) =
        Store.data.value.active?.exercises?.find { it.id == t.exId }?.sets?.find { it.id == t.setId }

    private fun commit() {
        val t = target ?: return
        Store.updateSet(t.exId, t.setId) {
            when (t.field) {
                KField.KG -> it.copy(weight = text.toDoubleOrNull())
                KField.REPS -> it.copy(reps = text.toIntOrNull())
            }
        }
    }

    fun digit(d: Char) {
        val t = target ?: return
        val next = if (fresh) "$d" else text + d
        val limit = if (t.field == KField.KG) 6 else 3
        if (next.length > limit) return
        // Max two decimals on weights (e.g. 1.25 plates).
        if (next.contains('.') && next.substringAfter('.').length > 2) return
        text = if (next.length > 1 && next.startsWith("0") && next[1] != '.') next.trimStart('0').ifEmpty { "0" } else next
        fresh = false
        commit()
    }

    fun dot() {
        val t = target ?: return
        if (t.field != KField.KG) return
        text = if (fresh || text.isEmpty()) "0." else if ('.' in text) return else "$text."
        fresh = false
        commit()
    }

    fun backspace() {
        target ?: return
        text = if (fresh) "" else text.dropLast(1)
        fresh = false
        commit()
    }

    /** − / +: from the typed value, or last time's grey value if nothing is typed. */
    fun step(dir: Int) {
        val t = target ?: return
        val s = set(t) ?: return
        when (t.field) {
            KField.KG -> {
                val base = text.toDoubleOrNull() ?: s.hintWeight ?: 0.0
                text = fmtNum(max(0.0, base + dir * 2.5))
            }
            KField.REPS -> {
                val base = text.toIntOrNull() ?: s.hintReps ?: 0
                text = max(0, base + dir).toString()
            }
        }
        fresh = true
        commit()
    }

    /** →: KG moves to REPS; REPS moves to the next unticked set's KG, or closes the pad. */
    fun next() {
        val t = target ?: return
        if (t.field == KField.KG) { open(t.copy(field = KField.REPS)); return }
        val a = Store.data.value.active ?: return close()
        val flat = a.exercises.flatMap { e -> e.sets.map { e.id to it } }
        val i = flat.indexOfFirst { it.second.id == t.setId }
        val nxt = flat.drop(i + 1).firstOrNull { !it.second.done }
        if (nxt == null) close() else open(KTarget(nxt.first, nxt.second.id, KField.KG))
    }
}

@Composable
fun KeypadPanel(modifier: Modifier = Modifier) {
    val t = Keypad.target ?: return
    val gap = 8.dp
    Column(
        modifier
            .fillMaxWidth()
            .background(Color(0xFF121214))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (t.field == KField.KG) {
            Surface(
                onClick = { Keypad.platesOpen = true },
                color = Color(0xFF2C2C2E),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(38.dp),
            ) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    PlateIcon()
                    Text("  Plate calculator", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Key("1", Modifier.weight(1f)) { Keypad.digit('1') }
            Key("2", Modifier.weight(1f)) { Keypad.digit('2') }
            Key("3", Modifier.weight(1f)) { Keypad.digit('3') }
            KeyBox(Modifier.weight(0.8f), Color(0xFFC62F3A), onClick = Keypad::backspace) { BackspaceIcon() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Key("4", Modifier.weight(1f)) { Keypad.digit('4') }
            Key("5", Modifier.weight(1f)) { Keypad.digit('5') }
            Key("6", Modifier.weight(1f)) { Keypad.digit('6') }
            Key("+", Modifier.weight(0.8f), Color(0xFF8E8E93), size = 28) { Keypad.step(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Key("7", Modifier.weight(1f)) { Keypad.digit('7') }
            Key("8", Modifier.weight(1f)) { Keypad.digit('8') }
            Key("9", Modifier.weight(1f)) { Keypad.digit('9') }
            Key("−", Modifier.weight(0.8f), Color(0xFF8E8E93), size = 28) { Keypad.step(-1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            KeyBox(Modifier.weight(1f), Color.Transparent, onClick = Keypad::close) { HideKeyboardIcon() }
            Key("0", Modifier.weight(1f)) { Keypad.digit('0') }
            if (t.field == KField.KG) Key(".", Modifier.weight(1f), Color(0xFF8E8E93)) { Keypad.dot() }
            else Spacer(Modifier.weight(1f))
            Key("→", Modifier.weight(0.8f), Palette.Blue, size = 26) { Keypad.next() }
        }
    }
    if (Keypad.platesOpen) {
        PlateDialog(Keypad.currentWeight(), onUse = Keypad::setWeight, onDismiss = { Keypad.platesOpen = false })
    }
}

@Composable
private fun PlateIcon() {
    Canvas(Modifier.size(26.dp, 18.dp)) {
        val w = size.width; val h = size.height
        drawRect(Color(0xFF9A9AA0), Offset(0f, h / 2 - 1.dp.toPx()), androidx.compose.ui.geometry.Size(w, 2.dp.toPx()))
        val pw = 3.dp.toPx()
        listOf(w * 0.18f to Palette.Blue, w * 0.82f - pw to Palette.Blue).forEach { (x, c) ->
            drawRect(c, Offset(x, 0f), androidx.compose.ui.geometry.Size(pw, h))
        }
        drawRect(Color(0xFF43A047), Offset(w * 0.18f - pw - 1.dp.toPx(), h * 0.2f), androidx.compose.ui.geometry.Size(pw, h * 0.6f))
        drawRect(Color(0xFF43A047), Offset(w * 0.82f + 1.dp.toPx(), h * 0.2f), androidx.compose.ui.geometry.Size(pw, h * 0.6f))
    }
}

@Composable
private fun Key(label: String, modifier: Modifier, color: Color = Color(0xFF2C2C2E), size: Int = 24, onClick: () -> Unit) {
    KeyBox(modifier, color, onClick) {
        Text(label, color = Color.White, fontSize = size.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun KeyBox(modifier: Modifier, color: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(onClick = onClick, color = color, shape = RoundedCornerShape(10.dp), modifier = modifier.height(50.dp)) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun BackspaceIcon() {
    Canvas(Modifier.size(28.dp, 20.dp)) {
        val w = size.width; val h = size.height
        val st = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        val p = Path().apply {
            moveTo(w * 0.3f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w * 0.3f, h); lineTo(0f, h / 2); close()
        }
        drawPath(p, Color.White, style = st)
        drawLine(Color.White, Offset(w * 0.5f, h * 0.3f), Offset(w * 0.78f, h * 0.7f), st.width, StrokeCap.Round)
        drawLine(Color.White, Offset(w * 0.78f, h * 0.3f), Offset(w * 0.5f, h * 0.7f), st.width, StrokeCap.Round)
    }
}

@Composable
private fun HideKeyboardIcon() {
    Canvas(Modifier.size(30.dp, 26.dp)) {
        val w = size.width; val h = size.height
        val sw = 1.8.dp.toPx()
        drawRoundRect(Color.White, topLeft = Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(w * 0.8f, h * 0.6f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = Stroke(sw))
        val kw = w * 0.8f / 6
        for (r in 0..1) for (c in 0..3) {
            drawRect(Color.White, Offset(kw * (c + 1) - kw * 0.25f, h * (0.14f + r * 0.16f)), androidx.compose.ui.geometry.Size(kw * 0.5f, h * 0.08f))
        }
        drawLine(Color.White, Offset(kw * 1.5f, h * 0.47f), Offset(w * 0.8f - kw * 1.5f, h * 0.47f), sw)
        // down arrow
        val ax = w * 0.85f
        drawLine(Color.White, Offset(ax, h * 0.55f), Offset(ax, h * 0.98f), sw, StrokeCap.Round)
        drawLine(Color.White, Offset(ax - w * 0.08f, h * 0.84f), Offset(ax, h * 0.98f), sw, StrokeCap.Round)
        drawLine(Color.White, Offset(ax + w * 0.08f, h * 0.84f), Offset(ax, h * 0.98f), sw, StrokeCap.Round)
    }
}
