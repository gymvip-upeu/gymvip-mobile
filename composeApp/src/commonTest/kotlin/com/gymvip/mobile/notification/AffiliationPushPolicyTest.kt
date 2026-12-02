package com.gymvip.mobile.notification

import kotlin.test.*

class AffiliationPushPolicyTest {
    private val account = "00000000-0000-0000-0000-000000000001"
    private val request = "00000000-0000-0000-0000-000000000002"
    @AfterTest fun clear() = PushNavigation.clear()
    @Test fun affiliationRequiresPlatformRoleAndValidEvent() {
        val event = "affiliation:$request:123456"
        assertTrue(AffiliationPushPolicy.allowed(setOf("SUPER_ADMIN"), "GYMVIP_AFFILIATION", event))
        assertFalse(AffiliationPushPolicy.allowed(setOf("CLIENTE"), "GYMVIP_AFFILIATION", event))
        assertFalse(AffiliationPushPolicy.allowed(setOf("ADMIN_EMPRESA"), "GYMVIP_AFFILIATION", event))
        assertFalse(AffiliationPushPolicy.allowed(setOf("SUPER_ADMIN"), "GYMVIP_INBOX", request))
        assertFalse(AffiliationPushPolicy.allowed(setOf("SUPER_ADMIN"), "GYMVIP_AFFILIATION", "https://example.com"))
    }
    @Test fun affiliationNavigationDoesNotAcceptUrlsOrTrackingCapabilities() {
        PushNavigation.offerAffiliation(account, "GYM-PRIVATE")
        assertNull(PushNavigation.pending.value)
        PushNavigation.offerAffiliation(account, "affiliation:$request:123456")
        assertEquals(PushDestination.AFFILIATIONS, PushNavigation.pending.value?.destination)
        assertEquals(request, PushNavigation.pending.value?.itemId)
    }
}
