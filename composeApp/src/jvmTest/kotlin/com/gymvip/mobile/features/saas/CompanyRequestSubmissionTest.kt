package com.gymvip.mobile.features.saas

import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CompanyRequestSubmissionTest {
    @Test fun legalDocumentsUsePublishedCodesAndMarkdown() = runTest {
        val client = GymVipHttpClient.create(engine = MockEngine {
            respond("""[{"documentCode":"TERMS_OF_SERVICE","version":"v2.1-2026-11-29","title":"Términos","contentMarkdown":"Contenido vigente"},{"documentCode":"PRIVACY_POLICY","version":"v2.0-2026","title":"Privacidad","contentMarkdown":"Protección de datos"}]""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val docs = SaasExperienceApi(client, "https://example.test").publicLegalDocuments().getOrThrow()
            assertEquals("v2.1-2026-11-29", docs.first { it.documentCode == "TERMS_OF_SERVICE" }.version)
            assertEquals("Protección de datos", docs.first { it.documentCode == "PRIVACY_POLICY" }.contentMarkdown)
        } finally { client.close() }
    }
    private fun request(accepted: Boolean = true) = CompanyAffiliationRequest(
        businessName = "Empresa de prueba", ruc = "20123456789", city = "Lima", district = "Surco",
        contactName = "Contacto", contactEmail = "prueba@example.test", contactPhone = "+51912345678",
        legalAccepted = accepted, legalVersion = "version-from-server"
    )

    @Test fun submitsNativeFormAndPreservesTrackingCode() = runTest {
        val code = "GYM-" + "B".repeat(28)
        val client = GymVipHttpClient.create(engine = MockEngine { call ->
            assertEquals(HttpMethod.Post, call.method)
            assertEquals("/api/v1/public/company-requests", call.url.encodedPath)
            respond("""{"trackingCode":"$code","status":"RECIBIDA"}""", HttpStatusCode.Created,
                headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val submitted = SaasExperienceApi(client, "https://example.test").submitCompanyRequest(request()).getOrThrow()
            assertEquals(code, submitted.trackingCode)
            assertEquals("RECIBIDA", submitted.status)
        } finally { client.close() }
    }

    @Test fun neverSendsMissingConsentOrInvalidRuc() = runTest {
        var calls = 0
        val client = GymVipHttpClient.create(engine = MockEngine { calls++; respond("{}") })
        try {
            val api = SaasExperienceApi(client, "https://example.test")
            assertTrue(api.submitCompanyRequest(request(false)).isFailure)
            assertTrue(api.submitCompanyRequest(request().copy(ruc = "123")).isFailure)
            assertTrue(api.submitCompanyRequest(request().copy(legalVersion = "")).isFailure)
            assertEquals(0, calls)
        } finally { client.close() }
    }
}
