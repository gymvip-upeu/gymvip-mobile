package com.gymvip.mobile.notification

import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Base64
import com.google.firebase.messaging.FirebaseMessaging
import com.gymvip.mobile.BuildConfig
import com.gymvip.mobile.di.AppContainer
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.coroutines.resume

object PushDeviceRuntime {
    private lateinit var context: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    internal val mutex = Mutex()
    internal val displayLock = Any()
    private val prefs get() = context.getSharedPreferences("push_registration", Context.MODE_PRIVATE)
    fun initialize(value: Context) {
        context = value.applicationContext
        AffiliationTrackingRuntime.initialize(context)
        context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { scope.launch { syncPushRegistration() } }
        })
    }
    internal fun registeredToken(): String? = prefs.getString("token", null)
    internal fun scheduleNotificationsEnabled(): Boolean = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O || context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(GymVipFirebaseMessagingService.CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE)
    internal fun scheduleRegistration(): Boolean = prefs.getBoolean("schedule", false)
    internal fun blocked(tag: String): Boolean = prefs.getString("blocked", null) == tag
    internal fun matchesBinding(account: String, tag: String): Boolean = !blocked(tag) &&
        prefs.getString("account", null) == account && prefs.getString("session", null) == tag &&
        prefs.getString("origin", null) == GymVipHttpClient.baseUrl.trimEnd('/')
    internal fun save(token: String, account: String, tag: String, schedule: Boolean = false, origin: String = GymVipHttpClient.baseUrl.trimEnd('/')) {
        synchronized(displayLock) {
            if (!blocked(tag) && origin == GymVipHttpClient.baseUrl.trimEnd('/')) prefs.edit().putString("token", token).putString("account", account).putString("session", tag).putString("origin", origin).putBoolean("schedule", schedule).commit()
        }
    }
    internal fun clear(tag: String?) {
        synchronized(displayLock) {
            prefs.edit().clear().putString("blocked", tag).commit()
            context.getSystemService(NotificationManager::class.java).cancelAll()
            PushNavigation.clear()
        }
    }
    internal fun sessionTag(jwt: String): String? = runCatching {
        val payload = String(Base64.decode(jwt.split('.')[1], Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
        val jti = JSONObject(payload).getString("jti")
        MessageDigest.getInstance("SHA-256").digest(jti.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()
    internal suspend fun owns(account: String, tag: String, type: String = "GYMVIP_INBOX", item: String? = null): Boolean {
        if (!AppContainer.isInitialized) return false
        val store = AppContainer.secureTokenStore
        val jwt = store.getAccessToken() ?: return false
        val expires = runCatching {
            JSONObject(String(Base64.decode(jwt.split('.')[1], Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)).getLong("exp")
        }.getOrDefault(0)
        if (expires <= System.currentTimeMillis() / 1000) return false
        val roles = store.getAccountRoles().toSet()
        val origin = AppContainer.memberApi.snapshotOrigin
        val permitted = if (item != null && type == SchedulePushPolicy.TYPE) SchedulePushPolicy.allowed(roles, item)
            else if (item != null) AffiliationPushPolicy.allowed(roles, type, item)
            else "CLIENTE" in roles || "SUPER_ADMIN" in roles
        if (store.getAccountId() != account || !permitted || sessionTag(jwt) != tag || !matchesBinding(account, tag)) return false
        if (type == "GYMVIP_AFFILIATION") {
            val event = item ?: return false
            val current = withTimeoutOrNull(8000) { AppContainer.memberApi.isCurrentAffiliationNotice(account, event, jwt).getOrDefault(false) } ?: false
            if (!current) return false
        }
        if (type == SchedulePushPolicy.TYPE) {
            val event = item ?: return false
            val current = withTimeoutOrNull(8000) { AppContainer.memberApi.isCurrentScheduleNotice(account, event, jwt, origin).getOrDefault(false) } ?: false
            if (!current) return false
        }
        return store.getAccessToken() == jwt && store.getAccountId() == account && store.getAccountRoles().toSet() == roles &&
            origin == GymVipHttpClient.baseUrl.trimEnd('/') && matchesBinding(account, tag)
    }
}

actual suspend fun syncPushRegistration() {
    if (!BuildConfig.FIREBASE_ENABLED || !AppContainer.isInitialized) return
    AffiliationTrackingRuntime.sync()
    PushDeviceRuntime.mutex.withLock {
        val store = AppContainer.secureTokenStore
        val jwt = store.getAccessToken() ?: return
        val account = store.getAccountId() ?: return
        val roles = store.getAccountRoles().toSet()
        val schedule = SchedulePushPolicy.canRegisterStaff(roles)
        if (!schedule && roles.none { it == "CLIENTE" || it == "SUPER_ADMIN" }) return
        val origin = AppContainer.memberApi.snapshotOrigin
        if (origin != GymVipHttpClient.baseUrl.trimEnd('/')) return
        val tag = PushDeviceRuntime.sessionTag(jwt) ?: return
        if (PushDeviceRuntime.blocked(tag)) return
        if (schedule && !PushDeviceRuntime.scheduleNotificationsEnabled()) {
            PushDeviceRuntime.registeredToken()?.let { old -> withTimeoutOrNull(3000) { AppContainer.memberApi.changeScheduleDevice(old, account, jwt, origin, unregister = true) } }
            return
        }
        val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull() ?: return
        val token = withTimeoutOrNull(8_000) {
            suspendCancellableCoroutine<String?> { continuation ->
                messaging.token.addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
                    .addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
            }
        } ?: return
        repeat(3) { attempt ->
            if (store.getAccessToken() != jwt || store.getAccountId() != account || store.getAccountRoles().toSet() != roles || GymVipHttpClient.baseUrl.trimEnd('/') != origin) return
            val result = withTimeoutOrNull(8_000) {
                if (schedule) AppContainer.memberApi.changeScheduleDevice(token, account, jwt, origin)
                else AppContainer.memberApi.registerDevice(token, expectedAccount = account, expectedSession = jwt, expectedOrigin = origin)
            }
            if (result?.isSuccess == true) {
                if (store.getAccessToken() == jwt && store.getAccountId() == account && store.getAccountRoles().toSet() == roles && GymVipHttpClient.baseUrl.trimEnd('/') == origin) {
                    val previous = PushDeviceRuntime.registeredToken()
                    val previousSchedule = PushDeviceRuntime.scheduleRegistration()
                    PushDeviceRuntime.save(token, account, tag, schedule, origin)
                    if (previous != null && previous != token) withTimeoutOrNull(3_000) {
                        if (previousSchedule) AppContainer.memberApi.changeScheduleDevice(previous, account, jwt, origin, unregister = true)
                        else AppContainer.memberApi.unregisterDevice(previous, expectedAccount = account, expectedSession = jwt, expectedOrigin = origin)
                    }
                }
                return
            }
            if (attempt < 2) delay((attempt + 1) * 2_000L)
        }
    }
}

actual suspend fun clearPushRegistration() {
    if (!AppContainer.isInitialized) return
    val token = PushDeviceRuntime.registeredToken()
    val schedule = PushDeviceRuntime.scheduleRegistration()
    val account = AppContainer.secureTokenStore.getAccountId()
    val jwt = AppContainer.secureTokenStore.getAccessToken()
    val origin = AppContainer.memberApi.snapshotOrigin
    val tag = jwt?.let(PushDeviceRuntime::sessionTag)
    PushDeviceRuntime.clear(tag) // Immediate, before waiting for any registration or network call.
    withTimeoutOrNull(6_000) { PushDeviceRuntime.mutex.withLock {
        if (AppContainer.secureTokenStore.getAccessToken() != jwt || AppContainer.secureTokenStore.getAccountId() != account) return@withLock
        if (token != null) withTimeoutOrNull(3_000) {
            if (schedule && account != null && jwt != null) AppContainer.memberApi.changeScheduleDevice(token, account, jwt, origin, unregister = true)
            else AppContainer.memberApi.unregisterDevice(token, expectedAccount = account, expectedSession = jwt, expectedOrigin = origin)
        }
        if (AppContainer.secureTokenStore.getAccessToken() != jwt || AppContainer.secureTokenStore.getAccountId() != account) return@withLock
        if (BuildConfig.FIREBASE_ENABLED) withTimeoutOrNull(3_000) {
            suspendCancellableCoroutine<Unit> { continuation ->
                val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull()
                if (messaging == null) continuation.resume(Unit)
                else messaging.deleteToken().addOnCompleteListener { if (continuation.isActive) continuation.resume(Unit) }
            }
        }
    } }
}
