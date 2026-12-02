package com.gymvip.mobile.features.saas

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.repository.ConfigRepositoryImpl
import com.gymvip.mobile.features.exercises.ExerciseCatalogRepository
import com.gymvip.mobile.features.training.EnterpriseTrainingApi
import com.gymvip.mobile.features.training.EnterpriseTrainingRepository
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class PublishedExerciseCatalogTest {
    @Test fun libraryUsesPublishedServerIdsTechniqueAndAccountScopedOfflineCache() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        var offline = false
        val client = GymVipHttpClient.create(engine = MockEngine {
            if (offline) throw java.io.IOException("offline")
            respond("""[{"id":"server-exercise-id","name":"Sentadilla publicada","muscleGroup":"Piernas","equipment":"Barra","technique":"Instrucción del gimnasio","warnings":"Precaución publicada","imageUrl":"https://example.test/licensed-image.webp"}]""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            GymVipDatabase.Schema.create(driver)
            val db = GymVipDatabase(driver)
            val training = EnterpriseTrainingRepository(EnterpriseTrainingApi(client), db, ConfigRepositoryImpl(db))
            val library = ExerciseCatalogRepository(db, training)
            val exercise = library.loadCatalog("a", includeReference = false).single()
            assertEquals("server-exercise-id", exercise.id)
            assertEquals(listOf("Instrucción del gimnasio"), exercise.steps)
            assertEquals("Precaución publicada", exercise.warningText)
            offline = true
            assertEquals(listOf(exercise), library.loadCatalog("a", includeReference = false))
            assertTrue(runCatching { library.loadCatalog("b", includeReference = false) }.isFailure)
        } finally { client.close(); driver.close() }
    }
}
