package com.gymvip.mobile.data.mapper

import com.gymvip.mobile.data.remote.dto.OwnAccessPeriodDto
import com.gymvip.mobile.data.remote.dto.OwnMembershipAccessDto
import com.gymvip.mobile.domain.error.AppError
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*

class CorporateMembershipAccessMapperTest {
    private val account="11111111-1111-4111-8111-111111111111"
    private val period=OwnAccessPeriodDto("22222222-2222-4222-8222-222222222222","Convenio QA","CORPORATE",
        "2026-12-01","2027-01-01",true,false,true,true,200)
    private fun snapshot(row:OwnAccessPeriodDto=period)=OwnMembershipAccessDto(account,
        "33333333-3333-4333-8333-333333333333","44444444-4444-4444-8444-444444444444","Sede QA",
        "2026-12-09","2026-12-09T18:00:00Z",null,listOf(row),false)

    @Test fun nomineeUnderstandsCorporateCoverageWithoutAnotherPersonsIdentity() {
        val value=snapshot().toOwnAccess(account)
        assertEquals("CORPORATE",value.periods.single().mode.name)
        assertTrue(value.periods.single().beneficiary)
        assertNull(value.periods.single().assignedMembers)
        assertEquals(200,value.periods.single().maxMembers)
    }
    @Test fun paymentAloneNeverTurnsThePayerIntoAnEligibleMember() {
        val value=snapshot(period.copy(beneficiary=false,eligibleToday=false)).toOwnAccess(account)
        assertFalse(value.periods.single().eligibleToday)
        assertTrue(value.periods.single().paid)
        assertFalse(value.periods.single().beneficiary)
    }
    @Test fun corporateLimitsAndUnexpectedSessionOrRosterDataRemainRejected() {
        for(row in listOf(period.copy(maxMembers=0),period.copy(maxMembers=201),period.copy(includedSessions=2),period.copy(assignedMembers=1))) {
            assertFailsWith<AppError.Validation> { snapshot(row).toOwnAccess(account) }
        }
        assertFailsWith<AppError.Validation> { snapshot(period.copy(mode="FAMILY",maxMembers=21)).toOwnAccess(account) }
    }
    @Test fun payerNominatedIntoTheirOwnContractKeepsServerEligibility() {
        val value=snapshot(period.copy(beneficiary=false,eligibleToday=true)).toOwnAccess(account)
        assertTrue(value.periods.single().eligibleToday)
        assertFalse(value.periods.single().beneficiary)
    }
    @Test fun cachedCorporateDtoKeepsItsOwnIdentityAndOfflineWarningState() {
        val json=Json { encodeDefaults=true }
        val value=json.decodeFromString<OwnMembershipAccessDto>(json.encodeToString(snapshot())).toOwnAccess(account,cached=true)
        assertTrue(value.isCached)
        assertEquals(account,value.accountId)
        assertEquals("CORPORATE",value.periods.single().mode.name)
    }
    @Test fun duplicatesAndForeignAccountAreStillInvalid() {
        assertFailsWith<AppError.Validation> { snapshot().copy(periods=listOf(period,period)).toOwnAccess(account) }
        assertFailsWith<AppError.Validation> { snapshot().toOwnAccess("55555555-5555-4555-8555-555555555555") }
    }
}
