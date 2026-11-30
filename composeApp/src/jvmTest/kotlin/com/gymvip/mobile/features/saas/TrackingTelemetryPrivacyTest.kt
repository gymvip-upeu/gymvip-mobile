package com.gymvip.mobile.features.saas

import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.telemetry.GlobalNetworkTracker
import com.gymvip.mobile.telemetry.NetworkPerformanceTracker
import com.gymvip.mobile.telemetry.NetworkTraceHandle
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TrackingTelemetryPrivacyTest {
    @Test fun trackingCapabilityReachesOnlyTheApiAndNeverNetworkMetrics() = runTest {
        val code = "GYM-1234567890123456789012345678"
        var actualPath: String? = null
        var metricUrl: String? = null
        val previous = GlobalNetworkTracker.tracker
        GlobalNetworkTracker.tracker = object : NetworkPerformanceTracker {
            override fun startTrace(url: String, httpMethod: String): NetworkTraceHandle {
                metricUrl = url
                return object : NetworkTraceHandle {
                    override fun stop(httpStatusCode: Int, responseSizeBytes: Long) {}
                    override fun recordError(throwable: Throwable) {}
                }
            }
        }
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            actualPath = request.url.encodedPath
            respond("""{"trackingCode":"$code","status":"RECIBIDA"}""", HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"))
        }, enableLogging = false)
        try {
            SaasExperienceApi(client, "https://example.test").trackCompanyRequest(code).getOrThrow()
            assertEquals("/api/v1/public/company-requests/$code", actualPath)
            assertEquals("https://example.test/api/v1/public/company-requests/{trackingCode}", metricUrl)
        } finally {
            client.close()
            GlobalNetworkTracker.tracker = previous
        }
    }
}
