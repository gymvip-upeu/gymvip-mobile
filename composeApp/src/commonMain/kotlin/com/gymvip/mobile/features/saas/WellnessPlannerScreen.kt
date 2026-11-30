package com.gymvip.mobile.features.saas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt
import com.gymvip.mobile.util.installedAndroidVersionCode
import kotlinx.datetime.Clock

internal fun paceSeconds(distanceKm: Double, minutes: Double): Int? =
    if (!distanceKm.isFinite() || !minutes.isFinite() || distanceKm <= 0 || minutes <= 0) null
    else (minutes * 60 / distanceKm).takeIf { it <= Int.MAX_VALUE }?.roundToInt()
internal fun sessionEstimateSeconds(exercises: Int, sets: Int, workSeconds: Int, restSeconds: Int, warmupMinutes: Int): Long? =
    if (exercises !in 1..30 || sets !in 1..20 || workSeconds !in 1..600 || restSeconds !in 0..600 || warmupMinutes !in 0..60) null
    else warmupMinutes * 60L + exercises * sets * workSeconds.toLong() + (exercises * sets - 1) * restSeconds.toLong()
@Serializable
private data class WeekFocus(val day: String, val focus: String)
private val weekJson = Json { ignoreUnknownKeys = true }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WellnessPlannerScreen(saasApi: SaasExperienceApi, accountId: String, weekStore: WellnessWeekStore, onOpenExercises: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var tab by rememberSaveable { mutableStateOf(0) }
    var tool by rememberSaveable { mutableStateOf(0) }
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var adult by rememberSaveable { mutableStateOf(false) }
    var goal by remember { mutableStateOf("FUERZA_GENERAL") }
    var level by remember { mutableStateOf("PRINCIPIANTE") }
    var availability by remember { mutableStateOf(3) }
    var plans by remember { mutableStateOf<List<WeeklyTrainingPlanDto>>(emptyList()) }
    var planId by remember { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf("Mi semana de entrenamiento") }
    val dayCodes = listOf("LUN", "MAR", "MIE", "JUE", "VIE", "SAB", "DOM")
    val dayNames = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
    var focus by remember { mutableStateOf(List(7) { "" }) }
    var busy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var weeksOffline by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var distance by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableStateOf("") }
    var exerciseCount by rememberSaveable { mutableStateOf("5") }
    var setCount by rememberSaveable { mutableStateOf("2") }
    var work by rememberSaveable { mutableStateOf("30") }
    var rest by rememberSaveable { mutableStateOf("90") }
    var warmup by rememberSaveable { mutableStateOf("5") }
    var result by remember { mutableStateOf<String?>(null) }
    var releaseInfo by remember { mutableStateOf<AppReleaseManifestDto?>(null) }
    LaunchedEffect(Unit) {
        installedAndroidVersionCode?.let { code -> saasApi.getLatestAppRelease(code).onSuccess { releaseInfo = it } }
    }
    LaunchedEffect(Unit) {
        saasApi.getPhysicalProfile().onSuccess { p ->
            height = p.heightCm?.toString().orEmpty(); weight = p.weightKg?.toString().orEmpty()
            goal = p.primaryGoal ?: goal; level = p.experienceLevel ?: level; availability = p.weeklyAvailabilityDays ?: 3
        }
        plans = weekStore.plans(accountId)
        saasApi.listWeeklyPlans().onSuccess { plans = weekStore.merge(accountId, it) }.onFailure { weeksOffline = true }
        loading = false
    }
    fun action(block: suspend () -> Unit) {
        if (!busy) { busy = true; error = null; message = null; scope.launch {
            try { block() } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = "No se pudo completar el guardado. Tus registros anteriores se conservan; intenta otra vez." }
            finally { busy = false }
        } }
    }
    Scaffold(topBar = { TopAppBar(title = { Text("Calculadoras y mi semana") }, navigationIcon = {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver") }
    }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Calculadoras") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Mi semana") })
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                releaseInfo?.takeIf { it.hasVerifiedMetadata && it.updateAvailable }?.let { release ->
                    Text("Nueva versión disponible: ${release.versionName}\n${release.releaseNotes}", style = MaterialTheme.typography.bodyMedium)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                message?.let { Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) { Text(it, Modifier.padding(16.dp)) } }
                if (tab == 0) {
                    Icon(Icons.Outlined.Calculate, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    Text("Herramientas para tu actividad", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Elige qué quieres calcular. Los resultados son orientativos y no se guardan automáticamente.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf("Ritmo y velocidad", "Duración de sesión", "IMC para adultos").forEachIndexed { index, label ->
                        OutlinedCard(onClick = { tool = index; result = null }, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = if (tool == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                Icon(Icons.Outlined.ExpandMore, null)
                            }
                        }
                        if (tool == index) Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            when (index) {
                                0 -> {
                                    Text("Convierte distancia y tiempo de una caminata o carrera en ritmo medio.")
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        MeasureField("Distancia (km)", distance, { distance = it; result = null }, Modifier.weight(1f))
                                        MeasureField("Tiempo (min)", minutes, { minutes = it; result = null }, Modifier.weight(1f))
                                    }
                                    Button(onClick = {
                                        val d = distance.toDoubleOrNull(); val m = minutes.toDoubleOrNull()
                                        val pace = if (d != null && m != null) paceSeconds(d, m) else null
                                        result = if (pace == null) "Introduce distancia y tiempo mayores que cero." else "Ritmo: ${pace / 60}:${(pace % 60).toString().padStart(2, '0')} min/km · Velocidad: ${((d!! / m!! * 60) * 10).roundToInt() / 10.0} km/h"
                                    }) { Text("Calcular ritmo") }
                                }
                                1 -> {
                                    Text("Estima el tiempo de bloques iguales. No incluye cambios de máquina ni pausas adicionales.")
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        MeasureField("Ejercicios", exerciseCount, { exerciseCount = it; result = null }, Modifier.weight(1f), true)
                                        MeasureField("Series", setCount, { setCount = it; result = null }, Modifier.weight(1f), true)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        MeasureField("Trabajo (s)", work, { work = it; result = null }, Modifier.weight(1f), true)
                                        MeasureField("Descanso (s)", rest, { rest = it; result = null }, Modifier.weight(1f), true)
                                    }
                                    MeasureField("Calentamiento (min)", warmup, { warmup = it; result = null }, integer = true)
                                    Button(onClick = {
                                        val total = sessionEstimateSeconds(exerciseCount.toIntOrNull() ?: 0, setCount.toIntOrNull() ?: 0, work.toIntOrNull() ?: 0, rest.toIntOrNull() ?: -1, warmup.toIntOrNull() ?: -1)
                                        result = total?.let { "Tiempo estimado: ${it / 60} min ${it % 60} s" } ?: "Revisa: 1–30 ejercicios, 1–20 series, 1–600 s de trabajo, 0–600 s de descanso y 0–60 min de calentamiento."
                                    }) { Text("Estimar duración") }
                                }
                                else -> {
                                    Text("El IMC relaciona masa y estatura; no mide composición corporal ni determina por sí solo la salud. Referencia educativa del CDC.")
                                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(adult, { adult = it; result = null }); Text("Tengo 20 años o más", Modifier.weight(1f)) }
                                    if (adult) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            MeasureField("Estatura (cm)", height, { height = it; result = null }, Modifier.weight(1f))
                                            MeasureField("Masa (kg)", weight, { weight = it; result = null }, Modifier.weight(1f))
                                        }
                                        Button(onClick = {
                                            result = runCatching { EducationalBmiCalculator.evaluate(height.toDoubleOrNull(), weight.toDoubleOrNull()) }.getOrNull()?.let { "IMC referencial: ${it.bmi} kg/m². Fórmula: masa / estatura² (en metros)." } ?: "Revisa la estatura (100–250 cm) y la masa (30–300 kg)."
                                        }) { Text("Calcular referencia") }
                                        TextButton(onClick = { action {
                                            val h = height.toDoubleOrNull(); val w = weight.toDoubleOrNull()
                                            if (runCatching { EducationalBmiCalculator.evaluate(h, w) }.getOrNull() == null) { error = "Revisa ambas medidas antes de guardarlas."; return@action }
                                            saasApi.savePhysicalProfile(SavePhysicalProfileRequest(h, w, goal, level, availability)).onSuccess { message = "Perfil opcional guardado en tu cuenta." }.onFailure { error = "No se pudo guardar el perfil. Intenta otra vez." }
                                        } }, enabled = !busy && !loading) { Text("Guardar medidas en mi perfil opcional") }
                                    } else Text("En menores de 20 años la evaluación utiliza crecimiento y edad. Consulta a un profesional de salud; esta referencia de adultos no corresponde.", style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = { uriHandler.openUri("https://www.cdc.gov/bmi/faq/") }) { Text("Acerca del IMC · CDC") }
                                    TextButton(onClick = { action { saasApi.deletePhysicalProfile().onSuccess { height = ""; weight = ""; result = null; message = "Medidas del perfil eliminadas." }.onFailure { error = "No se pudieron eliminar las medidas. Intenta otra vez." } } }, enabled = !busy && !loading) { Text("Eliminar mis medidas guardadas") }
                                }
                            }
                            result?.let { Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) { Text(it, Modifier.fillMaxWidth().padding(16.dp), fontWeight = FontWeight.SemiBold) } }
                        }
                    }
                } else {
                    Text("Organiza tu semana", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Anota el enfoque de cada día y acuerda la distribución con tu entrenador. Puedes dejar días de recuperación.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (weeksOffline) Text("El servicio de semanas no está disponible. Puedes guardar y consultar tu semana en este dispositivo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (plans.isNotEmpty()) {
                        var open by remember { mutableStateOf(false) }
                        OutlinedButton(onClick = { open = !open }, modifier = Modifier.fillMaxWidth()) { Text("Semanas guardadas (${plans.size})") }
                        if (open) plans.forEach { plan -> TextButton(onClick = {
                            title = plan.title; planId = plan.id; goal = plan.goal; level = plan.level
                            val stored = runCatching { weekJson.decodeFromString<List<WeekFocus>>(plan.daysJson) }.getOrDefault(emptyList())
                            focus = dayCodes.map { code -> stored.firstOrNull { it.day == code }?.focus.orEmpty() }; open = false
                        }) { Text(plan.title) } }
                    }
                    OutlinedTextField(title, { title = it.take(100) }, label = { Text("Nombre de mi semana") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    WellnessChoice("Enfoque", goal, listOf("FUERZA_GENERAL" to "Fuerza general", "RESISTENCIA" to "Resistencia", "SALUD_ACTIVA" to "Actividad y bienestar")) { goal = it }
                    WellnessChoice("Experiencia", level, listOf("PRINCIPIANTE" to "Principiante", "INTERMEDIO" to "Intermedio", "AVANZADO" to "Avanzado")) { level = it }
                    WellnessChoice("Disponibilidad", availability.toString(), (1..7).map { it.toString() to "$it días por semana" }) { availability = it.toInt() }
                    dayNames.forEachIndexed { i, day ->
                        OutlinedTextField(focus[i], { value -> focus = focus.mapIndexed { index, old -> if (i == index) value.take(100) else old } }, label = { Text(day) }, placeholder = { Text("Actividad o descanso") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    }
                    Button(onClick = { action {
                        if (title.isBlank() || focus.all { it.isBlank() }) { error = "Escribe un nombre y al menos un día para guardar tu semana."; return@action }
                        val days = focus.mapIndexedNotNull { i, value -> value.trim().takeIf(String::isNotBlank)?.let { WeekFocus(dayCodes[i], it) } }
                        val localId = planId ?: "local-week-${Clock.System.now().toEpochMilliseconds()}"
                        val candidate = WeeklyTrainingPlanDto(localId, title.trim(), goal, level, daysJson = Json.encodeToString(days))
                        weekStore.save(accountId, candidate, true)
                        plans = weekStore.plans(accountId); planId = localId
                        saasApi.saveWeeklyPlan(SaveWeeklyPlanRequest(localId.takeUnless { it.startsWith("local-week-") }, candidate.title, goal, level, candidate.daysJson)).onSuccess { saved ->
                            weekStore.save(accountId, saved, false, localId)
                            plans = weekStore.plans(accountId); planId = saved.id; weeksOffline = false
                            message = "Tu semana se guardó y fue confirmada por el servidor."
                        }.onFailure {
                            weeksOffline = true; message = "Semana guardada en este dispositivo. No se confirmó con el servidor; abre esta semana y vuelve a guardarla para reintentar."
                        }
                    } }, enabled = !busy && !loading, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Guardando…" else "Guardar mi semana") }
                    TextButton(onClick = { planId = null; title = "Mi semana de entrenamiento"; focus = List(7) { "" }; message = null }) { Text("Crear otra semana") }
                    OutlinedButton(onClick = onOpenExercises, modifier = Modifier.fillMaxWidth()) { Text("Explorar ejercicios") }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun MeasureField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, integer: Boolean = false) {
    OutlinedTextField(value, { candidate ->
        val normalized = candidate.replace(',', '.')
        if (integer && normalized.matches(Regex("[0-9]{0,3}")) || !integer && normalized.matches(Regex("[0-9]{0,5}(\\.[0-9]{0,2})?"))) onChange(normalized)
    }, label = { Text(label) }, modifier = modifier.fillMaxWidth(), singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal))
}

@Composable
private fun WellnessChoice(label: String, value: String, options: List<Pair<String, String>>, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${options.firstOrNull { it.first == value }?.second ?: value}", Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { onChange(id); open = false }) }
        }
    }
}
