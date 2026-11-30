package com.gymvip.mobile.features.exercises

/** Normaliza texto para búsqueda en español e inglés sin depender de APIs específicas de plataforma. */
fun normalizeExerciseText(value: String): String = buildString(value.length) {
    value.lowercase().forEach { char ->
        append(
            when (char) {
                'á', 'à', 'ä', 'â' -> 'a'
                'é', 'è', 'ë', 'ê' -> 'e'
                'í', 'ì', 'ï', 'î' -> 'i'
                'ó', 'ò', 'ö', 'ô' -> 'o'
                'ú', 'ù', 'ü', 'û' -> 'u'
                'ñ' -> 'n'
                else -> char
            }
        )
    }
}.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex("\\s+"), " ")

fun filterExerciseCatalog(
    exercises: List<ExerciseCatalogItem>,
    filters: ExerciseCatalogFilters
): List<ExerciseCatalogItem> {
    val query = normalizeExerciseText(filters.query)
    val muscle = filters.muscle?.let(::normalizeExerciseText).orEmpty()
    val equipment = filters.equipment?.let(::normalizeExerciseText).orEmpty()
    return exercises.filter { exercise ->
        val searchText = normalizeExerciseText(
            listOf(
                exercise.nameEs,
                exercise.nameEn,
                exercise.category,
                exercise.bodyPart,
                exercise.target,
                exercise.equipment,
                exercise.muscleGroup
            ).plus(exercise.secondaryMuscles).joinToString(" ")
        )
        (query.isBlank() || searchText.contains(query)) &&
            (muscle.isBlank() || listOf(exercise.category, exercise.bodyPart, exercise.target, exercise.muscleGroup)
                .any { normalizeExerciseText(it).contains(muscle) }) &&
            (equipment.isBlank() || normalizeExerciseText(exercise.equipment).contains(equipment))
    }
}

/** Match published server IDs first; names only support older routines lacking an ID. */
fun findRoutineExercise(exercises: List<ExerciseCatalogItem>, exerciseId: String?, exerciseName: String): ExerciseCatalogItem? =
    exercises.firstOrNull { it.id == exerciseId }
        ?: exercises.firstOrNull { normalizeExerciseText(it.nameEs) == normalizeExerciseText(exerciseName) }

internal fun toggleFavoriteId(currentIds: Set<String>, exerciseId: String): Set<String> =
    if (exerciseId in currentIds) currentIds - exerciseId else currentIds + exerciseId

