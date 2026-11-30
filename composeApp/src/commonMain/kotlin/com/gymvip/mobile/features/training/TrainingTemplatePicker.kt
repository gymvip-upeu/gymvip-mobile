package com.gymvip.mobile.features.training

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.exercises.ExerciseCatalogItem
import com.gymvip.mobile.features.exercises.ExerciseMedia

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrainingTemplatePicker(templates: List<TrainingTemplate>, exercises: List<ExerciseCatalogItem>, enabled: Boolean, onStart: (WorkoutRoutineDto) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<TrainingTemplate?>(null) }
    var dayIndex by remember { mutableStateOf(0) }
    OutlinedCard(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Explorar rutinas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${templates.size} sistemas · Elige una distribución y un día", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ExpandMore, contentDescription = null)
        }
    }
    if (expanded) {
        Text("Plantillas de referencia", style = MaterialTheme.typography.titleMedium)
        Text("El entrenador adapta la carga, la frecuencia y los ejercicios a cada persona. Las distribuciones de 5–6 días son opciones avanzadas para adultos.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        templates.forEach { template ->
            val openTemplate = { chosen = template; dayIndex = 0 }
            Card(onClick = openTemplate, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(template.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${template.level} · ${template.frequency}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(template.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = openTemplate, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) {
                        Text("Ver días y ejercicios")
                    }
                }
            }
        }
    }
    chosen?.let { template ->
        ModalBottomSheet(onDismissRequest = { chosen = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(template.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("${template.level} · ${template.frequency}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Selecciona el día", style = MaterialTheme.typography.titleSmall)
                template.days.forEachIndexed { index, day ->
                    FilterChip(selected = dayIndex == index, onClick = { dayIndex = index }, label = { Text(day.title) })
                }
                val day = template.days[dayIndex]
                Text("${day.items.size} ejercicios · ${day.items.sumOf { it.sets }} series de referencia", style = MaterialTheme.typography.titleMedium)
                day.items.forEach { item ->
                    val media = exercises.firstOrNull { it.id == item.catalogId }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (media != null) ExerciseMedia(media, false, Modifier.size(64.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text("${item.sets} × ${item.reps} · Descanso ${item.rest} s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (media == null) Text("Técnica con el entrenador · Sin imagen exacta", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Text("Calienta 5–10 minutos. La plantilla no asigna una carga ni reemplaza la indicación de tu entrenador.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { onStart(TrainingTemplates.routine(template, dayIndex)); chosen = null }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Iniciar este día") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
