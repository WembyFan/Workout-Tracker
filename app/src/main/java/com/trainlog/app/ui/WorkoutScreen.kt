@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.trainlog.app.ui

import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.trainlog.app.data.Defaults
import com.trainlog.app.data.GymSession
import com.trainlog.app.data.LoggedExercise
import com.trainlog.app.data.SetEntry
import com.trainlog.app.data.Store
import com.trainlog.app.data.lastSets
import com.trainlog.app.data.exerciseNotes
import com.trainlog.app.data.muscleOf
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import java.time.LocalDate

@Composable
fun WorkoutScreen(data: AppData, nav: Nav) {
    val a = data.active
    if (a == null) {
        // Finished or discarded: leave this screen.
        LaunchedEffect(Unit) { nav.pop() }
        return
    }
    val ctx = LocalContext.current
    // Needed for the rest timer on the lock screen (Android 13+ asks once).
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) toast(ctx, "Rest timer will only vibrate while the app is open")
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var picker by remember { mutableStateOf(false) }
    var reorder by remember { mutableStateOf(false) }
    var swapping by remember { mutableStateOf<LoggedExercise?>(null) }
    var confirmFinish by remember { mutableStateOf(false) }
    var editTime by remember { mutableStateOf(false) }
    // Length to save on Finish if changed there (null = use the timer).
    var finishMin by remember { mutableStateOf<Int?>(null) }
    var editFinishTime by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var rpeFor by remember { mutableStateOf<Pair<Long, Long>?>(null) } // exerciseId to setId
    var title by remember { mutableStateOf(a.title) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    ScreenScaffold(
        title = "Log workout",
        onBack = nav.pop,
        actions = {
            Button(
                onClick = { confirmFinish = true },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Blue),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                modifier = Modifier.padding(end = 10.dp).height(38.dp),
            ) { Text("Finish", fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
        },
    ) { pad ->
      Column(Modifier.padding(pad).fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().imePadding(),
            contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                WorkoutHeader(
                    title = title,
                    onTitle = { t -> title = t; Store.updateActive { it.copy(title = t) } },
                    loggingFor = a.date.takeIf { it != LocalDate.now() }?.nice(),
                    elapsedSec = ((now - a.startMillis) / 1000).coerceAtLeast(0),
                    volume = a.exercises.sumOf { e -> e.sets.filter { it.done }.sumOf { it.w * it.r } },
                    sets = a.exercises.sumOf { e -> e.sets.count { it.done } },
                    onDuration = { editTime = true },
                )
            }
            items(a.exercises, key = { it.id }) { ex ->
                ExerciseCard(
                    data = data,
                    ex = ex,
                    muscle = muscleOf(data, ex.name),
                    exNotes = exerciseNotes(data, ex.name),
                    previous = lastSets(data, ex.name),
                    restSec = ex.restSec ?: data.settings.restSeconds,
                    onRpe = { setId -> rpeFor = ex.id to setId },
                    onOpen = { nav.push(Route.Exercise(ex.name)) },
                    onSwap = { swapping = ex },
                    onReorder = { reorder = true },
                )
            }
            item {
                Button(
                    onClick = { picker = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(44.dp),
                ) { Text("+  Add Exercise", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            }
            item {
                TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Discard workout", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        KeypadPanel()
      }
    }
    // Close the number pad with Back, and when leaving the screen.
    androidx.activity.compose.BackHandler(enabled = Keypad.target != null) { Keypad.close() }
    DisposableEffect(Unit) { onDispose { Keypad.close() } }

    rpeFor?.let { (exId, setId) ->
        val set = a.exercises.find { it.id == exId }?.sets?.find { it.id == setId }
        if (set == null) {
            rpeFor = null
        } else {
            RpeSheet(
                initial = set.rpe,
                onPick = { v -> Store.updateSet(exId, setId) { it.copy(rpe = v) }; rpeFor = null },
                onDismiss = { rpeFor = null },
            )
        }
    }
    if (reorder) {
        ReorderDialog(
            names = a.exercises.map { it.id to it.name },
            onSave = { ids ->
                Store.updateActive { w -> w.copy(exercises = ids.mapNotNull { id -> w.exercises.find { it.id == id } }) }
                reorder = false
            },
            onDismiss = { reorder = false },
        )
    }
    if (picker) {
        ExercisePicker(data, onPick = { Store.addExercise(it); picker = false }, onDismiss = { picker = false })
    }
    swapping?.let { old ->
        ExercisePicker(
            data,
            onPick = { Store.swapExercise(old.id, it); swapping = null },
            onDismiss = { swapping = null },
            initialGroup = muscleOf(data, old.name),
            title = "Swap ${old.name}",
        )
    }
    if (editTime) {
        DurationDialog(
            title = "Workout time so far",
            initialMin = ((System.currentTimeMillis() - a.startMillis) / 60_000).toInt(),
            note = "The timer keeps running from here.",
            onSave = { Store.setActiveDuration(it); editTime = false },
            onDismiss = { editTime = false },
        )
    }
    if (confirmFinish) {
        val done = a.exercises.sumOf { e -> e.sets.count { it.done } }
        val notDone = a.exercises.sumOf { e -> e.sets.count { !it.done } }
        val timerMin = ((System.currentTimeMillis() - a.startMillis) / 60_000).toInt()
        val minutes = finishMin ?: timerMin
        val close = { confirmFinish = false; finishMin = null }
        AlertDialog(
            onDismissRequest = close,
            title = { Text("Finish workout?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        when {
                            done == 0 -> "No sets are ticked, so nothing will be saved."
                            notDone > 0 -> "$done sets will be saved. $notDone unticked sets will be left out."
                            else -> "$done sets will be saved."
                        },
                    )
                    if (done > 0) {
                        // Workout length, tap to change.
                        Surface(
                            onClick = { editFinishTime = true },
                            color = Palette.Raised,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Time", color = Palette.Grey, fontSize = 13.sp)
                                    Text(if (minutes < 1) "<1 min" else fmtMinutes(minutes.toDouble()), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                }
                                Text("Change", color = Palette.Blue, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (finishMin == null && timerMin > 4 * 60) {
                            Text("⚠ That's over 4 hours. Did the timer keep running? Tap Time to fix it.", color = Color(0xFFFF9F0A), fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    close()
                    RestTimer.stop(ctx)
                    val before = Store.data.value.sessions.map { it.id }.toSet()
                    val saved = Store.finishWorkout(finishMin)
                    if (!saved) {
                        toast(ctx, "Nothing to save")
                    } else {
                        val d = Store.data.value
                        d.sessions.firstOrNull { it.id !in before }?.let { s ->
                            FinishSummary.current = WorkoutSummary(
                                session = s,
                                prs = com.trainlog.app.data.prEvents(d).filter { it.sessionId == s.id },
                                streak = com.trainlog.app.data.gymStreak(d).first,
                                sessionsThisMonth = d.sessions.count { it.date.year == s.date.year && it.date.month == s.date.month },
                            )
                        }
                    }
                }) { Text("Finish") }
            },
            dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        )
        if (editFinishTime) {
            DurationDialog(
                title = "Workout time",
                initialMin = minutes.coerceAtMost(9 * 60 + 59),
                onSave = { finishMin = it; editFinishTime = false },
                onDismiss = { editFinishTime = false },
            )
        }
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard workout?",
            text = "Everything in this workout will be thrown away.",
            confirm = "Discard",
            onConfirm = { RestTimer.stop(ctx); Store.discardWorkout() },
            onDismiss = { confirmDiscard = false },
        )
    }
}

private val SetColW = 30.dp
private val ButtonW = 42.dp
private val RowH = 38.dp
private val Gap = 6.dp

@Composable
private fun ExerciseCard(data: AppData, ex: LoggedExercise, muscle: String?, exNotes: String, previous: List<SetEntry>?, restSec: Int, onRpe: (Long) -> Unit, onOpen: () -> Unit, onSwap: () -> Unit, onReorder: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var regroup by remember { mutableStateOf(false) }
    var editRest by remember { mutableStateOf(false) }
    var editNote by remember { mutableStateOf(false) }
    var warmup by remember { mutableStateOf(false) }

    // Every set ticked: fold the card to one line. Tap it to open it again.
    val allDone = ex.sets.isNotEmpty() && ex.sets.all { it.done }
    var reopened by remember(ex.id) { mutableStateOf(false) }
    LaunchedEffect(allDone) { if (allDone) reopened = false }
    if (allDone && !reopened) {
        CollapsedExercise(ex, onClick = { reopened = true }, onLongClick = onReorder)
        return
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Title + menu
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ex.name, color = Palette.Blue, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.combinedClickable(onClick = onOpen, onLongClick = onReorder))
                if (exNotes.isNotBlank()) {
                    Text(
                        "ℹ $exNotes",
                        color = Palette.Grey,
                        fontSize = 12.sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        modifier = Modifier.padding(top = 2.dp).clickable { regroup = true },
                    )
                }
            }
            if (allDone) {
                // Fold it back up.
                Box(
                    Modifier.size(36.dp, 32.dp).clip(RoundedCornerShape(8.dp)).clickable { reopened = false },
                    contentAlignment = Alignment.Center,
                ) { Text("▴", fontSize = 18.sp, color = Palette.Grey) }
            }
            Box {
                Box(
                    Modifier.padding(end = 4.dp).size(40.dp, 32.dp).clip(RoundedCornerShape(8.dp)).clickable { menu = true },
                    contentAlignment = Alignment.Center,
                ) { Text("⋮", fontSize = 22.sp, color = Color.White, fontWeight = FontWeight.Bold) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(if (muscle == null) "Set muscle group" else "Muscle group: $muscle") }, onClick = { menu = false; regroup = true })
                    DropdownMenuItem(text = { Text("Swap exercise") }, onClick = { menu = false; onSwap() })
                    DropdownMenuItem(text = { Text("Reorder exercises") }, onClick = { menu = false; onReorder() })
                    DropdownMenuItem(
                        text = { Text("Remove exercise", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menu = false
                            Store.updateActive { a -> a.copy(exercises = a.exercises.filter { it.id != ex.id }) }
                        },
                    )
                }
            }
        }
        // Rest + Note chips
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Rest: ${restLabel(restSec)}", ChipIcon.Timer) { editRest = true }
            Chip(if (ex.note.isBlank()) "Note" else "Edit note", ChipIcon.Note) { editNote = true }
            Chip("Warm-up", ChipIcon.Ramp) { warmup = true }
        }
        if (ex.note.isNotBlank()) {
            Text(ex.note, color = Palette.Grey, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp))
        }
        // Column headings
        Row(Modifier.padding(horizontal = 12.dp).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(Gap), verticalAlignment = Alignment.CenterVertically) {
            Heading("SET", Modifier.width(SetColW))
            Heading("PREVIOUS", Modifier.weight(1.25f))
            Heading("KG", Modifier.weight(1f))
            Heading("REPS", Modifier.weight(1f))
            Heading("RPE", Modifier.width(ButtonW))
            Box(Modifier.width(ButtonW), contentAlignment = Alignment.Center) { CheckMark(Palette.Grey, Modifier.size(17.dp)) }
        }
        ex.sets.forEachIndexed { i, s ->
            key(s.id) {
                SetRow(
                    n = i + 1,
                    s = s,
                    prev = previous?.getOrNull(i),
                    exerciseId = ex.id,
                    exerciseName = ex.name,
                    restSec = restSec,
                    onRpe = { onRpe(s.id) },
                )
            }
        }
        Surface(
            onClick = { Store.addSet(ex.id) },
            color = Palette.Raised,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 4.dp).height(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { Text("+  Add Set", fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Medium) }
        }
    }

    if (warmup) {
        val first = ex.sets.firstOrNull()
        WarmupDialog(ex.name, first?.weight ?: first?.hintWeight ?: previous?.maxOfOrNull { it.w }) { warmup = false }
    }
    if (regroup) ExerciseEditDialog(data, ex.name, muscle, onSaved = {}, onDismiss = { regroup = false })
    if (editRest) RestDialog(restSec, onSave = { sec -> Store.updateExercise(ex.id) { it.copy(restSec = sec) } }, onDismiss = { editRest = false })
    if (editNote) NoteDialog(ex.note, onSave = { t -> Store.updateExercise(ex.id) { it.copy(note = t) } }, onDismiss = { editNote = false })
}

