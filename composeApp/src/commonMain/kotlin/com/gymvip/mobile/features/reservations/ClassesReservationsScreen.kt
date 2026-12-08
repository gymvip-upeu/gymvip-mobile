package com.gymvip.mobile.features.reservations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.features.training.EnterpriseTrainingRepository
import com.gymvip.mobile.features.training.GymClassDto
import com.gymvip.mobile.presentation.component.GuideHint
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private data class ReservationProposal(val item: GymClassDto, val cancel: Boolean, val requestId: String)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalUuidApi::class)
@Composable
fun ClassesReservationsScreen(repository: EnterpriseTrainingRepository, canReserve: Boolean = false, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var classes by remember(repository) { mutableStateOf<List<GymClassDto>>(emptyList()) }
    var sessionKey by remember(repository) { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var changingClass by remember { mutableStateOf<String?>(null) }
    var uncertain by remember { mutableStateOf(false) }
    var proposal by remember { mutableStateOf<ReservationProposal?>(null) }

    suspend fun loadClasses(): Boolean {
        loading = true; loadError = null
        val current = repository.classSessionKey()
        if (current == null || sessionKey != null && current != sessionKey) {
            classes = emptyList(); loadError = "La cuenta cambió. Vuelve a abrir las clases."; loading = false
            return false
        }
        sessionKey = current
        val result = repository.listClasses(current)
        result.onSuccess { classes = it; uncertain = false }
            .onFailure {
                if (it is AppError.Unauthorized) classes = emptyList()
                loadError = "No pudimos actualizar las clases. Revisa tu conexión y vuelve a consultar."
            }
        loading = false
        return result.isSuccess
    }
    LaunchedEffect(repository, canReserve) { loadClasses() }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Clases y reservas") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver") }
        }, actions = {
            IconButton(enabled = !loading && changingClass == null, onClick = { scope.launch { loadClasses() } }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Actualizar clases")
            }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            GuideHint(title = if (canReserve) "Reserva tu próxima clase" else "Programación de clases",
                description = if (canReserve) "La espera sigue el orden de solicitud y requiere cobertura válida al liberar un cupo. Reservar no consume sesiones; la asistencia sí. Necesitas conexión para confirmar los cambios."
                else "Consulta las clases de tu ámbito. Gestiona participantes y cancelaciones desde el portal web.")
            if (loading) CircularProgressIndicator()
            loadError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (loadError != null && classes.isNotEmpty()) Text("Se conserva la última consulta de esta pantalla. Los cupos pueden haber cambiado; actualiza antes de operar.", style = MaterialTheme.typography.bodySmall)
            feedback?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (uncertain) Text("El resultado no pudo confirmarse. Actualiza las clases antes de repetir la operación.", color = MaterialTheme.colorScheme.error)
            if (!loading && loadError == null && classes.isEmpty()) Text("No hay clases programadas en este momento.")
            classes.forEach { item ->
                val future = runCatching { Instant.parse(item.startsAt) > Clock.System.now() }.getOrDefault(false)
                val open = item.status == "PROGRAMADA" && future
                val available = (item.capacity - item.reservedCount).coerceAtLeast(0)
                val enabled = !loading && changingClass == null && !uncertain && loadError == null && open
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${item.category} · ${item.trainerName}", style = MaterialTheme.typography.bodySmall)
                        item.branchName?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        item.spaceName?.takeIf(String::isNotBlank)?.let { Text("Espacio: $it", style = MaterialTheme.typography.bodySmall) }
                        Text("${formatClassTime(item.startsAt)} (Lima) · ${item.durationMinutes} min")
                        Text("Confirmadas: ${item.reservedCount} / ${item.capacity} · Disponibles: $available", style = MaterialTheme.typography.labelMedium)
                        item.waitingCount?.let { Text("En espera: $it", style = MaterialTheme.typography.labelMedium) }
                        if (!canReserve) Text("Estado: ${if (item.status == "PROGRAMADA") "Programada" else if (item.status == "CANCELADA") "Cancelada" else "Consulta el portal"}")
                        else if (item.reservedByMe) {
                            Text(if (item.myReservationStatus == "LISTA_ESPERA") {
                                item.myWaitlistPosition?.let { "En espera · Posición $it" } ?: "En espera · Actualiza para consultar tu posición"
                            } else "Reserva confirmada", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            if (item.myReservationId == null) Text("Actualiza las clases para identificar tu reserva antes de cancelarla.")
                            OutlinedButton(enabled = enabled && item.myReservationId != null, onClick = {
                                proposal = ReservationProposal(item, true, Uuid.random().toString())
                            }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Outlined.Close, contentDescription = null)
                                Text(if (item.myReservationStatus == "LISTA_ESPERA") "Salir de lista de espera" else "Cancelar reserva", Modifier.padding(start = 8.dp))
                            }
                        } else if (open) {
                            Button(enabled = enabled, onClick = { proposal = ReservationProposal(item, false, Uuid.random().toString()) }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                                Text(if (available > 0 && item.waitingCount == 0) "Solicitar cupo" else "Solicitar reserva o espera", Modifier.padding(start = 8.dp))
                            }
                        } else Text("Las reservas y cancelaciones de esta clase están cerradas.")
                        if (changingClass == item.id) Text("Confirmando con el servidor…")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    proposal?.let { current ->
        AlertDialog(onDismissRequest = { if (changingClass == null) proposal = null },
            title = { Text(if (current.cancel) "Confirmar cancelación" else "Solicitar reserva") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(current.item.title, fontWeight = FontWeight.Bold)
                Text("${formatClassTime(current.item.startsAt)} (Lima)")
                Text(if (current.cancel) "Dejarás esta reserva o tu posición de espera. Si tenías cupo, el servidor considerará a la siguiente persona elegible. No se devuelve ninguna sesión consumida por otra asistencia."
                    else "El servidor confirmará cupo o posición de espera según disponibilidad, cobertura y reservas previas. Esto no realiza ningún cobro.")
            } },
            dismissButton = { TextButton(enabled = changingClass == null, onClick = { proposal = null }) { Text("Volver") } },
            confirmButton = { TextButton(enabled = changingClass == null && !uncertain, onClick = {
                if (changingClass == null) {
                    changingClass = current.item.id
                    scope.launch {
                        val result = if (current.cancel) repository.cancelClass(current.item.id, current.item.myReservationId, sessionKey)
                            else repository.reserveClass(current.item.id, current.requestId, sessionKey)
                        result.onSuccess { response ->
                            val status = (response["status"] as? JsonPrimitive)?.contentOrNull
                            feedback = if (current.cancel) "Cancelación confirmada." else when (status) {
                                "RESERVADA" -> "Reserva confirmada."
                                "LISTA_ESPERA" -> "Solicitud recibida en lista de espera. Consulta tu posición actualizada."
                                else -> "Este intento ya fue cancelado. Consulta las clases antes de solicitar otra reserva."
                            }
                        }.onFailure {
                            uncertain = true
                            feedback = if (it is AppError.Unauthorized) "La sesión cambió. Vuelve a abrir las clases."
                                else "No pudimos confirmar el cambio. Consulta el estado antes de repetirlo."
                            if (it is AppError.Unauthorized) classes = emptyList()
                        }
                        proposal = null
                        if (result.isSuccess) loadClasses()
                        changingClass = null
                    }
                }
            }) { Text(if (changingClass == null) "Confirmar" else "Confirmando…") } })
    }
}

private fun formatClassTime(value: String): String = runCatching {
    Instant.parse(value).toLocalDateTime(TimeZone.of("America/Lima")).toString().replace('T', ' ').take(16)
}.getOrDefault("Horario no disponible")
