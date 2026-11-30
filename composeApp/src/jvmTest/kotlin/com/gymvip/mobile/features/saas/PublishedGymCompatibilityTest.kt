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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PublishedGymCompatibilityTest {
    @Test fun livePublishedGymContractParsesWithoutSessionOrFilters() = runTest {
        val fixture = checkNotNull(javaClass.getResource("/public-gyms.json")).readText()
        val client = GymVipHttpClient.create(engine = MockEngine { call ->
            assertEquals("/api/v1/public/gyms", call.url.encodedPath)
            assertEquals("", call.url.encodedQuery)
            assertNull(call.headers[HttpHeaders.Authorization])
            respond(fixture, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val gyms = SaasExperienceApi(client, "https://example.test").listPublicGymsShowcase().getOrThrow()
            assertTrue(gyms.isNotEmpty())
            assertEquals("vip-center-fit", gyms.first().code)
            assertEquals(2, gyms.first().branches.size)
            assertEquals("Miraflores", gyms.first().branches.first().district)
        } finally { client.close() }
    }
}
