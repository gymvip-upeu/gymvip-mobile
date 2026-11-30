package com.gymvip.mobile.features.training

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.exercises.ExerciseCatalogItem
import com.gymvip.mobile.features.exercises.ExerciseCatalogRepository
import com.gymvip.mobile.features.exercises.ExerciseMedia
import com.gymvip.mobile.features.exercises.exerciseIdForRoutineName
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

@Composable
fun TrainingExperienceScreen(
    accountId: String,
    repository: EnterpriseTrainingRepository,
    exerciseRepository: ExerciseCatalogRepository,
    onOpenExercises: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenJournal: () -> Unit,
    onOpenWellnessPlanner: () -> Unit,
    onOpenClasses: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var routines by remember(accountId) { mutableStateOf<List<WorkoutRoutineDto>>(emptyList()) }
    var templates by remember { mutableStateOf<List<TrainingTemplate>>(emptyList()) }
    var assignedExpanded by remember { mutableStateOf(false) }
    var exercises by remember(accountId) { mutableStateOf<List<ExerciseCatalogItem>>(emptyList()) }
    var activeRoutine by remember(accountId) { mutableStateOf<WorkoutRoutineDto?>(null) }
    var loading by remember(accountId) { mutableStateOf(true) }
    var statusMessage by remember(accountId) { mutableStateOf<String?>(null) }
    var elapsedSeconds by remember(accountId) { mutableStateOf(0) }
    var restSecondsRemaining by remember(accountId) { mutableStateOf(0) }
    var isPaused by remember(accountId) { mutableStateOf(false) }
    var exerciseIndex by rememberSaveable(accountId) { mutableStateOf(0) }
    var completion by remember(accountId) { mutableStateOf<WorkoutCompletion?>(null) }
    var savedDraft by remember(accountId) { mutableStateOf<ActiveWorkoutDraft?>(null) }
    val setDrafts = remember(accountId) { mutableStateMapOf<String, SetDraft>() }
    var restored by remember(accountId) { mutableStateOf(false) }
    var saving by remember(accountId) { mutableStateOf(false) }

    LaunchedEffect(accountId) {
        repository.readActiveWorkout(accountId)?.let { draft ->
            setDrafts.putAll(draft.sets)
            elapsedSeconds = draft.elapsedSeconds
            restSecondsRemaining = draft.restSeconds
            isPaused = true
            exerciseIndex = draft.currentExerciseIndex.coerceIn(0, (draft.routine.items.size - 1).coerceAtLeast(0))
            activeRoutine = draft.routine
        }
        restored = true
    }

    LaunchedEffect(accountId) {
        loading = true
        templates = TrainingTemplates.load()
        repository.fetchRoutines(accountId)
            .onSuccess { routines = it }
            .onFailure { statusMessage = it.message ?: "No hay conexión. Las rutinas guardadas se mostrarán si están disponibles." }
        runCatching { exerciseRepository.loadCatalog() }.onSuccess { exercises = it }
        loading = false
    }

    val snapshot = setDrafts.toMap()
    LaunchedEffect(restored, activeRoutine, snapshot, elapsedSeconds / 10, restSecondsRemaining == 0, isPaused, exerciseIndex) {
        if (restored) activeRoutine?.let {
            repository.persistActiveWorkout(
                accountId,
                ActiveWorkoutDraft(it, snapshot, elapsedSeconds, restSecondsRemaining, isPaused, exerciseIndex)
            )
        }
    }

    LaunchedEffect(activeRoutine != null, isPaused) {
        while (activeRoutine != null && !isPaused) {
            delay(1000)
            elapsedSeconds++
            if (restSecondsRemaining > 0) restSecondsRemaining--
        }
    }

    val current = activeRoutine
    val currentItem = current?.items?.getOrNull(exerciseIndex)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (current == null) {
            Text("Entreno", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Rutinas y herramientas para acompañar tu progreso.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            QuickTrainingActions(
                onOpenExercises = onOpenExercises,
                onOpenProgress = onOpenProgress,
                onOpenJournal = onOpenJournal,
                onOpenClasses = onOpenClasses,
                onOpenWellnessPlanner = onOpenWellnessPlanner
            )
            statusMessage?.let {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Text(it, Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            savedDraft?.let { draft ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tienes una sesión pausada", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${draft.routine.title} · ${draft.sets.values.count { it.done }} series marcadas", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                setDrafts.clear()
                                setDrafts.putAll(draft.sets)
                                elapsedSeconds = draft.elapsedSeconds
                                restSecondsRemaining = draft.restSeconds
                                exerciseIndex = draft.currentExerciseIndex.coerceIn(0, (draft.routine.items.size - 1).coerceAtLeast(0))
                                isPaused = true
                                activeRoutine = draft.routine
                                savedDraft = null
                            }, modifier = Modifier.weight(1f)) { Text("Continuar sesión") }
                            TextButton(onClick = {
                                repository.persistActiveWorkout(accountId, null)
                                savedDraft = null
                                statusMessage = "Sesión pausada descartada."
                            }) { Text("Descartar") }
                        }
                    }
                }
            }
            completion?.let { WorkoutCompletionCard(it) }
            fun startRoutine(routine: WorkoutRoutineDto) {
                completion = null; statusMessage = null; setDrafts.clear(); exerciseIndex = 0
                elapsedSeconds = 0; restSecondsRemaining = 0; isPaused = false; activeRoutine = routine
            }
            if (loading) Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else {
                TrainingTemplatePicker(templates, exercises, savedDraft == null, ::startRoutine)
                if (routines.isNotEmpty()) {
                    OutlinedButton(onClick = { assignedExpanded = !assignedExpanded }, modifier = Modifier.fillMaxWidth()) { Text(if (assignedExpanded) "Ocultar rutinas de mi cuenta" else "Rutinas de mi cuenta (" + routines.size + ")") }
                    if (assignedExpanded) routines.forEach { routine -> RoutineFeatureCard(routine, exercises, enabled = savedDraft == null) { startRoutine(routine) } }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = {
                    isPaused = true
                    val draft = ActiveWorkoutDraft(current, setDrafts.toMap(), elapsedSeconds, restSecondsRemaining, true, exerciseIndex)
                    repository.persistActiveWorkout(accountId, draft)
                    savedDraft = draft
                    activeRoutine = null
                    statusMessage = "La sesión quedó guardada para retomarla."
                }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver a rutinas")
                }
                Column(Modifier.weight(1f)) {
                    Text(if (isPaused) "SESIÓN EN PAUSA" else "SESIÓN EN CURSO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(current.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { isPaused = !isPaused }) {
                    Icon(if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, contentDescription = if (isPaused) "Reanudar sesión" else "Pausar sesión")
                }
            }
            SessionTimerCard(elapsedSeconds, isPaused)
            if (currentItem != null) {
                val progress = (exerciseIndex + 1f) / current.items.size.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Ejercicio ${exerciseIndex + 1} de ${current.items.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
                val catalogExercise = remember(exercises, currentItem.exerciseName, currentItem.exerciseId) {
                    val id = currentItem.exerciseId.takeIf { it.startsWith("catalog:") }?.removePrefix("catalog:") ?: exerciseIdForRoutineName(currentItem.exerciseName)
                    exercises.firstOrNull { it.id == id }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (catalogExercise != null) {
                        ExerciseMedia(catalogExercise, animated = true, modifier = Modifier.fillMaxWidth().height(210.dp))
                    } else {
                        Box(Modifier.fillMaxWidth().height(170.dp).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.FitnessCenter, null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(currentItem.muscleGroup.ifBlank { "Ejercicio" }, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(currentItem.exerciseName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("${currentItem.muscleGroup.ifBlank { "Rutina" }} · ${currentItem.equipment.ifBlank { "Equipo según rutina" }}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Objetivo: ${currentItem.setsCount.coerceIn(0, 20)} series × ${currentItem.repsTarget}${if (currentItem.repsTarget.contains("segundo")) "" else " repeticiones"}", style = MaterialTheme.typography.bodyMedium)
                    currentItem.trainerNotes?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                if (restSecondsRemaining > 0) RestTimerCard(
                    seconds = restSecondsRemaining,
                    onAdd = { restSecondsRemaining += 15 },
                    onSkip = { restSecondsRemaining = 0 }
                )
                Text("Registra tus series", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                for (setNumber in 1..currentItem.setsCount.coerceIn(0, 20)) {
                    val key = "${currentItem.id}_$setNumber"
                    val fallbackWeight = remember(accountId, currentItem.exerciseId, currentItem.exerciseName) {
                        repository.lastWeightKg(accountId, currentItem.exerciseId, currentItem.exerciseName)?.let(::formatWorkoutWeight) ?: "0"
                    }
                    val draft = setDrafts[key] ?: SetDraft(reps = targetReps(currentItem.repsTarget).toString(), weight = fallbackWeight, done = false)
                    SetEntryCard(
                        setNumber = setNumber,
                        timed = currentItem.repsTarget.contains("segundo"),
                        draft = draft,
                        enabled = !isPaused && !saving,
                        onRepsChange = { setDrafts[key] = draft.copy(reps = it.filter(Char::isDigit).take(3)) },
                        onWeightChange = { setDrafts[key] = draft.copy(weight = normalizeWeightInput(it)) },
                        onWeightStep = { amount -> setDrafts[key] = draft.copy(weight = adjustWorkoutWeight(draft.weight, amount)) },
                        onDoneChange = { checked ->
                            setDrafts[key] = draft.copy(done = checked)
                            if (checked) restSecondsRemaining = currentItem.restSeconds.coerceAtLeast(0)
                        }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { exerciseIndex = (exerciseIndex - 1).coerceAtLeast(0); restSecondsRemaining = 0 },
                        enabled = exerciseIndex > 0,
                        modifier = Modifier.weight(1f)
                    ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null); Spacer(Modifier.width(6.dp)); Text("Anterior") }
                    Button(
                        onClick = { exerciseIndex = (exerciseIndex + 1).coerceAtMost(current.items.lastIndex); restSecondsRemaining = 0 },
                        enabled = exerciseIndex < current.items.lastIndex,
                        modifier = Modifier.weight(1f)
                    ) { Text("Siguiente"); Spacer(Modifier.width(6.dp)); Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) }
                }
            }
            val completedCount = setDrafts.values.count { it.done }
            val allSets = current.items.sumOf { it.setsCount.coerceIn(0, 20) }
            Text("$completedCount de $allSets series marcadas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        activeRoutine = null
                        repository.persistActiveWorkout(accountId, null)
                        setDrafts.clear()
                        elapsedSeconds = 0
                        restSecondsRemaining = 0
                        statusMessage = "Sesión cancelada. No se envió al historial."
                    },
                    enabled = !saving,
                    modifier = Modifier.weight(1f)
                ) { Text("Cancelar") }
                Button(
                    enabled = !saving && !isPaused && setDrafts.values.any { it.done },
                    onClick = {
                        saving = true
                        scope.launch {
                            try {
                            val loggedSets = current.items.flatMap { item ->
                                (1..item.setsCount.coerceIn(0, 20)).mapNotNull { setIdx ->
                                    val draft = setDrafts["${item.id}_$setIdx"]
                                    if (draft?.done == true) WorkoutSetPayload(
                                        exerciseId = item.exerciseId.takeUnless { it.startsWith("catalog:") },
                                        exerciseName = if (item.repsTarget.contains("segundo")) "${item.exerciseName} (${draft.reps} s)" else item.exerciseName,
                                        setNumber = setIdx,
                                        reps = if (item.repsTarget.contains("segundo")) 1 else draft.reps.toIntOrNull() ?: 10,
                                        weightKg = if (item.repsTarget.contains("segundo")) 0.0 else draft.weight.toDoubleOrNull() ?: 0.0
                                    ) else null
                                }
                            }
                            val now = Clock.System.now()
                            val nowIso = now.toString().take(19)
                            val syncId = "wrk_${accountId}_${now.toEpochMilliseconds()}"
                            val payload = WorkoutSessionPayload(
                                routineId = current.id.takeUnless { it.startsWith("template:") },
                                routineTitle = current.title,
                                durationSeconds = elapsedSeconds,
                                notes = "Registrado desde GYM VIP Mobile",
                                clientSyncId = syncId,
                                startedAt = nowIso,
                                completedAt = nowIso,
                                sets = loggedSets
                            )
                            val (saved, message) = repository.saveAndSyncWorkoutSession(accountId, payload)
                            statusMessage = message
                            if (saved || repository.hasQueuedWorkout(accountId, syncId)) {
                                val newRecords = repository.rememberLastWorkoutWeights(accountId, loggedSets)
                                completion = WorkoutCompletion(
                                    routineTitle = current.title,
                                    elapsedSeconds = elapsedSeconds,
                                    completedSets = loggedSets.size,
                                    totalVolumeKg = loggedSets.sumOf { it.reps * it.weightKg },
                                    newRecords = newRecords
                                )
                                activeRoutine = null
                                repository.persistActiveWorkout(accountId, null)
                                setDrafts.clear()
                                exerciseIndex = 0
                                elapsedSeconds = 0
                                restSecondsRemaining = 0
                            }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                statusMessage = failure.message ?: "No se pudo guardar. La sesión sigue abierta para intentarlo otra vez."
                            } finally {
                                saving = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Finalizar")
                }
            }
        }
    }
}

private data class WorkoutCompletion(
    val routineTitle: String,
    val elapsedSeconds: Int,
    val completedSets: Int,
    val totalVolumeKg: Double,
    val newRecords: List<WorkoutSetPayload>
)

@Composable
private fun QuickTrainingActions(
    onOpenExercises: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenJournal: () -> Unit,
    onOpenClasses: () -> Unit,
    onOpenWellnessPlanner: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            TrainingActionCard("Ejercicios", "Busca técnica y grupos musculares", Icons.Outlined.FitnessCenter, onOpenExercises, Modifier.weight(1f))
            TrainingActionCard("Mi progreso", "Sesiones y récords registrados", Icons.Outlined.History, onOpenProgress, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            TrainingActionCard("Mi Bitácora", "Registra cómo te fue", Icons.AutoMirrored.Outlined.MenuBook, onOpenJournal, Modifier.weight(1f))
            TrainingActionCard("Clases", "Consulta horarios y reservas", Icons.Outlined.Groups, onOpenClasses, Modifier.weight(1f))
        }
        OutlinedButton(onClick = onOpenWellnessPlanner, modifier = Modifier.fillMaxWidth()) { Text("Calculadoras y mi semana") }
    }
}

@Composable
private fun TrainingActionCard(title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2)
        }
    }
}

