@file:OptIn(ExperimentalLayoutApi::class)

package com.trainlog.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.CardioEntry
import com.trainlog.app.data.DayMark
import com.trainlog.app.data.RugbyEntry
import com.trainlog.app.data.RugbyKind
import com.trainlog.app.data.Store
import com.trainlog.app.data.plannedTemplate
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun calendarDots(d: AppData): Map<LocalDate, List<Color>> {
    val m = HashMap<LocalDate, MutableList<Color>>()
    fun add(date: LocalDate, c: Color) = m.getOrPut(date) { mutableListOf() }.add(c)
    d.sessions.forEach { add(it.date, ActivityColors.Gym) }
    d.cardio.forEach { add(it.date, ActivityColors.Cardio) }
    d.rugby.forEach { add(it.date, it.color()) }
    d.dayMarks.forEach { (date, _) -> add(date, ActivityColors.Rest) }
    return m
}

/** Calendar tab: weekly summary, month grid with coloured dots, and the selected day's details. */
@Composable
fun HomeScreen(data: AppData, nav: Nav) {
    val today = LocalDate.now()
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var selected by rememberSaveable { mutableStateOf(today) }
    var showSettings by remember { mutableStateOf(false) }
    var editCardio by remember { mutableStateOf<CardioEntry?>(null) }
    var editRugby by remember { mutableStateOf<RugbyEntry?>(null) }
    val dots = remember(data) { calendarDots(data) }
    val plannedDays = remember(data, month) {
        (1..month.lengthOfMonth()).map { month.atDay(it) }
            .filter { !it.isBefore(today) && plannedTemplate(data, it) != null && data.sessions.none { s -> s.date == it } }
            .toSet()
    }

    ScreenScaffold("TrainLog", actions = {
        TextButton(onClick = { showSettings = true }) { Text("⚙", fontSize = 22.sp) }
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            data.active?.let { a -> ActiveBanner(a) { nav.push(Route.Workout) } }
            WeekSummary(data, today)
            MonthCalendar(month, { month = it }, selected, { selected = it }, dots, plannedDays, today)
            Legend()
            HorizontalDivider(color = Palette.Raised)
            DayDetail(selected, data, today, nav, onCardio = { editCardio = it }, onRugby = { editRugby = it })
        }
    }

    editCardio?.let { e -> CardioDialog(e, isNew = data.cardio.none { it.id == e.id }) { editCardio = null } }
    editRugby?.let { e -> RugbyDialog(e, isNew = data.rugby.none { it.id == e.id }) { editRugby = null } }
    if (showSettings) SettingsDialog(data) { showSettings = false }
}

