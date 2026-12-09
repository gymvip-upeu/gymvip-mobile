package com.gymvip.mobile.data.mapper

import com.gymvip.mobile.data.remote.dto.CampaignFeedDto
import com.gymvip.mobile.data.remote.dto.CampaignMessageDto
import com.gymvip.mobile.data.remote.dto.CampaignPreferenceDto
import com.gymvip.mobile.data.remote.dto.LoyaltyProgressDto
import com.gymvip.mobile.data.remote.dto.OwnLoyaltyDto
import com.gymvip.mobile.domain.error.AppError
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OwnLoyaltyMapperTest {
    private val account = "11111111-1111-4111-8111-111111111111"
    private val origin = "https://api.example.test"

    private fun snapshot() = OwnLoyaltyDto(
        accountId = account,
        clientId = "22222222-2222-4222-8222-222222222222",
        organizationId = "33333333-3333-4333-8333-333333333333",
        branchId = "44444444-4444-4444-8444-444444444444",
        branchName = "Sede de prueba",
        generatedAt = "2026-12-09T14:00:00Z",
        enrolled = true, pointsBalance = 20, lifetimePoints = 500, tierLevel = "ORO",
        revision = 3, canManage = true, history = emptyList(), hasMore = false, policyVersion = "LOYALTY_V1",
        progress = LoyaltyProgressDto("LOYALTY_LEVELS_V1", "ORO", true, 500, 2000, 1500, 0),
        campaigns = CampaignFeedDto(
            CampaignPreferenceDto(true, 1, "CRM_IN_APP_V1"),
            listOf(CampaignMessageDto("CAM-ABCDEF12", "Novedad de prueba", "Texto voluntario de la sede.", "2026-12-10")),
            false
        )
    )

    @Test
    fun rejectsEnabledCampaignsWithoutARecordedConsentRevision() {
        val dto = snapshot()
        val feed = requireNotNull(dto.campaigns)
        val incoherent = dto.copy(campaigns = feed.copy(preference = feed.preference.copy(revision = 0)))
        assertFailsWith<AppError.Validation> { incoherent.toOwnLoyalty(account, origin) }
    }

    @Test
    fun mapsScopeAndKeepsAvailableBalanceSeparateFromLifetimeProgress() {
        val dto = snapshot()
        val result = dto.toOwnLoyalty(account, origin)
        assertEquals(account, result.accountId)
        assertEquals(dto.clientId, result.clientId)
        assertEquals(dto.organizationId, result.organizationId)
        assertEquals(dto.branchId, result.branchId)
        assertEquals(origin, result.sourceOrigin)
        assertEquals(20, result.pointsBalance)
        assertEquals(500, result.lifetimePoints)
        assertEquals(500, result.progress?.floorPoints)
        assertEquals(1500, result.progress?.remainingPoints)
        assertEquals(1, result.campaignPreference?.revision)
        assertEquals("CRM_IN_APP_V1", result.campaignPreference?.policyVersion)
        assertEquals("CAM-ABCDEF12", result.campaigns.single().code)
        assertFalse(result.isCached)
    }

    @Test
    fun rejectsUnrecordedConsentInCachedSnapshotsToo() {
        val dto = snapshot()
        val feed = requireNotNull(dto.campaigns)
        val incoherent = dto.copy(campaigns = feed.copy(preference = feed.preference.copy(revision = 0)))
        assertFailsWith<AppError.Validation> { incoherent.toOwnLoyalty(account, origin, cached = true) }
    }

    @Test
    fun acceptsLegacyCacheWithoutInventingCurrentProgressOrCampaignConsent() {
        val dto = snapshot()
        assertFailsWith<AppError.Validation> { dto.copy(progress = null).toOwnLoyalty(account, origin) }
        assertFailsWith<AppError.Validation> { dto.copy(campaigns = null).toOwnLoyalty(account, origin) }
        val legacy = dto.copy(progress = null, campaigns = null).toOwnLoyalty(account, origin, cached = true)
        assertTrue(legacy.isCached)
        assertEquals(20, legacy.pointsBalance)
        assertEquals(origin, legacy.sourceOrigin)
        assertNull(legacy.progress)
        assertNull(legacy.campaignPreference)
        assertTrue(legacy.campaigns.isEmpty())
        assertFalse(legacy.hasMoreCampaigns)
    }

    @Test
    fun disabledConsentCannotCarryCampaignsOrMorePages() {
        val dto = snapshot()
        val feed = requireNotNull(dto.campaigns)
        val disabled = feed.preference.copy(enabled = false, revision = 0)
        assertFailsWith<AppError.Validation> { dto.copy(campaigns = feed.copy(preference = disabled)).toOwnLoyalty(account, origin) }
        assertFailsWith<AppError.Validation> { dto.copy(campaigns = CampaignFeedDto(disabled, emptyList(), true)).toOwnLoyalty(account, origin) }
        val result = dto.copy(campaigns = CampaignFeedDto(disabled, emptyList(), false)).toOwnLoyalty(account, origin)
        assertEquals(false, result.campaignPreference?.enabled)
        assertTrue(result.campaigns.isEmpty())
    }

    @Test
    fun rejectsAnotherAccountInvalidScopeAndIncoherentBalances() {
        val dto = snapshot()
        val bad = listOf(
            dto.copy(accountId = "55555555-5555-4555-8555-555555555555"),
            dto.copy(clientId = "invalid"), dto.copy(organizationId = "invalid"), dto.copy(branchId = "invalid"),
            dto.copy(pointsBalance = -1), dto.copy(lifetimePoints = 19), dto.copy(revision = -1),
            dto.copy(policyVersion = "UNKNOWN"), dto.copy(generatedAt = "not-an-instant")
        )
        bad.forEach { value ->
            val error = assertFailsWith<AppError.Validation> { value.toOwnLoyalty(account, origin) }
            assertFalse(error.message.contains(account))
        }
    }

    @Test
    fun rejectsIncoherentOrUnknownProgressInsteadOfRepairingServerData() {
        val dto = snapshot()
        val progress = requireNotNull(dto.progress)
        listOf(progress.copy(basisPoints = 1), progress.copy(policyVersion = "UNKNOWN"),
            progress.copy(floorPoints = 0), progress.copy(nextLevelPoints = 3000),
            progress.copy(registeredTierMatches = false)).forEach { value ->
            assertFailsWith<AppError.Validation> { dto.copy(progress = value).toOwnLoyalty(account, origin) }
        }
    }

    @Test
    fun preservesHistoricalTierAndSignalsMismatchWithoutRewritingIt() {
        val dto = snapshot()
        val source = dto.copy(tierLevel = "BRONCE", progress = requireNotNull(dto.progress).copy(registeredTierMatches = false))
        val result = source.toOwnLoyalty(account, origin)
        assertEquals("BRONCE", result.tierLevel)
        assertEquals("ORO", result.progress?.derivedTier)
        assertEquals(false, result.progress?.registeredTierMatches)
        assertEquals("BRONCE", source.tierLevel)
    }

    @Test
    fun rejectsOversizedOrMalformedCampaignFeeds() {
        val dto = snapshot()
        val feed = requireNotNull(dto.campaigns)
        val row = feed.items.single()
        val bad = listOf(
            feed.copy(items = List(11) { row }),
            feed.copy(items = listOf(row.copy(title = "Short"))),
            feed.copy(items = listOf(row.copy(message = "Short"))),
            feed.copy(items = listOf(row.copy(expiresOn = "2026-02-30"))),
            feed.copy(preference = feed.preference.copy(policyVersion = "UNKNOWN")),
            feed.copy(preference = feed.preference.copy(revision = -1))
        )
        bad.forEach { value -> assertFailsWith<AppError.Validation> { dto.copy(campaigns = value).toOwnLoyalty(account, origin) } }
    }
}
