package com.gymvip.mobile.features.exercises

import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ExerciseCatalogLogicTest {
    @Test
    fun catalogDatasetRowsDeserializeToSpanishFirstAppModel() {
        val items = Json.decodeFromString<List<ExerciseCatalogItem>>(
            """[{"id":"0043","nameEs":"Sentadilla libre con barra","nameEn":"barbell full squat","category":"Piernas","bodyPart":"Piernas","target":"Glúteos","equipment":"Barra","muscleGroup":"Glúteos","secondaryMuscles":["Cuádriceps"],"steps":["Colócate de pie."],"imagePath":"images/0043-qXTaZnJ.jpg","gifPath":"videos/0043-qXTaZnJ.gif","attribution":"© Gym visual — https://gymvisual.com/"}]"""
        )
        assertEquals(1, items.size)
        assertEquals("Sentadilla libre con barra", items.single().nameEs)
        assertEquals("Piernas", items.single().category)
        assertEquals("Colócate de pie.", items.single().steps.single())
        assertEquals("videos/0043-qXTaZnJ.gif", items.single().gifPath)
        assertEquals("© Gym visual — https://gymvisual.com/", items.single().attribution)
    }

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
    fun routineNamesResolveToEquivalentDatasetExercises() {
        assertEquals("0043", exerciseIdForRoutineName("Sentadilla Libre con Barra"))
        assertEquals("0025", exerciseIdForRoutineName("PRESS BANCA PLANO"))
        assertEquals("2330", exerciseIdForRoutineName("Jalón al Pecho en Polea"))
        assertEquals("0292", exerciseIdForRoutineName("Remo con Mancuerna a Una Mano"))
        assertEquals("1460", exerciseIdForRoutineName("Zancadas Caminando"))
        assertEquals(null, exerciseIdForRoutineName("Plancha abdominal isométrica"))
    }

    @Test
    fun favoriteIdsStayScopedToTheAccountThatOwnsThem() {
        val favoriteIdsByAccount = mutableMapOf("socia-a" to emptySet<String>(), "socio-b" to emptySet())
        favoriteIdsByAccount["socia-a"] = toggleFavoriteId(favoriteIdsByAccount.getValue("socia-a"), "0043")
        assertEquals(setOf("0043"), favoriteIdsByAccount.getValue("socia-a"))
        assertEquals(emptySet(), favoriteIdsByAccount.getValue("socio-b"))
        assertNotEquals(favoriteIdsByAccount.getValue("socia-a"), favoriteIdsByAccount.getValue("socio-b"))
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
