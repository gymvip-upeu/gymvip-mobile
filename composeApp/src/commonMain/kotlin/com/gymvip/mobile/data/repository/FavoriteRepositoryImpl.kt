package com.gymvip.mobile.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.mapper.toDomain
import com.gymvip.mobile.data.remote.api.FavoriteApi
import com.gymvip.mobile.data.sync.SyncQueueManager
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.Favorite
import com.gymvip.mobile.domain.model.SyncStatus
import com.gymvip.mobile.domain.repository.CatalogRepository
import com.gymvip.mobile.domain.repository.FavoriteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlin.random.Random

class FavoriteRepositoryImpl(
    private val favoriteApi: FavoriteApi,
    private val catalogRepository: CatalogRepository,
    private val database: GymVipDatabase,
    private val syncQueueManager: SyncQueueManager
) : FavoriteRepository {

    override fun observeFavorites(accountId: String): Flow<List<Favorite>> {
        return database.gymVipDatabaseQueries
            .selectFavoritesByAccountId(accountId)
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { list -> list.map { it.toDomain() } }
    }

    override suspend fun addFavorite(accountId: String, productId: String, personalNote: String): Result<Favorite> {
        val localResult: Result<Favorite> = syncQueueManager.withAccountLock(accountId) {
            // Verificar unicidad de favorito por producto y usuario
            val existing = database.gymVipDatabaseQueries.selectFavoriteByProduct(accountId, productId).executeAsOneOrNull()
            if (existing != null) {
                return@withAccountLock Result.failure(AppError.Conflict("DUPLICATE_FAVORITE", "Este producto ya se encuentra en sus favoritos"))
            }

            val product = catalogRepository.getProductById(productId)
                ?: return@withAccountLock Result.failure(AppError.NotFound("El producto seleccionado no existe en el catálogo"))

            val now = Clock.System.now().toString()
            val tempId = "fav_temp_" + Random.nextBytes(16).joinToString("") {
                (it.toInt() and 0xff).toString(16).padStart(2, '0')
            }

            val favorite = Favorite(
                id = tempId,
                accountId = accountId,
                productId = productId,
                productName = product.name,
                productCategory = product.category,
                productPrice = product.price,
                personalNote = personalNote,
                createdAt = now,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING_CREATE
            )

            database.gymVipDatabaseQueries.transaction {
                database.gymVipDatabaseQueries.insertOrReplaceFavorite(
                    id = favorite.id,
                    accountId = favorite.accountId,
                    productId = favorite.productId,
                    productName = favorite.productName,
                    productCategory = favorite.productCategory.name,
                    productPriceCents = favorite.productPrice.cents,
                    personalNote = favorite.personalNote,
                    createdAt = favorite.createdAt,
                    updatedAt = favorite.updatedAt,
                    syncStatus = favorite.syncStatus.name
                )
                syncQueueManager.enqueueFavoriteCreate(tempId, accountId, productId, personalNote)
            }
            Result.success(favorite)
        }
        val favorite = localResult.getOrElse { return Result.failure(it) }

        // Intento oportunista de sincronización inmediata si hay red
        // Los fallos de red conservan SQLite; la cancelación se propaga al llamador.
        syncQueueManager.processQueue(accountId)

        val updated = database.gymVipDatabaseQueries.selectFavoriteByProduct(accountId, productId).executeAsOneOrNull()
        return Result.success(updated?.toDomain() ?: favorite)
    }

    override suspend fun updateNote(accountId: String, favoriteId: String, newNote: String): Result<Favorite> {
        val localResult: Result<Favorite> = syncQueueManager.withAccountLock(accountId) {
            val existing = database.gymVipDatabaseQueries.selectFavoriteById(favoriteId, accountId).executeAsOneOrNull()
                ?: return@withAccountLock Result.failure(AppError.NotFound("Favorito no encontrado"))
            if (existing.syncStatus == SyncStatus.PENDING_DELETE.name) {
                return@withAccountLock Result.failure(AppError.Conflict("FAVORITE_PENDING_DELETE", "El favorito está pendiente de eliminación"))
            }

            val now = Clock.System.now().toString()
            val currentStatus = try { SyncStatus.valueOf(existing.syncStatus) } catch (_: Exception) { SyncStatus.SYNCED }
            val newStatus = if (currentStatus == SyncStatus.PENDING_CREATE) SyncStatus.PENDING_CREATE else SyncStatus.PENDING_UPDATE

            database.gymVipDatabaseQueries.transaction {
                database.gymVipDatabaseQueries.insertOrReplaceFavorite(
                    id = existing.id,
                    accountId = existing.accountId,
                    productId = existing.productId,
                    productName = existing.productName,
                    productCategory = existing.productCategory,
                    productPriceCents = existing.productPriceCents,
                    personalNote = newNote,
                    createdAt = existing.createdAt,
                    updatedAt = now,
                    syncStatus = newStatus.name
                )
                syncQueueManager.enqueueFavoriteUpdate(favoriteId, accountId, newNote)
            }
            Result.success(existing.toDomain().copy(personalNote = newNote, syncStatus = newStatus))
        }
        val favorite = localResult.getOrElse { return Result.failure(it) }

        syncQueueManager.processQueue(accountId)

        val updated = database.gymVipDatabaseQueries.selectFavoriteById(favoriteId, accountId).executeAsOneOrNull()
        return Result.success(updated?.toDomain() ?: favorite)
    }

    override suspend fun removeFavorite(accountId: String, favoriteId: String): Result<Unit> {
        val localResult: Result<Unit> = syncQueueManager.withAccountLock(accountId) {
            database.gymVipDatabaseQueries.selectFavoriteById(favoriteId, accountId).executeAsOneOrNull()
                ?: return@withAccountLock Result.failure(AppError.NotFound("Favorito no encontrado"))

            database.gymVipDatabaseQueries.transaction {
                database.gymVipDatabaseQueries.markFavoritePendingDelete(
                    updatedAt = Clock.System.now().toString(),
                    id = favoriteId,
                    accountId = accountId
                )
                syncQueueManager.enqueueFavoriteDelete(favoriteId, accountId)
            }
            Result.success(Unit)
        }
        if (localResult.isFailure) return localResult

        syncQueueManager.processQueue(accountId)

        return Result.success(Unit)
    }

    override suspend fun syncPending(accountId: String): Result<Int> {
        return syncQueueManager.processQueue(accountId)
    }

    override suspend fun clearFavorites(accountId: String) {
        syncQueueManager.withAccountLock(accountId) {
            database.gymVipDatabaseQueries.deleteFavoritesByAccountId(accountId)
        }
    }
}
