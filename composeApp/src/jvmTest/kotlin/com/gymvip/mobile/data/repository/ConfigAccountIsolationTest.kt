package com.gymvip.mobile.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.domain.model.AccountStatus
import com.gymvip.mobile.domain.model.MemberProfile
import com.gymvip.mobile.presentation.viewmodel.AuthUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConfigAccountIsolationTest {
    @Test fun verifiedDirectoryAccountKeepsItsPreferredBranchAcrossMemberAndLogoutTransitions() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        try {
            val database = GymVipDatabase(driver)
            val repo = ConfigRepositoryImpl(database)
            val member = MemberProfile("member-a", "member@example.test", "Socio", "Prueba", "DNI", "", null,
                AccountStatus.ACTIVO, "2026-11-29T00:00:00Z", listOf("CLIENTE"))
            val memberState = AuthUiState(isAuthenticated = true, authenticatedProfile = member)
            repo.setActiveAccount(memberState.preferenceAccountId)
            repo.setPreferredBranch("branch-member", "Sede socio")

            val directoryState = AuthUiState(directoryOnly = true, directoryAccountId = "prospect-b")
            repo.setActiveAccount(directoryState.preferenceAccountId)
            repo.setPreferredBranch("branch-directory", "Sede prospecto")
            assertEquals("Sede prospecto", repo.getPreferredBranchName().first())
            val reopened = ConfigRepositoryImpl(database)
            reopened.setActiveAccount(directoryState.preferenceAccountId)
            assertEquals("branch-directory", reopened.getPreferredBranch().first()?.id)

            repo.setActiveAccount(memberState.preferenceAccountId)
            assertEquals("Sede socio", repo.getPreferredBranchName().first())
            repo.setActiveAccount(directoryState.preferenceAccountId)
            assertEquals("Sede prospecto", repo.getPreferredBranchName().first())

            val loggedOut = AuthUiState(directoryAccountId = "stale-prospect", authenticatedProfile = member)
            assertEquals(null, loggedOut.preferenceAccountId)
            repo.setActiveAccount(loggedOut.preferenceAccountId)
            assertEquals(null, repo.getPreferredBranch().first())
            repo.setPreferredBranch("guest-branch", "No debe guardarse")
            repo.setActiveAccount(directoryState.preferenceAccountId)
            assertEquals("Sede prospecto", repo.getPreferredBranchName().first())
            repo.resetAllPreferences()
            assertEquals(null, repo.getPreferredBranch().first())
            assertEquals(null, AuthUiState(directoryOnly = true, directoryAccountId = " ").preferenceAccountId)
        } finally { driver.close() }
    }

    @Test fun agreedThemesPersistWithoutLeakingBetweenAccounts() = runTest {
        val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        try {
            val db=GymVipDatabase(driver)
            val repo=ConfigRepositoryImpl(db)
            repo.setActiveAccount("member-a")
            repo.setThemePreference("BLUE_DARK")
            repo.setActiveAccount("member-b")
            assertEquals("SYSTEM",repo.getThemePreference().first())
            repo.setThemePreference("LIGHT")
            val reopened=ConfigRepositoryImpl(db)
            reopened.setActiveAccount("member-a")
            assertEquals("BLUE_DARK",reopened.getThemePreference().first())
            reopened.setActiveAccount("member-b")
            assertEquals("LIGHT",reopened.getThemePreference().first())
        } finally { driver.close() }
    }
    @Test fun fontScaleAndSavedTimestampIsolatePerAccountAndResetExplicitly() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        try {
            val db = GymVipDatabase(driver)
            val repo = ConfigRepositoryImpl(db)
            repo.setActiveAccount("account-1")
            assertEquals(0f, repo.getFontScale().first())
            repo.setFontScale(1.30f)
            assertTrue((repo.getLastSavedEpochMs().first() ?: 0L) > 0L)

            repo.setActiveAccount("account-2")
            assertEquals(0f, repo.getFontScale().first())
            assertEquals(null, repo.getLastSavedEpochMs().first())

            repo.setActiveAccount("account-1")
            assertEquals(1.30f, repo.getFontScale().first())
            repo.resetAllPreferences()
            assertEquals(0f, repo.getFontScale().first())
            assertEquals("SYSTEM", repo.getThemePreference().first())
        } finally { driver.close() }
    }
    @Test fun deviceOnboardingRemainsSharedAndBiometricsRemainPerAccount() = runTest {
        val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        try {
            val repo=ConfigRepositoryImpl(GymVipDatabase(driver))
            repo.setActiveAccount("member-a")
            repo.setBooleanPreference("onboarding_completed",true)
            repo.setBooleanPreference("biometric_lock_enabled",true)
            repo.setActiveAccount("member-b")
            assertTrue(repo.getBooleanPreference("onboarding_completed",false))
            assertEquals(false,repo.getBooleanPreference("biometric_lock_enabled",false))
        } finally { driver.close() }
    }
}
