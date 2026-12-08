package com.gymvip.mobile.presentation.screen.membership

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardMembership
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.presentation.viewmodel.OwnBenefitsViewModel
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private fun benefitTime(value: String) = runCatching { Instant.parse(value).toLocalDateTime(TimeZone.of("America/Lima")).toString().replace('T',' ') }.getOrDefault("Fecha no disponible")

@Composable
fun OwnBenefitsPanel(viewModel: OwnBenefitsViewModel) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(viewModel) { viewModel.loadOnce() }
    val data = state.data
    val disabled = state.loading || state.writing || state.pending != null || state.pendingError || data?.isCached != false
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider()
        Text("Mis beneficios con puntos", style = MaterialTheme.typography.titleMedium)
        Text("Servicios y experiencias publicados por tu gimnasio. Solicitar reserva puntos y cupo; el servicio queda pendiente hasta que el personal confirme su cumplimiento. No son compras en dinero.", style = MaterialTheme.typography.bodyMedium)
        if (state.loading || state.writing) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.notice?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (data == null && state.backPage != null && state.backRequestPage != null) OutlinedButton(onClick = viewModel::backToSavedPage, enabled = !state.loading && !state.writing, modifier = Modifier.fillMaxWidth()) { Text("Volver a la consulta anterior") }
        state.pending?.let { pending -> Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Intento pendiente: ${when(pending.action) { "REDEEM" -> "solicitar beneficio"; "CANCEL" -> "cancelar y reintegrar puntos"; else -> "guardar personalización" }} · ${pending.label}. Preparado ${benefitTime(pending.preparedAt)} (Lima). No registres otro cambio hasta confirmar el resultado.")
            OutlinedButton(onClick = viewModel::recover, enabled = !state.writing && !state.loading) { Icon(Icons.Outlined.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Recuperar mismo intento") }
        } } }
        if (data != null) {
            Text("Catálogo de ${data.branchName}", style = MaterialTheme.typography.titleSmall)
            Text("Consulta ${benefitTime(data.generatedAt)} (Lima) · Saldo disponible en la consulta: ${data.pointsBalance} puntos", style = MaterialTheme.typography.bodySmall)
            if (data.isCached) Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) { Text("Datos guardados de esta sede, solo lectura. Cupos, puntos, condiciones y solicitudes pueden haber cambiado. Canjear, cancelar o guardar preferencias requiere conexión.", Modifier.padding(16.dp)) }
            Text("Preferencias aplicadas: ${data.preferences.categories.joinToString { benefitCategories[it] ?: it }} · ${benefitSortOrders[data.preferences.sortOrder]} · ${if (data.preferences.onlyAffordable) "Solo canjeables en la consulta" else "Todas las condiciones"}", style = MaterialTheme.typography.bodySmall)
            if (state.editing) {
                val preferences = state.preferences
                Text("Personalizar mis beneficios", style = MaterialTheme.typography.titleSmall)
                benefitCategories.forEach { (key, label) -> Row(Modifier.fillMaxWidth().toggleable(value = preferences?.categories?.contains(key) == true, enabled = !disabled, role = Role.Checkbox, onValueChange = { viewModel.toggleCategory(key) })) { Checkbox(preferences?.categories?.contains(key) == true, null, enabled = !disabled); Text(label, Modifier.padding(top = 12.dp)) } }
                Text("Selecciona al menos una categoría. Este cambio no autoriza marketing ni modifica tus puntos.", style = MaterialTheme.typography.bodySmall)
                benefitSortOrders.forEach { (key, label) -> Row(Modifier.fillMaxWidth().toggleable(value = preferences?.sortOrder == key, enabled = !disabled, role = Role.RadioButton, onValueChange = { viewModel.sortOrder(key) })) { RadioButton(preferences?.sortOrder == key, null, enabled = !disabled); Text(label, Modifier.padding(top = 12.dp)) } }
                Row(Modifier.fillMaxWidth().toggleable(value = preferences?.onlyAffordable == true, enabled = !disabled, role = Role.Checkbox, onValueChange = viewModel::onlyAffordable)) { Checkbox(preferences?.onlyAffordable == true, null, enabled = !disabled); Text("Solo beneficios que puedo canjear", Modifier.weight(1f).padding(top = 12.dp)) }
                OutlinedButton(onClick = viewModel::discardPreferences, enabled = !state.writing) { Text("Cerrar sin guardar") }
                Button(onClick = { viewModel.prepare("PREFERENCES") }, enabled = !disabled) { Icon(Icons.Outlined.CardMembership, null); Spacer(Modifier.width(8.dp)); Text("Revisar personalización") }
            } else OutlinedButton(onClick = viewModel::editPreferences, enabled = !disabled, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.CardMembership, null); Spacer(Modifier.width(8.dp)); Text("Personalizar categorías y orden") }
            Text("Catálogo · página ${data.page + 1}", style = MaterialTheme.typography.titleSmall)
            if (data.items.isEmpty()) Text("No hay beneficios en esta página con tus preferencias. Cambia el filtro o vuelve a la página anterior.", style = MaterialTheme.typography.bodyMedium)
            data.items.forEach { item ->
                HorizontalDivider()
                Text(item.title, style = MaterialTheme.typography.titleSmall)
                Text(item.terms, style = MaterialTheme.typography.bodyMedium)
                Text("${benefitCategories[item.category]} · ${item.pointsCost} puntos · ${item.remaining} de ${item.capacity} cupos en esta consulta", style = MaterialTheme.typography.bodySmall)
                Text("Nivel mínimo: ${when(item.minimumTier) { "ORO" -> "Oro"; "BLACK_VIP" -> "Black VIP"; else -> "Bronce" }} · Solicitud y cumplimiento hasta ${item.expiresOn} (Lima)", style = MaterialTheme.typography.bodySmall)
                Text(benefitEligibility[item.eligibility] ?: "Actualiza el estado del beneficio", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { viewModel.prepare("REDEEM", item.id) }, enabled = !disabled && !state.editing && item.canRequest, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.CardMembership, null); Spacer(Modifier.width(8.dp)); Text("Revisar canje de ${item.pointsCost} puntos") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                OutlinedButton(onClick = { viewModel.page(-1) }, enabled = !state.loading && !state.writing && !state.editing && data.page > 0) { Text("Anterior") }
                OutlinedButton(onClick = { viewModel.page(1) }, enabled = !state.loading && !state.writing && !state.editing && data.hasNext) { Text("Siguiente") }
            }
            HorizontalDivider(); Text("Mis solicitudes · página ${data.requestPage + 1}", style = MaterialTheme.typography.titleSmall)
            Text("Historial propio de esta empresa, con las pendientes primero. La sede indicada es donde se solicitó el servicio. El código es una referencia, no una autorización de entrega.", style = MaterialTheme.typography.bodySmall)
            if (data.requests.isEmpty()) Text("No hay solicitudes en esta página.")
            data.requests.forEach { request ->
                HorizontalDivider(); Text(request.title, style = MaterialTheme.typography.titleSmall)
                Text(request.terms, style = MaterialTheme.typography.bodyMedium)
                Text("Servicio hasta ${request.expiresOn} (Lima). Si sigue pendiente puedes cancelarlo y recuperar los puntos.", style = MaterialTheme.typography.bodySmall)
                Text("${request.code} · ${request.branchName} · ${request.pointsCost} puntos", style = MaterialTheme.typography.bodySmall)
                Text(benefitRequestStates[request.status] ?: "Revisar estado")
                request.appointment?.let { appointment -> Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${benefitAppointmentStates[appointment.status]} · ${appointment.code}", style = MaterialTheme.typography.titleSmall)
                    Text("${benefitTime(appointment.startsAt)} a ${benefitTime(appointment.endsAt)} (Lima)")
                    Text("Responsable: ${appointment.responsibleName}")
                    Text(if (data.isCached) "Horario guardado; confirma con conexión si hubo cambios." else "El gimnasio programa o reprograma la cita. Revisa también los avisos de tu bandeja.", style = MaterialTheme.typography.bodySmall)
                } } } ?: Text("Sin cita registrada. Consulta con tu gimnasio la atención de este beneficio.", style = MaterialTheme.typography.bodySmall)
                if (request.canCancel) OutlinedButton(onClick = { viewModel.prepare("CANCEL", request.id) }, enabled = !disabled && !state.editing, modifier = Modifier.fillMaxWidth()) { Text("Cancelar y recuperar ${request.pointsCost} puntos") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { viewModel.page(-1, requests = true) }, enabled = !state.loading && !state.writing && !state.editing && data.requestPage > 0, modifier = Modifier.weight(1f)) { Text("Solicitudes anteriores") }
                OutlinedButton(onClick = { viewModel.page(1, requests = true) }, enabled = !state.loading && !state.writing && !state.editing && data.hasMoreRequests, modifier = Modifier.weight(1f)) { Text("Más solicitudes") }
            }
        }
        OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading && !state.writing && !state.editing && state.proposal == null, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Actualizar beneficios") }
    }
    state.proposal?.let { proposal -> AlertDialog(
        onDismissRequest = viewModel::dismiss,
        title = { Text(when(proposal.action) { "REDEEM" -> "Solicitar beneficio con puntos"; "CANCEL" -> "Cancelar solicitud"; else -> "Guardar personalización" }) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(proposal.label)
            Text(when(proposal.action) { "REDEEM" -> "Se reservará un cupo y se descontarán ${proposal.pointsCost} puntos disponibles. El gimnasio deberá realizar y confirmar el servicio. Puedes cancelar mientras esté pendiente para recuperar esos puntos. No genera cobros, productos o comprobantes fiscales."
                "CANCEL" -> "Se cancelará la solicitud pendiente y se reintegrarán ${proposal.pointsCost} puntos disponibles una sola vez. Tu acumulado histórico no aumenta. Después del cumplimiento no se puede cancelar automáticamente."
                else -> "Guardarás categorías, orden y filtro en tu sede. No cambia tu membresía, puntos, tema o permisos de comunicación." })
            Row(Modifier.fillMaxWidth().toggleable(value = state.confirmed, enabled = !state.writing, role = Role.Checkbox, onValueChange = viewModel::confirmReview)) { Checkbox(state.confirmed, null, enabled = !state.writing); Text("Revisé las condiciones y confirmo esta operación", Modifier.weight(1f).padding(top = 12.dp)) }
        } },
        confirmButton = { TextButton(onClick = viewModel::confirm, enabled = state.confirmed && !state.writing) { Text("Confirmar operación") } },
        dismissButton = { TextButton(onClick = viewModel::dismiss, enabled = !state.writing) { Text("Volver") } }
    ) }
}
