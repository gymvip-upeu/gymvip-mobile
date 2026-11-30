package com.gymvip.mobile.data.sync

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.remote.api.FavoriteApi
import com.gymvip.mobile.data.remote.dto.FavoriteRequestDto
import com.gymvip.mobile.data.remote.dto.FavoriteUpdateNoteDto
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.SyncAction
import com.gymvip.mobile.domain.model.SyncStatus
import kotlinx.datetime.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class SyncQueueManager(
    private val database: GymVipDatabase,
    private val favoriteApi: FavoriteApi
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lockRegistry = Mutex()
    private val accountLocks = mutableMapOf<String, Mutex>()

    /** Compartido por reconciliación y escrituras locales; no suspender dentro de SQLite. */
    internal suspend fun <T> withAccountLock(accountId: String, block: suspend () -> T): T {
        val lock = lockRegistry.withLock { accountLocks.getOrPut(accountId) { Mutex() } }
        return lock.withLock { block() }
    }

    private fun operationId(accountId: String, action: SyncAction, entityId: String) =
        "op_${accountId.length}:$accountId:${action.name}:$entityId"

    internal fun enqueueFavoriteCreate(
        tempId: String,
        accountId: String,
        productId: String,
        note: String
    ) {
        val now = Clock.System.now().toString()
        val payload = buildJsonObject {
            put("productId", productId)
            put("personalNote", note)
        }.toString()
        database.gymVipDatabaseQueries.transaction {
            val existing = database.gymVipDatabaseQueries.selectPendingOperations(accountId).executeAsList()
                .find { it.entityType == "FAVORITE" && it.entityId == tempId && it.operation == SyncAction.CREATE.name }
            existing?.let { database.gymVipDatabaseQueries.deleteSyncOperation(it.id) }
            database.gymVipDatabaseQueries.insertSyncOperation(
                id = existing?.id ?: operationId(accountId, SyncAction.CREATE, tempId),
                accountId = accountId,
                entityType = "FAVORITE",
                entityId = tempId,
                operation = SyncAction.CREATE.name,
                payloadJson = payload,
                baseVersion = 1,
                attempts = 0,
                createdAt = existing?.createdAt ?: now,
                lastError = null
            )
        }
    }

    internal fun enqueueFavoriteUpdate(
        favoriteId: String,
        accountId: String,
        newNote: String
    ) {
        val now = Clock.System.now().toString()

        database.gymVipDatabaseQueries.transaction {
            // Optimización: si ya existe una operación CREATE pendiente para esta entidad, actualizamos el payload de ese CREATE directamente
            val pendingOps = database.gymVipDatabaseQueries.selectPendingOperations(accountId).executeAsList()
            val existingCreate = pendingOps.find { it.entityType == "FAVORITE" && it.entityId == favoriteId && it.operation == SyncAction.CREATE.name }

            if (existingCreate != null) {
                val parsed = json.parseToJsonElement(existingCreate.payloadJson).jsonObject
                val productId = parsed["productId"]?.jsonPrimitive?.content ?: ""
                val updatedPayload = buildJsonObject {
                    put("productId", productId)
                    put("personalNote", newNote)
                }.toString()
                database.gymVipDatabaseQueries.deleteSyncOperation(existingCreate.id)
                database.gymVipDatabaseQueries.insertSyncOperation(
                    id = existingCreate.id,
                    accountId = accountId,
                    entityType = "FAVORITE",
                    entityId = favoriteId,
                    operation = SyncAction.CREATE.name,
                    payloadJson = updatedPayload,
                    baseVersion = existingCreate.baseVersion,
                    attempts = existingCreate.attempts,
                    createdAt = existingCreate.createdAt,
                    lastError = null
                )
            } else {
                val existingUpdate = pendingOps.find { it.entityType == "FAVORITE" && it.entityId == favoriteId && it.operation == SyncAction.UPDATE.name }
                existingUpdate?.let { database.gymVipDatabaseQueries.deleteSyncOperation(it.id) }
                val payload = buildJsonObject { put("personalNote", newNote) }.toString()
                database.gymVipDatabaseQueries.insertSyncOperation(
                    id = existingUpdate?.id ?: operationId(accountId, SyncAction.UPDATE, favoriteId),
                    accountId = accountId,
                    entityType = "FAVORITE",
                    entityId = favoriteId,
                    operation = SyncAction.UPDATE.name,
                    payloadJson = payload,
                    baseVersion = 1,
                    attempts = 0,
                    createdAt = existingUpdate?.createdAt ?: now,
                    lastError = null
                )
            }
        }
    }

    internal fun enqueueFavoriteDelete(
        favoriteId: String,
        accountId: String
    ) {
        val now = Clock.System.now().toString()

        database.gymVipDatabaseQueries.transaction {
            // Optimización: si el ítem estaba solo en PENDING_CREATE local y aún no subió al servidor,
            // cancelamos ambas operaciones y borramos físicamente de SQLite sin llamada HTTP
            val pendingOps = database.gymVipDatabaseQueries.selectPendingOperations(accountId).executeAsList()
            val entityOps = pendingOps.filter { it.entityType == "FAVORITE" && it.entityId == favoriteId }
            val existingCreate = entityOps.find { it.operation == SyncAction.CREATE.name }
            // DELETE sustituye UPDATE y DELETE anteriores de la misma entidad.
            entityOps.forEach { database.gymVipDatabaseQueries.deleteSyncOperation(it.id) }

            if (existingCreate != null) {
                database.gymVipDatabaseQueries.deleteFavoritePhysical(favoriteId, accountId)
            } else {
                database.gymVipDatabaseQueries.insertSyncOperation(
                    id = operationId(accountId, SyncAction.DELETE, favoriteId),
                    accountId = accountId,
                    entityType = "FAVORITE",
                    entityId = favoriteId,
                    operation = SyncAction.DELETE.name,
                    payloadJson = "{}",
                    baseVersion = 1,
                    attempts = 0,
                    createdAt = now,
                    lastError = null
                )
            }
        }
    }

    suspend fun processQueue(accountId: String): Result<Int> = try {
        withAccountLock(accountId) {
            var processedCount = 0
            var firstFailure: Exception? = null
            val failedEntities = mutableSetOf<Pair<String, String>>()
            val operations = database.gymVipDatabaseQueries.selectPendingOperations(accountId).executeAsList()

            for (op in operations) {
                currentCoroutineContext().ensureActive()
                val entity = op.entityType to op.entityId
                // Conservar orden entre operaciones dependientes; otras entidades sí avanzan.
                if (entity in failedEntities) continue
                try {
                    if (op.entityType != "FAVORITE") throw AppError.Sync("Tipo de operación local no reconocido")
                    val action = try { SyncAction.valueOf(op.operation) }
                    catch (_: IllegalArgumentException) { throw AppError.Sync("Acción local no reconocida") }
                    when (action) {
                        SyncAction.CREATE -> {
                            val parsed = json.parseToJsonElement(op.payloadJson).jsonObject
                            val productId = parsed["productId"]?.jsonPrimitive?.content ?: ""
                            val note = parsed["personalNote"]?.jsonPrimitive?.content ?: ""

                            val local = database.gymVipDatabaseQueries.selectFavoriteById(op.entityId, accountId)
                                .executeAsOneOrNull() ?: error("Favorito local no encontrado")
                            val response = favoriteApi.addFavorite(FavoriteRequestDto(
                                productId = productId,
                                personalNote = note,
                                productTitle = local.productName,
                                productCategory = local.productCategory,
                                notes = note
                            ), accountId = accountId).getOrThrow()

                            // Reconciliación: actualizar ID local si el servidor generó uno nuevo
                            database.gymVipDatabaseQueries.transaction {
                                if (op.entityId != response.id) {
                                    database.gymVipDatabaseQueries.deleteFavoritePhysical(op.entityId, accountId)
                                }
                                database.gymVipDatabaseQueries.insertOrReplaceFavorite(
                                    id = response.id,
                                    accountId = accountId,
                                    productId = response.productId,
                                    productName = response.productName,
                                    productCategory = response.productCategory,
                                    productPriceCents = (response.pricePen * 100.0).toLong(),
                                    personalNote = response.personalNote,
                                    createdAt = response.createdAt,
                                    updatedAt = response.updatedAt,
                                    syncStatus = SyncStatus.SYNCED.name
                                )
                                database.gymVipDatabaseQueries.deleteSyncOperation(op.id)
                            }
                            processedCount++
                        }

                        SyncAction.UPDATE -> {
                            val parsed = json.parseToJsonElement(op.payloadJson).jsonObject
                            val note = parsed["personalNote"]?.jsonPrimitive?.content ?: ""

                            val response = favoriteApi.updateNote(op.entityId, FavoriteUpdateNoteDto(note), accountId).getOrThrow()

                            database.gymVipDatabaseQueries.transaction {
                                database.gymVipDatabaseQueries.insertOrReplaceFavorite(
                                    id = response.id,
                                    accountId = accountId,
                                    productId = response.productId,
                                    productName = response.productName,
                                    productCategory = response.productCategory,
                                    productPriceCents = (response.pricePen * 100.0).toLong(),
                                    personalNote = response.personalNote,
                                    createdAt = response.createdAt,
                                    updatedAt = response.updatedAt,
                                    syncStatus = SyncStatus.SYNCED.name
                                )
                                database.gymVipDatabaseQueries.deleteSyncOperation(op.id)
                            }
                            processedCount++
                        }

                        SyncAction.DELETE -> {
                            favoriteApi.deleteFavorite(op.entityId, accountId).getOrThrow()
                            database.gymVipDatabaseQueries.transaction {
                                database.gymVipDatabaseQueries.deleteFavoritePhysical(op.entityId, accountId)
                                database.gymVipDatabaseQueries.deleteSyncOperation(op.id)
                            }
                            processedCount++
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    if (e is AppError.Unauthorized) {
                        // Detener procesamiento si la sesión expiró para no reintentar en bucle
                        throw e
                    } else {
                        val nextAttempt = op.attempts + 1
                        database.gymVipDatabaseQueries.updateSyncOperationAttempt(
                            attempts = nextAttempt,
                            lastError = if (e is AppError) e.message else "No se pudo procesar la operación local",
                            id = op.id
                        )
                        // Sin backoff ni cuarentena inventados: queda pendiente para un nuevo intento explícito.
                        failedEntities += entity
                        if (firstFailure == null) firstFailure = e
                    }
                }
            }
            firstFailure?.let { Result.failure(it) } ?: Result.success(processedCount)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
