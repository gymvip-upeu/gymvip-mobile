package com.gymvip.mobile.data.remote

import com.gymvip.mobile.data.remote.api.BackendEndpointPolicy
import com.gymvip.mobile.data.remote.api.AuthApi
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.dto.LoginRequestDto
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.util.isLocalQaBuild
import io.ktor.client.request.get
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ReleaseEndpointPolicyTest {
    private val azure = "https://gymvip-api-pilot.salmonwave-b60d55e2.westus.azurecontainerapps.io"

    @Test fun releaseUsesTrustedBuildUrlAndIgnoresOldRenderOverride() {
        assertEquals(azure, BackendEndpointPolicy.resolve(azure, false, "https://gymvip-backend.onrender.com"))
        assertEquals("http://10.0.2.2:8081", BackendEndpointPolicy.resolve(azure, true, "http://10.0.2.2:8081"))
        assertFailsWith<IllegalArgumentException> { BackendEndpointPolicy.resolve("http://localhost:8081", false, null) }
        assertFailsWith<IllegalArgumentException> { BackendEndpointPolicy.resolve("https://user:pass@example.test", false, null) }
    }

    @Test fun localQaPinsTheConfiguredLoopbackAndRejectsAProductionFallback() {
        val loopback = "http://127.0.0.1:8081"
        val emulator = "http://10.0.2.2:8081"
        assertEquals(loopback, BackendEndpointPolicy.resolve(loopback, true, azure, localQa = true))
        assertEquals(emulator, BackendEndpointPolicy.resolve(emulator, true, null, localQa = true))
        assertFailsWith<IllegalArgumentException> {
            BackendEndpointPolicy.resolve(azure, true, loopback, localQa = true)
        }
        assertFailsWith<IllegalArgumentException> {
            BackendEndpointPolicy.resolve("http://127.0.0.1", true, null, localQa = true)
        }
        assertFalse(BackendEndpointPolicy.authorized(Url("$azure/api/v1/auth/login"), loopback))
        assertFalse(BackendEndpointPolicy.authorized(Url("http://127.0.0.1:8082"), loopback))
        assertTrue(BackendEndpointPolicy.authorized(Url("$loopback/api/v1/auth/login"), loopback))
    }

    @Test fun bearerOriginRequiresHttpsHostAndPortOfConfiguredBuild() {
        assertTrue(BackendEndpointPolicy.authorized(Url("$azure/api/v1/auth/me"), azure))
        assertFalse(BackendEndpointPolicy.authorized(Url("https://gymvip-backend.onrender.com/api/v1/auth/me"), azure))
        assertFalse(BackendEndpointPolicy.authorized(Url("$azure:8443/api/v1/auth/me"), azure))
        assertFalse(BackendEndpointPolicy.authorized(Url(azure.replace("https:", "http:")+"/api/v1/auth/me"), azure))
    }

    @Test fun actualClientUsesBuildEndpointIncludingReleaseVariant() = runTest {
        val previous = GymVipHttpClient.baseUrl
        GymVipHttpClient.baseUrl = azure
        var requested: String? = null
        val client = GymVipHttpClient.create(engine = MockEngine {
            requested = it.url.toString()
            respond("{}", io.ktor.http.HttpStatusCode.Unauthorized)
        }, enableLogging = false)
        try {
            AuthApi(client).login(LoginRequestDto("qa@example.test", "dummy-only"))
            val runtimeEndpoint = if (isLocalQaBuild) previous else azure
            assertEquals("$runtimeEndpoint/api/v1/auth/login", requested)
            if (isLocalQaBuild) {
                val blocked = runCatching { client.get("$azure/api/v1/auth/me") }
                assertTrue(blocked.exceptionOrNull() is AppError.Network)
                assertEquals("$runtimeEndpoint/api/v1/auth/login", requested)
            }
            if (!com.gymvip.mobile.util.isDevelopmentBuild) {
                GymVipHttpClient.baseUrl = "https://gymvip-backend.onrender.com"
                assertEquals(azure, GymVipHttpClient.baseUrl)
            }
        } finally { client.close(); GymVipHttpClient.baseUrl = previous }
    }
    @Test fun localQaDoesNotFollowRedirectToAnotherOrigin() = runTest {
        if (!isLocalQaBuild) return@runTest

        var requests = 0
        val client = GymVipHttpClient.create(engine = MockEngine {
            requests++
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "$azure/api/v1/auth/me"))
        }, enableLogging = false)
        try {
            assertEquals(HttpStatusCode.Found, client.get("${GymVipHttpClient.baseUrl}/health").status)
            assertEquals(1, requests)
        } finally {
            client.close()
        }
    }

    @Test fun actualAuthApiMapsTimeoutBeforeReturningItToLoginUi() = runTest {
        val client = GymVipHttpClient.create(engine = MockEngine {
            throw HttpRequestTimeoutException("$azure/api/v1/auth/login", 60000)
        }, enableLogging = false)
        try {
            val endpoint = if (isLocalQaBuild) GymVipHttpClient.baseUrl else azure
            val error = AuthApi(client, endpoint).login(LoginRequestDto("qa@example.test", "dummy-only")).exceptionOrNull()
            assertTrue(error is AppError.Network)
            assertFalse(error.message.orEmpty().contains("https://"))
            assertFalse(error.message.orEmpty().contains("60000"))
        } finally { client.close() }
    }
}
