package com.gymvip.mobile.features.gyms

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.gymvip.mobile.notification.subscribeAffiliationPush
import com.gymvip.mobile.notification.unsubscribeAffiliationPush
import com.gymvip.mobile.presentation.permission.DevicePermissionStatus
import com.gymvip.mobile.presentation.permission.rememberNotificationPermission
import kotlinx.coroutines.launch

@Composable
internal fun AffiliationNotifications(trackingCode: String) {
    val permission = rememberNotificationPermission()
    val scope = rememberCoroutineScope()
    var awaiting by remember(trackingCode) { mutableStateOf(false) }
    var busy by remember(trackingCode) { mutableStateOf(false) }
    var enabled by remember(trackingCode) { mutableStateOf(false) }
    var feedback by remember(trackingCode) { mutableStateOf<String?>(null) }
    suspend fun enable() {
        busy = true
        subscribeAffiliationPush(trackingCode).onSuccess { enabled = true; feedback = "Avisos de resultado activados en este dispositivo." }
            .onFailure { feedback = "No pudimos activar los avisos. Puedes consultar el estado con tu código y reintentar." }
        busy = false
    }
    LaunchedEffect(permission.status, awaiting) {
        if (awaiting && permission.status == DevicePermissionStatus.ENABLED) { awaiting = false; enable() }
        else if (awaiting && permission.status == DevicePermissionStatus.DISABLED) {
            awaiting = false; feedback = "Activa el permiso de notificaciones en los ajustes del dispositivo y reintenta."
        }
    }
    Text("Puedes recibir avisos de cambios de esta solicitud en este dispositivo. Las notificaciones solo muestran un mensaje general.")
    OutlinedButton(enabled = !busy && !awaiting && permission.status != DevicePermissionStatus.UNAVAILABLE, onClick = {
        if (enabled) scope.launch {
            busy = true
            unsubscribeAffiliationPush(trackingCode).onSuccess { enabled = false; feedback = "Avisos desactivados." }
                .onFailure { enabled = true; feedback = "Avisos silenciados aquí. Reintenta desactivar para confirmar la baja en el servidor." }
            busy = false
        } else when (permission.status) {
            DevicePermissionStatus.ENABLED -> scope.launch { enable() }
            DevicePermissionStatus.CAN_REQUEST -> { awaiting = true; permission.request() }
            DevicePermissionStatus.DISABLED -> permission.openSettings()
            else -> Unit
        }
    }) { Text(if (busy) "Guardando…" else if (enabled) "Desactivar avisos de esta solicitud" else "Recibir avisos de mi solicitud") }
    if (permission.status == DevicePermissionStatus.UNAVAILABLE) Text("Consulta el resultado con tu código de seguimiento.")
    feedback?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}
