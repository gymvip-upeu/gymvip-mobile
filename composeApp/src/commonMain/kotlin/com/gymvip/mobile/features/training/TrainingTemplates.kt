package com.gymvip.mobile.features.training

import gymvip_mobile.composeapp.generated.resources.Res
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.ExperimentalResourceApi

@Serializable
data class TrainingTemplate(val id: String, val title: String, val description: String, val level: String, val frequency: String, val days: List<TemplateDay>)
@Serializable
data class TemplateDay(val title: String, val items: List<TemplateExercise>)
@Serializable
data class TemplateExercise(val name: String, val catalogId: String?, val sets: Int, val reps: String, val rest: Int, val target: String, val equipment: String)

object TrainingTemplates {
    private var cached: List<TrainingTemplate>? = null
    @OptIn(ExperimentalResourceApi::class)
    suspend fun load(): List<TrainingTemplate> = cached ?: Json.decodeFromString<List<TrainingTemplate>>(
        Res.readBytes("files/training_templates.json").decodeToString()).also { cached = it }

    fun routine(template: TrainingTemplate, dayIndex: Int): WorkoutRoutineDto {
        val day = template.days[dayIndex]
        return WorkoutRoutineDto(id = "template:${template.id}:$dayIndex", title = "${template.title} · ${day.title}",
            goal = template.description, level = template.level, durationMinutes = 0,
            notes = "Plantilla de referencia. Ajusta carga y técnica con tu entrenador; dedica 5–10 minutos a calentar y respeta la recuperación.",
            items = day.items.mapIndexed { index, item -> WorkoutRoutineItemDto(
                id = "${template.id}:$dayIndex:$index", exerciseId = "catalog:${item.catalogId.orEmpty()}",
                exerciseName = item.name, muscleGroup = item.target, equipment = item.equipment, sortOrder = index + 1,
                setsCount = item.sets, repsTarget = item.reps, restSeconds = item.rest,
                trainerNotes = if (item.catalogId == null) "Consulta la técnica con tu entrenador; sin imagen equivalente exacta en la biblioteca." else null) })
    }
    suspend fun routines(): List<WorkoutRoutineDto> = load().flatMap { template -> template.days.indices.map { routine(template, it) } }
}
