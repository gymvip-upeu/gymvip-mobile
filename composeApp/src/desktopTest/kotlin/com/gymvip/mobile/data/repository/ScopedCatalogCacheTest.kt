package com.gymvip.mobile.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.CatalogApi
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.usecase.GetCatalogUseCase
import com.gymvip.mobile.presentation.viewmodel.CatalogViewModel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.first
import kotlin.test.*

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScopedCatalogCacheTest {
    private class Store : SecureTokenStore {
        var account = "a"
        override suspend fun getAccountId() = account
        override suspend fun getAccessToken() = "token-" + account
        override suspend fun getRefreshToken(): String? = null
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) {}
        override suspend fun clear() {}
        override suspend fun saveRememberedIdentifier(identifier: String) {}
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() {}
    }
    private val previous = GymVipHttpClient.baseUrl
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    private val db = GymVipDatabase(driver).also { GymVipDatabase.Schema.create(driver) }
    private val tokens = Store()
    private var offline = false
    private var forbidden = false
    private var changeAccountDuringFetch = false
    private val image = "/api/v1/catalog/supplements/11111111-1111-4111-8111-111111111111/images/22222222-2222-4222-8222-222222222222?thumbnail=true"
    private val client = GymVipHttpClient.create(engine = MockEngine { request ->
        if (offline) throw AppError.Network("offline")
        if (forbidden) return@MockEngine respond("{}", HttpStatusCode.Forbidden, headersOf(HttpHeaders.ContentType, "application/json"))
        if (request.url.encodedPath.endsWith("/products")) {
            if (changeAccountDuringFetch) tokens.account = "b"
            respond("""[{"id":"p1","name":"Creatina","description":"Descripción completa","category":"CREATINA","pricePen":159,"brand":"Marca","availability":"DISPONIBLE","presentation":"Pote","netContent":"300 g","offer":{"id":"offer","name":"Oferta","description":"Promo","conditions":"Condiciones","pricePen":149,"startDate":"2026-12-01","endDate":"2026-12-31"}}]""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        } else respond("thumbnail-bytes", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/png"))
    }, enableLogging = false)
    private val repository = CatalogRepositoryImpl(CatalogApi(client), db, tokens)

    @BeforeTest fun setup() { GymVipHttpClient.baseUrl = "https://catalog.example.test" }
    @AfterTest fun close() { client.close(); driver.close(); GymVipHttpClient.baseUrl = previous }

    @Test fun cachedCatalogKeepsBrandCategoryAvailabilityAndOfferAcrossRepositoryRestart() = runTest {
        repository.refreshCatalog().getOrThrow()
        offline = true
        val recovered = CatalogRepositoryImpl(CatalogApi(client), db, tokens).cachedProducts().single()
        assertEquals("Marca", recovered.brand)
        assertEquals("CREATINA", recovered.catalogCategory)
        assertEquals("DISPONIBLE", recovered.availability)
        assertEquals("Descripción completa", recovered.description)
        assertEquals(14900L, recovered.currentPrice.cents)
        assertEquals("Condiciones", recovered.offer?.conditions)
    }

    @Test fun cacheAndThumbnailsAreIsolatedByAccountAndBackend() = runTest {
        repository.refreshCatalog().getOrThrow()
        repository.getThumbnail(image)
        tokens.account = "b"
        assertTrue(repository.cachedProducts().isEmpty())
        offline = true
        assertFailsWith<AppError.Network> { repository.getThumbnail(image) }
        tokens.account = "a"
        assertEquals("thumbnail-bytes", repository.getThumbnail(image).decodeToString())
        GymVipHttpClient.baseUrl = "https://another.example.test"
        assertTrue(repository.cachedProducts().isEmpty())
        assertFailsWith<AppError.Network> { repository.getThumbnail(image) }
    }

    @Test fun cachedProductsRemainVisibleOnNetworkFailureAndCannotBypassForbidden() = runTest {
        repository.refreshCatalog().getOrThrow()
        offline = true
        val viewModel = CatalogViewModel(GetCatalogUseCase(repository), this)
        viewModel.refresh()
        viewModel.uiState.first { !it.isLoading }
        assertEquals(1, viewModel.uiState.value.products.size)
        assertTrue(viewModel.uiState.value.usingCache)
        assertTrue(viewModel.uiState.value.isOffline)
        offline = false
        forbidden = true
        viewModel.refresh()
        viewModel.uiState.first { !it.isLoading }
        assertTrue(viewModel.uiState.value.products.isEmpty())
        assertFalse(viewModel.uiState.value.usingCache)
        assertFalse(viewModel.uiState.value.isOffline)
    }

    @Test fun authorizationFailureNeverReturnsAnOldThumbnail() = runTest {
        repository.getThumbnail(image)
        forbidden = true
        assertFailsWith<AppError.Forbidden> { repository.getThumbnail(image) }
    }

    @Test fun accountChangeDuringFetchCannotWriteAnotherAccountsSnapshot() = runTest {
        changeAccountDuringFetch = true
        assertFailsWith<CancellationException> { repository.refreshCatalog() }
        assertTrue(repository.cachedProducts().isEmpty())
        tokens.account = "a"
        assertTrue(repository.cachedProducts().isEmpty())
    }
}
