package com.gymvip.mobile.features.saas

import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.MemberApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.*

class CompanyRequestReviewTest {
    private class Session(var owner: String = "admin-a") : SecureTokenStore {
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) { owner = accountId }
        override suspend fun getAccessToken() = "test-session"
        override suspend fun getRefreshToken(): String? = null
        override suspend fun getAccountId() = owner
        override suspend fun clear() {}
        override suspend fun saveRememberedIdentifier(identifier: String) {}
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() {}
    }
    private val command = ApproveCompanyRequest("00000000-0000-4000-8000-000000000001", contactAuthorized = true)

    @Test fun approvalCanConfirmAReviewableApplicationWithFiscalValidationPending() {
        val request = CompanyRequestDto("id", "Empresa", "RECIBIDA")
        for (status in listOf("RECIBIDA", "EN_REVISION", "OBSERVADA")) {
            assertTrue(request.copy(status = status).canApprove)
        }
        for (status in listOf("APROBADA", "INVITACION_ENVIADA", "ACTIVADA", "RECHAZADA", "ARCHIVADA", "UNKNOWN")) {
            assertFalse(request.copy(status = status).canApprove)
        }
    }

    @Test fun confirmationSendsStableIntentAndDecodesOnlyProvisioningStatus() = runTest {
        var calls = 0
        val client = GymVipHttpClient.create(MockEngine { request ->
            calls++
            assertEquals(HttpMethod.Post, request.method)
            assertTrue(request.url.encodedPath.endsWith("/platform/company-requests/request/approve"))
            assertEquals("true", request.url.parameters["startTrial"])
            assertEquals("Bearer test-session", request.headers[HttpHeaders.Authorization])
            val json = Json.parseToJsonElement(request.body.toByteArray().decodeToString())
            assertEquals(Json.parseToJsonElement("""{"requestId":"${command.requestId}","contactAuthorized":true}"""), json)
            if (calls == 1) {
                respond("""{"message":"Correo no confirma aún"}""", HttpStatusCode.ServiceUnavailable,
                    headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                respond("""{"requestId":"request","status":"APROBADA","organizationId":"org","organizationName":"Empresa","organizationStatus":"PENDIENTE_ACTIVACION","emailStatus":"FALLIDO","contactStatus":"PENDIENTE","contactAuthorized":true,"temporaryPassword":"never-display-this"}""",
                    HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        }, Session(), false)
        try {
            val api = SaasExperienceApi(client)
            assertTrue(api.approveCompanyRequest("admin-a", "request", true, command, "test-session").isFailure)
            val result = api.approveCompanyRequest("admin-a", "request", true, command, "test-session").getOrThrow()
            assertEquals("request", result.requestId)
            assertEquals("org", result.organizationId)
            assertEquals("FALLIDO", result.emailStatus)
            assertFalse(result.toString().contains("never-display-this"))
            assertEquals(2, calls)
        } finally { client.close() }
    }

    @Test fun staleSessionAndForeignAccountCannotSubmitNewApproval() = runTest {
        var calls = 0
        val client = GymVipHttpClient.create(MockEngine { calls++; respond("{}") }, Session(), false)
        try {
            val api = SaasExperienceApi(client)
            assertTrue(api.approveCompanyRequest("admin-a", "request", true, command, "old-session").isFailure)
            assertTrue(api.approveCompanyRequest("admin-b", "request", true, command, "test-session").isFailure)
            assertTrue(api.reviewCompanyRequest("admin-a", "request", "OBSERVADA", "Motivo suficiente", "old-session").isFailure)
            assertEquals(0, calls)
        } finally { client.close() }
    }
    @Test fun refusalToAuthorizeTheContactNeverSendsAnApproval() = runTest {
        var calls = 0
        val client = GymVipHttpClient.create(MockEngine { calls++; respond("{}") }, Session(), false)
        try {
            val api = SaasExperienceApi(client)
            assertTrue(api.approveCompanyRequest("admin-a", "request", true,
                command.copy(contactAuthorized = false), "test-session").isFailure)
            assertEquals(0, calls)
        } finally { client.close() }
    }
    @Test fun delayedDecisionCannotBeSentAsAnotherAccount() = runTest {
        val session = Session("admin-b")
        var calls = 0
        val client = GymVipHttpClient.create(MockEngine { calls++; respond("{}") }, session, false)
        try {
            val api = SaasExperienceApi(client)
            assertTrue(api.reviewCompanyRequest("admin-a", "request", "RECHAZADA", "Motivo suficiente").isFailure)
            assertTrue(api.companyRequests("admin-a").isFailure)
            assertEquals(0, calls)
        } finally { client.close() }
    }
    @Test fun staleReadArchivedOrForeignAffiliationDoesNotPassTheNotificationGate() = runTest {
        val event = "affiliation:00000000-0000-0000-0000-000000000001:123"
        for ((isRead, archived, owner) in listOf(Triple(true, false, "admin-a"), Triple(false, true, "admin-a"), Triple(false, false, "admin-b"), Triple(false, false, "admin-a"))) {
            val client = GymVipHttpClient.create(MockEngine { request ->
                assertEquals("no-store", request.headers[HttpHeaders.CacheControl])
                assertEquals("Bearer test-session", request.headers[HttpHeaders.Authorization])
                respond("""[{"id":"$event","accountId":"$owner","title":"Afiliación","message":"Actualización","category":"AFILIACION_EMPRESA","createdAt":"2026-12-01T00:00:00Z","isRead":$isRead,"archived":$archived}]""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }, Session(), false)
            try { assertEquals(!isRead && !archived && owner == "admin-a", MemberApi(client).isCurrentAffiliationNotice("admin-a", event, "test-session").getOrThrow()) }
            finally { client.close() }
        }
        val empty = GymVipHttpClient.create(MockEngine { respond("[]", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }, Session(), false)
        try { assertFalse(MemberApi(empty).isCurrentAffiliationNotice("admin-a", event, "test-session").getOrThrow()) }
        finally { empty.close() }
    }
    @Test fun replacedSessionCannotValidateAnOldAffiliationPush() = runTest {
        var calls = 0
        val client = GymVipHttpClient.create(MockEngine { calls++; respond("[]") }, Session(), false)
        try {
            assertTrue(MemberApi(client).isCurrentAffiliationNotice("admin-a", "affiliation:00000000-0000-0000-0000-000000000001:123", "old-session").isFailure)
            assertEquals(0, calls)
        } finally { client.close() }
    }
    @Test fun revokedGuestSubscriptionDoesNotNeedASecretInResponse() = runTest {
        val client = GymVipHttpClient.create(MockEngine { request ->
            assertNull(request.headers[HttpHeaders.Authorization])
            assertNull(request.headers["X-Auth-Token"])
            assertEquals("no-store", request.headers[HttpHeaders.CacheControl])
            respond("""{"subscriptionId":null,"registered":false}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, Session(), false)
        try {
            val response = SaasExperienceApi(client).affiliationSubscription("GYM-" + "A".repeat(28), "installation").getOrThrow()
            assertFalse(response.registered); assertNull(response.subscriptionId)
        } finally { client.close() }
    }
}