@Composable
private fun WeekSummary(data: AppData, today: LocalDate) {
    val start = today.weekStart()
    val end = start.plusDays(6)
    val gym = data.sessions.filter { it.date.inRange(start, end) }
    val cardio = data.cardio.filter { it.date.inRange(start, end) }
    val rugby = data.rugby.filter { it.date.inRange(start, today) }
    val activeDays = (gym.map { it.date } + cardio.map { it.date } + rugby.map { it.date }).toSet().size
    val nextMatch = data.rugby.filter { it.kind == RugbyKind.MATCH && it.date.isAfter(today) }.minByOrNull { it.date }

    Surface(color = Color(0xFF161618), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("This week", color = Palette.Grey, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth()) {
                WeekStat("${gym.size}", "Gym", Modifier.weight(1f))
                WeekStat(fmtKm(cardio.sumOf { it.distanceKm }), "km", Modifier.weight(1f))
                WeekStat("${rugby.count { it.kind == RugbyKind.TRAINING }}", "Training", Modifier.weight(1f))
                WeekStat("${rugby.count { it.kind == RugbyKind.MATCH }}", "Matches", Modifier.weight(1f))
                WeekStat("$activeDays/7", "Active", Modifier.weight(1f))
            }
            StreakLine(data, small = true)
            if (nextMatch != null) {
                Text(
                    "Next match: ${nextMatch.date.nice()}" + if (nextMatch.opponent.isNotBlank()) " vs ${nextMatch.opponent}" else "",
                    color = ActivityColors.Match,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun WeekStat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(label, color = Palette.Grey, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun MonthCalendar(
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    dots: Map<LocalDate, List<Color>>,
    plannedDays: Set<LocalDate>,
    today: LocalDate,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).padding(start = 4.dp).clickable { onMonth(YearMonth.now()); onSelect(today) },
            )
            IconBox("‹", { onMonth(month.minusMonths(1)) }, Palette.Blue)
            IconBox("›", { onMonth(month.plusMonths(1)) }, Palette.Blue)
        }
        Row {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val offset = month.atDay(1).dayOfWeek.value - 1
        val days = month.lengthOfMonth()
        val rows = (offset + days + 6) / 7
        for (r in 0 until rows) {
            Row {
                for (c in 0 until 7) {
                    val dayNum = r * 7 + c - offset + 1
                    if (dayNum in 1..days) {
                        val d = month.atDay(dayNum)
                        DayCell(d, d == selected, d == today, dots[d].orEmpty(), d in plannedDays, Modifier.weight(1f)) { onSelect(d) }
                    } else {
                        Spacer(Modifier.weight(1f).aspectRatio(1.15f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, isSelected: Boolean, isToday: Boolean, colors: List<Color>, planned: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .aspectRatio(1.15f)
            .padding(2.dp)
            .clip(shape)
            .background(if (isSelected) cs.primaryContainer else Color.Transparent)
            .then(if (isToday) Modifier.border(1.5.dp, cs.primary, shape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${date.dayOfMonth}", style = MaterialTheme.typography.bodyMedium, fontWeight = if (isToday) FontWeight.Bold else null)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.height(7.dp)) {
                colors.take(4).forEach { Dot(it, 6) }
                if (planned) PlannedRing(6)
            }
        }
    }
}

/** Hollow blue circle = gym workout planned. */
@Composable
private fun PlannedRing(size: Int = 8) {
    Box(Modifier.size(size.dp).border(1.5.dp, ActivityColors.Gym, androidx.compose.foundation.shape.CircleShape))
}

@Composable
private fun Legend() {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(
            ActivityColors.Gym to "Gym",
            ActivityColors.Cardio to "Cardio",
            ActivityColors.Training to "Rugby training",
            ActivityColors.Match to "Match",
            ActivityColors.Rest to "Rest / injured",
        ).forEach { (c, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(c)
                Spacer(Modifier.width(4.dp))
                Text(label, fontSize = 11.sp, color = Palette.Grey)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlannedRing()
            Spacer(Modifier.width(4.dp))
            Text("Planned gym", fontSize = 11.sp, color = Palette.Grey)
        }
    }
}

@Composable
private fun DayDetail(
    date: LocalDate,
    data: AppData,
    today: LocalDate,
    nav: Nav,
    onCardio: (CardioEntry) -> Unit,
    onRugby: (RugbyEntry) -> Unit,
) {
    val gyms = data.sessions.filter { it.date == date }
    val cardio = data.cardio.filter { it.date == date }
    val rugby = data.rugby.filter { it.date == date }
    val mark = data.dayMarks[date]
    val isPastOrToday = !date.isAfter(today)
    val canPlan = !date.isBefore(today)
    val plan = if (canPlan && gyms.isEmpty()) plannedTemplate(data, date) else null
    var scheduling by remember { mutableStateOf(false) }
    if (scheduling) ScheduleDialog(data, date) { scheduling = false }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(date.format(longDate), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (gyms.isEmpty() && cardio.isEmpty() && rugby.isEmpty() && mark == null && plan == null) {
            Text(if (isPastOrToday) "Nothing logged." else "Nothing planned.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        mark?.let { m -> ActivityLine("${m.emoji} ${m.label}", "Tap to clear", ActivityColors.Rest) { Store.setDayMark(date, null) } }
        plan?.let { t ->
            ActivityLine("📋 Planned: ${t.name}", "${t.exercises.size} exercises · tap to change", ActivityColors.Gym) { scheduling = true }
        }
        gyms.forEach { s -> ActivityLine("🏋️ ${s.title}", s.subtitle(), ActivityColors.Gym) { nav.push(Route.Session(s.id)) } }
        cardio.forEach { c -> ActivityLine(c.title(), c.subtitle(), ActivityColors.Cardio) { onCardio(c) } }
        rugby.forEach { r -> ActivityLine(r.title(), r.subtitle(), r.color()) { onRugby(r) } }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            if (plan != null && date == today && data.active == null) {
                AssistChip(
                    onClick = { Store.startWorkout(plan, date); nav.push(Route.Workout) },
                    label = { Text("▶ Start ${plan.name}") },
                )
            }
            if (canPlan && gyms.isEmpty()) {
                AssistChip(onClick = { scheduling = true }, label = { Text(if (plan == null) "📋 Plan workout" else "📋 Change plan") })
            }
            AssistChip(onClick = { Store.upsertRugby(rugbyMark(date)) }, label = { Text("+ Rugby training") })
            AssistChip(onClick = { onRugby(newRugby(RugbyKind.MATCH, date)) }, label = { Text("+ Match") })
            if (isPastOrToday) {
                AssistChip(onClick = { onCardio(newCardio(date)) }, label = { Text("+ Cardio") })
                AssistChip(
                    onClick = {
                        if (data.active == null) Store.startWorkout(null, date)
                        nav.push(Route.Workout)
                    },
                    label = { Text(if (data.active == null) "+ Gym workout" else "Resume workout") },
                )
                if (mark == null) {
                    AssistChip(onClick = { Store.setDayMark(date, DayMark.REST) }, label = { Text("😴 Rest day") })
                    AssistChip(onClick = { Store.setDayMark(date, DayMark.INJURED) }, label = { Text("🤕 Injured/sick") })
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(data: AppData, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var confirmImport by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(Store.exportJson().toByteArray()) }
            }.onSuccess { toast(ctx, "Backup saved") }
                .onFailure { toast(ctx, "Couldn't save backup: ${it.message}") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                Store.importJson(text)
            }.onSuccess { toast(ctx, "Backup restored") }
                .onFailure { toast(ctx, "That file isn't a TrainLog backup") }
        }
    }
    val rest = data.settings.restSeconds

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Rest timer", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { Store.setRestSeconds((rest - 15).coerceAtLeast(15)) }) { Text("−15s") }
                    Text(fmtClock(rest.toLong()), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { Store.setRestSeconds((rest + 15).coerceAtMost(600)) }) { Text("+15s") }
                }
                Text("Starts when you tick a set as done, and vibrates when time's up.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider()
                Text("Backup", style = MaterialTheme.typography.labelLarge)
                Text("Save everything to a file (e.g. Google Drive) so you don't lose it if you change phones.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { exportLauncher.launch("trainlog-backup-${LocalDate.now()}.json") }, modifier = Modifier.fillMaxWidth()) { Text("Export backup") }
                OutlinedButton(onClick = { confirmImport = true }, modifier = Modifier.fillMaxWidth()) { Text("Restore from backup") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
    if (confirmImport) {
        ConfirmDialog(
            title = "Restore backup?",
            text = "Everything currently in the app will be replaced by the backup file.",
            confirm = "Choose file",
            onConfirm = { importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
            onDismiss = { confirmImport = false },
        )
    }
}
