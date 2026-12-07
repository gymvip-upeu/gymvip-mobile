package com.gymvip.mobile.features.saas

import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.*

class CompanyRucLookupApiTest {
    @Test fun lookupUsesPublicPostWithOnlyRucEvenForAuthenticatedAccount() = runTest {
        val client = GymVipHttpClient.create(MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/v1/public/company-ruc/lookup", request.url.encodedPath)
            assertNull(request.headers[HttpHeaders.Authorization])
            assertEquals(Json.parseToJsonElement("""{"ruc":"20123456786"}"""),
                Json.parseToJsonElement(request.body.toByteArray().decodeToString()))
            respond("""{"success":true,"code":"FOUND","ruc":"20123456786","businessName":"Empresa","address":"Dirección","fiscalStatus":"ACTIVO","fiscalCondition":"HABIDO","checkedAt":"2026-12-02T12:00:00Z","cached":true,"cacheAgeSeconds":30,"source":"SUNAT"}""",
                headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }, TestSession(), false)
        try {
            val result = SaasExperienceApi(client).lookupCompanyRuc("20123456786").getOrThrow()
            assertEquals("Empresa", result.businessName)
            assertEquals("Dirección", result.address)
            assertEquals(30L, result.cacheAgeSeconds)
        } finally { client.close() }
    }

    @Test fun safeErrorsDecodeAtEveryContractStatusWithoutExposingServerText() = runTest {
        val errors = mapOf(
            HttpStatusCode.BadRequest to "INVALID_RUC", HttpStatusCode.NotFound to "DOCUMENT_NOT_FOUND",
            HttpStatusCode.TooManyRequests to "RATE_LIMITED", HttpStatusCode.BadGateway to "PROVIDER_INVALID_RESPONSE",
            HttpStatusCode.ServiceUnavailable to "PROVIDER_UNAVAILABLE"
        )
        for ((status, code) in errors) {
            val client = GymVipHttpClient.create(MockEngine {
                respond("""{"success":false,"code":"$code","retryable":true,"message":"https://example.test/internal"}""",
                    status, headersOf(HttpHeaders.ContentType, "application/json"))
            }, TestSession(), false)
            try {
                val result = SaasExperienceApi(client).lookupCompanyRuc("20123456786").getOrThrow()
                assertFalse(result.success)
                assertEquals(code, result.code)
                assertTrue(result.retryable)
                assertFalse(result.toString().contains("https://"))
            } finally { client.close() }
        }
    }

    @Test fun invalidRucDoesNotSendAndUnstructuredErrorDoesNotReturnItsText() = runTest {
        var calls = 0
        val client = GymVipHttpClient.create(MockEngine {
            calls++
            respond("""{"message":"Internal debug"}""", HttpStatusCode.ServiceUnavailable,
                headersOf(HttpHeaders.ContentType, "application/json"))
        }, TestSession(), false)
        try {
            val api = SaasExperienceApi(client)
            assertTrue(api.lookupCompanyRuc("20123456789").isFailure)
            assertEquals(0, calls)
            val error = api.lookupCompanyRuc("20123456786").exceptionOrNull()
            assertNotNull(error)
            assertFalse(error.toString().contains("Internal debug"))
            assertEquals(1, calls)
        } finally { client.close() }
    }

    private class TestSession : SecureTokenStore {
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) = Unit
        override suspend fun getAccessToken() = "test-session"
        override suspend fun getRefreshToken(): String? = null
        override suspend fun getAccountId() = "test-account"
        override suspend fun clear() = Unit
        override suspend fun saveRememberedIdentifier(identifier: String) = Unit
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() = Unit
    }
}
