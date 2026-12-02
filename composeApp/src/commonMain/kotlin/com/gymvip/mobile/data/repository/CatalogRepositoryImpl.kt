package com.gymvip.mobile.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.OrderCheckoutScope
import com.gymvip.mobile.data.mapper.toDomain
import com.gymvip.mobile.data.remote.api.CatalogApi
import com.gymvip.mobile.data.remote.dto.AdminSupplementDto
import com.gymvip.mobile.domain.model.Product
import com.gymvip.mobile.domain.repository.CatalogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.datetime.Clock

class CatalogRepositoryImpl(
    private val catalogApi: CatalogApi,
    private val database: GymVipDatabase,
    private val tokenStore: SecureTokenStore? = null
) : CatalogRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private suspend fun scope(): OrderCheckoutScope? = tokenStore?.getAccountId()?.takeIf { it.isNotBlank() }
        ?.let { OrderCheckoutScope.fromBackend(it, GymVipHttpClient.baseUrl) }

    private suspend fun checkScope(expected: OrderCheckoutScope?) {
        if (expected != scope()) throw CancellationException("Catalog account or backend changed")
    }

    private fun cached(scope: OrderCheckoutScope): List<Product> = database.gymVipDatabaseQueries
        .selectScopedCatalog(scope.accountId, scope.backendOrigin).executeAsOneOrNull()
        ?.let { json.decodeFromString<List<Product>>(it) } ?: emptyList()

    override suspend fun cachedProducts(): List<Product> = scope()?.let(::cached).orEmpty()

    override fun observeProducts(): Flow<List<Product>> {
        if (tokenStore != null) return flow {
            val scope = scope()
            if (scope == null) emit(emptyList()) else emitAll(database.gymVipDatabaseQueries
                .selectScopedCatalog(scope.accountId, scope.backendOrigin).asFlow()
                .map { query -> query.executeAsOneOrNull()?.let { json.decodeFromString<List<Product>>(it) }.orEmpty() })
        }
        return database.gymVipDatabaseQueries
            .selectAllProducts()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { list -> list.map { it.toDomain() } }
    }

    override suspend fun refreshCatalog(): Result<List<Product>> {
        val scope = scope()
        if (com.gymvip.mobile.data.sync.NetworkConnectionState.online.value == false) {
            return Result.failure(AppError.Network("Sin conexión. Puedes usar el catálogo guardado de esta cuenta."))
        }
        val result = catalogApi.getCatalogProducts()
        checkScope(scope)
        return result.map { list ->
            val now = Clock.System.now().toString()
            val domainList = list.map { it.toDomain() }
            database.gymVipDatabaseQueries.transaction {
                if (scope != null) database.gymVipDatabaseQueries.saveScopedCatalog(
                    scope.accountId, scope.backendOrigin, json.encodeToString(domainList))
                database.gymVipDatabaseQueries.clearProducts()
                domainList.forEach { item ->
                    database.gymVipDatabaseQueries.insertOrReplaceProduct(
                        id = item.id,
                        name = item.name,
                        description = item.description,
                        category = item.category.name,
                        priceCents = item.price.cents,
                        isPromotion = if (item.isPromotion) 1L else 0L,
                        promotionDiscountPercent = item.promotionDiscountPercent?.toLong(),
                        imageUrl = item.imageUrl,
                        lastSyncedAt = now
                    )
                }
            }
            domainList
        }
    }

    override suspend fun getThumbnail(path: String): ByteArray {
        val scope = scope()
        if (com.gymvip.mobile.data.sync.NetworkConnectionState.online.value == false) {
            if (scope != null) database.gymVipDatabaseQueries.selectScopedThumbnail(scope.accountId, scope.backendOrigin, path)
                .executeAsOneOrNull()?.let { return it }
            throw AppError.Network("Imagen no disponible sin conexión.")
        }
        try {
            val bytes = catalogApi.getThumbnail(path)
            checkScope(scope)
            if (scope != null && bytes.size <= 512 * 1024) database.transaction {
                database.gymVipDatabaseQueries.saveScopedThumbnail(scope.accountId, scope.backendOrigin, path, bytes)
                database.gymVipDatabaseQueries.trimScopedThumbnails(scope.accountId, scope.backendOrigin, scope.accountId, scope.backendOrigin)
            }
            return bytes
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            checkScope(scope)
            if (scope != null && (error is AppError.Network || error is AppError.Server)) {
                database.gymVipDatabaseQueries.selectScopedThumbnail(scope.accountId, scope.backendOrigin, path)
                    .executeAsOneOrNull()?.let { return it }
            }
            throw error
        }
    }

    override suspend fun getProductById(id: String): Product? {
        if (tokenStore != null) return cachedProducts().firstOrNull { it.id == id }
        return database.gymVipDatabaseQueries.selectProductById(id).executeAsOneOrNull()?.toDomain()
    }

    override suspend fun scanSupplement(code: String): Result<AdminSupplementDto> {
        return catalogApi.scanSupplement(code.trim())
    }

    override suspend fun updateSupplementBarcode(id: String, barcode: String): Result<AdminSupplementDto> {
        return catalogApi.updateSupplementBarcode(id, barcode.trim())
    }
}
