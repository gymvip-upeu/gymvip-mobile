package com.gymvip.mobile.presentation.screen.inbox

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.ScheduleNoticeKind
import com.gymvip.mobile.domain.model.ScheduleNoticeWindow
import com.gymvip.mobile.presentation.viewmodel.ScheduleNoticeUiState
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@Composable
internal fun ScheduleNoticeContent(state: ScheduleNoticeUiState, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider()
        Text("Horario y estado actual", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text("El mensaje anterior conserva lo anunciado entonces. Consultar o marcarlo como leído no confirma asistencia, no mueve citas ni cambia tu reserva.", style = MaterialTheme.typography.bodyMedium)
        if (state.loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text("Consultando el horario autorizado…")
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.detail?.let { d ->
            Text(d.label, style = MaterialTheme.typography.titleMedium)
            Text(d.branchName)
            Text(if (d.kind == ScheduleNoticeKind.CLASS) "Clase" else "Turno de trabajo", style = MaterialTheme.typography.labelLarge)
            if (d.changedAgain) Text("Hubo otro cambio después de este aviso. Utiliza la información actual consultada, no la fecha del mensaje histórico.", color = MaterialTheme.colorScheme.error)
            ScheduleWindow("Antes del cambio", d.before)
            ScheduleWindow(if (d.action == com.gymvip.mobile.domain.model.ScheduleNoticeAction.CANCEL) "Horario cancelado en este aviso" else "Anunciado en este aviso", d.announced)
            Text(when {
                d.cancelled -> "Estado actual: cancelado. El horario registrado ya no está vigente."
                d.currentStatus in setOf("FINALIZADA", "COMPLETADA", "REALIZADA") -> "Estado actual: finalizado."
                d.currentStatus in setOf("PROGRAMADA", "PROGRAMADO") -> "Estado actual: programado."
                else -> "Estado actual: consulta al gimnasio antes de asistir."
            }, fontWeight = FontWeight.SemiBold)
            ScheduleWindow(if (d.cancelled) "Último horario registrado" else "Horario registrado actual", d.current)
            d.reservationStatus?.let { status -> Text(when (status) {
                "RESERVADA" -> if (d.cancelled) "La clase figura cancelada. Consulta al gimnasio sobre tu reserva." else "Tu reserva sigue confirmada."
                "LISTA_ESPERA" -> "Sigues en lista de espera; este aviso no confirma un cupo."
                else -> "Tu reserva está cancelada."
            }) }
            Text("Los horarios se muestran en hora de Lima. Vuelve a consultar antes de asistir; esta lectura no reserva disponibilidad.", style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onRetry, enabled = !state.loading) {
            Icon(Icons.Outlined.Event, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (state.detail == null) "Consultar horario actual" else "Actualizar horario")
        }
    }
}

@Composable
private fun ScheduleWindow(label: String, window: ScheduleNoticeWindow?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(if (window == null) "Horario no disponible en este registro." else "${lima(window.startsAt)} a ${lima(window.endsAt)} (Lima)", style = MaterialTheme.typography.bodyMedium)
    }
}
private fun lima(value: String): String {
    val d = Instant.parse(value).toLocalDateTime(TimeZone.of("America/Lima"))
    fun Int.two() = toString().padStart(2, '0')
    return "${d.dayOfMonth.two()}/${d.monthNumber.two()}/${d.year} ${d.hour.two()}:${d.minute.two()}"
}
