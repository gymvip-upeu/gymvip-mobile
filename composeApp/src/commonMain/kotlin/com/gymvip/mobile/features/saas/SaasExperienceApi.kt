package com.gymvip.mobile.features.saas

import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.domain.error.AppError
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.patch
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

class SaasExperienceApi(
    private val client: HttpClient,
    private val explicitBaseUrl: String? = null
) {
    private val baseUrl: String get() = explicitBaseUrl ?: GymVipHttpClient.baseUrl

    private suspend inline fun <reified T> execute(crossinline block: suspend () -> HttpResponse): Result<T> =
        GymVipHttpClient.safeApiCall {
            val response = block()
            if (!response.status.isSuccess()) {
                throw GymVipHttpClient.parseResponseError(response)
            }
            response.body()
        }

    suspend fun lookupCompanyRuc(ruc: String): Result<CompanyRucLookup> = GymVipHttpClient.safeApiCall {
        if (!isValidCompanyRuc(ruc)) throw AppError.Validation("Revisa los 11 dígitos del RUC.")
        val response = client.post("$baseUrl/api/v1/public/company-ruc/lookup") {
            contentType(ContentType.Application.Json)
            setBody(CompanyRucLookupRequest(ruc))
        }
        val unavailable = "No pudimos consultar el RUC. Puedes presentar los datos declarados."
        if (response.status.value !in setOf(200, 400, 404, 429, 502, 503)) {
            throw AppError.Server(response.status.value, unavailable)
        }
        val payload = try {
            response.body<CompanyRucLookup>()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            throw AppError.Server(response.status.value, unavailable)
        }
        if (payload.success != response.status.isSuccess() || payload.success && payload.ruc != ruc) {
            throw AppError.Server(response.status.value, unavailable)
        }
        payload
    }

    suspend fun companyRequests(accountId: String, status: String? = null): Result<List<CompanyRequestDto>> =
        execute { client.get("$baseUrl/api/v1/platform/company-requests") {
            attributes.put(GymVipHttpClient.expectedAccountId, accountId)
            if (!status.isNullOrBlank()) parameter("status", status)
        } }

    suspend fun companyRequest(accountId: String, id: String): Result<CompanyRequestDto> =
        companyRequests(accountId).mapCatching { list ->
            list.firstOrNull { it.id == id } ?: throw IllegalStateException("La solicitud ya no está disponible.")
        }

    suspend fun reviewCompanyRequest(
        accountId: String,
        id: String,
        status: String,
        notes: String,
        expectedAccessToken: String? = null
    ): Result<Unit> =
        GymVipHttpClient.safeApiCall {
            require(status in setOf("EN_REVISION", "OBSERVADA", "RECHAZADA", "ARCHIVADA"))
            require(notes.trim().length in 8..2000)
            val response = client.patch("$baseUrl/api/v1/platform/company-requests/$id/review") {
                attributes.put(GymVipHttpClient.expectedAccountId, accountId)
                expectedAccessToken?.let { attributes.put(GymVipHttpClient.expectedAccessToken, it) }
                contentType(ContentType.Application.Json)
                setBody(ReviewCompanyRequest(status, notes.trim()))
            }
            if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        }

    suspend fun approveCompanyRequest(
        accountId: String,
        id: String,
        startTrial: Boolean,
        command: ApproveCompanyRequest,
        expectedAccessToken: String
    ): Result<CompanyApprovalResult> {
        if (!command.contactAuthorized) return Result.failure(AppError.Validation("Autoriza al contacto para continuar."))
        return execute<CompanyApprovalResult> {
            client.post("$baseUrl/api/v1/platform/company-requests/$id/approve") {
                attributes.put(GymVipHttpClient.expectedAccountId, accountId)
                attributes.put(GymVipHttpClient.expectedAccessToken, expectedAccessToken)
                parameter("startTrial", startTrial)
                contentType(ContentType.Application.Json)
                setBody(command)
            }
        }.mapCatching { result ->
            if (result.requestId != id) {
                throw AppError.Server(502, "La respuesta no corresponde a la solicitud.")
            }
            result
        }
    }

    suspend fun subscribeAffiliation(code: String, request: AffiliationDeviceRequest): Result<AffiliationDeviceResponse> =
        execute { client.post("$baseUrl/api/v1/public/company-requests/$code/devices") {
            contentType(ContentType.Application.Json); setBody(request)
        } }
    suspend fun affiliationSubscription(code: String, installationId: String): Result<AffiliationDeviceResponse> =
        execute { client.get("$baseUrl/api/v1/public/company-requests/$code/devices/$installationId") {
            header("Cache-Control", "no-store")
        } }
    suspend fun unsubscribeAffiliation(code: String, installationId: String): Result<Unit> = GymVipHttpClient.safeApiCall {
        val response = client.delete("$baseUrl/api/v1/public/company-requests/$code/devices/$installationId")
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
    }

    suspend fun trackCompanyRequest(trackingCode: String): Result<CompanyRequestStatusDto> {
        val code = trackingCode.trim().uppercase()
        if (!Regex("GYM-[A-Z0-9]{28}").matches(code)) {
            return Result.failure(IllegalArgumentException("Revisa el código de seguimiento recibido."))
        }
        return execute { client.get("$baseUrl/api/v1/public/company-requests/$code") }
    }

    suspend fun publicLegalDocuments(): Result<List<PublicLegalDocument>> =
        execute { client.get("$baseUrl/api/v1/legal/documents") }

    suspend fun submitCompanyRequest(request: CompanyAffiliationRequest): Result<CompanyRequestStatusDto> {
        if (!request.legalAccepted || request.legalVersion.isBlank()) {
            return Result.failure(IllegalArgumentException("Revisa y acepta los términos vigentes para continuar."))
        }
        if (!isValidCompanyRuc(request.ruc) || request.businessName.isBlank() ||
            request.city.isBlank() || request.district.isBlank() || request.contactName.isBlank() ||
            !request.contactEmail.matches(Regex("[^@ ]+@[^@ ]+[.][^@ ]+")) ||
            !request.contactPhone.matches(Regex("[+]?[0-9]{9,15}")) ||
            request.branchesCount !in 1..1000 || request.estimatedMembers !in 1..1000000) {
            return Result.failure(IllegalArgumentException("Revisa los datos de la empresa y del contacto."))
        }
        return execute {
            client.post("$baseUrl/api/v1/public/company-requests") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
    }

    suspend fun listMembershipPlans(branchId: String): Result<List<DirectoryMembershipPlanDto>> =
        execute { client.get("$baseUrl/api/v1/public/branches/$branchId/membership-plans") }

    suspend fun createMembershipIntent(request: CreateMembershipIntentRequest): Result<DirectoryMembershipIntentDto> {
        if (!request.termsAccepted) {
            return Result.failure(IllegalArgumentException("Acepta las condiciones antes de continuar."))
        }
        return execute {
            client.post("$baseUrl/api/v1/directory/membership-intents") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
    }

    suspend fun getMembershipIntent(id: String): Result<DirectoryMembershipIntentDto> =
        execute { client.get("$baseUrl/api/v1/directory/membership-intents/$id") }

    suspend fun getCurrentMembershipIntent(): Result<DirectoryMembershipIntentDto?> =
        GymVipHttpClient.safeApiCall {
            val response = client.get("$baseUrl/api/v1/directory/membership-intents/current")
            when {
                response.status == HttpStatusCode.NoContent -> null
                !response.status.isSuccess() -> throw GymVipHttpClient.parseResponseError(response)
                else -> response.body<DirectoryMembershipIntentDto>()
            }
        }

    suspend fun listPublicGymsShowcase(
        query: String? = null, district: String? = null, city: String? = null,
        minPricePen: String? = null, maxPricePen: String? = null, amenity: String? = null
    ): Result<List<PublicGymShowcaseDto>> =
        execute {
            client.get("$baseUrl/api/v1/public/gyms") {
                if (!query.isNullOrBlank()) parameter("q", query)
                if (!district.isNullOrBlank()) parameter("district", district)
                if (!city.isNullOrBlank()) parameter("city", city)
                if (!minPricePen.isNullOrBlank()) parameter("minPricePen", minPricePen)
                if (!maxPricePen.isNullOrBlank()) parameter("maxPricePen", maxPricePen)
                if (!amenity.isNullOrBlank()) parameter("amenity", amenity)
            }
        }

    suspend fun listCommercialChanges(): Result<List<CommercialChangeDto>> =
        execute { client.get("$baseUrl/api/v1/organization/commercial-changes") }

    suspend fun acceptCommercialChange(id: String, version: Int): Result<Unit> =
        GymVipHttpClient.safeApiCall {
            val response = client.post("$baseUrl/api/v1/organization/commercial-changes/$id/accept") {
                contentType(ContentType.Application.Json)
                setBody(AcceptCommercialChangeRequest(version, termsAccepted = true))
            }
            if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        }

    suspend fun questionCommercialChange(id: String, message: String): Result<Unit> =
        GymVipHttpClient.safeApiCall {
            val response = client.post("$baseUrl/api/v1/organization/commercial-changes/$id/questions") {
                contentType(ContentType.Application.Json)
                setBody(CommercialQuestionRequest(message))
            }
            if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        }

    suspend fun listGymReviews(organizationId: String): Result<List<GymReviewDto>> =
        execute { client.get("$baseUrl/api/v1/gyms/$organizationId/reviews") }

    suspend fun createGymReview(organizationId: String, req: CreateGymReviewRequest): Result<GymReviewDto> =
        execute {
            client.post("$baseUrl/api/v1/gyms/$organizationId/reviews") {
                contentType(ContentType.Application.Json)
                setBody(req)
            }
        }

    suspend fun listGroupPromotions(organizationId: String? = null): Result<List<GroupPromotionDto>> =
        execute {
            client.get("$baseUrl/api/v1/group-promotions") {
                if (!organizationId.isNullOrBlank()) parameter("organizationId", organizationId)
                parameter("onlyActive", true)
            }
        }

    suspend fun createGroupEnrollment(req: CreateGroupEnrollmentRequest): Result<GroupEnrollmentDto> =
        execute {
            client.post("$baseUrl/api/v1/group-enrollments") {
                contentType(ContentType.Application.Json)
                setBody(req)
            }
        }

    suspend fun listMyGroupEnrollments(): Result<List<GroupEnrollmentDto>> =
        execute { client.get("$baseUrl/api/v1/group-enrollments/my") }

    suspend fun joinGroupEnrollment(invitationCode: String, acceptConsent: Boolean = true): Result<GroupEnrollmentDto> =
        execute {
            client.post("$baseUrl/api/v1/group-enrollments/$invitationCode/join") {
                contentType(ContentType.Application.Json)
                setBody(JoinGroupEnrollmentRequest(acceptConsent = acceptConsent))
            }
        }

    suspend fun getPhysicalProfile(): Result<PhysicalProfileDto> =
        execute { client.get("$baseUrl/api/v1/member-app/physical-profile") }

    suspend fun savePhysicalProfile(req: SavePhysicalProfileRequest): Result<PhysicalProfileDto> =
        execute {
            client.put("$baseUrl/api/v1/member-app/physical-profile") {
                contentType(ContentType.Application.Json)
                setBody(req)
            }
        }

    suspend fun deletePhysicalProfile(): Result<Unit> =
        GymVipHttpClient.safeApiCall {
            val response = client.delete("$baseUrl/api/v1/member-app/physical-profile")
            if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        }

    suspend fun listWeeklyPlans(): Result<List<WeeklyTrainingPlanDto>> =
        execute { client.get("$baseUrl/api/v1/member-app/weekly-plans") }

    suspend fun saveWeeklyPlan(req: SaveWeeklyPlanRequest): Result<WeeklyTrainingPlanDto> =
        execute {
            client.post("$baseUrl/api/v1/member-app/weekly-plans") {
                contentType(ContentType.Application.Json)
                setBody(req)
            }
        }

    suspend fun getNotificationPreferences(): Result<NotificationPreferencesDto> =
        execute { client.get("$baseUrl/api/v1/member-app/notification-preferences") }

    suspend fun updateNotificationPreferences(req: NotificationPreferencesDto): Result<NotificationPreferencesDto> =
        execute {
            client.put("$baseUrl/api/v1/member-app/notification-preferences") {
                contentType(ContentType.Application.Json)
                setBody(req)
            }
        }

    suspend fun getLatestAppRelease(currentVersionCode: Int): Result<AppReleaseManifestDto> =
        execute {
            client.get("$baseUrl/api/v1/app/releases/latest") {
                parameter("platform", "ANDROID")
                parameter("channel", "PRODUCTION")
                parameter("currentVersionCode", currentVersionCode)
            }
        }
}
