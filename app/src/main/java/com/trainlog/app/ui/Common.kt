@file:OptIn(ExperimentalMaterial3Api::class)

package com.trainlog.app.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.RestAlarm
import com.trainlog.app.data.CardioEntry
import com.trainlog.app.data.CardioType
import com.trainlog.app.data.GymSession
import com.trainlog.app.data.RugbyEntry
import com.trainlog.app.data.RugbyKind
import com.trainlog.app.data.SetEntry
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// ---------- Colours ----------

object ActivityColors {
    val Gym = Color(0xFF1E88E5)
    val Cardio = Color(0xFF43A047)
    val Training = Color(0xFFFB8C00)
    val Match = Color(0xFFE53935)
    val Rest = Color(0xFF9E9E9E)
}

fun RugbyEntry.color() = if (kind == RugbyKind.MATCH) ActivityColors.Match else ActivityColors.Training

// ---------- Formatting ----------

fun fmtNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString()
    else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

fun fmtKm(km: Double): String = fmtNum((km * 10).roundToLong() / 10.0)

fun setText(s: SetEntry): String = if (s.w == 0.0) "${s.r}" else "${fmtNum(s.w)}×${s.r}"

/** "60kg x 6" + optional "@ 9.5 rpe", as shown in the Previous column. */
fun previousText(s: SetEntry): String =
    (if (s.w == 0.0) "BW" else "${fmtNum(s.w)}kg") + " x ${s.r}" + (s.rpe?.let { "\n@ ${fmtNum(it)} rpe" } ?: "")

fun fmtClock(totalSec: Long): String = String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)

fun fmtMinutes(min: Double): String {
    val total = min.roundToInt()
    return if (total >= 60) String.format(Locale.US, "%dh %02dm", total / 60, total % 60) else "$total min"
}

fun pace(km: Double, min: Double): String? =
    if (km <= 0 || min <= 0) null else "${fmtClock((min * 60 / km).roundToLong())} /km"

/** Accepts "25", "25.5", "25:30" (mm:ss) or "1:05:00" (h:mm:ss). Returns minutes. */
fun parseDuration(t: String): Double? {
    val p = t.trim().split(":")
    return runCatching {
        when (p.size) {
            1 -> p[0].toDouble()
            2 -> p[0].toDouble() + p[1].toDouble() / 60
            3 -> p[0].toDouble() * 60 + p[1].toDouble() + p[2].toDouble() / 60
            else -> null
        }
    }.getOrNull()
}

fun durationText(min: Double): String = when {
    min <= 0 -> ""
    min % 1.0 == 0.0 -> min.toLong().toString()
    else -> fmtClock((min * 60).roundToLong())
}

private val shortDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
val longDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK)

fun LocalDate.nice(): String {
    val t = LocalDate.now()
    return when (this) {
        t -> "Today"
        t.minusDays(1) -> "Yesterday"
        t.plusDays(1) -> "Tomorrow"
        else -> format(shortDate)
    }
}

fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun LocalDate.inRange(start: LocalDate, endInclusive: LocalDate) = !isBefore(start) && !isAfter(endInclusive)

/** Irish rugby season runs from August. */
fun rugbySeasonStart(today: LocalDate = LocalDate.now()): LocalDate =
    if (today.monthValue >= 8) LocalDate.of(today.year, 8, 1) else LocalDate.of(today.year - 1, 8, 1)

/** Estimated one-rep max (Epley). */
fun e1rm(s: SetEntry): Double = when {
    s.r <= 0 -> 0.0
    s.r == 1 -> s.w
    else -> s.w * (1 + s.r / 30.0)
}

fun GymSession.subtitle(): String =
    "${durationMinText()} · $totalSets sets" + if (volume > 0) " · ${fmtNum(volume.roundToLong().toDouble())} kg" else ""

private fun GymSession.durationMinText() = if (durationMin > 0) fmtMinutes(durationMin.toDouble()) else "<1 min"

fun CardioEntry.title(): String =
    "${type.emoji} ${type.label}" + if (distanceKm > 0) " ${fmtKm(distanceKm)} km" else ""

