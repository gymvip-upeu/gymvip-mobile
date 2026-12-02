package com.gymvip.mobile.notification

object AffiliationPushPolicy {
    private val event = Regex("affiliation:([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}):[0-9]{1,20}")
    fun requestId(itemId: String): String? = event.matchEntire(itemId)?.groupValues?.get(1)
    fun allowed(roles: Set<String>, type: String, itemId: String): Boolean = when (type) {
        "GYMVIP_AFFILIATION" -> "SUPER_ADMIN" in roles && requestId(itemId) != null
        "GYMVIP_ORDERS" -> "CLIENTE" in roles && itemId == "ORDERS"
        "GYMVIP_INBOX", "GYMVIP_PROMO" -> "CLIENTE" in roles &&
            Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}").matches(itemId)
        else -> false
    }
}
