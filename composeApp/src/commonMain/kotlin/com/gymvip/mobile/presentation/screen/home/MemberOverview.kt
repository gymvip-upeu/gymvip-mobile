package com.gymvip.mobile.presentation.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.saas.SaasExperienceApi
import com.gymvip.mobile.features.training.EnterpriseTrainingRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.math.round

@Composable
internal fun MemberOverview(
    accountId: String,
    training: EnterpriseTrainingRepository,
    wellness: SaasExperienceApi,
    onTraining: () -> Unit,
    onClasses: () -> Unit,
    onProgress: () -> Unit
) {
    var routine by remember(accountId) { mutableStateOf<String?>(null) }
    var upcoming by remember(accountId) { mutableStateOf<String?>(null) }
    var progress by remember(accountId) { mutableStateOf<String?>(null) }
    var bmi by remember(accountId) { mutableStateOf<Double?>(null) }

    LaunchedEffect(accountId) {
        coroutineScope {
            val routines = async { training.fetchRoutines(accountId) }
            val classes = async { training.listClasses() }
            val summary = async { training.fetchProgress(accountId) }
            val physical = async { wellness.getPhysicalProfile() }
            routine = routines.await().fold(
                onSuccess = { it.firstOrNull()?.title ?: "Aún no tienes rutinas disponibles." },
                onFailure = { "No se pudieron consultar tus rutinas." }
            )
            upcoming = classes.await().fold(
                onSuccess = { list ->
                    list.filter { it.myReservationStatus == "RESERVADA" || (it.myReservationStatus == null && it.reservedByMe) }
                        .minByOrNull { it.startsAt }?.let {
                            it.title + " · " + it.startsAt.replace('T', ' ').take(16) + " (Lima)"
                        } ?: "Aún no tienes clases reservadas."
                },
                onFailure = { "No se pudieron consultar tus reservas." }
            )
            progress = summary.await().let { it.totalSessions.toString() + " sesiones registradas" }
            bmi = physical.await().getOrNull()?.takeIf { it.configured }?.bmiValue?.takeIf { it.isFinite() && it > 0.0 }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                "Tu actividad",
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            OverviewRow(
                title = "Rutina disponible",
                value = routine,
                action = "Entrenar",
                icon = Icons.Outlined.FitnessCenter,
                onClick = onTraining
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            OverviewRow(
                title = "Próxima clase",
                value = upcoming,
                action = "Ver clases",
                icon = Icons.Outlined.CalendarMonth,
                onClick = onClasses
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            OverviewRow(
                title = "Progreso",
                value = progress,
                action = "Ver progreso",
                icon = Icons.Outlined.BarChart,
                onClick = onProgress
            )
            bmi?.let { value ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("IMC informativo", style = MaterialTheme.typography.labelMedium)
                            Text("${(round(value * 10.0) / 10.0)} · consulta su significado en tu perfil físico", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewRow(
    title: String,
    value: String?,
    action: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                value ?: "Consultando…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = onClick) { Text(action, maxLines = 1) }
    }
}
