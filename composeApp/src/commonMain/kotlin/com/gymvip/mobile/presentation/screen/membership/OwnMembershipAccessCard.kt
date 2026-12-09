package com.gymvip.mobile.presentation.screen.membership

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.MembershipAccessMode
import com.gymvip.mobile.presentation.viewmodel.MembershipUiState
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Read-only projection. Cached eligibility never becomes an offline access credential. */
@Composable
fun OwnMembershipAccessCard(state: MembershipUiState, onRetry: () -> Unit) {
    val value = state.access
    if (value == null && !state.accessLoading && state.accessError == null) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Modalidades y sesiones de mi cuenta", style = MaterialTheme.typography.titleMedium)
        if (state.accessLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.accessError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        if (value != null) {
            Text("Sede consultada: ${value.branchName}", style = MaterialTheme.typography.bodyMedium)
            val lastQuery = runCatching { Instant.parse(value.generatedAt).toLocalDateTime(TimeZone.of("America/Lima")).toString().replace('T', ' ') }.getOrDefault(value.asOfDate)
            Text("Estado al ${value.asOfDate}. Última consulta: $lastQuery (Lima)", style = MaterialTheme.typography.bodySmall)
            if (value.isCached) Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                Text("Instantánea guardada sin conexión. El saldo y la cobertura pueden haber cambiado. Esta pantalla no autoriza ingreso ni consumo de sesiones offline.",
                    modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium)
            }
            if (value.periods.isEmpty()) Text("No hay períodos de estas modalidades para mostrar. Recepción puede revisar la afiliación y sus derechos.")
            value.periods.forEach { period ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(period.planName, style = MaterialTheme.typography.titleSmall)
                        Text(when (period.mode) {
                            MembershipAccessMode.INDIVIDUAL -> "Individual"
                            MembershipAccessMode.FAMILY -> if (period.beneficiary) "Familiar · mi cobertura como beneficiario" else "Familiar · titular"
                            MembershipAccessMode.STUDENT -> "Estudiantil"
                            MembershipAccessMode.SESSIONS -> "Por sesiones"
                            MembershipAccessMode.CORPORATE -> if (period.beneficiary) "Corporativo · mi cobertura nominada" else "Corporativo · período del pagador"
                        })
                        Text("Inicio: ${period.startDate} · Termina antes del: ${period.endExclusive}", style = MaterialTheme.typography.bodySmall)
                        Text(if (value.isCached) "Elegibilidad guardada: requiere conexión para confirmar"
                            else if (period.eligibleToday) "Elegible en la fecha de consulta; cada ingreso se valida en el servidor"
                            else if (period.cancelled) "Período cancelado"
                            else "No elegible en la fecha de consulta. Revisa vigencia, acreditación o saldo con Recepción.",
                            color = if (!value.isCached && period.eligibleToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (period.mode == MembershipAccessMode.FAMILY && !period.beneficiary) Text("Personas asignadas: ${period.assignedMembers} de ${period.maxMembers}, incluido titular.")
                        if (period.mode == MembershipAccessMode.CORPORATE) Text("El pago centralizado no concede acceso al pagador. Cada persona necesita una nominación vigente para este período; Recepción gestiona los cambios.")
                        if (period.mode == MembershipAccessMode.SESSIONS) Text(if (period.remainingSessions == null) "Saldo de sesiones pendiente de confirmar."
                            else "Sesiones: ${period.usedSessions} usadas · ${period.remainingSessions} restantes de ${period.includedSessions}.")
                        if (period.mode == MembershipAccessMode.STUDENT) Text(value.studentValidUntil?.let { "Acreditación registrada hasta: $it. Su cobertura la valida el servidor." }
                            ?: "Sin acreditación activa registrada. Solicita revisión a Recepción.")
                    }
                }
            }
            if (value.historyLimited) Text("Historial limitado a30 períodos propios y30 como beneficiario. Solicita el detalle anterior a tu gimnasio.", style = MaterialTheme.typography.bodySmall)
            Text("Las altas y cambios de beneficiarios o acreditaciones se gestionan en el gimnasio. No se muestran documentos ni datos de otras personas.", style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = onRetry, enabled = !state.accessLoading, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Actualizar modalidades y sesiones")
        }
    }
}
