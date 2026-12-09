package com.trainlog.app.data

object Defaults {
    val muscleGroups = listOf(
        "Chest", "Back", "Shoulders", "Biceps", "Triceps",
        "Quads", "Hamstrings", "Glutes", "Calves", "Core", "Neck", "Full body / Power",
    )

    /** Starting suggestions for the built-in exercises; you can change any of them. */
    val suggestedMuscle: Map<String, String> = mapOf(
        "Chest" to listOf("Bench Press", "Incline Bench Press", "Incline Dumbbell Press", "Dumbbell Bench Press", "Push-up", "Dips", "Cable Fly"),
        "Shoulders" to listOf("Overhead Press", "Dumbbell Shoulder Press", "Lateral Raise", "Face Pull"),
        "Triceps" to listOf("Tricep Pushdown", "Skull Crusher"),
        "Back" to listOf("Deadlift", "Trap Bar Deadlift", "Pull-up", "Chin-up", "Barbell Row", "Dumbbell Row", "Lat Pulldown", "Seated Cable Row", "Shrugs"),
        "Biceps" to listOf("Bicep Curl", "Hammer Curl"),
        "Quads" to listOf("Back Squat", "Front Squat", "Leg Press", "Bulgarian Split Squat", "Walking Lunge", "Leg Extension", "Step-up"),
        "Hamstrings" to listOf("Romanian Deadlift", "Leg Curl", "Nordic Curl"),
        "Glutes" to listOf("Hip Thrust"),
        "Calves" to listOf("Calf Raise"),
        "Core" to listOf("Plank", "Side Plank", "Hanging Leg Raise", "Ab Wheel", "Russian Twist", "Pallof Press"),
        "Neck" to listOf("Neck Harness"),
        "Full body / Power" to listOf("Power Clean", "Hang Clean", "Push Press", "Box Jump", "Broad Jump", "Med Ball Slam", "Sled Push", "Farmer's Carry"),
    ).flatMap { (group, names) -> names.map { it.lowercase() to group } }.toMap()

    val exercises = listOf(
        // Push
        "Bench Press", "Incline Bench Press", "Incline Dumbbell Press", "Dumbbell Bench Press",
        "Overhead Press", "Dumbbell Shoulder Press", "Push Press", "Push-up", "Dips",
        "Lateral Raise", "Tricep Pushdown", "Skull Crusher", "Cable Fly",
        // Pull
        "Deadlift", "Trap Bar Deadlift", "Romanian Deadlift", "Pull-up", "Chin-up",
        "Barbell Row", "Dumbbell Row", "Lat Pulldown", "Seated Cable Row", "Face Pull",
        "Bicep Curl", "Hammer Curl", "Shrugs",
        // Legs
        "Back Squat", "Front Squat", "Leg Press", "Bulgarian Split Squat", "Walking Lunge",
        "Hip Thrust", "Leg Curl", "Leg Extension", "Calf Raise", "Nordic Curl", "Step-up",
        // Power / rugby S&C
        "Power Clean", "Hang Clean", "Box Jump", "Broad Jump", "Med Ball Slam", "Sled Push",
        "Farmer's Carry", "Neck Harness",
        // Core
        "Plank", "Side Plank", "Hanging Leg Raise", "Ab Wheel", "Russian Twist", "Pallof Press",
    )

    fun templates(): List<WorkoutTemplate> = listOf(
        WorkoutTemplate(
            name = "Push",
            exercises = listOf(
                TemplateExercise("Bench Press", 4, 6),
                TemplateExercise("Overhead Press", 3, 8),
                TemplateExercise("Incline Dumbbell Press", 3, 10),
                TemplateExercise("Lateral Raise", 3, 12),
                TemplateExercise("Tricep Pushdown", 3, 12),
            ),
        ),
        WorkoutTemplate(
            name = "Pull",
            exercises = listOf(
                TemplateExercise("Deadlift", 3, 5),
                TemplateExercise("Pull-up", 4, 8),
                TemplateExercise("Barbell Row", 3, 8),
                TemplateExercise("Face Pull", 3, 15),
                TemplateExercise("Bicep Curl", 3, 12),
            ),
        ),
        WorkoutTemplate(
            name = "Legs",
            exercises = listOf(
                TemplateExercise("Back Squat", 4, 6),
                TemplateExercise("Romanian Deadlift", 3, 8),
                TemplateExercise("Bulgarian Split Squat", 3, 10),
                TemplateExercise("Leg Curl", 3, 12),
                TemplateExercise("Calf Raise", 3, 15),
            ),
        ),
        WorkoutTemplate(
            name = "Rugby Power",
            exercises = listOf(
                TemplateExercise("Power Clean", 5, 3),
                TemplateExercise("Back Squat", 4, 5),
                TemplateExercise("Bench Press", 4, 5),
                TemplateExercise("Box Jump", 3, 5),
                TemplateExercise("Nordic Curl", 3, 6),
                TemplateExercise("Pallof Press", 3, 10),
            ),
        ),
    )
}
