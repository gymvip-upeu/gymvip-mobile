package com.gymvip.mobile.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.mapper.toDomain
import com.gymvip.mobile.data.remote.api.CatalogApi
import com.gymvip.mobile.data.remote.dto.AdminSupplementDto
import com.gymvip.mobile.domain.model.Product
import com.gymvip.mobile.domain.repository.CatalogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import com.gymvip.mobile.data.remote.dto.ProductDto
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.domain.error.AppError
import kotlinx.datetime.Clock

class CatalogRepositoryImpl(
    private val catalogApi: CatalogApi,
    private val database: GymVipDatabase,
    private val tokenStore: SecureTokenStore? = null
) : CatalogRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private fun snapshotKey() = "catalog_snapshot_v1:" + GymVipHttpClient.baseUrl

    override fun observeProducts(): Flow<List<Product>> {
        if (tokenStore != null) return flow {
            val account = tokenStore.getAccountId()
            val key = snapshotKey()
            if (account == null) { emit(emptyList()); return@flow }
            emitAll(database.gymVipDatabaseQueries.selectPreference(account, key).asFlow().mapToList(Dispatchers.Default).map { values ->
                if (tokenStore.getAccountId() != account || key != snapshotKey()) emptyList()
                else values.firstOrNull()?.let { raw ->
                    runCatching { json.decodeFromString<List<ProductDto>>(raw).map { it.toDomain() } }.getOrDefault(emptyList())
                }.orEmpty()
            })
        }
        return database.gymVipDatabaseQueries
            .selectAllProducts()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { list -> list.map { it.toDomain() } }
    }

    override suspend fun refreshCatalog(): Result<List<Product>> {
        val account = tokenStore?.getAccountId()
        val key = snapshotKey()
        return GymVipHttpClient.safeApiCall {
            if (tokenStore != null && account == null) throw AppError.Unauthorized("Inicia sesión para actualizar el catálogo.")
            val list = catalogApi.getCatalogProducts().getOrThrow()
            if (key != snapshotKey() || tokenStore != null && tokenStore.getAccountId() != account)
                throw AppError.Unauthorized("La cuenta cambió. Vuelve a abrir el catálogo.")
            val now = Clock.System.now().toString()
            val domainList = list.map { it.toDomain() }
            database.gymVipDatabaseQueries.transaction {
                if (account != null) database.gymVipDatabaseQueries.upsertPreference(account, key, json.encodeToString(list))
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

    override suspend fun getThumbnail(path: String): ByteArray = catalogApi.getThumbnail(path)

    override suspend fun getProductById(id: String): Product? {
        if (tokenStore != null) {
            val account = tokenStore.getAccountId() ?: return null
            val raw = database.gymVipDatabaseQueries.selectPreference(account, snapshotKey()).executeAsOneOrNull() ?: return null
            return runCatching { json.decodeFromString<List<ProductDto>>(raw).firstOrNull { it.id == id }?.toDomain() }.getOrNull()
        }
        return database.gymVipDatabaseQueries.selectProductById(id).executeAsOneOrNull()?.toDomain()
    }

    override suspend fun scanSupplement(code: String): Result<AdminSupplementDto> {
        return catalogApi.scanSupplement(code.trim())
    }

    override suspend fun updateSupplementBarcode(id: String, barcode: String): Result<AdminSupplementDto> {
        return catalogApi.updateSupplementBarcode(id, barcode.trim())
    }
}