/** A finished exercise folded to one line: tick, name, and what you did. */
@Composable
private fun CollapsedExercise(ex: LoggedExercise, onClick: () -> Unit, onLongClick: () -> Unit) {
    val top = ex.sets.maxWithOrNull(compareBy<SetEntry> { it.w }.thenBy { it.r })
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Palette.DoneRow)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(Palette.Green), contentAlignment = Alignment.Center) {
            CheckMark(Color.White, Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(ex.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(
                "${ex.sets.size} ${if (ex.sets.size == 1) "set" else "sets"}" +
                    (top?.let { " · best ${if (it.w == 0.0) "BW" else "${fmtNum(it.w)} kg"} × ${it.r}" } ?: ""),
                color = Palette.Grey, fontSize = 13.sp,
            )
        }
        Text("▾", color = Palette.Grey, fontSize = 18.sp)
    }
}

/** Drag the ≡ handles to change exercise order. */
@Composable
private fun ReorderDialog(names: List<Pair<Long, String>>, onSave: (List<Long>) -> Unit, onDismiss: () -> Unit) {
    val items = remember { mutableStateListOf(*names.toTypedArray()) }
    var dragging by remember { mutableStateOf<Long?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val rowH = 52.dp
    val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { rowH.toPx() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reorder exercises") },
        text = {
            Column {
                Text("Drag ≡ to move", color = Palette.Grey, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                items.forEach { (id, name) ->
                    key(id) {
                        val isDragging = dragging == id
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(rowH)
                                .zIndex(if (isDragging) 1f else 0f)
                                .offset { IntOffset(0, if (isDragging) dragY.roundToInt() else 0) }
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isDragging) Color(0xFF3A3A3C) else Palette.Raised)
                                .pointerInput(id) {
                                    detectDragGestures(
                                        onDragStart = { dragging = id; dragY = 0f },
                                        onDragEnd = { dragging = null; dragY = 0f },
                                        onDragCancel = { dragging = null; dragY = 0f },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragY += amount.y
                                            val i = items.indexOfFirst { it.first == id }
                                            // Swap with the neighbour once dragged past half a row.
                                            if (dragY > rowPx / 2 && i < items.lastIndex) {
                                                items.add(i + 1, items.removeAt(i)); dragY -= rowPx
                                            } else if (dragY < -rowPx / 2 && i > 0) {
                                                items.add(i - 1, items.removeAt(i)); dragY += rowPx
                                            }
                                        },
                                    )
                                }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(name, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text("≡", color = Palette.Grey, fontSize = 22.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(items.map { it.first }) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun restLabel(sec: Int): String {
    val m = sec / 60
    val s = sec % 60
    return when {
        m == 0 -> "${s}s"
        s == 0 -> "${m}min"
        else -> "${m}min ${s}s"
    }
}

@Composable
private fun Heading(text: String, modifier: Modifier) {
    Text(text, modifier, color = Palette.Grey, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1, letterSpacing = 0.5.sp)
}

@Composable
private fun Chip(text: String, icon: ChipIcon, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Palette.Raised, shape = RoundedCornerShape(9.dp)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            ChipGlyph(icon, Modifier.size(15.dp))
            Text(text, color = Color.White, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

private enum class ChipIcon { Timer, Note, Ramp }

/** Thin line icons for the chips (white, like the text). */
@Composable
private fun ChipGlyph(icon: ChipIcon, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        val sw = 1.5.dp.toPx()
        val st = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val c = Color.White
        when (icon) {
            ChipIcon.Timer -> {
                val r = w * 0.4f
                val ctr = androidx.compose.ui.geometry.Offset(w / 2, h * 0.56f)
                drawCircle(c, r, ctr, style = st)
                drawLine(c, ctr, androidx.compose.ui.geometry.Offset(ctr.x + r * 0.45f, ctr.y - r * 0.45f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(c, androidx.compose.ui.geometry.Offset(w * 0.38f, h * 0.04f), androidx.compose.ui.geometry.Offset(w * 0.62f, h * 0.04f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            ChipIcon.Note -> {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.15f, h * 0.05f); lineTo(w * 0.6f, h * 0.05f); lineTo(w * 0.85f, h * 0.3f)
                    lineTo(w * 0.85f, h * 0.95f); lineTo(w * 0.15f, h * 0.95f); close()
                }
                drawPath(p, c, style = st)
                drawLine(c, androidx.compose.ui.geometry.Offset(w * 0.32f, h * 0.55f), androidx.compose.ui.geometry.Offset(w * 0.68f, h * 0.55f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(c, androidx.compose.ui.geometry.Offset(w * 0.32f, h * 0.75f), androidx.compose.ui.geometry.Offset(w * 0.6f, h * 0.75f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            ChipIcon.Ramp -> {
                // Three rising bars: building up to the working weight.
                listOf(0.35f, 0.6f, 0.9f).forEachIndexed { i, f ->
                    val x = w * (0.18f + i * 0.32f)
                    drawLine(c, androidx.compose.ui.geometry.Offset(x, h * 0.95f), androidx.compose.ui.geometry.Offset(x, h * (0.95f - f * 0.9f)), sw * 1.6f, androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
    }
}

/** Top of the workout: name, then Duration (tap to change) · Volume · Sets. */
@Composable
private fun WorkoutHeader(
    title: String,
    onTitle: (String) -> Unit,
    loggingFor: String?,
    elapsedSec: Long,
    volume: Double,
    sets: Int,
    onDuration: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        TitleField(title, onTitle, "Workout name")
        if (loggingFor != null) {
            Text("Logging for $loggingFor", color = Palette.Blue, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp))
        }
        StatStrip(listOf(
            Stat("Duration", fmtDuration(elapsedSec), highlight = true, onClick = onDuration),
            Stat("Volume", "${fmtNum(kotlin.math.round(volume))} kg"),
            Stat("Sets", "$sets"),
        ))
    }
}

/** "12min 05s", "1h 05min 12s". */
fun fmtDuration(sec: Long): String {
    val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
    return if (h > 0) "${h}h ${m}min ${s}s" else "${m}min ${s}s"
}

@Composable
private fun SetRow(
    n: Int,
    s: SetEntry,
    prev: SetEntry?,
    exerciseId: Long,
    exerciseName: String,
    restSec: Int,
    onRpe: () -> Unit,
) {
    val ctx = LocalContext.current

    val toggleDone = {
        if (s.done) {
            Store.updateSet(exerciseId, s.id) { it.copy(done = false) }
        } else {
            // Anything not typed in is taken from last time, as if typed.
            val w = s.weight ?: s.hintWeight ?: 0.0
            val r = s.reps ?: s.hintReps
            if (r == null || r <= 0) {
                toast(ctx, "Enter reps first")
            } else {
                if (Keypad.target?.setId == s.id) Keypad.close()
                val filled = s.copy(weight = w, reps = r, done = true)
                val prs = com.trainlog.app.data.livePrs(Store.data.value, exerciseName, filled)
                Store.updateSet(exerciseId, s.id) { it.copy(weight = w, reps = r, done = true) }
                RestTimer.start(ctx, restSec, exerciseName)
                if (prs.isNotEmpty()) PrBanner.show(ctx, exerciseName, prs, filled)
            }
        }
    }

    SwipeToDelete(onDelete = {
        Store.updateExercise(exerciseId) { e -> e.copy(sets = e.sets.filter { it.id != s.id }) }
    }) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (s.done) Palette.DoneRow else Color.Black)
            .padding(horizontal = 12.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Set number
        Box(
            Modifier
                .size(SetColW, RowH)
                .clip(RoundedCornerShape(8.dp))
                .background(if (s.done) Color.Black.copy(alpha = 0.25f) else Palette.Raised),
            contentAlignment = Alignment.Center,
        ) { Text("$n", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
        // Previous
        Text(
            prev?.let { previousText(it) } ?: "–",
            modifier = Modifier.weight(1.25f),
            color = Palette.Grey,
            fontSize = 13.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
        )
        // KG + REPS
        if (s.done) {
            DoneValue(if (s.w == 0.0) "BW" else fmtNum(s.w), Modifier.weight(1f))
            DoneValue("${s.r}", Modifier.weight(1f))
        } else {
            SetInput(
                target = KTarget(exerciseId, s.id, KField.KG),
                value = s.weight?.let { fmtNum(it) } ?: "",
                hint = s.hintWeight?.let { if (it == 0.0) "BW" else fmtNum(it) } ?: "",
                modifier = Modifier.weight(1f),
            )
            SetInput(
                target = KTarget(exerciseId, s.id, KField.REPS),
                value = s.reps?.toString() ?: "",
                hint = s.hintReps?.toString() ?: "",
                modifier = Modifier.weight(1f),
            )
        }
        // RPE
        Box(
            Modifier
                .size(ButtonW, RowH)
                .clip(RoundedCornerShape(8.dp))
                .background(if (s.done) Color.Black.copy(alpha = 0.25f) else Palette.Raised)
                .clickable(onClick = onRpe),
            contentAlignment = Alignment.Center,
        ) {
            val rpe = s.rpe
            if (rpe == null) GaugeIcon(Palette.Grey, Modifier.size(20.dp))
            else Text(fmtNum(rpe), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        // Tick
        Box(
            Modifier
                .size(ButtonW, RowH)
                .clip(RoundedCornerShape(8.dp))
                .background(if (s.done) Palette.Green else Palette.Raised)
                .clickable(onClick = toggleDone),
            contentAlignment = Alignment.Center,
        ) { CheckMark(if (s.done) Color.White else Palette.Grey, Modifier.size(20.dp)) }
    }
    }
}

/**
 * Swipe the row right to delete it. Past ~35% of the width (or a quick flick) the red
 * turns brighter and the phone ticks; let go there to delete, anywhere else to cancel.
 */
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var width by remember { mutableIntStateOf(1) }
    // Plain state, updated in the same frame as the finger moves (no per-event coroutines).
    var offsetX by remember { mutableFloatStateOf(0f) }
    var deleting by remember { mutableStateOf(false) }
    val threshold = width * 0.35f
    val armed = offsetX >= threshold
    LaunchedEffect(armed) {
        if (armed) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
    }
    val dragState = rememberDraggableState { delta ->
        if (!deleting) offsetX = (offsetX + delta).coerceIn(0f, width.toFloat())
    }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width.coerceAtLeast(1) }) {
        // Red "Delete" revealed on the left as the row slides right.
        if (offsetX > 0f) {
            Box(
                Modifier.matchParentSize().background(if (armed) Color(0xFFE53935) else Color(0xFF7F1D1D)),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    if (armed) "Release to delete" else "Delete",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp),
                )
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        if (deleting) return@draggable
                        if (offsetX >= threshold || (velocity > 2000f && offsetX > width * 0.1f)) {
                            deleting = true
                            androidx.compose.animation.core.animate(offsetX, width.toFloat(), animationSpec = tween(140)) { v, _ -> offsetX = v }
                            onDelete()
                        } else {
                            androidx.compose.animation.core.animate(offsetX, 0f, animationSpec = androidx.compose.animation.core.spring(stiffness = 600f)) { v, _ -> offsetX = v }
                        }
                    },
                ),
        ) { content() }
    }
}

@Composable
private fun DoneValue(text: String, modifier: Modifier) {
    Box(modifier.height(RowH), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * KG / REPS box. Tapping it opens the in-app number pad (no phone keyboard).
 * Shows last time's value in grey until you enter one; entered values are bold white.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SetInput(target: KTarget, value: String, hint: String, modifier: Modifier) {
    val active = Keypad.target == target
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    LaunchedEffect(active) {
        if (active) { delay(120); bring.bringIntoView() }
    }
    val shown = if (active) Keypad.text else value
    Box(
        modifier
            .height(RowH)
            .bringIntoViewRequester(bring)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Palette.Blue.copy(alpha = 0.18f) else Color.Transparent)
            .border(if (active) 1.5.dp else 1.dp, if (active) Palette.Blue else Palette.Border, RoundedCornerShape(8.dp))
            .clickable { focus.clearFocus(); Keypad.open(target) },
        contentAlignment = Alignment.Center,
    ) {
        if (shown.isEmpty()) Text(hint, color = Palette.Grey, fontSize = 16.sp, textAlign = TextAlign.Center)
        else Text(shown, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun RestDialog(current: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var sec by remember { mutableIntStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rest timer") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { sec = (sec - 15).coerceAtLeast(15) }) { Text("−15s") }
                    Text(restLabel(sec), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { sec = (sec + 15).coerceAtMost(600) }) { Text("+15s") }
                }
                Text(
                    "For this exercise. It's remembered next time you do it.",
                    color = Palette.Grey,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(sec); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NoteDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Note") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("e.g. seat height 4, grip felt weak") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
