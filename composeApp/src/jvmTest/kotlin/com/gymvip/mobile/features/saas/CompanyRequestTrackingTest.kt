package com.gymvip.mobile.features.saas

import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CompanyRequestTrackingTest {
    @Test
    fun trackingNormalizesOnlyValidOpaqueCodeAndPreservesServerState() = runTest {
        val code = "GYM-" + "A".repeat(28)
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            assertEquals("/api/v1/public/company-requests/$code", request.url.encodedPath)
            assertEquals("", request.url.encodedQuery)
            respond("""{"trackingCode":"$code","status":"OBSERVADA","createdAtUtc":"2026-11-29T00:00:00Z"}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val result = SaasExperienceApi(client, "https://example.test").trackCompanyRequest(" ${code.lowercase()} ").getOrThrow()
            assertEquals(code, result.trackingCode)
            assertEquals("OBSERVADA", result.status)
        } finally { client.close() }
    }

    @Test
    fun invalidCodeNeverBecomesRequestPath() = runTest {
        var calls = 0
        val client = GymVipHttpClient.create(engine = MockEngine {
            calls++
            respond("{}")
        })
        try {
            val api = SaasExperienceApi(client, "https://example.test")
            for (code in listOf("", "GYM-123", "../accounts", "GYM-" + "A".repeat(28) + "?x=1")) {
                assertTrue(api.trackCompanyRequest(code).isFailure)
            }
            assertEquals(0, calls)
        } finally { client.close() }
    }
}
