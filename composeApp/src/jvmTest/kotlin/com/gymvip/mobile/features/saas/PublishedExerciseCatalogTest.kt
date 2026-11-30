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
            val loaded = library.loadCatalog("a")
            val exercise = loaded.single { it.id == "server-exercise-id" }
            assertTrue(loaded.size > 1000, "El catálogo completo sigue disponible junto a los publicados")
            assertEquals("server-exercise-id", exercise.id)
            assertEquals(listOf("Instrucción del gimnasio"), exercise.steps)
            assertEquals("Precaución publicada", exercise.attribution)
            offline = true
            assertEquals(loaded, library.loadCatalog("a"))
            val otherAccount = library.loadCatalog("b")
            assertTrue(otherAccount.size > 1000)
            assertFalse(otherAccount.any { it.id == exercise.id }, "La caché del servidor no se comparte entre cuentas")
        } finally { client.close(); driver.close() }
    }
}
