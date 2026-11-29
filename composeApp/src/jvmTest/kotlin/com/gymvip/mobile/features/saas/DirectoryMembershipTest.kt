package com.gymvip.mobile.features.saas

import com.gymvip.mobile.data.remote.api.GymVipHttpClient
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

class DirectoryMembershipTest {
    @Test
    fun currentPurchaseIsRecoveredWithoutStartingAnotherPayment() = runTest {
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            assertEquals("/api/v1/directory/membership-intents/current", request.url.encodedPath)
            assertEquals("GET", request.method.value)
            respond("""{"id":"intent-1","status":"REVIEW","amountPen":120,"membershipActivated":false}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val payment = SaasExperienceApi(client, "https://example.test").getCurrentMembershipIntent().getOrThrow()
            assertEquals("intent-1", payment?.id)
            assertEquals("REVIEW", payment?.status)
            assertFalse(payment?.membershipActivated ?: true)
        } finally { client.close() }
    }

    @Test
    fun noCurrentPurchaseIsAnEmptyResult() = runTest {
        val client = GymVipHttpClient.create(engine = MockEngine {
            respond("", HttpStatusCode.NoContent)
        })
        try {
            assertEquals(null, SaasExperienceApi(client, "https://example.test").getCurrentMembershipIntent().getOrThrow())
        } finally { client.close() }
    }

    @Test
    fun branchPlansUseAuthoritativePublishedCatalogAndSupportMissingBenefits() = runTest {
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            assertEquals("/api/v1/public/branches/branch-1/membership-plans", request.url.encodedPath)
            respond("""[{"id":"plan-1","planVersionId":"version-1","name":"Mensual","pricePen":120.50,"durationDays":30,"benefits":null}]""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val plan = SaasExperienceApi(client, "https://example.test").listMembershipPlans("branch-1").getOrThrow().single()
            assertEquals(120.50, plan.pricePen)
            assertEquals(30, plan.durationDays)
            assertEquals("version-1", plan.planVersionId)
            assertEquals(null, plan.benefits)
        } finally { client.close() }
    }

    @Test
    fun checkoutPreservesIdempotencyAndRequiresExplicitConsent() = runTest {
        var calls = 0
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            calls++
            assertEquals("/api/v1/directory/membership-intents", request.url.encodedPath)
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals("request-1", body.getValue("requestId").jsonPrimitive.content)
            assertEquals("branch-1", body.getValue("branchId").jsonPrimitive.content)
            assertEquals("plan-1", body.getValue("planId").jsonPrimitive.content)
            assertEquals("version-1", body.getValue("planVersionId").jsonPrimitive.content)
            assertEquals("true", body.getValue("termsAccepted").jsonPrimitive.content)
            respond("""{"id":"intent-1","status":"PENDING","paymentUrl":"https://checkout.culqi.com/pay","expiresAt":"2026-11-29T20:00:00Z","amountPen":120.00,"membershipActivated":false}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val api = SaasExperienceApi(client, "https://example.test")
            assertTrue(api.createMembershipIntent(CreateMembershipIntentRequest("request-1", "branch-1", "plan-1", "version-1", false)).isFailure)
            val request = CreateMembershipIntentRequest("request-1", "branch-1", "plan-1", "version-1", true)
            val first = api.createMembershipIntent(request).getOrThrow()
            val retry = api.createMembershipIntent(request).getOrThrow()
            assertEquals(first.id, retry.id)
            assertFalse(first.membershipActivated)
            assertEquals(2, calls)
        } finally { client.close() }
    }

    @Test
    fun paymentReturnDoesNotReplaceAuthoritativeActivationState() = runTest {
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            assertEquals("/api/v1/directory/membership-intents/intent-1", request.url.encodedPath)
            respond("""{"id":"intent-1","status":"REVIEW","amountPen":120,"membershipActivated":false}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val intent = SaasExperienceApi(client, "https://example.test").getMembershipIntent("intent-1").getOrThrow()
            assertEquals("REVIEW", intent.status)
            assertFalse(intent.membershipActivated)
        } finally { client.close() }
    }

    @Test
    fun expiredPaymentNeverActivatesMembership() = runTest {
        val client = GymVipHttpClient.create(engine = MockEngine {
            respond("""{"id":"intent-1","status":"EXPIRED","amountPen":120,"membershipActivated":false}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val intent = SaasExperienceApi(client, "https://example.test").getMembershipIntent("intent-1").getOrThrow()
            assertEquals("EXPIRED", intent.status)
            assertFalse(intent.membershipActivated)
        } finally { client.close() }
    }
}
