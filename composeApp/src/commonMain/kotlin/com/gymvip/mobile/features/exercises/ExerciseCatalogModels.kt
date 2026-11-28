package com.gymvip.mobile.features.exercises

import kotlinx.serialization.Serializable

@Serializable
data class ExerciseCatalogItem(
    val id: String,
    val nameEs: String,
    val nameEn: String,
    val category: String,
    val bodyPart: String,
    val target: String,
    val equipment: String,
    val muscleGroup: String,
    val secondaryMuscles: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    val imagePath: String,
    val gifPath: String,
    val attribution: String = "© Gym visual — https://gymvisual.com/"
)

data class ExerciseCatalogFilters(
    val query: String = "",
    val muscle: String? = null,
    val equipment: String? = null
)
