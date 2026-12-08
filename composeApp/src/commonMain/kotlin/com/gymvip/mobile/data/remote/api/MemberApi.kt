package com.gymvip.mobile.data.remote.api

import com.gymvip.mobile.data.remote.dto.*
import com.gymvip.mobile.domain.error.AppError
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType

/**
 * Cliente Ktor conciliado formalmente con los endpoints de MemberAppController (/api/v1/member-app)
 * en Spring Boot 3.4.3 para la experiencia del socio.
 */
class MemberApi(
    private val client: HttpClient,
    baseUrl: String? = null
) {
    private val explicitBaseUrl: String? = baseUrl
    private val baseUrl: String get() = explicitBaseUrl ?: GymVipHttpClient.baseUrl
    val snapshotOrigin: String get() = baseUrl.trimEnd('/')

    suspend fun getAssignedBenefitAgenda(token: String, origin: String, page: Int): Result<AssignedBenefitAgendaDto> = GymVipHttpClient.safeApiCall {
        val response = client.get("$origin/api/v1/loyalty/benefit-agenda/assigned?page=$page") { header("Authorization", "Bearer $token") }
        when (response.status.value) { 200 -> response.body<AssignedBenefitAgendaDto>(); 401 -> throw AppError.Unauthorized(); 403 -> throw AppError.Forbidden("Tu cuenta no permite consultar una agenda de sede asignada."); 400 -> throw AppError.Validation("Revisa la página de agenda."); else -> throw GymVipHttpClient.parseResponseError(response) }
    }
    suspend fun getOwnBenefits(token: String, origin: String, page: Int, requestPage: Int): Result<OwnBenefitsDto> = GymVipHttpClient.safeApiCall {
        val response = client.get("$origin/api/v1/member-app/loyalty-benefits?page=$page&requestPage=$requestPage") { header("Authorization", "Bearer $token") }
        when (response.status.value) { 200 -> response.body<OwnBenefitsDto>(); 401 -> throw AppError.Unauthorized(); 403 -> throw AppError.Forbidden("Tu cuenta no permite consultar estos beneficios."); 400 -> throw AppError.Validation("Revisa la página de beneficios."); 409 -> throw AppError.Conflict("BENEFITS_CHANGED", "El catálogo o saldo requiere revisión."); else -> throw GymVipHttpClient.parseResponseError(response) }
    }
    suspend fun changeOwnBenefit(token: String, origin: String, command: OwnBenefitCommandDto): Result<OwnBenefitResultDto> = GymVipHttpClient.safeApiCall {
        val response = client.post("$origin/api/v1/member-app/loyalty-benefits/commands") { header("Authorization", "Bearer $token"); contentType(ContentType.Application.Json); setBody(command) }
        when (response.status.value) { 200 -> response.body<OwnBenefitResultDto>(); 400 -> throw AppError.Validation("Revisa la operación y la confirmación del beneficio."); 409 -> throw AppError.Conflict("BENEFITS_CHANGED", "La solicitud, cupo, saldo o revisión cambió. Actualiza beneficios."); 401 -> throw AppError.Unauthorized(); 403 -> throw AppError.Forbidden("Tu cuenta no permite esta operación de beneficio."); else -> throw GymVipHttpClient.parseResponseError(response) }
    }
    suspend fun getOwnLoyalty(token: String, origin: String): Result<OwnLoyaltyDto> = GymVipHttpClient.safeApiCall {
        val response = client.get("$origin/api/v1/member-app/loyalty") { header("Authorization", "Bearer $token") }
        if (response.status == HttpStatusCode.OK) response.body<OwnLoyaltyDto>() else throw GymVipHttpClient.parseResponseError(response)
    }
    suspend fun changeOwnCampaignConsent(token: String, origin: String, command: OwnCampaignConsentCommandDto): Result<OwnLoyaltyResultDto> = GymVipHttpClient.safeApiCall {
        val response = client.post("$origin/api/v1/member-app/crm-campaign-consent") { header("Authorization", "Bearer $token"); contentType(ContentType.Application.Json); setBody(command) }
        when (response.status.value) {
            200 -> response.body<OwnLoyaltyResultDto>()
            400 -> throw AppError.Validation("Revisa la confirmación de novedades.")
            409 -> throw AppError.Conflict("CAMPAIGN_CONSENT_CHANGED", "Tu preferencia o afiliación cambió. Actualiza la consulta.")
            401 -> throw AppError.Unauthorized()
            403 -> throw AppError.Forbidden("Tu cuenta no permite esta preferencia.")
            else -> throw GymVipHttpClient.parseResponseError(response)
        }
    }
    suspend fun changeOwnLoyalty(token: String, origin: String, command: OwnLoyaltyCommandDto): Result<OwnLoyaltyResultDto> = GymVipHttpClient.safeApiCall {
        val response = client.post("$origin/api/v1/member-app/loyalty/commands") { header("Authorization", "Bearer $token"); contentType(ContentType.Application.Json); setBody(command) }
        when (response.status.value) {
            200 -> response.body<OwnLoyaltyResultDto>()
            400 -> throw AppError.Validation("Revisa la confirmación y el programa actual.")
            409 -> throw AppError.Conflict("LOYALTY_CHANGED", "La inscripción o su revisión cambió. Consulta el estado actual.")
            401 -> throw AppError.Unauthorized()
            403 -> throw AppError.Forbidden("Tu cuenta no permite esta inscripción.")
            else -> throw GymVipHttpClient.parseResponseError(response)
        }
    }

    suspend fun getOwnMembershipAccess(token: String, origin: String): Result<OwnMembershipAccessDto> = GymVipHttpClient.safeApiCall {
        val response = client.get("$origin/api/v1/member-app/membership-access") { header("Authorization", "Bearer $token") }
        if (response.status == HttpStatusCode.OK) response.body<OwnMembershipAccessDto>()
        else throw GymVipHttpClient.parseResponseError(response)
    }

    suspend fun getAvailablePlans(): Result<List<AvailableMembershipPlanDto>> = GymVipHttpClient.safeApiCall {
        val response = client.get("$baseUrl/api/v1/member-app/plans")
        if (response.status == HttpStatusCode.OK) response.body<List<AvailableMembershipPlanDto>>()
        else throw GymVipHttpClient.parseResponseError(response)
    }

    suspend fun updateOwnProfile(firstName: String, lastName: String, phone: String): Result<MemberClientDto> =
        GymVipHttpClient.safeApiCall {
            val response = client.patch("$baseUrl/api/v1/member-app/profile") {
                contentType(ContentType.Application.Json)
                setBody(mapOf("firstName" to firstName, "lastName" to lastName, "phone" to phone))
            }
            if (response.status == HttpStatusCode.OK) response.body<MemberClientDto>()
            else throw GymVipHttpClient.parseResponseError(response)
        }

    /**
     * Consulta el espacio de trabajo unificado del socio autenticado (GET /api/v1/member-app/me).
     * Retorna cliente, vigencia/cobertura, periodos, pagos y asistencias en una sola invocación.
     */
    suspend fun getWorkspace(): Result<MemberWorkspaceDto> = GymVipHttpClient.safeApiCall {
        val response = client.get("$baseUrl/api/v1/member-app/me")
        if (response.status == HttpStatusCode.OK) {
            response.body<MemberWorkspaceDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Perfil del socio autenticado. Prioriza /api/v1/member-app/me y solo realiza fallback
     * a /api/v1/me/profile si el servidor no tiene implementado el endpoint unificado (404/501).
     */
    suspend fun getProfile(accountId: String = ""): Result<MemberProfileDto> = GymVipHttpClient.safeApiCall {
        val workspaceResult = getWorkspace()
        if (workspaceResult.isSuccess) {
            return@safeApiCall workspaceResult.getOrThrow().toProfileDto()
        }

        val err = workspaceResult.exceptionOrNull()
        val shouldFallback = err is AppError.NotFound || (err is AppError.Server && (err.statusCode == 404 || err.statusCode == 501))
        if (!shouldFallback) {
            throw err ?: AppError.Network("Error al consultar datos de perfil")
        }

        val fallbackResponse = client.get("$baseUrl/api/v1/me/profile")
        if (fallbackResponse.status == HttpStatusCode.OK) {
            fallbackResponse.body<MemberProfileDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(fallbackResponse)
        }
    }

    /**
     * Resumen de membresía y vigencia. Reutiliza /api/v1/member-app/me con fallback controlado.
     */
    suspend fun getMembership(accountId: String = ""): Result<MembershipSummaryDto> = GymVipHttpClient.safeApiCall {
        val workspaceResult = getWorkspace()
        if (workspaceResult.isSuccess) {
            return@safeApiCall workspaceResult.getOrThrow().toMembershipDto()
        }

        val err = workspaceResult.exceptionOrNull()
        val shouldFallback = err is AppError.NotFound || (err is AppError.Server && (err.statusCode == 404 || err.statusCode == 501))
        if (!shouldFallback) {
            throw err ?: AppError.Network("Error al consultar vigencia de membresía")
        }

        val fallbackResponse = client.get("$baseUrl/api/v1/me/membership")
        if (fallbackResponse.status == HttpStatusCode.OK) {
            fallbackResponse.body<MembershipSummaryDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(fallbackResponse)
        }
    }

    /**
     * Historial de pagos. Reutiliza /api/v1/member-app/me con fallback controlado.
     */
    suspend fun getPayments(accountId: String = ""): Result<List<PaymentSummaryDto>> = GymVipHttpClient.safeApiCall {
        val workspaceResult = getWorkspace()
        if (workspaceResult.isSuccess) {
            return@safeApiCall workspaceResult.getOrThrow().toPaymentsDto()
        }

        val err = workspaceResult.exceptionOrNull()
        val shouldFallback = err is AppError.NotFound || (err is AppError.Server && (err.statusCode == 404 || err.statusCode == 501))
        if (!shouldFallback) {
            throw err ?: AppError.Network("Error al consultar historial de pagos")
        }

        val fallbackResponse = client.get("$baseUrl/api/v1/me/payments")
        if (fallbackResponse.status == HttpStatusCode.OK) {
            fallbackResponse.body<List<PaymentSummaryDto>>()
        } else {
            throw GymVipHttpClient.parseResponseError(fallbackResponse)
        }
    }

    /**
     * Generación de credencial QR dinámica (GET /api/v1/member-app/qr, HU-13).
     * TTL: 60 segundos con firma temporal para validación en mostrador.
     */
    suspend fun getDynamicQr(): Result<DynamicQrResponseDto> = GymVipHttpClient.safeApiCall {
        val response = client.get("$baseUrl/api/v1/member-app/qr")
        if (response.status == HttpStatusCode.OK) {
            response.body<DynamicQrResponseDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Historial de asistencias registradas en recepción (GET /api/v1/member-app/attendance).
     */
    suspend fun getAttendance(): Result<List<MemberAttendanceDto>> = GymVipHttpClient.safeApiCall {
        val response = client.get("$baseUrl/api/v1/member-app/attendance")
        if (response.status == HttpStatusCode.OK) {
            response.body<List<MemberAttendanceDto>>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Consulta si la sesión activa exige cambio forzoso de contraseña (GET /api/v1/member-app/session).
     */
    suspend fun getSessionStatus(): Result<MemberSessionStatusDto> = GymVipHttpClient.safeApiCall {
        val response = client.get("$baseUrl/api/v1/member-app/session")
        if (response.status == HttpStatusCode.OK) {
            response.body<MemberSessionStatusDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /** Crea la contraseña propia usando la sesión temporal ya autenticada. */
    suspend fun createFirstPassword(request: FirstPasswordRequestDto): Result<PasswordChangeResponseDto> = GymVipHttpClient.safeApiCall {
        val response = client.post("$baseUrl/api/v1/member-app/first-password") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (response.status == HttpStatusCode.OK) response.body<PasswordChangeResponseDto>()
        else throw GymVipHttpClient.parseResponseError(response)
    }

    /**
     * Cambio obligatorio de contraseña temporal (POST /api/v1/member-app/password, HU-05).
     */
    suspend fun changePassword(request: PasswordChangeRequestDto): Result<PasswordChangeResponseDto> = GymVipHttpClient.safeApiCall {
        val response = client.post("$baseUrl/api/v1/member-app/password") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (response.status == HttpStatusCode.OK) {
            response.body<PasswordChangeResponseDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Consulta preguntas frecuentes oficiales (GET /api/v1/member-app/faqs, HU-28).
     */
    suspend fun getFaqs(): Result<List<FaqDto>> = GymVipHttpClient.safeApiCall {
        val response = client.get("$baseUrl/api/v1/member-app/faqs")
        if (response.status == HttpStatusCode.OK) {
            response.body<List<FaqDto>>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Consulta catálogo de servicios e instalaciones publicadas (GET /api/v1/member-app/services, HU-33).
     */
    suspend fun getServices(): Result<List<GymServiceDto>> = GymVipHttpClient.safeApiCall {
        val response = client.get("$baseUrl/api/v1/member-app/services")
        if (response.status == HttpStatusCode.OK) {
            response.body<List<GymServiceDto>>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Consulta bandeja de notificaciones y avisos del socio (GET /api/v1/member-app/inbox, HU-15, HU-34).
     */
    @kotlinx.serialization.Serializable
    private data class UnreadCount(val unreadCount: Long)
    suspend fun getInboxUnreadCount(accountId: String): Result<Long> = GymVipHttpClient.safeApiCall {
        val response = client.get("$baseUrl/api/v1/member-app/inbox/unread-count") {
            attributes.put(GymVipHttpClient.expectedAccountId, accountId)
        }
        if (response.status != HttpStatusCode.OK) throw GymVipHttpClient.parseResponseError(response)
        response.body<UnreadCount>().unreadCount.also { require(it >= 0) }
    }

    /** Both native display and tap must reject stale, read, archived or revoked platform hints. */
    suspend fun isCurrentAffiliationNotice(accountId: String, itemId: String, sessionSnapshot: String): Result<Boolean> =
        GymVipHttpClient.safeApiCall {
            val response = client.get("$baseUrl/api/v1/member-app/inbox") {
                attributes.put(GymVipHttpClient.expectedAccountId, accountId)
                attributes.put(GymVipHttpClient.expectedAccessToken, sessionSnapshot)
                header("Cache-Control", "no-store")
            }
            if (response.status != HttpStatusCode.OK) throw GymVipHttpClient.parseResponseError(response)
            response.body<List<InboxItemDto>>().any {
                it.id == itemId && it.accountId == accountId && it.category == "AFILIACION_EMPRESA" && !it.isRead && !it.archived
            }
        }

    suspend fun getScheduleNotice(accountId: String, itemId: String, token: String, origin: String): Result<ScheduleNoticeDetailDto> = GymVipHttpClient.safeApiCall {
        require(com.gymvip.mobile.domain.model.isScheduleNoticeId(itemId))
        val safeItemId = itemId.replace(":", "%3A")
        val response = client.get("$origin/api/v1/member-app/inbox/$safeItemId/schedule") {
            attributes.put(GymVipHttpClient.expectedAccountId, accountId)
            attributes.put(GymVipHttpClient.expectedAccessToken, token)
            header("Authorization", "Bearer $token")
        }
        when (response.status.value) {
            200 -> response.body<ScheduleNoticeDetailDto>()
            401 -> throw AppError.Unauthorized()
            403 -> throw AppError.Forbidden()
            404 -> throw AppError.NotFound()
            else -> throw GymVipHttpClient.parseResponseError(response)
        }
    }

    suspend fun getScheduleInboxNotice(accountId: String, itemId: String, session: String, origin: String): Result<InboxItemDto> = GymVipHttpClient.safeApiCall {
        require(com.gymvip.mobile.domain.model.isScheduleNoticeId(itemId))
        val safeId = itemId.replace(":", "%3A")
        val response = client.get("$origin/api/v1/member-app/inbox/$safeId/schedule/notice") {
            attributes.put(GymVipHttpClient.expectedAccountId, accountId)
            attributes.put(GymVipHttpClient.expectedAccessToken, session)
        }
        if (response.status != HttpStatusCode.OK) throw GymVipHttpClient.parseResponseError(response)
        response.body<InboxItemDto>()
    }

    @kotlinx.serialization.Serializable
    private data class ScheduleEligibility(val itemId: String, val accountId: String, val eligible: Boolean)
    suspend fun isCurrentScheduleNotice(accountId: String, itemId: String, session: String, origin: String): Result<Boolean> = GymVipHttpClient.safeApiCall {
        require(com.gymvip.mobile.domain.model.isScheduleNoticeId(itemId))
        val safeId = itemId.replace(":", "%3A")
        val response = client.get("$origin/api/v1/member-app/inbox/$safeId/schedule/push-eligibility") {
            attributes.put(GymVipHttpClient.expectedAccountId, accountId)
            attributes.put(GymVipHttpClient.expectedAccessToken, session)
        }
        if (response.status != HttpStatusCode.OK) throw GymVipHttpClient.parseResponseError(response)
        response.body<ScheduleEligibility>().let { it.itemId == itemId && it.accountId == accountId && it.eligible }
    }
    @kotlinx.serialization.Serializable
    private data class ScheduleDevice(val token: String, val platform: String = "ANDROID", val consent: Boolean)
    suspend fun changeScheduleDevice(token: String, account: String, session: String, origin: String, unregister: Boolean = false): Result<Unit> = GymVipHttpClient.safeApiCall {
        val suffix = if (unregister) "/unregister" else ""
        val response = client.post("$origin/api/v1/member-app/schedule-devices$suffix") {
            attributes.put(GymVipHttpClient.expectedAccountId, account)
            attributes.put(GymVipHttpClient.expectedAccessToken, session)
            contentType(ContentType.Application.Json)
            setBody(ScheduleDevice(token, consent = !unregister))
        }
        if (response.status != HttpStatusCode.OK) throw GymVipHttpClient.parseResponseError(response)
        Unit
    }

    suspend fun getInbox(archived: Boolean = false, expectedAccount: String? = null, expectedSession: String? = null, expectedOrigin: String? = null): Result<List<InboxItemDto>> = GymVipHttpClient.safeApiCall {
        val query = if (archived) "?archived=true" else ""
        val origin = expectedOrigin ?: baseUrl
        val response = client.get("$origin/api/v1/member-app/inbox$query") {
            expectedAccount?.let { attributes.put(GymVipHttpClient.expectedAccountId, it) }
            expectedSession?.let { attributes.put(GymVipHttpClient.expectedAccessToken, it) }
        }
        if (response.status == HttpStatusCode.OK) {
            response.body<List<InboxItemDto>>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Marca un aviso como leído (POST /api/v1/member-app/inbox/{id}/read, HU-34).
     */
    suspend fun archiveInboxItem(itemId: String, expectedAccount: String? = null, expectedSession: String? = null, expectedOrigin: String? = null): Result<Unit> = GymVipHttpClient.safeApiCall {
        val origin = expectedOrigin ?: baseUrl
        val response = client.post("$origin/api/v1/member-app/inbox/$itemId/archive") {
            expectedAccount?.let { attributes.put(GymVipHttpClient.expectedAccountId, it) }
            expectedSession?.let { attributes.put(GymVipHttpClient.expectedAccessToken, it) }
        }
        if (response.status != HttpStatusCode.OK && response.status != HttpStatusCode.NoContent) {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    suspend fun markInboxAsRead(itemId: String, expectedAccount: String? = null, expectedSession: String? = null, expectedOrigin: String? = null): Result<Unit> = GymVipHttpClient.safeApiCall {
        val origin = expectedOrigin ?: baseUrl
        val response = client.post("$origin/api/v1/member-app/inbox/$itemId/read") {
            expectedAccount?.let { attributes.put(GymVipHttpClient.expectedAccountId, it) }
            expectedSession?.let { attributes.put(GymVipHttpClient.expectedAccessToken, it) }
        }
        if (response.status != HttpStatusCode.OK && response.status != HttpStatusCode.NoContent) {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Consulta el estado de consentimientos legales del socio (GET /api/v1/member-app/consents, HU-05).
     */
    suspend fun getConsents(): Result<ConsentStatusDto> = GymVipHttpClient.safeApiCall {
        val response = client.get("$baseUrl/api/v1/member-app/consents")
        if (response.status == HttpStatusCode.OK) {
            response.body<ConsentStatusDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Registra aceptación de términos, privacidad y consentimiento de comunicaciones (POST /api/v1/member-app/consents, HU-05, HU-15).
     */
    suspend fun submitConsents(request: ConsentSubmitRequestDto): Result<ConsentStatusDto> = GymVipHttpClient.safeApiCall {
        val response = client.post("$baseUrl/api/v1/member-app/consents") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (response.status == HttpStatusCode.OK) {
            response.body<ConsentStatusDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Registra asistencia del socio escaneando el código QR de recepción (POST /api/v1/member-app/attendance/check-in).
     */
    suspend fun selfCheckIn(challenge: String, requestId: String? = null): Result<MemberCheckInResponseDto> = GymVipHttpClient.safeApiCall {
        val response = client.post("$baseUrl/api/v1/member-app/attendance/check-in") {
            contentType(ContentType.Application.Json)
            setBody(MemberSelfCheckInRequestDto(challenge = challenge, requestId = requestId))
        }
        if (response.status == HttpStatusCode.OK) {
            response.body<MemberCheckInResponseDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Solicitud de supresión de cuenta bajo LPDP Ley 29733 (POST /api/v1/member-app/delete-account).
     */
    suspend fun requestAccountDeletion(reason: String = "Solicitud voluntaria del titular"): Result<AccountDeletionResultDto> = GymVipHttpClient.safeApiCall {
        val response = client.post("$baseUrl/api/v1/member-app/delete-account") {
            contentType(ContentType.Application.Json)
            setBody(mapOf("reason" to reason))
        }
        if (response.status == HttpStatusCode.OK) {
            response.body<AccountDeletionResultDto>()
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Registra token FCM del dispositivo para avisos push (POST /api/v1/member-app/devices).
     */
    suspend fun registerDevice(token: String, platform: String = "ANDROID", model: String = "", expectedAccount: String? = null, expectedSession: String? = null, expectedOrigin: String? = null): Result<Unit> = GymVipHttpClient.safeApiCall {
        val response = client.post("${expectedOrigin ?: baseUrl}/api/v1/member-app/devices") {
            expectedAccount?.let { attributes.put(GymVipHttpClient.expectedAccountId, it) }
            expectedSession?.let { attributes.put(GymVipHttpClient.expectedAccessToken, it) }
            contentType(ContentType.Application.Json)
            setBody(mapOf("token" to token, "platform" to platform, "deviceModel" to model))
        }
        if (response.status == HttpStatusCode.OK) {
            Unit
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }

    /**
     * Desregistra token FCM del dispositivo al cerrar sesión (POST /api/v1/member-app/devices/unregister).
     */
    suspend fun unregisterDevice(token: String, expectedAccount: String? = null, expectedSession: String? = null, expectedOrigin: String? = null): Result<Unit> = GymVipHttpClient.safeApiCall {
        val response = client.post("${expectedOrigin ?: baseUrl}/api/v1/member-app/devices/unregister") {
            expectedAccount?.let { attributes.put(GymVipHttpClient.expectedAccountId, it) }
            expectedSession?.let { attributes.put(GymVipHttpClient.expectedAccessToken, it) }
            contentType(ContentType.Application.Json)
            setBody(mapOf("token" to token))
        }
        if (response.status == HttpStatusCode.OK) {
            Unit
        } else {
            throw GymVipHttpClient.parseResponseError(response)
        }
    }
}
