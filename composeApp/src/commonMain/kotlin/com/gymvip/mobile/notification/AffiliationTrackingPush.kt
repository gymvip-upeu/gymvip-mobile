package com.gymvip.mobile.notification

/** Capability is persisted only by the platform secure store; never passed in push payloads. */
expect suspend fun subscribeAffiliationPush(trackingCode: String): Result<Unit>
expect suspend fun unsubscribeAffiliationPush(trackingCode: String): Result<Unit>
expect suspend fun savedAffiliationTrackingCode(subscriptionId: String): String?
