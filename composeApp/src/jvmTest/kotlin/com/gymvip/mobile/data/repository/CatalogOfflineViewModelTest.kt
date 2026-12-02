package com.gymvip.mobile.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.remote.api.CatalogApi
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.domain.usecase.GetCatalogUseCase
import com.gymvip.mobile.presentation.viewmodel.CatalogViewModel
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.test.*
import kotlinx.coroutines.flow.first
import kotlin.test.*

class CatalogOfflineViewModelTest {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun cachedProductsRemainVisibleAfterNetworkFailureAndRecreation() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val db = GymVipDatabase(driver)
        db.gymVipDatabaseQueries.insertOrReplaceProduct("cached", "Creatina", "Descripción", "SUPLEMENTO", 12900, 0, null, null, "2026-12-01T10:00:00Z")
        val client = GymVipHttpClient.create(MockEngine { throw java.io.IOException("offline") }, enableLogging = false)
        try {
            val useCase = GetCatalogUseCase(CatalogRepositoryImpl(CatalogApi(client), db))
            val vm = CatalogViewModel(useCase, backgroundScope)
            runCurrent()
            // The SQLDelight observer executes its reads on Dispatchers.Default.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { kotlinx.coroutines.withTimeout(5000) { vm.uiState.first { it.products.isNotEmpty() } } }
            assertEquals("cached", vm.uiState.value.products.single().id)
            vm.refresh(); runCurrent()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { kotlinx.coroutines.withTimeout(5000) { vm.uiState.first { !it.isLoading && it.errorMessage != null } } }
            assertEquals("cached", vm.uiState.value.products.single().id)
            assertNotNull(vm.uiState.value.errorMessage)
        } finally { client.close(); driver.close() }
    }
}
