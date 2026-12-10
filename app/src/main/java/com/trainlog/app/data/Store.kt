package com.trainlog.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * All app data lives in memory as one [AppData] and is saved to a JSON file in the
 * app's private storage after every change (on a background thread).
 */
object Store {
    private var file: File? = null
    private val io = Executors.newSingleThreadExecutor()
    private val writePending = AtomicBoolean(false)
    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data.asStateFlow()

    fun init(context: Context) {
        if (file != null) return
        appContext = context.applicationContext
        val f = File(context.filesDir, "trainlog.json")
        file = f
        _data.value = if (f.exists()) {
            try {
                JsonCodec.decode(f.readText())
            } catch (e: Exception) {
                // Keep the unreadable file rather than overwrite it.
                f.copyTo(File(context.filesDir, "trainlog-unreadable-${System.currentTimeMillis()}.json"), overwrite = true)
                AppData(templates = Defaults.templates())
            }
        } else {
            AppData(templates = Defaults.templates()).also { writeNow(it) }
        }
    }

    fun update(f: (AppData) -> AppData) {
        _data.update(f)
        scheduleWrite()
    }

    private fun scheduleWrite() {
        if (writePending.compareAndSet(false, true)) {
            io.execute {
                writePending.set(false)
                writeNow(_data.value)
            }
        }
    }

    private var appContext: Context? = null

