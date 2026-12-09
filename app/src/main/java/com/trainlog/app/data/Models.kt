package com.trainlog.app.data

import java.time.LocalDate
import java.util.concurrent.atomic.AtomicLong

private val idCounter = AtomicLong(System.currentTimeMillis() * 1000)

/** Unique, increasing id. Seeded from the clock so ids stay unique across app restarts. */
fun newId(): Long = idCounter.incrementAndGet()

interface Dated {
    val date: LocalDate
}

/**
 * One set. weight/reps are null until typed (or filled in when ticked).
 * weight 0 means bodyweight. For timed holds (plank) use reps as seconds.
 * hintWeight/hintReps are last time's numbers, shown greyed out in the boxes.
 */
data class SetEntry(
    val id: Long = newId(),
    val weight: Double? = null,
    val reps: Int? = null,
    val rpe: Double? = null,
    val done: Boolean = false,
    val hintWeight: Double? = null,
    val hintReps: Int? = null,
) {
    val w: Double get() = weight ?: 0.0
    val r: Int get() = reps ?: 0
}

data class LoggedExercise(
    val id: Long = newId(),
    val name: String,
    val sets: List<SetEntry> = emptyList(),
    /** Rest after each set; null = the default from Settings. */
    val restSec: Int? = null,
    val note: String = "",
)

data class GymSession(
    val id: Long = newId(),
    override val date: LocalDate,
    val startMillis: Long,
    val endMillis: Long,
    val title: String,
    val exercises: List<LoggedExercise>,
    val notes: String = "",
) : Dated {
    val durationMin: Int get() = ((endMillis - startMillis) / 60_000).toInt()
    val totalSets: Int get() = exercises.sumOf { it.sets.size }
    val volume: Double get() = exercises.sumOf { e -> e.sets.sumOf { it.w * it.r } }
}

data class TemplateExercise(
    val name: String,
    val sets: Int,
    val reps: Int,
    val weight: Double = 0.0,
)

data class WorkoutTemplate(
    val id: Long = newId(),
    val name: String,
    val exercises: List<TemplateExercise>,
)

/** The gym workout currently in progress (kept in storage so it survives the app closing). */
data class ActiveWorkout(
    val title: String,
    val date: LocalDate,
    val startMillis: Long,
    val exercises: List<LoggedExercise>,
)

enum class CardioType(val label: String, val emoji: String) {
    RUN("Run", "🏃"),
    CYCLE("Cycle", "🚴"),
    SWIM("Swim", "🏊"),
    ROW("Row", "🚣"),
    WALK("Walk", "🚶"),
    OTHER("Other", "❤️"),
}

data class CardioEntry(
    val id: Long = newId(),
    override val date: LocalDate,
    val type: CardioType,
    val distanceKm: Double,
    val durationMin: Double,
    val notes: String = "",
) : Dated

enum class RugbyKind(val label: String) {
    TRAINING("Rugby training"),
    MATCH("Rugby match"),
}

data class RugbyEntry(
    val id: Long = newId(),
    override val date: LocalDate,
    val kind: RugbyKind,
    val durationMin: Int,
    /** Session effort, 1 (very easy) to 10 (max). */
    val rpe: Int,
    val opponent: String = "",
    val scoreFor: Int? = null,
    val scoreAgainst: Int? = null,
    val notes: String = "",
) : Dated

enum class DayMark(val label: String, val emoji: String) {
    REST("Rest day", "😴"),
    INJURED("Injured / sick", "🤕"),
}

const val NO_PLAN = -1L

/** Things you can measure. [key] is what's stored in the save file. */
enum class BodyMetric(val key: String, val label: String, val unit: String) {
    WEIGHT("weight", "Weight", "kg"),
    BODY_FAT("bf", "Body fat", "%"),
    WAIST("waist", "Waist", "cm"),
    CHEST("chest", "Chest", "cm"),
    ARM("arm", "Arm", "cm"),
    THIGH("thigh", "Thigh", "cm"),
    CALF("calf", "Calf", "cm"),
    NECK("neck", "Neck", "cm"),
    HIPS("hips", "Hips", "cm"),
    RESTING_HR("hr", "Resting HR", "bpm"),
    ;
    companion object { fun of(key: String) = entries.find { it.key == key } }
}

/** One day's measurements. Only the ones you filled in are stored. */
data class BodyEntry(
    val id: Long = newId(),
    override val date: LocalDate,
    val values: Map<BodyMetric, Double> = emptyMap(),
    val notes: String = "",
) : Dated

data class Profile(
    val heightCm: Double? = null,
    val goalWeightKg: Double? = null,
)

data class Settings(
    val restSeconds: Int = 90,
)

data class AppData(
    val sessions: List<GymSession> = emptyList(),
    val templates: List<WorkoutTemplate> = emptyList(),
    val cardio: List<CardioEntry> = emptyList(),
    val rugby: List<RugbyEntry> = emptyList(),
    val dayMarks: Map<LocalDate, DayMark> = emptyMap(),
    val customExercises: List<String> = emptyList(),
    /** Muscle group per exercise, keyed by lower-case exercise name. Set by you. */
    val exerciseMuscles: Map<String, String> = emptyMap(),
    /** Your standing notes per exercise (setup, cues), keyed by lower-case exercise name. */
    val exerciseNotes: Map<String, String> = emptyMap(),
    /** Repeating plan: day of week (1 = Monday … 7 = Sunday) → template id. */
    val weeklyPlan: Map<Int, Long> = emptyMap(),
    /** One-off plans for a date → template id. [NO_PLAN] means "nothing that day" (overrides the weekly plan). */
    val planned: Map<LocalDate, Long> = emptyMap(),
    val body: List<BodyEntry> = emptyList(),
    val profile: Profile = Profile(),
    val settings: Settings = Settings(),
    val active: ActiveWorkout? = null,
)
