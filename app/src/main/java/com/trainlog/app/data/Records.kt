package com.trainlog.app.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class PrType(val label: String) {
    HEAVIEST("Heaviest weight"),
    SET_VOLUME("Best set volume"),
    E1RM("Est. 1RM"),
    REPS("Most reps"),
}

data class PrEvent(val date: LocalDate, val sessionId: Long, val exercise: String, val type: PrType, val set: SetEntry)

private fun est1rm(w: Double, r: Int): Double = when {
    r <= 0 -> 0.0
    r == 1 -> w
    else -> w * (1 + r / 30.0)
}

/** Running bests for one exercise. */
private class Bests {
    var any = false
    var w = 0.0
    var vol = 0.0
    var e1 = 0.0
    var reps = 0

    /** Which records [s] would beat. Bodyweight sets only count for reps. */
    fun beaten(s: SetEntry): List<PrType> {
        if (!any || s.r <= 0) return emptyList()
        val out = mutableListOf<PrType>()
        if (s.w > 0) {
            if (s.w > w) out += PrType.HEAVIEST
            if (s.w * s.r > vol) out += PrType.SET_VOLUME
            if (est1rm(s.w, s.r) > e1 + 0.01 && PrType.HEAVIEST !in out) out += PrType.E1RM
        } else if (w == 0.0 && s.r > reps) {
            out += PrType.REPS
        }
        return out
    }

    fun add(s: SetEntry) {
        any = true
        w = maxOf(w, s.w)
        vol = maxOf(vol, s.w * s.r)
        e1 = maxOf(e1, est1rm(s.w, s.r))
        reps = maxOf(reps, s.r)
    }
}

/**
 * Every PR you've set, oldest first. The first time you do an exercise doesn't count.
 * Within one session only the best set per record type is reported.
 */
fun prEvents(d: AppData): List<PrEvent> {
    val bests = HashMap<String, Bests>()
    val out = mutableListOf<PrEvent>()
    d.sessions.sortedWith(compareBy<GymSession> { it.date }.thenBy { it.startMillis }).forEach { s ->
        s.exercises.groupBy { it.name.lowercase() }.forEach { (key, exs) ->
            val b = bests.getOrPut(key) { Bests() }
            val sets = exs.flatMap { it.sets }
            val hits = HashMap<PrType, SetEntry>()
            sets.forEach { set ->
                b.beaten(set).forEach { t ->
                    val cur = hits[t]
                    val better = cur == null || when (t) {
                        PrType.HEAVIEST -> set.w > cur.w
                        PrType.SET_VOLUME -> set.w * set.r > cur.w * cur.r
                        PrType.E1RM -> est1rm(set.w, set.r) > est1rm(cur.w, cur.r)
                        PrType.REPS -> set.r > cur.r
                    }
                    if (better) hits[t] = set
                }
            }
            hits.entries.sortedBy { it.key.ordinal }.forEach { (t, set) -> out += PrEvent(s.date, s.id, exs.first().name, t, set) }
            sets.forEach(b::add)
        }
    }
    return out
}

/** Records a set in the current workout beats: compared with past sessions and sets already ticked today. */
fun livePrs(d: AppData, exercise: String, set: SetEntry): List<PrType> {
    val b = Bests()
    d.sessions.forEach { s -> s.exercises.filter { it.name.equals(exercise, true) }.forEach { e -> e.sets.forEach(b::add) } }
    if (!b.any) return emptyList()
    d.active?.exercises?.filter { it.name.equals(exercise, true) }?.forEach { e ->
        e.sets.filter { it.done && it.id != set.id }.forEach(b::add)
    }
    return b.beaten(set)
}

/** Consecutive Monday–Sunday weeks with at least one gym session. This week counts once you've trained. */
fun gymStreak(d: AppData, today: LocalDate = LocalDate.now()): Pair<Int, Int> {
    if (d.sessions.isEmpty()) return 0 to 0
    fun week(x: LocalDate) = x.minusDays((x.dayOfWeek.value - 1).toLong())
    val weeks = d.sessions.map { week(it.date) }.toSortedSet()
    // Best ever.
    var best = 0
    var run = 0
    var prev: LocalDate? = null
    for (w in weeks) {
        run = if (prev != null && ChronoUnit.WEEKS.between(prev, w) == 1L) run + 1 else 1
        best = maxOf(best, run)
        prev = w
    }
    // Current: count back from this week (or last week if nothing yet this week).
    var w = week(today)
    if (w !in weeks) w = w.minusWeeks(1)
    var cur = 0
    while (w in weeks) { cur++; w = w.minusWeeks(1) }
    return cur to best
}