fun CardioEntry.subtitle(): String = listOfNotNull(
    durationMin.takeIf { it > 0 }?.let { fmtMinutes(it) },
    if (type == CardioType.RUN || type == CardioType.WALK) pace(distanceKm, durationMin) else null,
    notes.takeIf { it.isNotBlank() },
).joinToString(" · ")

fun RugbyEntry.result(): String? {
    val f = scoreFor ?: return null
    val a = scoreAgainst ?: return null
    val letter = when {
        f > a -> "W"
        f < a -> "L"
        else -> "D"
    }
    return "$letter $f–$a"
}

fun RugbyEntry.title(): String = when (kind) {
    RugbyKind.TRAINING -> "🏉 Rugby training"
    RugbyKind.MATCH -> "🏉 Match" + (if (opponent.isNotBlank()) " vs $opponent" else "") +
        (result()?.let { " · $it" } ?: "")
}

fun RugbyEntry.subtitle(): String {
    val planned = date.isAfter(LocalDate.now())
    return listOfNotNull(
        if (planned) "Planned" else null,
        if (durationMin > 0) "$durationMin min" else null,
        if (!planned && rpe > 0) "RPE $rpe" else null,
        notes.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { "Tap to add details or remove" }
}

fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

fun vibrate(ctx: Context) {
    val effect = VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400), -1)
    if (Build.VERSION.SDK_INT >= 31) {
        ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(effect)
    } else {
        @Suppress("DEPRECATION")
        (ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.vibrate(effect)
    }
}

// ---------- Rest timer ----------

object RestTimer {
    var endAt by mutableLongStateOf(0L)
        private set
    var total by mutableIntStateOf(90)
        private set

    /** Exercise the rest is after, shown on the bar. */
    var label by mutableStateOf("")
        private set

    fun start(ctx: Context, seconds: Int, label: String) {
        total = seconds
        this.label = label
        endAt = System.currentTimeMillis() + seconds * 1000L
        RestAlarm.schedule(ctx.applicationContext, endAt, label)
    }

    fun add(ctx: Context, seconds: Int) {
        if (endAt == 0L) return
        endAt = maxOf(System.currentTimeMillis() + 1000L, endAt + seconds * 1000L)
        total = (total + seconds).coerceAtLeast(1)
        RestAlarm.schedule(ctx.applicationContext, endAt, label)
    }

    /** Cancel the timer and its notification. */
    fun stop(ctx: Context) {
        endAt = 0L
        RestAlarm.cancel(ctx.applicationContext)
    }

    /** Timer ran out: clear the in-app bar but leave the "Rest over" notification. */
    fun clearLocal() {
        endAt = 0L
    }
}

@Composable
fun RestTimerBar(modifier: Modifier = Modifier) {
    val end = RestTimer.endAt
    if (end == 0L) return
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(end) {
        while (true) {
            now = System.currentTimeMillis()
            if (now >= end) {
                // The alarm notification vibrates; only buzz here if notifications are off.
                if (!RestAlarm.canNotify(ctx)) vibrate(ctx)
                RestTimer.clearLocal()
                break
            }
            delay(50) // smooth progress line
        }
    }
    val leftMs = (end - now).coerceAtLeast(0)
    val leftSec = (leftMs + 999) / 1000
    val frac = (leftMs / (RestTimer.total * 1000f)).coerceIn(0f, 1f)
    val urgent = leftSec <= 10
    Surface(color = Color(0xFF161618), modifier = modifier.fillMaxWidth()) {
        Column {
            // Thin progress line across the top, shrinking as rest runs down.
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF2C2C2E))) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(if (urgent) Color(0xFFFF9F0A) else Palette.Blue))
            }
            Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        fmtClock(leftSec),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (urgent) Color(0xFFFF9F0A) else Color.White,
                    )
                    Text(
                        if (RestTimer.label.isBlank()) "Rest" else "Rest · ${RestTimer.label}",
                        color = Palette.Grey, fontSize = 12.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                RestPill("−15", Color(0xFF2C2C2E)) { RestTimer.add(ctx, -15) }
                Spacer(Modifier.width(8.dp))
                RestPill("+15", Color(0xFF2C2C2E)) { RestTimer.add(ctx, 15) }
                Spacer(Modifier.width(8.dp))
                RestPill("Skip", Palette.Blue) { RestTimer.stop(ctx) }
            }
        }
    }
}

