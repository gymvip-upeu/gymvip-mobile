package com.gymvip.mobile.domain

import com.gymvip.mobile.domain.model.LoyaltyProgress
import com.gymvip.mobile.domain.model.loyaltyProgress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class LoyaltyProgressTest {
    @Test
    fun honorsThresholdsAndMaximumIntegerWithoutOverflow() {
        val cases = listOf(
            0 to LoyaltyProgress("LOYALTY_LEVELS_V1", "BRONCE", true, 0, 500, 500, 0),
            499 to LoyaltyProgress("LOYALTY_LEVELS_V1", "BRONCE", true, 0, 500, 1, 9980),
            500 to LoyaltyProgress("LOYALTY_LEVELS_V1", "ORO", true, 500, 2000, 1500, 0),
            1999 to LoyaltyProgress("LOYALTY_LEVELS_V1", "ORO", true, 500, 2000, 1, 9993),
            2000 to LoyaltyProgress("LOYALTY_LEVELS_V1", "BLACK_VIP", true, 2000, null, 0, 10000),
            Int.MAX_VALUE to LoyaltyProgress("LOYALTY_LEVELS_V1", "BLACK_VIP", true, 2000, null, 0, 10000)
        )
        cases.forEach { (points, expected) -> assertEquals(expected, loyaltyProgress(points, expected.derivedTier), "Points: $points") }
    }

    @Test
    fun registeredTierMismatchIsInformational() {
        val result = loyaltyProgress(2000, "ORO")
        assertEquals("BLACK_VIP", result.derivedTier)
        assertFalse(result.registeredTierMatches)
        assertEquals(10000, result.basisPoints)
        assertEquals(0, result.remainingPoints)
    }

    @Test
    fun rejectsNegativeLifetimePoints() {
        assertFailsWith<IllegalArgumentException> { loyaltyProgress(-1, "BRONCE") }
    }
}
