package com.gymvip.mobile.features.journal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.training.WorkoutRoutineDto
import com.gymvip.mobile.presentation.component.VipTopAppBar
import com.gymvip.mobile.presentation.navigation.AppBackHandler
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(accountId: String, memberName: String, repository: JournalRepository, onBack: () -> Unit) {
    key(accountId) { AccountJournalScreen(accountId, memberName, repository, onBack) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountJournalScreen(accountId: String, memberName: String, repository: JournalRepository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val workflow = remember(accountId, repository) { JournalWorkflow(accountId, repository) }
    DisposableEffect(workflow) { onDispose { workflow.close() } }
    var days by remember(accountId) { mutableStateOf<List<JournalDay>>(emptyList()) }
    var routines by remember(accountId) { mutableStateOf<List<WorkoutRoutineDto>>(emptyList()) }
    var error by remember(accountId) { mutableStateOf<String?>(null) }
    var warnings by remember(accountId) { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember(accountId) { mutableStateOf(true) }
    var revision by remember(accountId) { mutableStateOf(0) }
    var selectedDate by remember(accountId) { mutableStateOf<String?>(null) }
    var editing by remember(accountId) { mutableStateOf<JournalEntry?>(null) }
    var form by remember(accountId) { mutableStateOf(false) }
    var sharing by remember(accountId) { mutableStateOf(false) }
    var savingEntry by remember(accountId) { mutableStateOf(false) }
    var refreshPending by remember(accountId) { mutableStateOf(false) }
    var refreshingSavedList by remember(accountId) { mutableStateOf(false) }
    var deleteId by remember(accountId) { mutableStateOf<String?>(null) }
    var calendarOpen by remember(accountId) { mutableStateOf(false) }
    var tab by remember(accountId) { mutableStateOf(0) }
    var weeklyGoal by remember(accountId) { mutableStateOf(3) }
    var savingGoal by remember(accountId) { mutableStateOf(false) }
    var unlockedAchievements by remember(accountId) { mutableStateOf<List<JournalAchievement>>(emptyList()) }
    var showAchievementDialog by remember(accountId) { mutableStateOf(false) }
    var month by remember(accountId) { mutableStateOf(LocalDate(journalToday().year, journalToday().monthNumber, 1)) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(accountId, revision) {
        loading = true
        try {
            val snapshot = repository.snapshot(accountId)
            days = snapshot.days; routines = snapshot.routines; warnings = snapshot.warnings; error = null
        }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = "No se pudo leer tu bitácora. Tus datos se conservan. Intenta de nuevo." }
        finally { loading = false }
    }
    LaunchedEffect(accountId) { weeklyGoal = runCatching { repository.weeklyGoal(accountId) }.getOrDefault(3) }
    val day = days.firstOrNull { it.date == selectedDate } ?: JournalDay(selectedDate ?: journalToday().toString(), emptyList(), emptyList())
    fun back() { if (!savingEntry) when { sharing -> sharing = false; form -> form = false; selectedDate != null -> selectedDate = null; calendarOpen -> calendarOpen = false; else -> onBack() } }
    fun updateWeeklyGoal(next: Int) {
        if (savingGoal) return
        savingGoal = true
        scope.launch {
            try {
                repository.setWeeklyGoal(accountId, next)
                weeklyGoal = next
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { snackbar.showSnackbar("No se pudo guardar la meta. Intenta nuevamente.") }
            finally { savingGoal = false }
        }
    }
    fun retrySavedList() {
        if (refreshingSavedList || savingEntry) return
        refreshingSavedList = true
        scope.launch {
            try {
                val refreshed = workflow.refresh()
                if (refreshed != null) {
                    days = refreshed.days
                    routines = refreshed.routines
                    warnings = refreshed.warnings
                    refreshPending = false
                } else snackbar.showSnackbar("Tu registro está guardado. La lista aún no pudo actualizarse.")
            } finally { refreshingSavedList = false }
        }
    }
    AppBackHandler(enabled = true) { back() }
    Scaffold(topBar = { TopAppBar(title = { Text(if (sharing) "Compartir mi día" else "Mi Bitácora") }, navigationIcon = {
        IconButton(onClick = { back() }, enabled = !savingEntry) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver") }
    }) }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            if (refreshPending) {
                Text("Tu registro está guardado en este dispositivo. Falta actualizar la lista.", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = ::retrySavedList, enabled = !refreshingSavedList && !savingEntry) {
                    Text(if (refreshingSavedList) "Actualizando lista…" else "Reintentar lectura")
                }
            }
            warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            when {
                loading -> CircularProgressIndicator()
                error != null -> { Text(error!!, color = MaterialTheme.colorScheme.error); Button(onClick = { revision++ }) { Text("Reintentar") } }
                sharing -> JournalShareScreen(day, days, memberName) { message -> scope.launch { snackbar.showSnackbar(message) } }
                form -> JournalForm(editing, day.date, routines, savingEntry || refreshingSavedList, onCancel = { form = false }) { entry ->
                    if (savingEntry || refreshingSavedList) return@JournalForm
                    savingEntry = true
                    scope.launch {
                        val previousAchievements = journalAchievements(days).filter { it.unlocked }.map { it.id }.toSet()
                        try {
                            workflow.save(entry)
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) {
                            savingEntry = false
                            snackbar.showSnackbar("No se pudo guardar. Revisa el registro e inténtalo de nuevo.")
                            return@launch
                        }
                        // The write is confirmed. Close this draft before attempting a separate read.
                        form = false
                        editing = null
                        selectedDate = null
                        val savedDate = LocalDate.parse(entry.date)
                        month = LocalDate(savedDate.year, savedDate.monthNumber, 1)
                        val refreshed = try { workflow.refresh() } finally { savingEntry = false }
                        refreshPending = refreshed == null
                        calendarOpen = refreshed != null
                        if (refreshed != null) {
                            val newlyUnlocked = journalAchievements(refreshed.days).filter { it.unlocked && it.id !in previousAchievements }
                            days = refreshed.days
                            routines = refreshed.routines
                            warnings = refreshed.warnings
                            unlockedAchievements = newlyUnlocked
                            showAchievementDialog = newlyUnlocked.isNotEmpty()
                        }
                        snackbar.showSnackbar(if (refreshed == null)
                            "Registro guardado en este dispositivo. La lista está pendiente de actualizar."
                        else "Registro guardado en este dispositivo")
                    }
                }
                else -> {
                    TabRow(selectedTabIndex = tab) { listOf("Calendario", "Evolución").forEachIndexed { index, label -> Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) }) } }
                    if (tab == 0) Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Spacer(Modifier.height(8.dp))
                        Text("Tu constancia, día a día", style = MaterialTheme.typography.headlineSmall)
                        Text("Registra lo que hiciste y cómo te sentiste. Disponible sin conexión.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val stats = journalStats(days, month)
                        val streak = journalStreak(days.map { LocalDate.parse(it.date) }.toSet(), journalToday())
                        val weeklyCount = journalWeeklyActivityCount(days, journalToday())
                        JournalPanel {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                JournalGoalRing((weeklyCount.toFloat() / weeklyGoal).coerceIn(0f, 1f), "$weeklyCount/$weeklyGoal")
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Tu constancia", style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                    Text("Racha actual: $streak ${if (streak == 1) "día" else "días"}")
                                    Text("${stats.days} ${if (stats.days == 1) "día entrenado" else "días entrenados"} · ${stats.minutes / 60} h ${stats.minutes % 60} min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Meta semanal: $weeklyGoal ${if (weeklyGoal == 1) "día" else "días"}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                                IconButton(onClick = {
                                    updateWeeklyGoal((weeklyGoal - 1).coerceAtLeast(1))
                                }, enabled = !savingGoal && weeklyGoal > 1) { Icon(Icons.Outlined.Remove, contentDescription = "Reducir meta semanal") }
                                IconButton(onClick = {
                                    updateWeeklyGoal((weeklyGoal + 1).coerceAtMost(7))
                                }, enabled = !savingGoal && weeklyGoal < 7) { Icon(Icons.Outlined.Add, contentDescription = "Aumentar meta semanal") }
                            }
                            Text("Promedio: ${stats.averageMinutes} min por día entrenado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedCard(onClick = { calendarOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Abrir mi calendario", style = MaterialTheme.typography.titleMedium)
                                    Text("Consulta un día y registra tu experiencia", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                            }
                        }
                        if (days.isEmpty()) Text("Tu historia empieza con el primer registro. Entrena a tu ritmo.")
                        Spacer(Modifier.height(24.dp))
                    } else JournalEvolution(days)
                }
            }
        }
    }
    if (calendarOpen && selectedDate == null && !form && !sharing && !loading && error == null && !showAchievementDialog) {
        JournalCalendarDialog(
            days = days,
            month = month,
            onMonthChange = { month = it },
            onSelectDate = { selectedDate = it.toString() },
            onRegisterToday = { selectedDate = journalToday().toString(); editing = null; form = true },
            onDismiss = { calendarOpen = false }
        )
    }
    if (selectedDate != null && !form && !sharing) {
        ModalBottomSheet(onDismissRequest = { selectedDate = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(day.date, style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text("${day.seconds / 60} min · ${day.volume.toLong()} kg de volumen", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!day.hasActivity) Text("Este día aún no tiene registros. Puedes agregar cómo te fue.")
                day.sessions.forEach { session -> JournalPanel {
                    Text("Sesión de Entreno", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    Text(session.title, style = MaterialTheme.typography.titleMedium)
                    Text("${session.seconds / 60} min · ${session.volume.toLong()} kg · Solo lectura", style = MaterialTheme.typography.bodySmall)
                } }
                day.entries.forEach { entry -> JournalPanel {
                    Text("${entry.type} · ${entry.startTime} · ${entry.durationMinutes} min", style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    if (entry.muscles.isNotEmpty()) Text(entry.muscles.joinToString(" · "), color = MaterialTheme.colorScheme.primary)
                    Text("Energía ${entry.energy}/5 · Esfuerzo ${entry.effort}/5")
                    listOf("Qué hice" to entry.whatIDid, "Cómo me sentí" to entry.howIFelt, "Objetivo" to entry.whyGoal, "Notas" to entry.notes)
                        .filter { it.second.isNotBlank() }.forEach { (label, value) -> JournalNotePreview(label, value) }
                    entry.exercises.forEach { Text("${it.name}: ${it.sets} × ${it.reps} · ${it.kg} kg", style = MaterialTheme.typography.bodySmall) }
                    Row {
                        TextButton(onClick = { editing = entry; form = true }) { Text("Editar") }
                        TextButton(onClick = { deleteId = entry.id }) { Text("Eliminar") }
                    }
                } }
                Button(onClick = { editing = null; form = true }, enabled = runCatching { LocalDate.parse(day.date) <= journalToday() }.getOrDefault(false), modifier = Modifier.fillMaxWidth()) { Text("Agregar registro") }
                OutlinedButton(onClick = { sharing = true }, enabled = day.hasActivity, modifier = Modifier.fillMaxWidth()) { Text("Compartir mi día") }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    if (showAchievementDialog && unlockedAchievements.isNotEmpty()) AlertDialog(
        onDismissRequest = { showAchievementDialog = false },
        title = { Text(if (unlockedAchievements.size == 1) "¡Logro desbloqueado!" else "¡Nuevos logros!") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { unlockedAchievements.forEach { achievement ->
            Text(achievement.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(achievement.description)
        } } },
        confirmButton = { TextButton(onClick = { showAchievementDialog = false }) { Text("Continuar") } }
    )
    if (deleteId != null) AlertDialog(onDismissRequest = { deleteId = null }, title = { Text("¿Eliminar este registro?") }, text = { Text("Esta acción elimina solo el registro manual de tu bitácora.") }, confirmButton = { TextButton(onClick = {
        val id = deleteId!!; deleteId = null
        scope.launch { try { repository.delete(accountId, id); selectedDate = null; revision++; snackbar.showSnackbar("Registro eliminado") } catch (e: CancellationException) { throw e } catch (e: Exception) { snackbar.showSnackbar("No se pudo eliminar el registro") } }
    }) { Text("Eliminar") } }, dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Cancelar") } })
}

@Composable
private fun JournalGoalRing(progress: Float, centerText: String) {
    val progressColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(5.dp)) {
            val strokeWidth = 6.dp.toPx()
            drawArc(trackColor, -90f, 360f, false, style = Stroke(strokeWidth))
            drawArc(progressColor, -90f, 360f * progress, false, style = Stroke(strokeWidth))
        }
        Text(centerText, style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    }
}

internal val monthNames = listOf("Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre")

@Composable
internal fun JournalPanel(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun JournalEvolution(days: List<JournalDay>) {
    val entries = days.flatMap { it.entries }
    val exercises = entries.flatMap { it.exercises }.map { it.name }.distinct().sorted()
    var exercise by remember(exercises) { mutableStateOf(exercises.firstOrNull().orEmpty()) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Evolución personal", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp))
        Text("Observa tus propios registros a lo largo del tiempo.")
        if (days.isEmpty()) Text("Cuando registres tus entrenamientos verás aquí tu evolución.")
        else {
            val current = journalStats(days, journalToday()); val previous = journalStats(days, journalToday().minus(1, DateTimeUnit.MONTH))
            JournalPanel { Text("Este mes frente al anterior", style = MaterialTheme.typography.titleMedium); Text("Días: ${current.days} / ${previous.days} · Minutos: ${current.minutes} / ${previous.minutes}"); Text("Volumen: ${current.volume.toLong()} / ${previous.volume.toLong()} kg") }
            Text("Fuerza por ejercicio · 1RM estimado", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { exercises.forEach { name -> FilterChip(selected = exercise == name, onClick = { exercise = name }, label = { Text(name) }) } }
            val points = strengthTimeline(entries, exercise)
            if (points.isEmpty()) Text("Agrega ejercicios con repeticiones y peso para ver una estimación de fuerza.")
            else { JournalChart(points.map { it.estimatedMax.toFloat() }, false); points.takeLast(8).forEach { Text("${it.date}: ${it.estimatedMax.toInt()} kg estimados") }; Text("Estimación Epley basada en tus registros; no es una indicación de peso a levantar.", style = MaterialTheme.typography.bodySmall) }
            val weeks = journalWeeks(days)
            Text("Tiempo por semana (min)", style = MaterialTheme.typography.titleMedium)
            JournalChart(weeks.map { it.minutes.toFloat() }, true)
            Text("Volumen por semana (kg)", style = MaterialTheme.typography.titleMedium)
            JournalChart(weeks.map { it.volume.toFloat() }, true)
            weeks.forEach { Text("Semana ${it.start}: ${it.minutes} min · ${it.volume.toLong()} kg") }
            Text("Las sesiones de rutina aportan tiempo y volumen; la estimación por ejercicio usa los registros manuales disponibles.", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun JournalChart(values: List<Float>, bars: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        drawLine(axis, Offset(0f, size.height - 4), Offset(size.width, size.height - 4), 2f)
        val max = values.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val step = size.width / values.size.coerceAtLeast(1)
        values.forEachIndexed { i, v ->
            val point = Offset(step * (i + .5f), size.height - 8 - v / max * (size.height - 20))
            if (bars) drawLine(color, Offset(point.x, size.height - 8), point, step * .5f)
            else { drawCircle(color, 5.dp.toPx(), point); if (i > 0) drawLine(color, Offset(step * (i - .5f), size.height - 8 - values[i - 1] / max * (size.height - 20)), point, 3.dp.toPx()) }
        }
    }
}
