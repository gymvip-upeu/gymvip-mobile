package com.gymvip.mobile.notification

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.firebase.messaging.FirebaseMessaging
import com.gymvip.mobile.BuildConfig
import com.gymvip.mobile.di.AppContainer
import com.gymvip.mobile.features.saas.AffiliationDeviceRequest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.coroutines.resume

internal object AffiliationTrackingRuntime {
    private var prefs: SharedPreferences? = null
    val mutex = Mutex()
    fun initialize(context: Context) {
        prefs = runCatching {
            val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(context, "gymvip_affiliation_push", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
        }.getOrNull()
    }
    private fun installation(): String? {
        val p = prefs ?: return null
        p.getString("installation", null)?.let { return it }
        val id = UUID.randomUUID().toString()
        return if (p.edit().putString("installation", id).commit()) id else null
    }
    private suspend fun token(): String? = withTimeoutOrNull(8000) {
        suspendCancellableCoroutine { continuation ->
            val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull()
            if (messaging == null) continuation.resume(null)
            else messaging.token.addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
                .addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
        }
    }
    suspend fun subscribe(code: String): Result<Unit> = mutex.withLock {
        if (!BuildConfig.FIREBASE_ENABLED || !AppContainer.isInitialized || prefs == null)
            return@withLock Result.failure(IllegalStateException("No pudimos activar las notificaciones en este dispositivo."))
        val p = prefs!!
        val installation = installation() ?: return@withLock Result.failure(IllegalStateException("No se pudo guardar el consentimiento de forma segura."))
        val token = token() ?: return@withLock Result.failure(IllegalStateException("No pudimos obtener el permiso de notificación. Reintenta."))
        val previous = p.getString("code", null)
        if (previous != null && previous != code) {
            // Do not silently leave a prior applicant subscribed on a shared installation.
            val removal = AppContainer.saasExperienceApi.unsubscribeAffiliation(previous, installation)
            if (removal.isFailure) return@withLock removal
        }
        AppContainer.saasExperienceApi.subscribeAffiliation(code, AffiliationDeviceRequest(token, installation)).mapCatching {
            check(it.registered && !it.subscriptionId.isNullOrBlank())
            check(p.edit().putString("code", code).putString("subscription", it.subscriptionId).putString("token", token).commit())
        }
    }
    suspend fun unsubscribe(code: String): Result<Unit> = mutex.withLock {
        val p = prefs ?: return@withLock Result.success(Unit)
        val id = p.getString("installation", null) ?: return@withLock Result.success(Unit)
        // Suppress immediately even if the remote request needs a retry.
        synchronized(PushDeviceRuntime.displayLock) { p.edit().remove("subscription").commit(); PushNavigation.clear() }
        AppContainer.saasExperienceApi.unsubscribeAffiliation(code, id).onSuccess {
            p.edit().remove("code").remove("token").commit()
        }
    }
    suspend fun validate(subscription: String): String? {
        if (!AppContainer.isInitialized || AppContainer.secureTokenStore.getAccessToken() != null) return null
        val p = prefs ?: return null
        if (p.getString("subscription", null) != subscription) return null
        val code = p.getString("code", null) ?: return null
        val id = p.getString("installation", null) ?: return null
        val current = withTimeoutOrNull(8000) { AppContainer.saasExperienceApi.affiliationSubscription(code, id).getOrNull() } ?: return null
        if (!current.registered || current.subscriptionId != subscription || p.getString("subscription", null) != subscription || AppContainer.secureTokenStore.getAccessToken() != null) return null
        return code
    }
    fun matches(subscription: String): Boolean = prefs?.getString("subscription", null) == subscription &&
        AppContainer.isInitialized && kotlinx.coroutines.runBlocking { AppContainer.secureTokenStore.getAccessToken() == null }
    suspend fun sync() {
        val p = prefs ?: return
        if (!AppContainer.isInitialized || AppContainer.secureTokenStore.getAccessToken() != null) return
        if (p.getString("subscription", null) == null) return
        val code = p.getString("code", null) ?: return
        // Revalidate first: token rotation must not resurrect a remotely revoked subscription.
        val subscription = p.getString("subscription", null) ?: return
        if (validate(subscription) != null) subscribe(code)
    }
}
actual suspend fun subscribeAffiliationPush(trackingCode: String) = AffiliationTrackingRuntime.subscribe(trackingCode)
actual suspend fun unsubscribeAffiliationPush(trackingCode: String) = AffiliationTrackingRuntime.unsubscribe(trackingCode)
actual suspend fun savedAffiliationTrackingCode(subscriptionId: String) = AffiliationTrackingRuntime.validate(subscriptionId)
