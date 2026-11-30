package com.gymvip.mobile.presentation.navigation

import com.gymvip.mobile.domain.model.AccountCapabilities
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountNavigationTest {
    @Test
    fun technicalDiagnosticsAreExclusiveToPlatformAdministrator() {
        listOf("CLIENTE", "GERENTE_SEDE", "ENTRENADOR", "ADMIN_EMPRESA", "SOPORTE_PLATAFORMA").forEach {
            assertFalse(AccountCapabilities(listOf(it)).canViewTechnicalDiagnostics, it)
        }
        assertTrue(AccountCapabilities(listOf("ROLE_SUPER_ADMIN")).canViewTechnicalDiagnostics)
    }

    @Test
    fun staffCanReachOnlyTrainingViewsTheirServerPermissionsAuthorize() {
        val coach = AccountCapabilities(listOf("ENTRENADOR"), listOf("training.routines.read", "training.classes.roster"))
        assertTrue(MainTab.TRAINING in coach.mainTabs())
        assertTrue(coach.canViewExerciseLibrary)
        assertTrue(coach.canViewClasses)
        assertFalse(MainTab.CATALOG in coach.mainTabs())
        val manager = AccountCapabilities(listOf("GERENTE_SEDE"), listOf("training.classes.manage"))
        assertTrue(MainTab.STAFF_OPERATIONS in manager.mainTabs())
        assertTrue(manager.canViewClasses)
        assertFalse(manager.canViewExerciseLibrary)
        assertFalse(MainTab.TRAINING in AccountCapabilities(listOf("ENTRENADOR"), emptyList()).mainTabs())
        assertFalse(MainTab.TRAINING in AccountCapabilities(listOf("SUPER_ADMIN"), listOf("training.classes.manage")).mainTabs())
    }

    @Test
    fun clientTrainingAndMembershipRemainAvailableWithoutStaffPermissions() {
        val client = AccountCapabilities(listOf("CLIENTE"), emptyList())
        assertTrue(MainTab.MEMBERSHIP in client.mainTabs())
        assertTrue(MainTab.TRAINING in client.mainTabs())
        assertTrue(MainTab.CATALOG in client.mainTabs())
        assertFalse(MainTab.MEMBERSHIP in AccountCapabilities(listOf("GERENTE_SEDE"), emptyList()).mainTabs())
    }

    @Test fun staffManagementRequiresServerPermissionsAndCannotLeakToMember() {
        val reception=AccountCapabilities(listOf("RECEPCION"),listOf("members.read","orders.dispatch"))
        assertTrue(MainTab.STAFF_MEMBERS in reception.mainTabs())
        assertFalse(MainTab.STAFF_MANAGEMENT in reception.mainTabs())
        val manager=AccountCapabilities(listOf("GERENTE_SEDE"),listOf("members.read","employees.read","reports.read"))
        assertTrue(MainTab.STAFF_MANAGEMENT in manager.mainTabs())
        assertFalse(MainTab.MEMBERSHIP in manager.mainTabs())
        assertFalse(AccountCapabilities(listOf("CLIENTE"),listOf("employees.read")).canManageBranch)
        assertFalse(AccountCapabilities(listOf("SUPER_ADMIN"),listOf("employees.read")).isBranchOperator)
    }
}