@Composable
private fun RestPill(text: String, color: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, color = color, shape = RoundedCornerShape(10.dp), modifier = Modifier.height(36.dp)) {
        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ---------- Small building blocks ----------

/** A row of small grey labels over values, e.g. Duration · Volume · Sets. */
data class Stat(val label: String, val value: String, val highlight: Boolean = false, val onClick: (() -> Unit)? = null)

@Composable
fun StatStrip(stats: List<Stat>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            stats.forEach { st ->
                Column(Modifier.weight(1f).then(if (st.onClick != null) Modifier.clickable(onClick = st.onClick) else Modifier)) {
                    Text(st.label, color = Palette.Grey, fontSize = 12.sp)
                    Text(st.value, color = if (st.highlight) Palette.Blue else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
        HorizontalDivider(color = Palette.Raised)
    }
}

/** Big plain text field for a name (workout / template), no box around it. */
@Composable
fun TitleField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Palette.Blue),
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
        decorationBox = { inner ->
            Box { if (value.isEmpty()) Text(placeholder, color = Palette.Grey, fontSize = 20.sp); inner() }
        },
    )
}

/** Small square button with a symbol, for rows of compact actions. */
@Composable
fun IconBox(symbol: String, onClick: () -> Unit, color: Color = Color.White) {
    Box(
        Modifier.size(36.dp, 32.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = color, fontSize = 17.sp) }
}

/** Blue full-width action button in the slim style. */
@Composable
fun SlimButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Palette.Blue) {
    Surface(onClick = onClick, color = color, shape = RoundedCornerShape(10.dp), modifier = modifier.fillMaxWidth().height(44.dp)) {
        Box(contentAlignment = Alignment.Center) { Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    onTitleClick: (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (onTitleClick == null) Text(title, maxLines = 1)
                    else Text(
                        title,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .clickable(onClick = onTitleClick)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                },
                navigationIcon = {
                    if (onBack != null) TextButton(onClick = onBack) { Text("←", fontSize = 22.sp) }
                },
                actions = actions,
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        content = content,
    )
}

@Composable
fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    decimal: Boolean = true,
    allowColon: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { t ->
            val clean = t.replace(',', '.')
            val ok = clean.length <= 8 && clean.all {
                it.isDigit() || (decimal && it == '.') || (allowColon && it == ':')
            }
            if (ok) onChange(clean)
        },
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal || allowColon) KeyboardType.Decimal else KeyboardType.Number,
        ),
        modifier = modifier,
    )
}

@Composable
fun DateRow(date: LocalDate, onChange: (LocalDate) -> Unit, allowFuture: Boolean = false) {
    var picking by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = { onChange(date.minusDays(1)) }) { Text("◀") }
        TextButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
            Text(date.nice() + if (date.nice() != date.format(shortDate)) " · ${date.format(shortDate)}" else "")
        }
        TextButton(onClick = { onChange(date.plusDays(1)) }, enabled = allowFuture || date.isBefore(today)) { Text("▶") }
    }
    if (picking) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val picked = LocalDate.ofEpochDay(Math.floorDiv(ms, 86_400_000L))
                        onChange(if (!allowFuture && picked.isAfter(today)) today else picked)
                    }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

@Composable
fun StatBox(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun Dot(color: Color, size: Int = 8) {
    Box(Modifier.size(size.dp).background(color, CircleShape))
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun ActivityLine(title: String, subtitle: String, color: Color, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF161618))
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).height(34.dp).background(color, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = Palette.Grey, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
        if (onClick != null) Text("›", color = Palette.Grey, fontSize = 20.sp)
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
