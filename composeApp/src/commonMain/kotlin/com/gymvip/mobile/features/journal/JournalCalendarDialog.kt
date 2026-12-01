package com.gymvip.mobile.features.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.datetime.*

@Composable
internal fun JournalCalendarDialog(
    days: List<JournalDay>,
    month: LocalDate,
    onMonthChange: (LocalDate) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onRegisterToday: () -> Unit,
    onDismiss: () -> Unit
) {
    val today = journalToday()
    val offset = month.dayOfWeek.isoDayNumber - 1
    val count = month.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).dayOfMonth
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(0.95f), shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
            Column(Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Mi calendario", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Cerrar calendario") }
                }
                Text("Toca un día para ver o completar su registro. Los días con actividad quedan marcados al guardar.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onMonthChange(month.minus(1, DateTimeUnit.MONTH)) }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Mes anterior") }
                    Text("${monthNames[month.monthNumber - 1]} ${month.year}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { onMonthChange(month.plus(1, DateTimeUnit.MONTH)) }) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Mes siguiente") }
                }
                Column(Modifier.horizontalScroll(rememberScrollState()).width(360.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    listOf("L", "M", "X", "J", "V", "S", "D").forEach { label ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (row in 0 until (offset + count + 6) / 7) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(7) { col ->
                            val number = row * 7 + col - offset + 1
                            val date = if (number in 1..count) LocalDate(month.year, month.monthNumber, number) else null
                            val matchingDay = date?.let { target -> days.firstOrNull { it.date == target.toString() } }
                            val completed = journalHeatLevel(matchingDay) > 0
                            val isToday = date == today
                            val fill = when {
                                completed -> MaterialTheme.colorScheme.primaryContainer
                                isToday -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp))
                                .then(if (date != null) Modifier.background(fill).clickable(role = Role.Button) { onSelectDate(date) }
                                    .semantics { contentDescription = "$number de ${monthNames[month.monthNumber - 1]} de ${month.year}${if (completed) ", con registro" else ", sin registro"}${if (isToday) ", hoy" else ""}" } else Modifier),
                                contentAlignment = Alignment.Center) {
                                if (date != null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(number.toString(), style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (completed || isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = if (completed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                                    if (completed) Icon(Icons.Outlined.Check, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    else if (isToday) Box(Modifier.size(4.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSecondaryContainer))
                                }
                            }
                        }
                    }
                }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Día con actividad guardada", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = onRegisterToday, modifier = Modifier.fillMaxWidth()) { Text("¿Cómo te fue hoy?") }
            }
        }
    }
}
