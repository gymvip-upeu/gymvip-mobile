package com.gymvip.mobile.presentation.screen.membership

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.presentation.viewmodel.BenefitAgendaViewModel
import kotlinx.datetime.*

private fun agendaTime(value: String) = runCatching { Instant.parse(value).toLocalDateTime(TimeZone.of("America/Lima")).toString().replace('T', ' ') }.getOrDefault("Fecha no disponible")
@Composable fun AssignedBenefitAgendaPanel(viewModel: BenefitAgendaViewModel) {
    val state by viewModel.uiState.collectAsState(); LaunchedEffect(viewModel) { viewModel.loadOnce() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(); Text("Mis citas de beneficios", style = MaterialTheme.typography.titleMedium)
        Text("Solo citas asignadas a tu cuenta y sede actuales. La web comprueba turnos y cruces con clases antes de programar. El cumplimiento se gestiona con el permiso correspondiente. Requiere conexión.")
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.data?.let { data ->
            Text("${data.from} a ${data.until} (Lima). Consulta ${agendaTime(data.generatedAt)}", style = MaterialTheme.typography.bodySmall)
            if (data.items.isEmpty()) Text("No tienes citas asignadas en este intervalo.")
            data.items.forEach { e -> Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(e.benefitTitle, style = MaterialTheme.typography.titleSmall); Text("${e.memberName} · ${e.branchName}")
                Text("${e.requestCode} · ${e.appointment.code}", style = MaterialTheme.typography.bodySmall)
                Text("${agendaTime(e.appointment.startsAt)} a ${agendaTime(e.appointment.endsAt)} (Lima)")
                Text("${benefitAppointmentStates[e.appointment.status]} · ${benefitRequestStates[e.requestStatus]}")
            } } }
        }
        OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Actualizar mi agenda") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedButton(onClick = { viewModel.page(-1) }, enabled = !state.loading && state.page > 0, modifier = Modifier.weight(1f)) { Text("Anterior") }; OutlinedButton(onClick = { viewModel.page(1) }, enabled = !state.loading && state.data?.hasNext == true, modifier = Modifier.weight(1f)) { Text("Siguiente") } }
    }
}
