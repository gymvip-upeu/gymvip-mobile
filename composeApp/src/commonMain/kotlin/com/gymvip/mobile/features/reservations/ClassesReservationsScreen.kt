package com.gymvip.mobile.features.reservations

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.gymvip.mobile.features.training.EnterpriseTrainingRepository
import com.gymvip.mobile.features.training.GymClassDto
import com.gymvip.mobile.presentation.component.GuideHint
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassesReservationsScreen(
    repository: EnterpriseTrainingRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var classes by remember { mutableStateOf<List<GymClassDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var feedback by remember { mutableStateOf<String?>(null) }

    var changingClass by remember { mutableStateOf<String?>(null) }

    suspend fun loadClasses() {
        loading = true
        repository.listClasses()
            .onSuccess { classes = it }
            .onFailure { feedback = it.message ?: "No se pudieron cargar las clases disponibles." }
        loading = false
    }

    LaunchedEffect(Unit) { loadClasses() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Clases y Reservas") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GuideHint(
                title = "Validación de cupos en servidor",
                description = "Toda reserva verifica tu membresía vigente y disponibilidad de cupos en tiempo real para evitar sobreocupación o reservas duplicadas."
            )

            if (!feedback.isNullOrBlank()) {
                Text(feedback ?: "", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }

            if (loading) {
                CircularProgressIndicator()
            } else if (classes.isEmpty()) {
                Text("No hay clases programadas en este momento.")
            } else {
                classes.forEach { item ->
                    val available = (item.capacity - item.reservedCount).coerceAtLeast(0)
                    val occupancy = if (item.capacity > 0) (item.reservedCount.toFloat() / item.capacity).coerceIn(0f, 1f) else 0f
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(item.category, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.weight(1f))
                                Text("${item.durationMinutes} min", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Instructor · ${item.trainerName}", style = MaterialTheme.typography.bodyMedium)
                            if (!item.branchName.isNullOrBlank()) {
                                Text(item.branchName.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("Horario: ${formatClassTime(item.startsAt)} (${item.durationMinutes} min)", style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(progress = { occupancy }, modifier = Modifier.fillMaxWidth())
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${item.reservedCount.coerceAtMost(item.capacity)} inscritos", style = MaterialTheme.typography.labelMedium)
                                Text("$available cupos libres", style = MaterialTheme.typography.labelMedium, color = if (available > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                            }
                            if (item.reservedByMe) {
                                Text(
                                    if (item.myReservationStatus == "LISTA_ESPERA") "En lista de espera" else "Reserva confirmada",
                                    color = MaterialTheme.colorScheme.primary
                                )
                                OutlinedButton(enabled = changingClass == null, onClick = {
                                    changingClass = item.id
                                    scope.launch {
                                        repository.cancelClass(item.id)
                                            .onSuccess { feedback = "Reserva cancelada."; loadClasses() }
                                            .onFailure { feedback = it.message }
                                        changingClass = null
                                    }
                                }, modifier = Modifier.fillMaxWidth()) { Text(if (item.myReservationStatus == "LISTA_ESPERA") "Salir de lista de espera" else "Cancelar reserva") }
                            } else {
                                Button(enabled = changingClass == null, onClick = {
                                    changingClass = item.id
                                    scope.launch {
                                        repository.reserveClass(item.id)
                                            .onSuccess { res ->
                                                val st = res["status"]?.toString()?.replace("\"", "") ?: "RESERVADA"
                                                feedback = if (st == "LISTA_ESPERA") "Clase llena: añadido a lista de espera." else "Cupo reservado con éxito."
                                                loadClasses()
                                            }
                                            .onFailure { feedback = it.message ?: "No se pudo completar la reserva." }
                                        changingClass = null
                                    }
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (available > 0) "Reservar cupo" else "Unirse a lista de espera")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatClassTime(value: String): String {
    val local = runCatching { Instant.parse(value).toLocalDateTime(TimeZone.of("America/Lima")).toString() }
        .getOrDefault(value)
    return local.replace('T', ' ').take(16)
}
