package com.gymvip.mobile.features.saas

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import kotlin.test.*

class WellnessWeekStoreTest {
    @Test fun pendingWeeksRemainPrivateAndSurviveRemoteRefresh() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val store = WellnessWeekStore(GymVipDatabase(driver))
            val local = WeeklyTrainingPlanDto("local-week-one", "Mi semana", "SALUD_ACTIVA")
            store.save("member-a", local, true)
            assertTrue(store.plans("member-b").isEmpty())
            assertEquals(local, store.merge("member-a", emptyList()).single())
            val confirmed = local.copy(id = "remote-week-id")
            store.save("member-a", confirmed, false, local.id)
            assertEquals(listOf(confirmed), store.plans("member-a"))
            assertFalse(store.entries("member-a").single().pending)
        } finally { driver.close() }
    }
    @Test fun unsentEditsAreNotOverwrittenByAnOlderServerCopy() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val store = WellnessWeekStore(GymVipDatabase(driver))
            val remote = WeeklyTrainingPlanDto("week-one", "Antes", "SALUD_ACTIVA")
            store.merge("a", listOf(remote))
            store.save("a", remote.copy(title = "Cambios locales"), true)
            assertEquals("Cambios locales", store.merge("a", listOf(remote)).single().title)
        } finally { driver.close() }
    }
}
