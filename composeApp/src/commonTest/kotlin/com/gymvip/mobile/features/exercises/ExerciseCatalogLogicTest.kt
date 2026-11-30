package com.gymvip.mobile.features.exercises

import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ExerciseCatalogLogicTest {
    @Test
    fun searchIgnoresSpanishAccentsAndCase() {
        assertEquals("jalon al pecho", normalizeExerciseText("Jalón al PECHO"))
        assertEquals("sentadilla piernas", normalizeExerciseText("  Sentadílla — PIERNAS  "))
    }

    @Test
    fun combinedMuscleEquipmentAndTextFiltersAreIntersected() {
        val expected = exercise("Prensa de piernas", "Cuádriceps", "Máquina")
        val sameMuscleWrongEquipment = exercise("Sentadilla", "Cuádriceps", "Barra")
        val wrongMuscleSameEquipment = exercise("Press de pecho", "Pectorales", "Máquina")
        val result = filterExerciseCatalog(
            listOf(expected, sameMuscleWrongEquipment, wrongMuscleSameEquipment),
            ExerciseCatalogFilters(query = "piernas", muscle = "cuadriceps", equipment = "maquina")
        )
        assertEquals(listOf(expected), result)
    }

    @Test
    fun routineLookupUsesServerIdsAndSupportsAccentInsensitiveLegacyNames() {
        val first = exercise("Sentadilla", "Piernas", "Barra").copy(id = "server-id-1")
        val second = exercise("Jalón al pecho", "Espalda", "Polea").copy(id = "server-id-2")
        assertEquals(first, findRoutineExercise(listOf(first, second), "server-id-1", "Nombre anterior"))
        assertEquals(second, findRoutineExercise(listOf(first, second), null, "JALON AL PECHO"))
        assertEquals(null, findRoutineExercise(listOf(first, second), null, "Ejercicio sin publicar"))
    }

    @Test
    fun favoriteToggleAddsAndRemovesWithoutDuplicates() {
        val selected = toggleFavoriteId(emptySet(), "server-id-1")
        assertEquals(setOf("server-id-1"), selected)
        assertEquals(emptySet(), toggleFavoriteId(selected, "server-id-1"))

    }

    private fun exercise(name: String, muscle: String, equipment: String) = ExerciseCatalogItem(
        id = name,
        nameEs = name,
        nameEn = name,
        category = muscle,
        bodyPart = muscle,
        target = muscle,
        equipment = equipment,
        muscleGroup = muscle,
        imagePath = "images/test.jpg",
        gifPath = "videos/test.gif"
    )
}
