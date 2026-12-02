package com.gymvip.mobile.notification

actual suspend fun subscribeAffiliationPush(trackingCode: String): Result<Unit> = Result.failure(IllegalStateException("Las notificaciones de afiliación están disponibles en Android."))
actual suspend fun unsubscribeAffiliationPush(trackingCode: String): Result<Unit> = Result.success(Unit)
actual suspend fun savedAffiliationTrackingCode(subscriptionId: String): String? = null
