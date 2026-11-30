package com.gymvip.mobile.features.saas

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.repository.ConfigRepositoryImpl
import com.gymvip.mobile.features.exercises.ExerciseCatalogRepository
import com.gymvip.mobile.features.journal.JournalRepository
import com.gymvip.mobile.features.training.EnterpriseTrainingApi
import com.gymvip.mobile.features.training.EnterpriseTrainingRepository
import com.gymvip.mobile.features.training.WorkoutSetPayload
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class TrainingPreferencesIsolationTest {
    @Test fun favoritesGoalsAndPreviousWeightsRemainPrivateAcrossAccountsAndRestarts() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val client = GymVipHttpClient.create(engine = MockEngine { error("Local preferences must not call network") })
        try {
            GymVipDatabase.Schema.create(driver)
            val db = GymVipDatabase(driver)
            val journal = JournalRepository(db)
            val training = EnterpriseTrainingRepository(EnterpriseTrainingApi(client), db, ConfigRepositoryImpl(db))
            val favorites = ExerciseCatalogRepository(db, training)
            favorites.toggleFavorite("a", "0043")
            journal.setWeeklyGoal("a", 5)
            training.rememberLastWorkoutWeights("a", listOf(WorkoutSetPayload("id-one", "Sentadilla", 1, 10, 42.5)))
            assertEquals(setOf("0043"), ExerciseCatalogRepository(db, training).favorites("a"))
            assertEquals(5, JournalRepository(db).weeklyGoal("a"))
            assertEquals(42.5, training.lastWeightKg("a", "id-one", "Sentadilla"))
            assertTrue(favorites.favorites("b").isEmpty())
            assertEquals(3, journal.weeklyGoal("b"))
            assertNull(training.lastWeightKg("b", "id-one", "Sentadilla"))
            training.rememberLastWorkoutWeights("a", listOf(WorkoutSetPayload("id-one", "Sentadilla", 1, 10, 0.0)))
            assertEquals(0.0, training.lastWeightKg("a", "id-one", "Sentadilla"))
            assertFailsWith<IllegalArgumentException> { journal.setWeeklyGoal("a", 8) }
            assertFailsWith<IllegalArgumentException> { favorites.favorites("") }
        } finally { client.close(); driver.close() }
    }
}
