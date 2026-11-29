package com.gymvip.mobile.features.saas

import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.domain.model.AccountCapabilities
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommercialChangesTest {
    @Test
    fun effectiveDateUsesLimaOffsetAndInvalidDateIsNotInvented() {
        assertEquals("2026-12-19 19:00 · Lima", commercialDateLabel("2026-12-20T00:00:00Z"))
        assertEquals("Fecha pendiente de confirmar", commercialDateLabel("invalid"))
    }

    @Test
    fun onlyCompanyAdministratorCanAcceptAndMixedClientContextCannot() {
        assertTrue(AccountCapabilities(listOf("ADMIN_EMPRESA")).canReviewCommercialChanges)
        assertTrue(AccountCapabilities(listOf("ROLE_ADMIN")).canReviewCommercialChanges)
        listOf("CLIENTE", "SUPER_ADMIN", "SOPORTE_PLATAFORMA", "GERENTE_GENERAL", "GERENTE_SEDE",
            "RECEPCION", "ENTRENADOR", "CONTADOR", "AUDITOR_EMPRESA", "RECURSOS_HUMANOS").forEach {
            assertFalse(AccountCapabilities(listOf(it)).canReviewCommercialChanges, it)
        }
        assertFalse(AccountCapabilities(listOf("ADMIN_EMPRESA", "CLIENTE")).canReviewCommercialChanges)
    }

    @Test
    fun explicitPermissionsOverrideLegacyCatalogNavigationAndSupportStaysRestricted() {
        assertFalse(AccountCapabilities(listOf("ADMIN_EMPRESA"), emptyList()).canBrowseCatalog)
        assertTrue(AccountCapabilities(listOf("CLIENTE"), emptyList()).canBrowseCatalog)
        assertTrue(AccountCapabilities(listOf("GERENTE_SEDE"), listOf("supplements.stock.read")).canBrowseCatalog)
        assertFalse(AccountCapabilities(listOf("SOPORTE_PLATAFORMA")).canBrowseCatalog)
        assertFalse(AccountCapabilities(listOf("CONTADOR")).canBrowseCatalog)
        assertTrue(AccountCapabilities(listOf("RECEPCION")).canBrowseCatalog)
        assertFalse(AccountCapabilities(listOf("UNRECOGNIZED")).canBrowseCatalog)
    }

    @Test
    fun commercialApiPreservesVersionAndTermsAcceptanceAndUsesOwnCompanyScope() = runTest {
        val paths = mutableListOf<String>()
        val payloads = mutableListOf<String>()
        val engine = MockEngine { request ->
            paths += request.url.encodedPath
            assertEquals("", request.url.encodedQuery)
            (request.body as? TextContent)?.let { payloads += it.text }
            if (request.url.encodedPath.endsWith("/commercial-changes")) {
                respond("""[{"id":"change-1","organizationId":"org-1","version":2,"status":"PROPOSED","motive":"Más sedes","termsText":"Condiciones v2","percentageRate":0.03,"maxBranches":3,"maxUsers":20,"effectiveAt":"2026-12-20T00:00:00Z","createdAt":"2026-11-29T00:00:00Z"}]""",
                    HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            } else respond("", HttpStatusCode.NoContent)
        }
        val client = GymVipHttpClient.create(engine = engine)
        try {
            val api = SaasExperienceApi(client, "https://example.test")
            assertEquals(2, api.listCommercialChanges().getOrThrow().single().version)
            api.acceptCommercialChange("change-1", 2).getOrThrow()
            api.questionCommercialChange("change-1", "Necesito aclarar los límites.").getOrThrow()
            assertEquals(listOf("/api/v1/organization/commercial-changes",
                "/api/v1/organization/commercial-changes/change-1/accept",
                "/api/v1/organization/commercial-changes/change-1/questions"), paths)
            val accepted = Json.parseToJsonElement(payloads[0]).jsonObject
            assertEquals("2", accepted.getValue("version").jsonPrimitive.content)
            assertEquals("true", accepted.getValue("termsAccepted").jsonPrimitive.content)
            assertEquals("Necesito aclarar los límites.",
                Json.parseToJsonElement(payloads[1]).jsonObject.getValue("message").jsonPrimitive.content)
        } finally { client.close() }
    }

    @Test
    fun staleVersionAndForbiddenAreNotReportedAsSuccessfulAcceptance() = runTest {
        for (status in listOf(HttpStatusCode.Conflict, HttpStatusCode.Forbidden)) {
            val client = GymVipHttpClient.create(engine = MockEngine {
                respond("""{"message":"La propuesta requiere una revisión actualizada."}""", status,
                    headersOf(HttpHeaders.ContentType, "application/json"))
            })
            try {
                assertTrue(SaasExperienceApi(client, "https://example.test").acceptCommercialChange("change-1", 1).isFailure)
            } finally { client.close() }
        }
    }
}
