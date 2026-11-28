package com.gymvip.mobile.features.exercises

import com.gymvip.mobile.data.local.GymVipDatabase
import gymvip_mobile.composeapp.generated.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.ExperimentalResourceApi

class ExerciseCatalogRepository(private val database: GymVipDatabase) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var cachedCatalog: List<ExerciseCatalogItem>? = null

    @OptIn(ExperimentalResourceApi::class)
    suspend fun loadCatalog(): List<ExerciseCatalogItem> = withContext(Dispatchers.Default) {
        cachedCatalog ?: json.decodeFromString<List<ExerciseCatalogItem>>(
            Res.readBytes("files/exercise_catalog.json").decodeToString()
        ).also { cachedCatalog = it }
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
