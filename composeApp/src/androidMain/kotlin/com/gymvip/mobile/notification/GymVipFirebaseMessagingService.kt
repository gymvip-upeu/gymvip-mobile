package com.gymvip.mobile.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.gymvip.mobile.MainActivity
import kotlinx.coroutines.*

class GymVipFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { syncPushRegistration() }
    }
    override fun onMessageReceived(message: RemoteMessage) {
        // Finish local validation before the FCM callback ends; do not fetch private content here.
        runBlocking(Dispatchers.IO) { display(this@GymVipFirebaseMessagingService, message.data) }
    }
    companion object {
        const val CHANNEL_ID = "gymvip_member_ops"
        const val CHANNEL_PROMO_ID = "gymvip_member_promos"
        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Avisos operativos y seguridad", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Accesos QR, vencimientos, pedidos y alertas operativas de cuenta"
                        lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                        setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
                    }
                )
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_PROMO_ID, "Promociones y novedades (Opt-in)", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Beneficios grupales y campañas comerciales autorizadas por el socio"
                        lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                        setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
                    }
                )
            }
        }
        private suspend fun displayTracking(context: Context, data: Map<String, String>): Boolean {
            val subscription = data["subscriptionId"] ?: return false
            val item = data["itemId"] ?: return false
            if (AffiliationPushPolicy.requestId(item) == null || AffiliationTrackingRuntime.validate(subscription) == null) return false
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return false
            createNotificationChannel(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return false
            val key = "affiliation:$subscription:$item"
            val seen = context.getSharedPreferences("push_seen", Context.MODE_PRIVATE)
            if (seen.contains(key)) return false
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                action = "com.gymvip.mobile.OPEN_TRACKING.$key"
                putExtra("pushSubscriptionId", subscription); putExtra("pushItemId", item)
                putExtra("pushType", "GYMVIP_AFFILIATION_TRACKING")
            }
            val pending = PendingIntent.getActivity(context, key.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(com.gymvip.mobile.R.drawable.ic_stat_notice).setContentTitle("GYM VIP")
                .setContentText("Hay una actualización de tu solicitud de afiliación. Abre la app para consultarla.")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_SOUND).setContentIntent(pending).setAutoCancel(true).setOnlyAlertOnce(true).build()
            return synchronized(PushDeviceRuntime.displayLock) { try {
                if (!AffiliationTrackingRuntime.matches(subscription) || seen.contains(key)) return@synchronized false
                manager.notify(key, 0, notification)
                val editor = seen.edit()
                if (seen.all.size >= 200) editor.clear()
                editor.putBoolean(key, true).commit()
                true
            } catch (_: SecurityException) { false } }
        }

        internal suspend fun display(context: Context, data: Map<String, String>): Boolean {
            val type = data["type"] ?: return false
            if (type == "GYMVIP_AFFILIATION_TRACKING") return displayTracking(context, data)
            if (type == SchedulePushPolicy.TYPE) return displaySchedule(context, data)
            val affiliation = type == "GYMVIP_AFFILIATION"
            val orders = type == "GYMVIP_ORDERS"
            val promo = data["type"] == "GYMVIP_PROMO"
            if (!orders && !promo && !affiliation && type != "GYMVIP_INBOX") return false
            val targetChannel = if (promo) CHANNEL_PROMO_ID else CHANNEL_ID
            val account = data["accountId"] ?: return false
            val item = data["itemId"] ?: return false
            val tag = data["sessionTag"] ?: return false
            if (!PushDeviceRuntime.owns(account, tag, type, item)) return false
            if (!orders && !promo) PushNavigation.changed()
            if (orders && item != "ORDERS") return false
            if (!orders && !affiliation && !Regex("[0-9a-fA-F-]{36}").matches(item)) return false
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return false
            createNotificationChannel(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                context.getSystemService(NotificationManager::class.java).getNotificationChannel(targetChannel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
            val seen = context.getSharedPreferences("push_seen", Context.MODE_PRIVATE)
            val key = "$account:$tag:$item"
            if (seen.contains(key)) return false
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                // Distinct PendingIntent identity prevents opening the last notice for every notification.
                action = "com.gymvip.mobile.OPEN_NOTICE.$key"
                putExtra("pushAccountId", account)
                putExtra("pushItemId", item)
                putExtra("pushSessionTag", tag)
                putExtra("pushType", data["type"])
            }
            val pending = PendingIntent.getActivity(context, key.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, targetChannel)
                .setSmallIcon(com.gymvip.mobile.R.drawable.ic_stat_notice)
                .setContentTitle(if (promo) "GYM VIP · Novedad" else "GYM VIP")
                .setContentText(
                    when {
                        affiliation -> "Hay una actualización de afiliación. Revisa las solicitudes de empresas."
                        orders -> "Hay una actualización en tus pedidos."
                        promo -> "Nueva promoción disponible en tu gimnasio."
                        else -> "Tienes un nuevo aviso operativo. Ábrelo en tu bandeja."
                    }
                )
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPriority(if (promo) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_SOUND)
                .setContentIntent(pending).setAutoCancel(true).setOnlyAlertOnce(true).build()
            return synchronized(PushDeviceRuntime.displayLock) { try {
                if (!PushDeviceRuntime.matchesBinding(account, tag)) return@synchronized false
                if (seen.contains(key)) return@synchronized false
                manager.notify(key, 0, notification)
                val editor = seen.edit()
                if (seen.all.size >= 200) editor.clear()
                editor.putBoolean(key, true).commit()
                true
            } catch (_: SecurityException) { false } }
        }
        private suspend fun displaySchedule(context: Context, data: Map<String, String>): Boolean {
            val account = data["accountId"] ?: return false
            val item = data["itemId"] ?: return false
            val tag = data["sessionTag"] ?: return false
            if (!PushDeviceRuntime.scheduleNotificationsEnabled()) return false
            if (!PushDeviceRuntime.owns(account, tag, SchedulePushPolicy.TYPE, item)) return false
            PushNavigation.changed()
            val key = "$account:$tag:$item"
            val seen = context.getSharedPreferences("schedule_push_seen", Context.MODE_PRIVATE)
            val manager = NotificationManagerCompat.from(context)
            createNotificationChannel(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                action = "com.gymvip.mobile.OPEN_SCHEDULE.$key"
                putExtra("pushAccountId", account); putExtra("pushItemId", item)
                putExtra("pushSessionTag", tag); putExtra("pushType", SchedulePushPolicy.TYPE)
            }
            val pending = PendingIntent.getActivity(context, key.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(com.gymvip.mobile.R.drawable.ic_stat_notice).setContentTitle("GYM VIP")
                .setContentText("Hay un cambio de horario. Abre el aviso para consultar el estado actual.")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_SOUND).setContentIntent(pending).setAutoCancel(true).setOnlyAlertOnce(true).build()
            return synchronized(PushDeviceRuntime.displayLock) { try {
                if (!PushDeviceRuntime.matchesBinding(account, tag) || !PushDeviceRuntime.scheduleNotificationsEnabled()) return@synchronized false
                val now = System.currentTimeMillis()
                val editor = seen.edit()
                val active = seen.all.filter { (_, value) -> value is Long && value > now - 25 * 60 * 60 * 1000L }
                seen.all.keys.filterNot { it in active }.forEach { editor.remove(it) }
                // Never erase current dedupe keys to make room. The durable inbox remains available.
                if (key in active || active.size >= 500) return@synchronized false
                if (!editor.putLong(key, now).commit()) return@synchronized false
                manager.notify(key, 0, notification)
                true
            } catch (_: SecurityException) { false } }
        }
    }
}
