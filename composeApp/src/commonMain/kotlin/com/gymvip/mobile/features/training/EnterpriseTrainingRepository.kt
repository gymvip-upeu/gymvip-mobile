package com.gymvip.mobile.features.training

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.repository.ConfigRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Repositorio feature-first offline-first para Sedes, Rutinas, Ejercicios,
 * Registro de Sesiones Offline con cola idempotente y Reservas de Clases.
 */
class EnterpriseTrainingRepository(
    private val api: EnterpriseTrainingApi,
    private val database: GymVipDatabase,
    private val configRepository: ConfigRepository,
    private val tokenStore: SecureTokenStore? = null
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val workoutSyncMutex = Mutex()

    private fun readPref(scope: String, key: String): String? =
        database.gymVipDatabaseQueries.selectPreference(scope, key).executeAsOneOrNull()

    private fun writePref(scope: String, key: String, value: String) {
        database.gymVipDatabaseQueries.upsertPreference(scope, key, value)
    }

    internal fun readActiveWorkout(accountId: String): ActiveWorkoutDraft? =
        readPref(accountId, "active_workout_json")?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString<ActiveWorkoutDraft>(it) }.getOrNull()
        }

    internal fun persistActiveWorkout(accountId: String, draft: ActiveWorkoutDraft?) {
        writePref(accountId, "active_workout_json", draft?.let { json.encodeToString(it) }.orEmpty())
    }

    /** Cuenta-scoped local preference used only to prefill the next session's weight controls. */
    fun lastWeightKg(accountId: String, exerciseId: String?, exerciseName: String): Double? {
        val key = lastWeightPreferenceKey(exerciseId, exerciseName)
        return readPref(accountId, key)?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    }

    fun rememberLastWorkoutWeights(accountId: String, sets: List<WorkoutSetPayload>): List<WorkoutSetPayload> {
        val newRecords = mutableListOf<WorkoutSetPayload>()
        sets.groupBy { lastWeightPreferenceKey(it.exerciseId, it.exerciseName) }.forEach { (key, rows) ->
            val latest = rows.lastOrNull()
            latest?.weightKg?.takeIf { it.isFinite() && it >= 0.0 }?.let { weight ->
                writePref(accountId, key, weight.toString())
            }
            rows.maxByOrNull { it.weightKg }?.takeIf { it.weightKg.isFinite() && it.weightKg >= 0.0 }?.let { bestSet ->
                val bestKey = "${key}_best"
                val previousBest = readPref(accountId, bestKey)?.toDoubleOrNull() ?: -1.0
                if (bestSet.weightKg > previousBest) {
                    writePref(accountId, bestKey, bestSet.weightKg.toString())
                    newRecords.add(bestSet)
                }
            }
        }
        return newRecords
    }

    private fun lastWeightPreferenceKey(exerciseId: String?, exerciseName: String): String {
        val stableId = exerciseId?.takeIf(String::isNotBlank) ?: exerciseName
        val safeId = stableId.lowercase().map { if (it.isLetterOrDigit()) it else '_' }.joinToString("").take(64)
        return "workout_last_weight_$safeId"
    }

    internal fun hasQueuedWorkout(accountId: String, syncId: String): Boolean =
        (loadPendingWorkouts(accountId, api.snapshotOrigin) + loadLegacyPendingWorkouts(accountId))
            .any { it.clientSyncId == syncId }

    suspend fun fetchGyms(query: String? = null, district: String? = null, scopeId: String = "__public__"): Result<List<PublishedGymDto>> {
        val remote = api.listPublishedGyms(query, district)
        return remote.onSuccess { list ->
            runCatching { writePref(scopeId, "cache_gyms_json", json.encodeToString(list)) }
        }.recoverCatching { err ->
            val cached = readPref(scopeId, "cache_gyms_json")
            if (!cached.isNullOrBlank()) json.decodeFromString<List<PublishedGymDto>>(cached)
            else throw err
        }
    }

    suspend fun selectPreferredBranch(accountId: String, branch: PublishedBranchDto): Result<Unit> =
        GymVipHttpClient.safeApiCall {
            if (accountId.isBlank() || branch.id.isBlank() || branch.name.isBlank()) {
                throw AppError.Validation("Selecciona una sede válida desde el directorio.")
            }
            val saved = api.updatePreferredBranch(accountId, branch.id).getOrThrow()
            if (saved.preferredBranchId != branch.id) {
                throw AppError.Server(502, "El servidor no confirmó la sede preferida.")
            }
            if (!configRepository.setPreferredBranch(branch.id, branch.name, expectedAccountId = accountId)) {
                throw AppError.Unauthorized("La cuenta cambió. Vuelve a abrir el directorio.")
            }
        }

    suspend fun toggleFavoriteGym(accountId: String, gymId: String): Set<String> {
        val current = getFavoriteGymIds(accountId).toMutableSet()
        if (!current.add(gymId)) current.remove(gymId)
        writePref(accountId, "favorite_gym_ids_json", json.encodeToString(current.toList()))
        return current
    }

    fun getFavoriteGymIds(accountId: String): Set<String> {
        val raw = readPref(accountId, "favorite_gym_ids_json") ?: return emptySet()
        return runCatching { json.decodeFromString<List<String>>(raw).toSet() }.getOrDefault(emptySet())
    }

    suspend fun fetchExercises(scopeId: String, muscleGroup: String? = null): Result<List<ExerciseDto>> =
        readTrainingSnapshot<List<ExerciseDto>>(scopeId, "exercises") { session ->
            // Keep a complete authorized snapshot; a filtered request must not replace it.
            api.listExercises(null, session)
        }.map { all ->
            if (muscleGroup.isNullOrBlank()) all else all.filter { it.muscleGroup.contains(muscleGroup, ignoreCase = true) }
        }

    suspend fun fetchRoutines(scopeId: String): Result<List<WorkoutRoutineDto>> =
        readTrainingSnapshot(scopeId, "routines") { session -> api.listRoutines(session) }

    private suspend inline fun <reified T> readTrainingSnapshot(
        accountId: String,
        resource: String,
        crossinline fetch: suspend (TrainingReadSession?) -> Result<T>
    ): Result<T> = GymVipHttpClient.safeApiCall {
        if (accountId.isBlank()) throw AppError.Unauthorized("Inicia sesión para consultar tu entrenamiento.")
        val origin = api.snapshotOrigin
        val key = trainingSnapshotKey(resource, origin)
        val session = tokenStore?.let { store ->
            val token = store.getAccessToken()
            if (token.isNullOrBlank() || store.getAccountId() != accountId) {
                throw AppError.Unauthorized("La cuenta cambió. Vuelve a abrir tu entrenamiento.")
            }
            TrainingReadSession(accountId, token)
        }
        val remote = fetch(session)
        // Check before reading, writing or invalidating SQLite: late responses belong to the old session.
        if (origin != api.snapshotOrigin || session != null && !isCurrentSession(session)) {
            throw AppError.Unauthorized("La cuenta cambió. Vuelve a abrir tu entrenamiento.")
        }
        val error = remote.exceptionOrNull()
        if (error is AppError.Unauthorized || error is AppError.Forbidden) {
            database.gymVipDatabaseQueries.deletePreference(accountId, key)
            throw error
        }
        if (error != null) {
            if (error !is AppError.Network && error !is AppError.Server) throw error
            val cached = readPref(accountId, key)?.takeIf(String::isNotBlank) ?: throw error
            json.decodeFromString<T>(cached)
        } else {
            remote.getOrThrow().also { value -> runCatching { writePref(accountId, key, json.encodeToString(value)) } }
        }
    }

    private suspend fun isCurrentSession(session: TrainingReadSession): Boolean =
        tokenStore?.let { store ->
            store.getAccountId() == session.accountId && store.getAccessToken() == session.accessToken &&
                store.getAccountId() == session.accountId
        } ?: false

    /**
     * Guarda localmente en SQLite primero y sincroniza con el backend usando clientSyncId idempotente.
     * Si no hay conexión, deja la sesión en cola local para sincronización posterior sin pérdida de datos.
     */
    suspend fun saveAndSyncWorkoutSession(accountId: String, payload: WorkoutSessionPayload): Pair<Boolean, String> {
        val session = captureSyncSession(accountId)
            ?: return false to "La cuenta cambió. Vuelve a abrir tu entrenamiento."
        // A legacy queue has no trustworthy API origin. Never relabel or replay it automatically.
        if (loadLegacyPendingWorkouts(accountId).any { it.clientSyncId == payload.clientSyncId }) {
            return false to "El entrenamiento sigue guardado en este dispositivo y requiere recuperar su origen con soporte."
        }
        val pending = loadPendingWorkouts(accountId, session.origin).toMutableList()
        if (pending.none { it.clientSyncId == payload.clientSyncId }) {
            pending.add(payload)
            writePref(accountId, pendingWorkoutKey(session.origin), json.encodeToString(pending))
        }

        val localHistory = loadLocalSessions(accountId).toMutableList()
        if (localHistory.none { it.id == payload.clientSyncId }) {
            val vol = payload.sets.sumOf { it.reps * it.weightKg }
            localHistory.add(
                0,
                WorkoutSessionSummaryDto(
                    id = payload.clientSyncId,
                    routineTitle = payload.routineTitle,
                    durationSeconds = payload.durationSeconds,
                    totalVolumeKg = vol,
                    completedAt = payload.completedAt
                )
            )
            writePref(accountId, "local_workout_sessions_json", json.encodeToString(localHistory))
        }

        syncPendingWorkouts(session)
        return if (isCurrentSyncSession(session) && loadPendingWorkouts(accountId, session.origin).none { it.clientSyncId == payload.clientSyncId }) {
            true to "Entrenamiento registrado y sincronizado con el servidor."
        } else {
            false to "Entrenamiento guardado localmente en el dispositivo. Se sincronizará automáticamente al recuperar conexión."
        }
    }

    suspend fun syncPendingWorkouts(accountId: String): Int {
        val session = captureSyncSession(accountId) ?: return 0
        return syncPendingWorkouts(session)
    }

    private suspend fun syncPendingWorkouts(session: TrainingSyncSession): Int = workoutSyncMutex.withLock {
        if (!isCurrentSyncSession(session)) return@withLock 0
        val pending = loadPendingWorkouts(session.accountId, session.origin)
        var synced = 0
        for (item in pending) {
            if (!isCurrentSyncSession(session)) break
            val res = api.recordSession(item, session)
            // The server may have accepted this ID, but a replaced session cannot acknowledge it locally.
            // Retrying the same clientSyncId reconciles that uncertainty without creating another workout.
            if (!isCurrentSyncSession(session)) break
            if (res.isSuccess) {
                val remaining = loadPendingWorkouts(session.accountId, session.origin)
                    .filterNot { it.clientSyncId == item.clientSyncId }
                writePref(session.accountId, pendingWorkoutKey(session.origin), json.encodeToString(remaining))
                synced++
            }
        }
        synced
    }

    private suspend fun captureSyncSession(accountId: String): TrainingSyncSession? {
        if (accountId.isBlank()) return null
        val store = tokenStore ?: return null
        val origin = api.snapshotOrigin
        val token = store.getAccessToken()?.takeIf(String::isNotBlank) ?: return null
        return TrainingSyncSession(accountId, token, origin).takeIf { isCurrentSyncSession(it) }
    }

    private suspend fun isCurrentSyncSession(session: TrainingSyncSession): Boolean =
        tokenStore?.let { store ->
            session.origin == api.snapshotOrigin && session.origin == GymVipHttpClient.baseUrl &&
                store.getAccountId() == session.accountId && store.getAccessToken() == session.accessToken &&
                store.getAccountId() == session.accountId &&
                session.origin == api.snapshotOrigin && session.origin == GymVipHttpClient.baseUrl
        } ?: false

    suspend fun fetchProgress(accountId: String): WorkoutProgressDto {
        val session = captureSyncSession(accountId)
            ?: throw AppError.Unauthorized("La cuenta cambió. Vuelve a abrir tu entrenamiento.")
        syncPendingWorkouts(session)
        if (!isCurrentSyncSession(session)) {
            throw AppError.Unauthorized("La cuenta cambió. Vuelve a abrir tu entrenamiento.")
        }
        val result = api.getProgress(session)
        if (!isCurrentSyncSession(session)) {
            throw AppError.Unauthorized("La cuenta cambió. Vuelve a abrir tu entrenamiento.")
        }
        val remote = result.getOrNull()
        val local = loadLocalSessions(accountId)
        return if (remote != null) {
            val merged = (remote.recentSessions + local.filter { l -> remote.recentSessions.none { it.completedAt == l.completedAt && it.routineTitle == l.routineTitle } })
            remote.copy(
                totalSessions = maxOf(remote.totalSessions, merged.size),
                recentSessions = merged.take(30)
            )
        } else {
            WorkoutProgressDto(
                totalSessions = local.size,
                totalVolumeKg = local.sumOf { it.totalVolumeKg },
                recentSessions = local,
                personalRecords = emptyList()
            )
        }
    }

    private val reservationMutex = Mutex()
    private val classUuid = Regex("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}")
    private fun reservationKey(session: TrainingSyncSession) = "${session.origin}:${session.accountId}"
    private suspend fun classSession(expectedKey: String? = null): TrainingSyncSession? {
        val account = tokenStore?.getAccountId() ?: return null
        return captureSyncSession(account)?.takeIf { expectedKey == null || reservationKey(it) == expectedKey }
    }
    suspend fun classSessionKey(): String? = classSession()?.let(::reservationKey)

    suspend fun listClasses(expectedSessionKey: String? = null): Result<List<GymClassDto>> {
        val session = classSession(expectedSessionKey) ?: return Result.failure(AppError.Unauthorized("La cuenta cambió. Vuelve a abrir las clases."))
        val result = api.listClasses(session)
        if (!isCurrentSyncSession(session)) return Result.failure(AppError.Unauthorized("La cuenta cambió. Vuelve a abrir las clases."))
        return result.mapCatching { items ->
            require(items.map { it.id }.distinct().size == items.size && items.all {
                classUuid.matches(it.id) && it.capacity > 0 && it.reservedCount in 0..it.capacity &&
                    (it.waitingCount == null || it.waitingCount >= 0) &&
                    (!it.reservedByMe || it.myReservationStatus in setOf("RESERVADA", "LISTA_ESPERA"))
            }) { "No pudimos interpretar la lista de clases." }
            items
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    suspend fun reserveClass(classId: String, requestId: String = Uuid.random().toString(), expectedSessionKey: String? = null) = reservationMutex.withLock {
        val session = classSession(expectedSessionKey) ?: return@withLock Result.failure(AppError.Unauthorized("La cuenta cambió. Vuelve a abrir las clases."))
        if (!classUuid.matches(classId) || !classUuid.matches(requestId)) return@withLock Result.failure(IllegalArgumentException("Actualiza y selecciona una clase."))
        val result = api.reserveClass(classId, requestId, session)
        if (!isCurrentSyncSession(session)) return@withLock Result.failure(AppError.Unauthorized("La cuenta cambió. Vuelve a abrir las clases."))
        result.mapCatching { value ->
            val status = (value["status"] as? JsonPrimitive)?.contentOrNull
            require((value["classId"] as? JsonPrimitive)?.contentOrNull == classId &&
                (value["reservationId"] as? JsonPrimitive)?.contentOrNull?.let(classUuid::matches) == true &&
                status in setOf("RESERVADA", "LISTA_ESPERA", "CANCELADA") &&
                (status != "LISTA_ESPERA" || ((value["waitlistPosition"] as? JsonPrimitive)?.intOrNull ?: 0) > 0)) {
                "No pudimos confirmar la reserva. Actualiza antes de repetirla."
            }
            value
        }
    }

    suspend fun cancelClass(classId: String, reservationId: String? = null, expectedSessionKey: String? = null) = reservationMutex.withLock {
        val session = classSession(expectedSessionKey) ?: return@withLock Result.failure(AppError.Unauthorized("La cuenta cambió. Vuelve a abrir las clases."))
        if (!classUuid.matches(classId) || reservationId == null || !classUuid.matches(reservationId)) {
            return@withLock Result.failure(IllegalArgumentException("Actualiza las clases para identificar la reserva que deseas cancelar."))
        }
        val result = api.cancelClassReservation(classId, reservationId, session)
        if (!isCurrentSyncSession(session)) return@withLock Result.failure(AppError.Unauthorized("La cuenta cambió. Vuelve a abrir las clases."))
        result.mapCatching { value ->
            require((value["classId"] as? JsonPrimitive)?.contentOrNull == classId &&
                (value["cancelled"] as? JsonPrimitive)?.booleanOrNull == true) {
                "No pudimos confirmar la cancelación. Actualiza antes de repetirla."
            }
            value
        }
    }

    suspend fun syncShowGuidesToServer(showGuides: Boolean) {
        runCatching {
            api.updatePreferences(
                UserPreferencesDto(
                    showGuides = showGuides,
                    experienceMode = if (showGuides) "GUIDED" else "COMPACT"
                )
            )
        }
    }

    fun pendingWorkoutCount(accountId: String): Int =
        loadPendingWorkouts(accountId, api.snapshotOrigin).size + loadLegacyPendingWorkouts(accountId).size

    internal fun legacyPendingWorkoutCount(accountId: String): Int = loadLegacyPendingWorkouts(accountId).size

    private fun pendingWorkoutKey(origin: String) = "training_pending_workout_sync_v2:$origin"

    private fun loadPendingWorkouts(accountId: String, origin: String): List<WorkoutSessionPayload> =
        readPendingWorkouts(accountId, pendingWorkoutKey(origin))

    private fun loadLegacyPendingWorkouts(accountId: String): List<WorkoutSessionPayload> =
        readPendingWorkouts(accountId, "pending_workout_sync_json")

    private fun readPendingWorkouts(accountId: String, key: String): List<WorkoutSessionPayload> {
        val raw = readPref(accountId, key) ?: return emptyList()
        return runCatching { json.decodeFromString<List<WorkoutSessionPayload>>(raw) }.getOrDefault(emptyList())
    }

    private fun loadLocalSessions(accountId: String): List<WorkoutSessionSummaryDto> {
        val raw = readPref(accountId, "local_workout_sessions_json") ?: return emptyList()
        return runCatching { json.decodeFromString<List<WorkoutSessionSummaryDto>>(raw) }.getOrDefault(emptyList())
    }
}