@Composable
private fun RoutineFeatureCard(routine: WorkoutRoutineDto, exercises: List<ExerciseCatalogItem>, enabled: Boolean, onStart: () -> Unit) {
    val featured = remember(exercises, routine.items) {
        routine.items.take(5).mapNotNull { item ->
            val id = item.exerciseId.takeIf { it.startsWith("catalog:") }?.removePrefix("catalog:") ?: exerciseIdForRoutineName(item.exerciseName)
            exercises.firstOrNull { it.id == id }
        }
    }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.FitnessCenter, null, tint = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f)) {
                    Text(routine.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${routine.goal} · ${routine.level}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${routine.durationMinutes} min", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Text("${routine.items.size} ejercicios · Rutina ${if (routine.isPersonal) "personal" else "disponible"}", style = MaterialTheme.typography.bodyMedium)
            if (featured.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    featured.forEach { item ->
                        Column(Modifier.width(84.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ExerciseMedia(item, animated = false, modifier = Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)))
                            Text(item.nameEs, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                        }
                    }
                }
            } else {
                routine.items.take(4).forEach { Text("• ${it.exerciseName} · ${it.setsCount} × ${it.repsTarget}", style = MaterialTheme.typography.bodySmall) }
            }
            routine.notes?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Button(onClick = onStart, enabled = enabled && routine.items.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Iniciar rutina") }
        }
    }
}

