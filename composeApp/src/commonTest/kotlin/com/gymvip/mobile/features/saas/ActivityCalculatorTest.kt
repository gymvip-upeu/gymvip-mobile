package com.gymvip.mobile.features.saas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ActivityCalculatorTest {
    @Test fun paceConvertsMinutesAndKilometresToSecondsPerKilometre() {
        assertEquals(300, paceSeconds(5.0, 25.0))
        assertNull(paceSeconds(0.0, 25.0))
        assertNull(paceSeconds(Double.NaN, 10.0))
        assertNull(paceSeconds(1.0, Double.POSITIVE_INFINITY))
    }
    @Test fun sessionEstimateIncludesWarmupAndOnlyRestsBetweenSets() {
        assertEquals(1410L, sessionEstimateSeconds(5, 2, 30, 90, 5))
        assertEquals(30L, sessionEstimateSeconds(1, 1, 30, 90, 0))
        assertNull(sessionEstimateSeconds(0, 2, 30, 90, 5))
        assertNull(sessionEstimateSeconds(5, 2, 30, -1, 5))
    }
}
