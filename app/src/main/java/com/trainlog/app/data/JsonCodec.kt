package com.trainlog.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Saves/loads everything as one JSON document (also used for backup files). */
object JsonCodec {

    fun encode(d: AppData): String {
        val o = JSONObject()
        o.put("version", 1)
        o.put("sessions", arr(d.sessions) { s ->
            JSONObject()
                .put("id", s.id)
                .put("date", s.date.toString())
                .put("start", s.startMillis)
                .put("end", s.endMillis)
                .put("title", s.title)
                .put("notes", s.notes)
                .put("ex", exercises(s.exercises))
        })
        o.put("templates", arr(d.templates) { t ->
            JSONObject()
                .put("id", t.id)
                .put("name", t.name)
                .put("ex", arr(t.exercises) { e ->
                    JSONObject().put("name", e.name).put("sets", e.sets).put("reps", e.reps).put("w", e.weight)
                })
        })
        o.put("cardio", arr(d.cardio) { c ->
            JSONObject()
                .put("id", c.id)
                .put("date", c.date.toString())
                .put("type", c.type.name)
                .put("km", c.distanceKm)
                .put("min", c.durationMin)
                .put("notes", c.notes)
        })
        o.put("rugby", arr(d.rugby) { r ->
            JSONObject()
                .put("id", r.id)
                .put("date", r.date.toString())
                .put("kind", r.kind.name)
                .put("min", r.durationMin)
                .put("rpe", r.rpe)
                .put("opp", r.opponent)
                .put("sf", r.scoreFor)
                .put("sa", r.scoreAgainst)
                .put("notes", r.notes)
        })
        val marks = JSONObject()
        d.dayMarks.forEach { (date, mark) -> marks.put(date.toString(), mark.name) }
        o.put("marks", marks)
        o.put("custom", arr(d.customExercises) { it })
        val muscles = JSONObject()
        d.exerciseMuscles.forEach { (k, v) -> muscles.put(k, v) }
        o.put("muscles", muscles)
        o.put("body", arr(d.body) { b ->
            val v = JSONObject()
            b.values.forEach { (m, x) -> v.put(m.key, x) }
            JSONObject().put("id", b.id).put("date", b.date.toString()).put("v", v).put("notes", b.notes)
        })
        o.put("profile", JSONObject().put("h", d.profile.heightCm).put("goal", d.profile.goalWeightKg))
        val weekly = JSONObject()
        d.weeklyPlan.forEach { (k, v) -> weekly.put(k.toString(), v) }
        o.put("weekly", weekly)
        val planned = JSONObject()
        d.planned.forEach { (k, v) -> planned.put(k.toString(), v) }
        o.put("planned", planned)
        val exNotes = JSONObject()
        d.exerciseNotes.forEach { (k, v) -> exNotes.put(k, v) }
        o.put("exNotes", exNotes)
        o.put("settings", JSONObject().put("rest", d.settings.restSeconds))
        d.active?.let { a ->
            o.put("active", JSONObject()
                .put("title", a.title)
                .put("date", a.date.toString())
                .put("start", a.startMillis)
                .put("ex", exercises(a.exercises)))
        }
        return o.toString()
    }