    private fun writeNow(d: AppData) {
        val f = file ?: return
        appContext?.let { runCatching { com.trainlog.app.TodayWidget.refresh(it) } }
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(JsonCodec.encode(d))
        if (!tmp.renameTo(f)) {
            f.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun exportJson(): String = JsonCodec.encode(_data.value)

    /** Replaces everything with a backup. Throws (and changes nothing) if [text] isn't a TrainLog backup. */
    fun importJson(text: String) {
        val o = org.json.JSONObject(text)
        require(o.has("version") && o.has("sessions") && o.has("templates")) { "Not a TrainLog backup" }
        val d = JsonCodec.decode(text)
        // Safety copy of what's being replaced, in case the wrong file was picked.
        file?.let { f -> runCatching { File(f.parentFile, "before-restore.json").writeText(JsonCodec.encode(_data.value)) } }
        _data.value = d
        scheduleWrite()
    }

    // ---- Gym workout in progress ----

    fun startWorkout(template: WorkoutTemplate?, date: LocalDate = LocalDate.now()) = update { d ->
        if (d.active != null) return@update d
        val exercises = template?.exercises?.map { te ->
            val lastEx = lastExercise(d, te.name)
            LoggedExercise(
                name = te.name,
                restSec = lastEx?.restSec,
                sets = List(te.sets) { i ->
                    // Grey hints: last time's set at this position, else the template's target.
                    val prev = lastEx?.sets?.getOrNull(i) ?: lastEx?.sets?.lastOrNull()
                    SetEntry(
                        hintWeight = prev?.weight ?: te.weight.takeIf { it > 0 },
                        hintReps = prev?.reps ?: te.reps,
                    )
                },
            )
        } ?: emptyList()
        d.copy(
            active = ActiveWorkout(
                title = template?.name ?: "Workout",
                date = date,
                startMillis = System.currentTimeMillis(),
                exercises = exercises,
            ),
        )
    }

    fun updateActive(f: (ActiveWorkout) -> ActiveWorkout) = update { d ->
        val a = d.active ?: return@update d
        d.copy(active = f(a))
    }

    fun updateExercise(exerciseId: Long, f: (LoggedExercise) -> LoggedExercise) = updateActive { a ->
        a.copy(exercises = a.exercises.map { if (it.id == exerciseId) f(it) else it })
    }

    fun updateSet(exerciseId: Long, setId: Long, f: (SetEntry) -> SetEntry) = updateExercise(exerciseId) { e ->
        e.copy(sets = e.sets.map { if (it.id == setId) f(it) else it })
    }

    /** Adds an exercise with one set per set you did last time, showing last time's numbers as hints. */
    fun addExercise(name: String) = update { d ->
        val a = d.active ?: return@update d
        val lastEx = lastExercise(d, name)
        val sets = lastEx?.sets?.map { SetEntry(hintWeight = it.weight, hintReps = it.reps) } ?: List(3) { SetEntry() }
        d.copy(active = a.copy(exercises = a.exercises + LoggedExercise(name = name, sets = sets, restSec = lastEx?.restSec)))
    }

    /** New set: hints from last time's set at that position, else copies this workout's previous set. */
    fun addSet(exerciseId: Long) = update { d ->
        val a = d.active ?: return@update d
        d.copy(active = a.copy(exercises = a.exercises.map { e ->
            if (e.id != exerciseId) return@map e
            val prev = lastExercise(d, e.name)?.sets?.getOrNull(e.sets.size)
            val mine = e.sets.lastOrNull()
            e.copy(sets = e.sets + SetEntry(
                hintWeight = prev?.weight ?: mine?.weight ?: mine?.hintWeight,
                hintReps = prev?.reps ?: mine?.reps ?: mine?.hintReps,
            ))
        }))
    }

    /** Replace an exercise in the workout with another, keeping the number of sets. Hints come from the new exercise's last session. */
    fun swapExercise(exerciseId: Long, newName: String) = update { d ->
        val a = d.active ?: return@update d
        val last = lastExercise(d, newName)
        d.copy(active = a.copy(exercises = a.exercises.map { e ->
            if (e.id != exerciseId) e
            else {
                val count = maxOf(e.sets.size, 1)
                LoggedExercise(
                    name = newName,
                    sets = List(count) { i -> last?.sets?.getOrNull(i)?.let { SetEntry(hintWeight = it.weight, hintReps = it.reps) } ?: SetEntry() },
                    restSec = last?.restSec,
                )
            }
        }))
    }

    fun moveExercise(exerciseId: Long, delta: Int) = updateActive { a ->
        val i = a.exercises.indexOfFirst { it.id == exerciseId }
        val j = i + delta
        if (i < 0 || j !in a.exercises.indices) a
        else a.copy(exercises = a.exercises.toMutableList().apply { add(j, removeAt(i)) })
    }

    /** Saves the ticked sets. Returns false if there was nothing to save. */
    /** Changes how long the workout in progress has been going (moves its start time). */
    fun setActiveDuration(minutes: Int) = update { d ->
        val a = d.active ?: return@update d
        d.copy(active = a.copy(startMillis = System.currentTimeMillis() - minutes * 60_000L))
    }

    /** Changes a saved workout's length (keeps its start time, moves its end). */
    fun setSessionDuration(id: Long, minutes: Int) = update { d ->
        d.copy(sessions = d.sessions.map { if (it.id == id) it.copy(endMillis = it.startMillis + minutes * 60_000L) else it })
    }

    /** Saves the workout. [durationMin] overrides the timer if you changed it in the Finish dialog. */
    fun finishWorkout(durationMin: Int? = null): Boolean {
        var saved = false
        update { d ->
            val a = d.active ?: return@update d
            val exercises = a.exercises
                .map { e -> e.copy(sets = e.sets.filter { it.done && it.r > 0 }) }
                .filter { it.sets.isNotEmpty() }
            if (exercises.isEmpty()) {
                saved = false
                d.copy(active = null)
            } else {
                saved = true
                val end = System.currentTimeMillis()
                val session = GymSession(
                    date = a.date,
                    startMillis = durationMin?.let { end - it * 60_000L } ?: a.startMillis,
                    endMillis = end,
                    title = a.title.ifBlank { "Workout" },
                    exercises = exercises,
                )
                d.copy(active = null, sessions = d.sessions + session)
            }
        }
        return saved
    }

    fun discardWorkout() = update { it.copy(active = null) }

    fun deleteSession(id: Long) = update { d -> d.copy(sessions = d.sessions.filter { it.id != id }) }

    // ---- Templates ----

    fun saveTemplate(t: WorkoutTemplate) = update { d ->
        val exists = d.templates.any { it.id == t.id }
        d.copy(templates = if (exists) d.templates.map { if (it.id == t.id) t else it } else d.templates + t)
    }

    fun deleteTemplate(id: Long) = update { d ->
        d.copy(
            templates = d.templates.filter { it.id != id },
            weeklyPlan = d.weeklyPlan.filterValues { it != id },
            planned = d.planned.filterValues { it != id },
        )
    }

    // ---- Cardio / rugby / day marks ----

    fun upsertCardio(e: CardioEntry) = update { d -> d.copy(cardio = d.cardio.filter { it.id != e.id } + e) }

    fun deleteCardio(id: Long) = update { d -> d.copy(cardio = d.cardio.filter { it.id != id }) }

    fun upsertBody(e: BodyEntry) = update { d -> d.copy(body = d.body.filter { it.id != e.id } + e) }

    fun deleteBody(id: Long) = update { d -> d.copy(body = d.body.filter { it.id != id }) }

    fun setProfile(p: Profile) = update { d -> d.copy(profile = p) }

    fun upsertRugby(e: RugbyEntry) = update { d -> d.copy(rugby = d.rugby.filter { it.id != e.id } + e) }

    fun deleteRugby(id: Long) = update { d -> d.copy(rugby = d.rugby.filter { it.id != id }) }

    /** Set (or clear with null) the template for a weekday, 1 = Monday. */
    fun setWeeklyPlan(dayOfWeek: Int, templateId: Long?) = update { d ->
        d.copy(weeklyPlan = if (templateId == null) d.weeklyPlan - dayOfWeek else d.weeklyPlan + (dayOfWeek to templateId))
    }

    /**
     * Plan a template for one date. null = nothing that day. If it matches the weekly plan,
     * the one-off entry is dropped so later changes to the weekly plan still apply.
     */
    fun planDate(date: LocalDate, templateId: Long?) = update { d ->
        val weekly = d.weeklyPlan[date.dayOfWeek.value]
        val want = templateId ?: NO_PLAN
        val planned = if (want == (weekly ?: NO_PLAN)) d.planned - date else d.planned + (date to want)
        d.copy(planned = planned)
    }

    fun setDayMark(date: LocalDate, mark: DayMark?) = update { d ->
        d.copy(dayMarks = if (mark == null) d.dayMarks - date else d.dayMarks + (date to mark))
    }

    fun addCustomExercise(name: String) = update { d ->
        if (d.customExercises.any { it.equals(name, ignoreCase = true) }) d
        else d.copy(customExercises = d.customExercises + name)
    }

    /** Assign (or clear, with null) an exercise's muscle group. */
    fun setMuscle(exercise: String, group: String?) = update { d ->
        val key = exercise.trim().lowercase()
        // Blank = deliberately no group (overrides the built-in suggestion).
        d.copy(exerciseMuscles = d.exerciseMuscles + (key to (group?.trim() ?: "")))
    }

    fun setExerciseNotes(exercise: String, notes: String) = update { d ->
        val key = exercise.trim().lowercase()
        d.copy(exerciseNotes = if (notes.isBlank()) d.exerciseNotes - key else d.exerciseNotes + (key to notes.trim()))
    }

    fun setRestSeconds(sec: Int) = update { d -> d.copy(settings = d.settings.copy(restSeconds = sec)) }
}

/** This exercise as you did it in the most recent session that included it. */
fun lastExercise(d: AppData, name: String): LoggedExercise? =
    d.sessions
        .sortedWith(compareByDescending<GymSession> { it.date }.thenByDescending { it.startMillis })
        .firstNotNullOfOrNull { s -> s.exercises.firstOrNull { it.name.equals(name, ignoreCase = true) } }

fun lastSets(d: AppData, name: String): List<SetEntry>? = lastExercise(d, name)?.sets

/** Your chosen group, else the built-in suggestion for library exercises, else null. */
fun muscleOf(d: AppData, name: String): String? {
    val key = name.trim().lowercase()
    val mine = d.exerciseMuscles[key]
    return if (mine != null) mine.ifBlank { null } else Defaults.suggestedMuscle[key]
}

/** The template planned for [date] (one-off plan first, then the weekly plan), or null. */
fun plannedTemplate(d: AppData, date: LocalDate): WorkoutTemplate? {
    val id = d.planned[date] ?: d.weeklyPlan[date.dayOfWeek.value] ?: return null
    return d.templates.find { it.id == id }
}

fun exerciseNotes(d: AppData, name: String): String = d.exerciseNotes[name.trim().lowercase()].orEmpty()

/** Built-in groups first, then any you've made up, in the order you made them. */
fun muscleGroups(d: AppData): List<String> =
    (Defaults.muscleGroups + d.exerciseMuscles.values.filter { it.isNotBlank() }).distinctBy { it.lowercase() }
