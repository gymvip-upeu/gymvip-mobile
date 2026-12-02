package com.gymvip.mobile.features.saas

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.repository.ConfigRepositoryImpl
import com.gymvip.mobile.features.exercises.ExerciseCatalogRepository
import com.gymvip.mobile.features.training.EnterpriseTrainingApi
import com.gymvip.mobile.features.training.EnterpriseTrainingRepository
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ExerciseReferenceLibraryTest {
    @Test fun packagedTextRemainsAvailableOfflineWithoutUnlicensedMediaOrCrossAccountFavorites() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val client = GymVipHttpClient.create(engine=MockEngine { throw java.io.IOException("offline") },enableLogging=false)
        try {
            GymVipDatabase.Schema.create(driver)
            val db = GymVipDatabase(driver)
            val library = ExerciseCatalogRepository(db,EnterpriseTrainingRepository(EnterpriseTrainingApi(client),db,ConfigRepositoryImpl(db)))
            val guides = library.loadCatalog("owner")
            assertEquals(1324,guides.size)
            assertEquals(1324,guides.map { it.id }.toSet().size)
            assertTrue(guides.all { it.id.startsWith("reference:") && it.imagePath.isBlank() && it.gifPath.isBlank() })
            assertTrue(guides.all { it.nameEs.isNotBlank() && it.attribution.contains("MIT") })
            library.toggleFavorite("owner",guides.first().id)
            assertEquals(setOf(guides.first().id),library.favorites("owner"))
            assertTrue(library.favorites("other").isEmpty())
            assertTrue(runCatching { library.loadCatalog("other",includeReference=false) }.isFailure)
        } finally { client.close(); driver.close() }
    }
}
