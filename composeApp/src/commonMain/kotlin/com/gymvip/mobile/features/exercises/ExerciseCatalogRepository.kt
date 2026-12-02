package com.gymvip.mobile.features.exercises

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.features.training.EnterpriseTrainingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CancellationException
import gymvip_mobile.composeapp.generated.resources.Res
import com.gymvip.mobile.util.licensedReferenceMediaBaseUrl

@OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
class ExerciseCatalogRepository(private val database: GymVipDatabase, private val training: EnterpriseTrainingRepository) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var references: List<ExerciseCatalogItem>? = null
    suspend fun loadCatalog(accountId: String, includeReference: Boolean = true): List<ExerciseCatalogItem> {
        require(accountId.isNotBlank()) { "Inicia sesión para consultar los ejercicios." }
        val guides = if (includeReference) references ?: withContext(Dispatchers.Default) {
            json.decodeFromString<List<ExerciseCatalogItem>>(Res.readBytes("files/exercise_reference_catalog.json").decodeToString())
                .map { licensedReferenceMedia(it, licensedReferenceMediaBaseUrl) }.also { references = it }
        } else emptyList()
        val published = training.fetchExercises(accountId).fold(onSuccess = { it }, onFailure = {
            if (it is CancellationException) throw it
            if (!includeReference) throw it
            emptyList()
        }).map { row ->
            ExerciseCatalogItem(
                id = row.id, nameEs = row.name, nameEn = "", category = row.muscleGroup,
                bodyPart = row.muscleGroup, target = row.muscleGroup, equipment = row.equipment,
                muscleGroup = row.muscleGroup, steps = row.technique.lines().filter(String::isNotBlank),
                imagePath = row.imageUrl.orEmpty(), gifPath = row.videoUrl.orEmpty(),
                warningText = row.warnings.orEmpty()
            )
        }
        return published + guides
    }

    suspend fun favorites(accountId: String): Set<String> = withContext(Dispatchers.Default) {
        require(accountId.isNotBlank()) { "Inicia sesión para consultar tus ejercicios guardados." }
        val raw = database.gymVipDatabaseQueries
            .selectPreference(accountId, FAVORITES_KEY)
            .executeAsOneOrNull()
        decodeFavoriteIds(raw)
    }

    suspend fun toggleFavorite(accountId: String, exerciseId: String): Set<String> = withContext(Dispatchers.Default) {
        require(accountId.isNotBlank()) { "Inicia sesión para guardar tus ejercicios." }
        require(exerciseId.isNotBlank()) { "Selecciona un ejercicio válido." }
        database.transactionWithResult {
            val raw = database.gymVipDatabaseQueries
                .selectPreference(accountId, FAVORITES_KEY)
                .executeAsOneOrNull()
            toggleFavoriteId(decodeFavoriteIds(raw), exerciseId).also { updated ->
                database.gymVipDatabaseQueries.upsertPreference(
                    accountId,
                    FAVORITES_KEY,
                    json.encodeToString(updated.sorted())
                )
            }
        }
    }

    private fun decodeFavoriteIds(raw: String?): Set<String> = raw
        ?.takeIf(String::isNotBlank)
        ?.let { runCatching { json.decodeFromString<List<String>>(it).toSet() }.getOrDefault(emptySet()) }
        ?: emptySet()

    private companion object {
        const val FAVORITES_KEY = "exercise_favorites_v1_json"
    }
}