    fun decode(text: String): AppData {
        val o = JSONObject(text)
        return AppData(
            sessions = o.optJSONArray("sessions").objs().map { s ->
                GymSession(
                    id = s.getLong("id"),
                    date = LocalDate.parse(s.getString("date")),
                    startMillis = s.optLong("start"),
                    endMillis = s.optLong("end"),
                    title = s.optString("title", "Workout"),
                    notes = s.optString("notes"),
                    exercises = exerciseList(s.optJSONArray("ex")),
                )
            },
            templates = o.optJSONArray("templates").objs().map { t ->
                WorkoutTemplate(
                    id = t.getLong("id"),
                    name = t.getString("name"),
                    exercises = t.optJSONArray("ex").objs().map { e ->
                        TemplateExercise(e.getString("name"), e.optInt("sets", 3), e.optInt("reps", 8), e.optDouble("w", 0.0))
                    },
                )
            },
            cardio = o.optJSONArray("cardio").objs().map { c ->
                CardioEntry(
                    id = c.getLong("id"),
                    date = LocalDate.parse(c.getString("date")),
                    type = runCatching { CardioType.valueOf(c.getString("type")) }.getOrDefault(CardioType.OTHER),
                    distanceKm = c.optDouble("km", 0.0),
                    durationMin = c.optDouble("min", 0.0),
                    notes = c.optString("notes"),
                )
            },
            rugby = o.optJSONArray("rugby").objs().map { r ->
                RugbyEntry(
                    id = r.getLong("id"),
                    date = LocalDate.parse(r.getString("date")),
                    kind = runCatching { RugbyKind.valueOf(r.getString("kind")) }.getOrDefault(RugbyKind.TRAINING),
                    durationMin = r.optInt("min", 0),
                    rpe = r.optInt("rpe", 5),
                    opponent = r.optString("opp"),
                    scoreFor = if (r.has("sf")) r.getInt("sf") else null,
                    scoreAgainst = if (r.has("sa")) r.getInt("sa") else null,
                    notes = r.optString("notes"),
                )
            },
            dayMarks = o.optJSONObject("marks")?.let { m ->
                m.keys().asSequence().mapNotNull { k ->
                    runCatching { LocalDate.parse(k) to DayMark.valueOf(m.getString(k)) }.getOrNull()
                }.toMap()
            } ?: emptyMap(),
            customExercises = o.optJSONArray("custom").strings(),
            exerciseMuscles = o.optJSONObject("muscles")?.let { m ->
                m.keys().asSequence().associateWith { m.getString(it) }
            } ?: emptyMap(),
            exerciseNotes = o.optJSONObject("exNotes")?.let { m ->
                m.keys().asSequence().associateWith { m.getString(it) }
            } ?: emptyMap(),
            weeklyPlan = o.optJSONObject("weekly")?.let { m ->
                m.keys().asSequence().mapNotNull { k -> k.toIntOrNull()?.let { it to m.getLong(k) } }.toMap()
            } ?: emptyMap(),
            planned = o.optJSONObject("planned")?.let { m ->
                m.keys().asSequence().mapNotNull { k -> runCatching { LocalDate.parse(k) to m.getLong(k) }.getOrNull() }.toMap()
            } ?: emptyMap(),
            body = o.optJSONArray("body").objs().map { b ->
                val v = b.optJSONObject("v")
                BodyEntry(
                    id = b.getLong("id"),
                    date = LocalDate.parse(b.getString("date")),
                    values = v?.keys()?.asSequence()?.mapNotNull { k -> BodyMetric.of(k)?.let { it to v.getDouble(k) } }?.toMap() ?: emptyMap(),
                    notes = b.optString("notes"),
                )
            },
            profile = o.optJSONObject("profile")?.let { p ->
                Profile(
                    heightCm = if (p.has("h")) p.getDouble("h") else null,
                    goalWeightKg = if (p.has("goal")) p.getDouble("goal") else null,
                )
            } ?: Profile(),
            settings = Settings(restSeconds = o.optJSONObject("settings")?.optInt("rest", 90) ?: 90),
            active = o.optJSONObject("active")?.let { a ->
                ActiveWorkout(
                    title = a.optString("title", "Workout"),
                    date = LocalDate.parse(a.getString("date")),
                    startMillis = a.getLong("start"),
                    exercises = exerciseList(a.optJSONArray("ex")),
                )
            },
        )
    }

    private fun exercises(list: List<LoggedExercise>): JSONArray = arr(list) { e ->
        JSONObject()
            .put("id", e.id)
            .put("name", e.name)
            .put("rest", e.restSec)
            .put("note", e.note)
            .put("sets", arr(e.sets) { s ->
                JSONObject()
                    .put("id", s.id)
                    .put("w", s.weight)
                    .put("r", s.reps)
                    .put("rpe", s.rpe)
                    .put("d", s.done)
                    .put("hw", s.hintWeight)
                    .put("hr", s.hintReps)
            })
    }

    private fun exerciseList(a: JSONArray?): List<LoggedExercise> = a.objs().map { e ->
        LoggedExercise(
            id = e.optLong("id", newId()),
            name = e.getString("name"),
            restSec = if (e.has("rest")) e.getInt("rest") else null,
            note = e.optString("note"),
            sets = e.optJSONArray("sets").objs().map { s ->
                SetEntry(
                    id = s.optLong("id", newId()),
                    weight = if (s.has("w")) s.getDouble("w") else null,
                    reps = if (s.has("r")) s.getInt("r") else null,
                    rpe = if (s.has("rpe")) s.getDouble("rpe") else null,
                    done = s.optBoolean("d", false),
                    hintWeight = if (s.has("hw")) s.getDouble("hw") else null,
                    hintReps = if (s.has("hr")) s.getInt("hr") else null,
                )
            },
        )
    }

    private fun <T> arr(items: List<T>, f: (T) -> Any): JSONArray =
        JSONArray().also { a -> items.forEach { a.put(f(it)) } }

    private fun JSONArray?.objs(): List<JSONObject> =
        if (this == null) emptyList() else List(length()) { getJSONObject(it) }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else List(length()) { getString(it) }
}
