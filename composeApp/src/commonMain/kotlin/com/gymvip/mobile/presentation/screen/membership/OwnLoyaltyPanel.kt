package com.gymvip.mobile.presentation.screen.membership

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.CardMembership
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import com.gymvip.mobile.presentation.viewmodel.OwnLoyaltyViewModel
import kotlinx.datetime.Instant
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private fun loyaltyTime(value: String): String = runCatching { Instant.parse(value).toLocalDateTime(TimeZone.of("America/Lima")).toString().replace('T', ' ') }.getOrDefault("Fecha no disponible")

@Composable
fun OwnLoyaltyPanel(viewModel: OwnLoyaltyViewModel) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(viewModel) { viewModel.loadOnce() }
    val data = state.data
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Mi fidelización", style = MaterialTheme.typography.titleMedium)
        Text("Programa voluntario. Los puntos los registra el gimnasio; no son dinero ni generan descuentos automáticos.", style = MaterialTheme.typography.bodyMedium)
        if (state.loading || state.writing) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.notice?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        state.pending?.let { pending ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Intento pendiente: ${if (pending.action == "CAMPAIGNS") if (pending.enrolled) "aceptar novedades en la app" else "dejar de recibir novedades" else if (pending.enrolled) "inscripción en puntos" else "retiro de puntos"}. Preparado: ${loyaltyTime(pending.preparedAt)} (Lima). Recupera su resultado antes de otro cambio.", color = MaterialTheme.colorScheme.onSecondaryContainer)
                    OutlinedButton(onClick = viewModel::recover, enabled = !state.writing && !state.loading) { Icon(Icons.Outlined.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Recuperar mismo intento") }
                }
            }
        }
        if (data != null) {
            Text("Sede de la consulta: ${data.branchName}", style = MaterialTheme.typography.bodyMedium)
            Text("Última consulta: ${loyaltyTime(data.generatedAt)} (Lima)", style = MaterialTheme.typography.bodySmall)
            if (data.isCached) Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                Text("Instantánea guardada sin conexión. El saldo o la inscripción pueden haber cambiado; requiere conexión para confirmar o cambiar el programa.", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text(if (data.enrolled) "Inscripción activa en la consulta" else "No inscrito en la consulta", style = MaterialTheme.typography.titleSmall)
            Text("Saldo: ${data.pointsBalance} puntos · Acumulado histórico: ${data.lifetimePoints}")
            Text("Nivel registrado: ${when (data.tierLevel) { "ORO" -> "Oro"; "BLACK_VIP" -> "Black VIP"; else -> "Bronce" }}")
            data.progress?.let { progress ->
                Text("Progreso de nivel", style = MaterialTheme.typography.titleSmall)
                progress.nextLevelPoints?.let { target -> Text(if (target == 500) "Siguiente umbral: Oro · 500 puntos históricos" else "Siguiente umbral: Black VIP · 2000 puntos históricos", style = MaterialTheme.typography.bodyMedium) }
                if (!progress.registeredTierMatches) Text("El nivel registrado difiere del calculado por puntos. Solicita revisión al gimnasio; no se cambiaron tus datos.", color = MaterialTheme.colorScheme.error)
                LinearProgressIndicator(progress = { progress.basisPoints / 10000f }, modifier = Modifier.fillMaxWidth())
                Text(if (progress.nextLevelPoints == null) "Alcanzaste el último umbral definido: 2000 puntos históricos."
                    else "${data.lifetimePoints - progress.floorPoints} de ${progress.nextLevelPoints - progress.floorPoints} puntos en este tramo. Faltan ${progress.remainingPoints} para el siguiente nivel.", style = MaterialTheme.typography.bodyMedium)
                Text("El progreso usa el acumulado histórico, no el saldo disponible. No implica dinero, premio o descuento. ${if (!data.enrolled) "Se conserva aunque no estés inscrito." else ""}", style = MaterialTheme.typography.bodySmall)
            } ?: Text("Actualiza con conexión para consultar la política de progreso vigente.", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = viewModel::prepare, enabled = !data.isCached && data.canManage && !state.loading && !state.writing && state.pending == null && !state.pendingError, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.CardMembership, null); Spacer(Modifier.width(8.dp)); Text(if (data.enrolled) "Retirar mi inscripción" else "Conocer e inscribirme voluntariamente") }
            Text("Historial reciente", style = MaterialTheme.typography.titleSmall)
            if (data.history.isEmpty()) Text("No hay movimientos de puntos registrados.")
            data.history.forEach { entry ->
                HorizontalDivider()
                Text("${entry.delta} puntos · ${entry.code}", style = MaterialTheme.typography.titleSmall)
                Text("${loyaltyTime(entry.recordedAt)} (Lima) · ${entry.reason}", style = MaterialTheme.typography.bodySmall)
            }
            if (data.hasMore) Text("Se muestran los 30 movimientos más recientes; el saldo considera todo el historial.", style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text("Novedades de mi sede en la app", style = MaterialTheme.typography.titleSmall)
            Text("Consentimiento separado de puntos, correo y WhatsApp. Puedes retirarlo cuando quieras; no cambia tu membresía.", style = MaterialTheme.typography.bodyMedium)
            val preference = data.campaignPreference
            if (preference != null) {
                Text(if (preference.enabled) "Novedades aceptadas en esta consulta" else "Novedades desactivadas en esta consulta")
                OutlinedButton(onClick = viewModel::prepareCampaignConsent, enabled = !data.isCached && data.canManage && !state.loading && !state.writing && state.pending == null && !state.pendingError, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CardMembership, null); Spacer(Modifier.width(8.dp)); Text(if (preference.enabled) "Dejar de recibir novedades en la app" else "Revisar y aceptar novedades en la app")
                }
                val today = Clock.System.now().toLocalDateTime(TimeZone.of("America/Lima")).date.toString()
                val visibleCampaigns = data.campaigns.filter { it.expiresOn >= today }
                if (preference.enabled && visibleCampaigns.isEmpty()) Text("No hay novedades disponibles en esta consulta. Las nuevas publicaciones requieren conexión.", style = MaterialTheme.typography.bodySmall)
                visibleCampaigns.forEach { campaign ->
                    HorizontalDivider()
                    Text(campaign.title, style = MaterialTheme.typography.titleSmall)
                    Text(campaign.message, style = MaterialTheme.typography.bodyMedium)
                    Text("${campaign.code} · Vigente hasta terminar ${campaign.expiresOn} (Lima). ${if (data.isCached) "Contenido guardado; verifica su vigencia con conexión." else ""}", style = MaterialTheme.typography.bodySmall)
                }
                if (data.hasMoreCampaigns) Text("Se muestran las 10 novedades más recientes disponibles.", style = MaterialTheme.typography.bodySmall)
            } else Text("Actualiza con conexión para consultar o modificar esta preferencia.", style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading && !state.writing, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Actualizar fidelización") }
    }
    if (state.desiredEnrollment != null || state.desiredCampaignConsent != null) AlertDialog(
        onDismissRequest = viewModel::dismiss,
        title = { Text(if (state.desiredCampaignConsent != null) if (state.desiredCampaignConsent == true) "Aceptar novedades de esta sede" else "Retirar novedades de esta sede" else if (state.desiredEnrollment == true) "Inscripción voluntaria" else "Retirar inscripción") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (state.desiredCampaignConsent != null) if (state.desiredCampaignConsent == true) "Aceptas recibir campañas y novedades comerciales de esta sede dentro de la app. Es voluntario y puedes retirarlo aquí. No autoriza correo, WhatsApp o push, ni modifica tu membresía o puntos. Se registra la política CRM_IN_APP_V1."
                else "Retiras el consentimiento de novedades dentro de la app para esta sede. Dejarán de estar disponibles al actualizar; se conserva la evidencia de tu decisión. No cambia tu membresía, puntos o preferencias de otros canales."
                else if (state.desiredEnrollment == true) "Aceptas participar voluntariamente en el programa de puntos de tu gimnasio. La inscripción no cambia tu membresía ni autoriza comunicaciones comerciales. Los puntos no son dinero y no se ofrecen descuentos automáticos."
                else "Se desactiva tu inscripción. Tu membresía, saldo histórico y pagos se conservan; no se modifican permisos de comunicaciones.")
            Row(Modifier.fillMaxWidth().toggleable(value = state.consentReviewed, enabled = !state.writing, role = Role.Checkbox, onValueChange = viewModel::reviewConsent)) { Checkbox(state.consentReviewed, onCheckedChange = null, enabled = !state.writing); Text("Leí y confirmo este cambio voluntario", modifier = Modifier.weight(1f).padding(top = 12.dp)) }
        } },
        confirmButton = { TextButton(onClick = viewModel::confirm, enabled = state.consentReviewed && !state.writing) { Text("Confirmar cambio") } },
        dismissButton = { TextButton(onClick = viewModel::dismiss, enabled = !state.writing) { Text("Volver") } }
    )
}
