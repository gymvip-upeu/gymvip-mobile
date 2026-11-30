package com.gymvip.mobile.features.gyms

import kotlin.test.*

class GymShowcaseDetailsTest {
    @Test fun structuredServicesPreservePublishedContentAndAllowMissingOptionalFields() {
        val rows = publishedGymServices("""[{"title":"Yoga","description":"Clase publicada","imageUrl":"/api/v1/public/media/12345678-1234-4234-9234-123456789abc"},{"title":"Musculación"},{}]""")
        assertEquals(2, rows.size)
        assertEquals("Yoga", rows.first().title)
        assertEquals("Clase publicada", rows.first().description)
        assertEquals("", rows.last().description)
        assertNull(rows.last().imageUrl)
    }

    @Test fun missingOrMalformedOptionalJsonDoesNotHideTheGym() {
        for (raw in listOf(null, "", "invalid", "{}")) {
            assertTrue(publishedGymServices(raw).isEmpty())
            assertTrue(publishedGymStrings(raw).isEmpty())
        }
        assertEquals(listOf("Duchas", "Cardio"), publishedGymStrings("""["Duchas","Cardio"]"""))
    }
}
