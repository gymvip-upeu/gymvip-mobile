package com.gymvip.mobile.data.remote

import com.gymvip.mobile.data.remote.api.BackendEndpointPolicy
import com.gymvip.mobile.data.remote.api.AuthApi
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.dto.LoginRequestDto
import com.gymvip.mobile.domain.error.AppError
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.Url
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
            assertEquals("$azure/api/v1/auth/login", requested)
            if (!com.gymvip.mobile.util.isDevelopmentBuild) {
                GymVipHttpClient.baseUrl = "https://gymvip-backend.onrender.com"
                assertEquals(azure, GymVipHttpClient.baseUrl)
            }
        } finally { client.close(); GymVipHttpClient.baseUrl = previous }
    }
    @Test fun actualAuthApiMapsTimeoutBeforeReturningItToLoginUi() = runTest {
        val client = GymVipHttpClient.create(engine = MockEngine {
            throw HttpRequestTimeoutException("$azure/api/v1/auth/login", 60000)
        }, enableLogging = false)
        try {
            val error = AuthApi(client, azure).login(LoginRequestDto("qa@example.test", "dummy-only")).exceptionOrNull()
            assertTrue(error is AppError.Network)
            assertFalse(error.message.orEmpty().contains("https://"))
            assertFalse(error.message.orEmpty().contains("60000"))
        } finally { client.close() }
    }
}
