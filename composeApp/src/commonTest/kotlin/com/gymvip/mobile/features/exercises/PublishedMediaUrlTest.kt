package com.gymvip.mobile.features.exercises

import com.gymvip.mobile.features.training.resolvePublishedMediaUrl
import kotlin.test.*

class PublishedMediaUrlTest {
    @Test fun relativeMediaStaysOnConfiguredBackendAndRejectsArbitraryPaths() {
        val route = "/api/v1/public/media/12345678-1234-4234-9234-123456789abc"
        assertEquals("https://backend.example.test$route", resolvePublishedMediaUrl(route, "https://backend.example.test"))
        for (raw in listOf("//evil.test/file", "/api/v1/public/media/../account", "$route?redirect=evil", "/other/image", "http://example.test/img", "https://user:pass@example.test/img")) {
            assertNull(resolvePublishedMediaUrl(raw, "https://backend.example.test"), raw)
        }
        assertEquals("https://images.example.test/licensed.webp", resolvePublishedMediaUrl("https://images.example.test/licensed.webp"))
    }
}