@Composable
private fun EmptyRoutineCard(onOpenExercises: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Todavía no hay rutinas disponibles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Puedes explorar la biblioteca de ejercicios mientras las rutinas se cargan desde tu cuenta.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onOpenExercises) { Text("Explorar ejercicios") }
        }
    }
}

@Composable
private fun SessionTimerCard(seconds: Int, paused: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Timer, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(if (paused) "Sesión pausada" else "Tiempo de entrenamiento", style = MaterialTheme.typography.labelMedium)
                Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            if (paused) Text("Pausa", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SetEntryCard(
    setNumber: Int,
    timed: Boolean = false,
    draft: SetDraft,
    enabled: Boolean,
    onRepsChange: (String) -> Unit,
    onWeightChange: (String) -> Unit,
    onWeightStep: (Double) -> Unit,
    onDoneChange: (Boolean) -> Unit
) {
    val validReps = draft.reps.toIntOrNull()?.let { it in 1..999 } == true
    val validWeight = timed || draft.weight.toDoubleOrNull()?.let { it.isFinite() && it in 0.0..1000.0 } == true
    Card(colors = CardDefaults.cardColors(containerColor = if (draft.done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Serie $setNumber", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Checkbox(draft.done, onDoneChange, enabled = enabled && (draft.done || validReps && validWeight))
                Text("Completada", style = MaterialTheme.typography.labelMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    draft.reps, onRepsChange, label = { Text(if (timed) "Segundos" else "Repeticiones") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), enabled = enabled && !draft.done,
                    isError = draft.reps.isNotBlank() && !validReps
                )
                if (!timed) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    OutlinedTextField(
                        draft.weight, onWeightChange, label = { Text("Peso (kg)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(), enabled = enabled && !draft.done,
                        isError = draft.weight.isNotBlank() && !validWeight
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { onWeightStep(-2.5) }, enabled = enabled && !draft.done) { Text("− 2.5") }
                        TextButton(onClick = { onWeightStep(2.5) }, enabled = enabled && !draft.done) { Text("+ 2.5") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RestTimerCard(seconds: Int, onAdd: () -> Unit, onSkip: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Timer, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("Descanso", style = MaterialTheme.typography.labelMedium)
                Text("${seconds}s", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onAdd) { Text("+15 s") }
            TextButton(onClick = onSkip) { Text("Saltar") }
        }
    }
}

@Composable
private fun WorkoutCompletionCard(result: WorkoutCompletion) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Text("Entrenamiento guardado", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(result.routineTitle)
            Text("${result.elapsedSeconds / 60} min · ${result.completedSets} series · ${formatWorkoutWeight(result.totalVolumeKg)} kg de volumen")
            if (result.newRecords.isNotEmpty()) {
                Text("Nuevo mejor peso", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                result.newRecords.forEach { Text("${it.exerciseName}: ${formatWorkoutWeight(it.weightKg)} kg") }
            }
        }
    }
}

private fun normalizeWeightInput(value: String): String {
    val normalized = value.replace(',', '.').filter { it.isDigit() || it == '.' }
    val dot = normalized.indexOf('.')
    return if (dot < 0) normalized.take(7) else normalized.take(dot + 1) + normalized.substring(dot + 1).replace(".", "").take(2)
}

private fun adjustWorkoutWeight(value: String, delta: Double): String {
    val adjusted = ((value.replace(',', '.').toDoubleOrNull() ?: 0.0) + delta).coerceAtLeast(0.0)
    return formatWorkoutWeight(adjusted)
}

private fun formatWorkoutWeight(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString().trimEnd('0').trimEnd('.')

private fun targetReps(value: String): Int = value.substringBefore('-').filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 1000) ?: 10
