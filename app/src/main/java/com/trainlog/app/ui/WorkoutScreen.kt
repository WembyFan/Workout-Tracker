package com.trainlog.app.ui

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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    var swapping by remember { mutableStateOf<LoggedExercise?>(null) }
    var confirmFinish by remember { mutableStateOf(false) }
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
        title = "⏱ " + fmtClock(((now - a.startMillis) / 1000).coerceAtLeast(0)),
        onBack = nav.pop,
        actions = {
            Button(
                onClick = { confirmFinish = true },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Green),
                modifier = Modifier.padding(end = 8.dp),
            ) { Text("Finish", fontWeight = FontWeight.Bold) }
        },
    ) { pad ->
      Column(Modifier.padding(pad).fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().imePadding(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { t -> title = t; Store.updateActive { it.copy(title = t) } },
                        label = { Text("Workout name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (a.date != LocalDate.now()) {
                        Text("Logging for ${a.date.nice()}", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    }
                }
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
                )
            }
            item {
                Button(
                    onClick = { picker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("+  Add Exercise", fontSize = 17.sp) }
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
    if (confirmFinish) {
        val done = a.exercises.sumOf { e -> e.sets.count { it.done } }
        val notDone = a.exercises.sumOf { e -> e.sets.count { !it.done } }
        ConfirmDialog(
            title = "Finish workout?",
            text = when {
                done == 0 -> "No sets are ticked, so nothing will be saved."
                notDone > 0 -> "$done sets will be saved. $notDone unticked sets will be left out."
                else -> "$done sets will be saved."
            },
            confirm = "Finish",
            onConfirm = {
                RestTimer.stop(ctx)
                val before = Store.data.value.sessions.map { it.id }.toSet()
                val saved = Store.finishWorkout()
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
            },
            onDismiss = { confirmFinish = false },
        )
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

private val SetColW = 34.dp
private val ButtonW = 44.dp
private val Gap = 6.dp

@Composable
private fun ExerciseCard(data: AppData, ex: LoggedExercise, muscle: String?, exNotes: String, previous: List<SetEntry>?, restSec: Int, onRpe: (Long) -> Unit, onOpen: () -> Unit, onSwap: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var regroup by remember { mutableStateOf(false) }
    var editRest by remember { mutableStateOf(false) }
    var editNote by remember { mutableStateOf(false) }
    var warmup by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Title + menu
        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ex.name, color = Palette.Blue, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onOpen))
                Text(
                    (muscle ?: "+ Add muscle group") + "  ✎",
                    color = Palette.Grey,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { regroup = true },
                )
                if (exNotes.isNotBlank()) {
                    Text(
                        "ℹ $exNotes",
                        color = Palette.Grey,
                        fontSize = 13.sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        modifier = Modifier.padding(top = 2.dp).clickable { regroup = true },
                    )
                }
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", fontSize = 24.sp, color = Color.White) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Swap exercise") }, onClick = { menu = false; onSwap() })
                    DropdownMenuItem(text = { Text("Move up") }, onClick = { Store.moveExercise(ex.id, -1); menu = false })
                    DropdownMenuItem(text = { Text("Move down") }, onClick = { Store.moveExercise(ex.id, 1); menu = false })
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
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("⏱  Rest: ${restLabel(restSec)}") { editRest = true }
            Chip(if (ex.note.isBlank()) "📝  Note" else "📝  Edit note") { editNote = true }
            Chip("🔥  Warm-up") { warmup = true }
        }
        if (ex.note.isNotBlank()) {
            Text(ex.note, color = Palette.Grey, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp))
        }
        // Column headings
        Row(Modifier.padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(Gap), verticalAlignment = Alignment.CenterVertically) {
            Heading("SET", Modifier.width(SetColW))
            Heading("PREVIOUS", Modifier.weight(1.25f))
            Heading("KG", Modifier.weight(1f))
            Heading("REPS", Modifier.weight(1f))
            Heading("RPE", Modifier.width(ButtonW))
            Box(Modifier.width(ButtonW), contentAlignment = Alignment.Center) { CheckMark(Palette.Grey, Modifier.size(20.dp)) }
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
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { Text("+  Add Set", fontSize = 17.sp, color = Color.White) }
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
    Text(text, modifier, color = Palette.Grey, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1)
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Palette.Raised, shape = RoundedCornerShape(12.dp)) {
        Text(text, color = Color.White, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp))
    }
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
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Set number
        Box(
            Modifier
                .size(SetColW, 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (s.done) Color.Black.copy(alpha = 0.25f) else Palette.Raised),
            contentAlignment = Alignment.Center,
        ) { Text("$n", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        // Previous
        Text(
            prev?.let { previousText(it) } ?: "–",
            modifier = Modifier.weight(1.25f),
            color = Palette.Grey,
            fontSize = 14.sp,
            lineHeight = 17.sp,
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
                .size(ButtonW)
                .clip(RoundedCornerShape(12.dp))
                .background(if (s.done) Color.Black.copy(alpha = 0.25f) else Palette.Raised)
                .clickable(onClick = onRpe),
            contentAlignment = Alignment.Center,
        ) {
            val rpe = s.rpe
            if (rpe == null) GaugeIcon(Palette.Grey, Modifier.size(24.dp))
            else Text(fmtNum(rpe), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        // Tick
        Box(
            Modifier
                .size(ButtonW)
                .clip(RoundedCornerShape(12.dp))
                .background(if (s.done) Palette.Green else Palette.Raised)
                .clickable(onClick = toggleDone),
            contentAlignment = Alignment.Center,
        ) { CheckMark(if (s.done) Color.White else Palette.Grey, Modifier.size(24.dp)) }
    }
    }
}

/** Drag the row left past ~40% of its width to delete it; otherwise it springs back. */
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val dragState = rememberDraggableState { delta ->
        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-width.toFloat(), 0f)) }
    }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width.coerceAtLeast(1) }) {
        // Red "Delete" revealed underneath as you swipe.
        Box(
            Modifier.matchParentSize().background(Color(0xFFD32F2F)),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text("Delete", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 20.dp))
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        if (offset.value < -width * 0.4f || velocity < -2500f) {
                            offset.animateTo(-width.toFloat(), tween(150))
                            onDelete()
                        } else {
                            offset.animateTo(0f)
                        }
                    },
                ),
        ) { content() }
    }
}

@Composable
private fun DoneValue(text: String, modifier: Modifier) {
    Box(modifier.height(44.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
            .height(44.dp)
            .bringIntoViewRequester(bring)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) Palette.Blue.copy(alpha = 0.18f) else Color.Transparent)
            .border(if (active) 2.dp else 1.5.dp, if (active) Palette.Blue else Palette.Border, RoundedCornerShape(12.dp))
            .clickable { focus.clearFocus(); Keypad.open(target) },
        contentAlignment = Alignment.Center,
    ) {
        if (shown.isEmpty()) Text(hint, color = Palette.Grey, fontSize = 18.sp, textAlign = TextAlign.Center)
        else Text(shown, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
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
