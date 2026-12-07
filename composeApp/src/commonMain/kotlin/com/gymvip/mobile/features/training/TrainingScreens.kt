package com.gymvip.mobile.features.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import com.gymvip.mobile.presentation.component.GuideHint
import kotlinx.serialization.Serializable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

@Serializable
internal data class SetDraft(
    val reps: String,
    val weight: String,
    val done: Boolean
)

@Serializable
internal data class ActiveWorkoutDraft(
    val routine: WorkoutRoutineDto,
    val sets: Map<String, SetDraft>,
    val elapsedSeconds: Int,
    val restSeconds: Int,
    val paused: Boolean,
    val currentExerciseIndex: Int = 0
)

@Composable
fun TrainingHubScreen(
    accountId: String,
    repository: EnterpriseTrainingRepository,
    onOpenExercises: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenJournal: () -> Unit = {},
    onOpenWellnessPlanner: () -> Unit = {},
    onOpenClasses: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var routines by remember { mutableStateOf<List<WorkoutRoutineDto>>(emptyList()) }
    var activeRoutine by remember(accountId) { mutableStateOf<WorkoutRoutineDto?>(null) }
    var loading by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var elapsedSeconds by remember(accountId) { mutableStateOf(0) }
    var restSecondsRemaining by remember(accountId) { mutableStateOf(0) }
    var isPaused by remember(accountId) { mutableStateOf(false) }

    val setDrafts = remember(accountId) { mutableStateMapOf<String, SetDraft>() }
    var restored by remember(accountId) { mutableStateOf(false) }
    var saving by remember(accountId) { mutableStateOf(false) }

    LaunchedEffect(accountId) {
        repository.readActiveWorkout(accountId)?.let { draft ->
            setDrafts.putAll(draft.sets)
            elapsedSeconds = draft.elapsedSeconds
            restSecondsRemaining = draft.restSeconds
            isPaused = true
            activeRoutine = draft.routine
        }
        restored = true
    }

    val snapshot = setDrafts.toMap()
    LaunchedEffect(restored, activeRoutine, snapshot, elapsedSeconds / 10, restSecondsRemaining == 0, isPaused) {
        if (restored) activeRoutine?.let {
            repository.persistActiveWorkout(accountId, ActiveWorkoutDraft(it, snapshot, elapsedSeconds, restSecondsRemaining, isPaused))
        }
    }

    LaunchedEffect(accountId) {
        loading = true
        repository.fetchRoutines(accountId)
            .onSuccess { routines = it }
            .onFailure { statusMessage = it.message ?: "Sin conexión. Conéctate una vez para cachear tus rutinas." }
        loading = false
    }

    LaunchedEffect(activeRoutine != null, isPaused) {
        while (activeRoutine != null && !isPaused) {
            delay(1000)
            elapsedSeconds++
            if (restSecondsRemaining > 0) restSecondsRemaining--
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val current = activeRoutine
        if (current == null) {
            Text("Tu entrenamiento", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onOpenExercises) { Text("Ejercicios") }
                TextButton(onClick = onOpenProgress) { Text("Progreso") }
                TextButton(onClick = onOpenClasses) { Text("Clases") }
                TextButton(onClick = onOpenJournal) { Text("Bitácora") }
                TextButton(onClick = onOpenWellnessPlanner) { Text("Plan e IMC") }
            }
        }

        statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium) }

        if (current != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isPaused) "SESIÓN EN PAUSA" else "SESIÓN EN CURSO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(current.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(setDrafts.values.count { it.done }.toString() + " series completadas")
                            Text("Tiempo: ${elapsedSeconds / 60}m ${elapsedSeconds % 60}s", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { isPaused = !isPaused }) {
                            Icon(
                                if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                contentDescription = if (isPaused) "Reanudar sesión" else "Pausar sesión"
                            )
                        }
                    }

                    if (restSecondsRemaining > 0) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Timer, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Descanso: ${restSecondsRemaining}s", fontWeight = FontWeight.Bold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { restSecondsRemaining += 15 }) { Text("+15s") }
                                    OutlinedButton(onClick = { restSecondsRemaining = 0 }) { Text("Saltar") }
                                }
                            }
                        }
                    }

                    current.items.forEach { item ->
                        Text("${item.exerciseName} (${item.setsCount} x ${item.repsTarget})", fontWeight = FontWeight.SemiBold)
                        for (setIdx in 1..item.setsCount) {
                            val key = "${item.id}_$setIdx"
                            val draft = setDrafts[key] ?: SetDraft("10", "20", false)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("S$setIdx", modifier = Modifier.width(26.dp))
                                OutlinedTextField(
                                    value = draft.reps,
                                    onValueChange = { setDrafts[key] = draft.copy(reps = it.filter(Char::isDigit)) },
                                    label = { Text("Reps") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = draft.weight,
                                    onValueChange = { setDrafts[key] = draft.copy(weight = it.filter { ch -> ch.isDigit() || ch == '.' }) },
                                    label = { Text("Kg") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Checkbox(
                                    checked = draft.done,
                                    onCheckedChange = { checked ->
                                        setDrafts[key] = draft.copy(done = checked)
                                        if (checked) restSecondsRemaining = item.restSeconds
                                    }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = {
                            activeRoutine = null
                            elapsedSeconds = 0
                            restSecondsRemaining = 0
                        }, modifier = Modifier.weight(1f)) { Text("Cancelar") }

                        Button(enabled = !saving && setDrafts.values.any { it.done }, onClick = {
                            saving = true
                            scope.launch {
                                val loggedSets = current.items.flatMap { item ->
                                    (1..item.setsCount).mapNotNull { setIdx ->
                                        val draft = setDrafts["${item.id}_$setIdx"]
                                        if (draft?.done == true) {
                                            WorkoutSetPayload(
                                                exerciseId = item.exerciseId,
                                                exerciseName = item.exerciseName,
                                                setNumber = setIdx,
                                                reps = draft.reps.toIntOrNull() ?: 10,
                                                weightKg = draft.weight.toDoubleOrNull() ?: 0.0
                                            )
                                        } else null
                                    }
                                }
                                val nowIso = Clock.System.now().toString().take(19)
                                val syncId = "wrk_${accountId}_${Clock.System.now().toEpochMilliseconds()}"
                                val (saved, msg) = repository.saveAndSyncWorkoutSession(
                                    accountId,
                                    WorkoutSessionPayload(
                                        routineId = current.id,
                                        routineTitle = current.title,
                                        durationSeconds = elapsedSeconds,
                                        notes = "Registrado desde GYM VIP Mobile",
                                        clientSyncId = syncId,
                                        startedAt = nowIso,
                                        completedAt = nowIso,
                                        sets = loggedSets
                                    )
                                )
                                statusMessage = msg
                                if (saved || repository.hasQueuedWorkout(accountId, syncId)) {
                                    activeRoutine = null
                                    repository.persistActiveWorkout(accountId, null)
                                    elapsedSeconds = 0
                                    restSecondsRemaining = 0
                                }
                                saving = false
                            }
                        }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Finalizar")
                        }
                    }
                }
            }
        } else {
            if (loading) {
                CircularProgressIndicator()
            } else if (routines.isEmpty()) {
                Text("Aún no tienes rutinas cargadas en esta cuenta.")
            } else {
                routines.forEach { routine ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.FitnessCenter, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(routine.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text("${routine.goal} • ${routine.level} • ~${routine.durationMinutes} min", style = MaterialTheme.typography.bodySmall)
                            if (!routine.notes.isNullOrBlank()) {
                                Text(routine.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            routine.items.forEach { ex ->
                                Text("• ${ex.exerciseName}: ${ex.setsCount} x ${ex.repsTarget} (desc. ${ex.restSeconds}s)", style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(enabled = restored, onClick = {
                                activeRoutine = routine
                                elapsedSeconds = 0
                                restSecondsRemaining = 0
                                isPaused = false
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text("Iniciar entrenamiento")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseCatalogScreen(
    accountId: String,
    repository: EnterpriseTrainingRepository,
    onBack: () -> Unit
) {
    val links = LocalUriHandler.current
    var filter by rememberSaveable { mutableStateOf("Todos") }
    var exercises by remember(accountId) { mutableStateOf<List<ExerciseDto>>(emptyList()) }
    var loading by remember(accountId) { mutableStateOf(true) }
    var loadFailed by remember(accountId) { mutableStateOf(false) }
    var selected by remember(accountId) { mutableStateOf<ExerciseDto?>(null) }
    var videoFailed by remember { mutableStateOf(false) }

    LaunchedEffect(accountId, filter) {
        loading = true
        loadFailed = false
        repository.fetchExercises(accountId, if (filter == "Todos") null else filter)
            .onSuccess { exercises = it }
            .onFailure { exercises = emptyList(); loadFailed = true }
        loading = false
    }

    selected?.let { exercise ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(exercise.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExerciseImage(exercise)
                    Text(exercise.muscleGroup + " · " + exercise.equipment + " · " + exercise.difficulty)
                    Text("Técnica", style = MaterialTheme.typography.titleSmall)
                    Text(exercise.technique)
                    exercise.warnings?.takeIf { it.isNotBlank() }?.let {
                        Text("Precauciones", style = MaterialTheme.typography.titleSmall)
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    exercise.videoUrl?.takeIf(::isExerciseMediaUrl)?.let { url ->
                        OutlinedButton(onClick = {
                            videoFailed = runCatching { links.openUri(url) }.isFailure
                        }) { Text("Ver video") }
                    }
                    if (videoFailed) Text("No se pudo abrir el video.")
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Cerrar") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Catálogo de Ejercicios") },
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Todos", "Piernas", "Pecho", "Espalda", "Core").forEach { group ->
                    FilterChip(selected = filter == group, onClick = { filter = group }, label = { Text(group) })
                }
            }
            when {
                loading -> CircularProgressIndicator()
                loadFailed -> Text("No se pudo cargar el catálogo. Intenta nuevamente.")
                exercises.isEmpty() -> Text("No hay ejercicios para este filtro.")
                else -> exercises.forEach { exercise ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                            Text(exercise.muscleGroup + " · " + exercise.equipment)
                            TextButton(onClick = { selected = exercise; videoFailed = false }) { Text("Ver ejercicio") }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingProgressScreen(
    accountId: String,
    repository: EnterpriseTrainingRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var summary by remember(accountId) { mutableStateOf(WorkoutProgressDto()) }
    var pendingSync by remember(accountId) { mutableStateOf(0) }
    var legacyPending by remember(accountId) { mutableStateOf(0) }
    var loading by remember(accountId) { mutableStateOf(true) }
    var errorMessage by remember(accountId) { mutableStateOf<String?>(null) }

    suspend fun reload() {
        loading = true
        errorMessage = null
        try {
            summary = repository.fetchProgress(accountId)
            legacyPending = repository.legacyPendingWorkoutCount(accountId)
            pendingSync = repository.pendingWorkoutCount(accountId) - legacyPending
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            summary = WorkoutProgressDto()
            pendingSync = 0
            legacyPending = 0
            errorMessage = if (failure is com.gymvip.mobile.domain.error.AppError.Unauthorized)
                "La cuenta cambió. Vuelve a cargar tu progreso."
            else "No se pudo cargar tu progreso. Tus sesiones siguen guardadas; vuelve a intentarlo."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(accountId) { reload() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mi Progreso y Récords") },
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
            if (loading) {
                CircularProgressIndicator()
            } else if (errorMessage != null) {
                Text(errorMessage.orEmpty(), color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = { scope.launch { reload() } }) { Text("Volver a cargar") }
            } else {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Tu progreso", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Datos registrados en tus sesiones", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ProgressMetric("Sesiones", summary.totalSessions.toString(), Modifier.weight(1f))
                            ProgressMetric("Volumen total", "${summary.totalVolumeKg.toLong()} kg", Modifier.weight(1f))
                        }
                        if (pendingSync > 0) {
                            Text("$pendingSync ${if (pendingSync == 1) "sesión pendiente" else "sesiones pendientes"} de sincronizar", color = MaterialTheme.colorScheme.primary)
                            OutlinedButton(onClick = { scope.launch { reload() } }) { Text("Sincronizar ahora") }
                        }
                        if (legacyPending > 0) {
                            Text("$legacyPending ${if (legacyPending == 1) "registro antiguo conservado" else "registros antiguos conservados"}. Soporte debe verificar su origen antes de recuperarlos.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                if (summary.recentSessions.isNotEmpty()) {
                    Text("Volumen por sesión", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    SessionVolumeChart(summary.recentSessions.take(7).reversed())
                    Text("Últimas ${summary.recentSessions.take(7).size} sesiones · kg levantados", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (summary.personalRecords.isNotEmpty()) {
                    Text("Récords personales", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    summary.personalRecords.forEach { pr ->
                        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(pr.exerciseName, fontWeight = FontWeight.SemiBold)
                                    Text("Máximas repeticiones: ${pr.maxReps}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${pr.maxWeightKg} kg", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (summary.recentSessions.isEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Tu evolución empieza con la primera sesión", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Completa una rutina desde Entreno. Aquí aparecerán solo tus sesiones y marcas guardadas; no mostramos datos de ejemplo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    Text("Historial reciente", fontWeight = FontWeight.Bold)
                    summary.recentSessions.forEach { s ->
                        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(s.routineTitle, fontWeight = FontWeight.SemiBold)
                                Text("${s.durationSeconds / 60} min • Volumen ${s.totalVolumeKg} kg • ${s.completedAt.take(10)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun SessionVolumeChart(sessions: List<WorkoutSessionSummaryDto>) {
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.fillMaxWidth().height(128.dp)) {
                drawLine(trackColor, Offset(0f, size.height - 8.dp.toPx()), Offset(size.width, size.height - 8.dp.toPx()), 2.dp.toPx())
                val maxValue = sessions.maxOfOrNull { it.totalVolumeKg }?.coerceAtLeast(1.0) ?: 1.0
                val slot = size.width / sessions.size.coerceAtLeast(1)
                sessions.forEachIndexed { index, session ->
                    val barHeight = ((session.totalVolumeKg / maxValue).toFloat() * (size.height - 18.dp.toPx())).coerceAtLeast(4.dp.toPx())
                    val left = index * slot + slot * 0.2f
                    drawRoundRect(barColor, Offset(left, size.height - 8.dp.toPx() - barHeight), androidx.compose.ui.geometry.Size(slot * 0.6f, barHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                sessions.forEach { session ->
                    Text(session.completedAt.take(10).takeLast(5), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
