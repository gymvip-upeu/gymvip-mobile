package com.gymvip.mobile.features.training

import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

class EnterpriseTrainingApi(
    private val client: HttpClient,
    private val explicitBaseUrl: String? = null
) {
    private val baseUrl: String get() = explicitBaseUrl ?: GymVipHttpClient.baseUrl
    internal val snapshotOrigin: String get() = baseUrl

    private suspend inline fun <reified T> execute(crossinline request: suspend () -> HttpResponse): Result<T> =
        GymVipHttpClient.safeApiCall {
            val response = request()
            if (!response.status.isSuccess()) {
                throw GymVipHttpClient.parseResponseError(response)
            }
            response.body()
        }

    suspend fun listPublishedGyms(query: String? = null, district: String? = null): Result<List<PublishedGymDto>> =
        execute {
            client.get("$baseUrl/api/v1/public/gyms") {
                if (!query.isNullOrBlank()) parameter("q", query)
                if (!district.isNullOrBlank()) parameter("district", district)
            }
        }

    suspend fun listExercises(muscleGroup: String? = null): Result<List<ExerciseDto>> = listExercises(muscleGroup, null)

    internal suspend fun listExercises(muscleGroup: String?, session: TrainingReadSession?): Result<List<ExerciseDto>> =
        execute {
            client.get("$baseUrl/api/v1/training/exercises") {
                if (session != null) {
                    attributes.put(GymVipHttpClient.expectedAccountId, session.accountId)
                    attributes.put(GymVipHttpClient.expectedAccessToken, session.accessToken)
                }
                if (!muscleGroup.isNullOrBlank()) parameter("muscleGroup", muscleGroup)
            }
        }

    suspend fun listRoutines(): Result<List<WorkoutRoutineDto>> = listRoutines(null)

    internal suspend fun listRoutines(session: TrainingReadSession?): Result<List<WorkoutRoutineDto>> =
        execute {
            client.get("$baseUrl/api/v1/training/routines") {
                if (session != null) {
                    attributes.put(GymVipHttpClient.expectedAccountId, session.accountId)
                    attributes.put(GymVipHttpClient.expectedAccessToken, session.accessToken)
                }
            }
        }

    internal suspend fun recordSession(payload: WorkoutSessionPayload, session: TrainingSyncSession): Result<Map<String, JsonElement>> =
        execute {
            client.post("${session.origin}/api/v1/training/sessions") {
                attributes.put(GymVipHttpClient.expectedAccountId, session.accountId)
                attributes.put(GymVipHttpClient.expectedAccessToken, session.accessToken)
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        }

    internal suspend fun getProgress(session: TrainingSyncSession): Result<WorkoutProgressDto> =
        execute {
            client.get("${session.origin}/api/v1/training/progress") {
                attributes.put(GymVipHttpClient.expectedAccountId, session.accountId)
                attributes.put(GymVipHttpClient.expectedAccessToken, session.accessToken)
            }
        }

    suspend fun listClasses(): Result<List<GymClassDto>> =
        execute {
            client.get("$baseUrl/api/v1/training/classes")
        }

    internal suspend fun listClasses(session: TrainingSyncSession): Result<List<GymClassDto>> = execute {
        client.get("${session.origin}/api/v1/training/classes") {
            attributes.put(GymVipHttpClient.expectedAccountId, session.accountId)
            attributes.put(GymVipHttpClient.expectedAccessToken, session.accessToken)
        }
    }

    internal suspend fun reserveClass(classId: String, requestId: String, session: TrainingSyncSession): Result<Map<String, JsonElement>> = execute {
        client.post("${session.origin}/api/v1/training/classes/$classId/reserve") {
            attributes.put(GymVipHttpClient.expectedAccountId, session.accountId)
            attributes.put(GymVipHttpClient.expectedAccessToken, session.accessToken)
            contentType(ContentType.Application.Json)
            setBody(ClassReservationAttempt(requestId))
        }
    }

    internal suspend fun cancelClassReservation(classId: String, reservationId: String, session: TrainingSyncSession): Result<Map<String, JsonElement>> = execute {
        client.post("${session.origin}/api/v1/training/classes/$classId/cancel") {
            attributes.put(GymVipHttpClient.expectedAccountId, session.accountId)
            attributes.put(GymVipHttpClient.expectedAccessToken, session.accessToken)
            contentType(ContentType.Application.Json)
            setBody(ClassReservationCancellation(reservationId))
        }
    }

    suspend fun reserveClass(classId: String): Result<Map<String, JsonElement>> =
        execute {
            client.post("$baseUrl/api/v1/training/classes/$classId/reserve")
        }

    suspend fun cancelClassReservation(classId: String): Result<Map<String, JsonElement>> =
        execute {
            client.post("$baseUrl/api/v1/training/classes/$classId/cancel")
        }

    suspend fun getPreferences(): Result<UserPreferencesDto> =
        execute {
            client.get("$baseUrl/api/v1/preferences")
        }

    suspend fun updatePreferences(dto: UserPreferencesDto): Result<UserPreferencesDto> =
        execute {
            client.put("$baseUrl/api/v1/preferences") {
                contentType(ContentType.Application.Json)
                setBody(dto)
            }
        }

    suspend fun updatePreferredBranch(accountId: String, branchId: String): Result<UserPreferencesDto> =
        execute {
            client.put("$baseUrl/api/v1/preferences") {
                attributes.put(GymVipHttpClient.expectedAccountId, accountId)
                contentType(ContentType.Application.Json)
                setBody(UpdatePreferredBranchRequest(branchId))
            }
        }
}

@Serializable
private data class ClassReservationAttempt(val requestId: String)
@Serializable
private data class ClassReservationCancellation(val reservationId: String)

internal data class TrainingReadSession(val accountId: String, val accessToken: String)
internal data class TrainingSyncSession(val accountId: String, val accessToken: String, val origin: String)

@Serializable
private data class UpdatePreferredBranchRequest(val preferredBranchId: String)
