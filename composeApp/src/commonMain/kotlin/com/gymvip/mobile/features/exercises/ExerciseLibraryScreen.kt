package com.gymvip.mobile.features.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.training.EnterpriseTrainingRepository
import com.gymvip.mobile.features.training.WorkoutRoutineDto
import com.gymvip.mobile.features.training.isExerciseMediaUrl
import androidx.compose.ui.platform.LocalUriHandler
import com.gymvip.mobile.presentation.theme.WarningAmber
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseLibraryScreen(
    accountId: String,
    repository: ExerciseCatalogRepository,
    trainingRepository: EnterpriseTrainingRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var exercises by remember(accountId) { mutableStateOf<List<ExerciseCatalogItem>>(emptyList()) }
    var favorites by remember(accountId) { mutableStateOf<Set<String>>(emptySet()) }
    var routines by remember(accountId) { mutableStateOf<List<WorkoutRoutineDto>>(emptyList()) }
    var query by remember(accountId) { mutableStateOf("") }
    var selectedMuscle by remember(accountId) { mutableStateOf<String?>(null) }
    var selectedEquipment by remember(accountId) { mutableStateOf<String?>(null) }
    var selectedTab by remember(accountId) { mutableStateOf(0) }
    var selectedExercise by remember(accountId) { mutableStateOf<ExerciseCatalogItem?>(null) }
    var loading by remember(accountId) { mutableStateOf(true) }
    var error by remember(accountId) { mutableStateOf<String?>(null) }
    var favoriteError by remember(accountId) { mutableStateOf<String?>(null) }
    var showCredits by remember { mutableStateOf(false) }

    LaunchedEffect(accountId) {
        loading = true
        error = null
        runCatching { repository.loadCatalog(accountId) }
            .onSuccess { exercises = it }
            .onFailure { error = "No se pudo abrir el catálogo de ejercicios. Intenta nuevamente." }
        favorites = runCatching { repository.favorites(accountId) }.getOrDefault(emptySet())
        trainingRepository.fetchRoutines(accountId).onSuccess { routines = it }
        loading = false
    }

    val filtered = remember(exercises, favorites, query, selectedMuscle, selectedEquipment, selectedTab) {
        filterExerciseCatalog(
            exercises,
            ExerciseCatalogFilters(
                query = query,
                muscle = selectedMuscle,
                equipment = selectedEquipment
            )
        ).let { list -> if (selectedTab == 1) list.filter { it.id in favorites } else list }
    }
    val muscleOptions = remember(exercises) { exercises.map { it.muscleGroup }.distinct().filter(String::isNotBlank).sorted() }
    val equipmentOptions = remember(exercises) { exercises.map { it.equipment }.distinct().filter(String::isNotBlank).sorted() }

    Scaffold(
        topBar = {
            androidx.compose.material3.TopAppBar(
                title = { Text("Ejercicios") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = { showCredits = true }) { Icon(Icons.Outlined.Info, contentDescription = "Fuentes de la biblioteca") }
                    IconButton(onClick = { selectedTab = if (selectedTab == 0) 1 else 0 }) {
                        Icon(
                            imageVector = if (selectedTab == 1) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (selectedTab == 1) "Ver todos los ejercicios" else "Ver favoritos"
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Biblioteca de ejercicios", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Guías generales y ejercicios publicados por tu gimnasio. Tus rutinas siguen las indicaciones de tu entrenador.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Buscar ejercicio") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = if (query.isNotEmpty()) ({
                            IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, contentDescription = "Limpiar búsqueda") }
                        }) else null
                    )
                    Text("Grupo muscular", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(selected = selectedMuscle == null, onClick = { selectedMuscle = null }, label = { Text("Todos") })
                        }
                        items(muscleOptions.size) { index ->
                            val option = muscleOptions[index]
                            FilterChip(
                                selected = selectedMuscle == option,
                                onClick = { selectedMuscle = if (selectedMuscle == option) null else option },
                                label = { Text(option) }
                            )
                        }
                    }
                    Text("Equipo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(selected = selectedEquipment == null, onClick = { selectedEquipment = null }, label = { Text("Todos") })
                        }
                        items(equipmentOptions.size) { index ->
                            val option = equipmentOptions[index]
                            FilterChip(
                                selected = selectedEquipment == option,
                                onClick = { selectedEquipment = if (selectedEquipment == option) null else option },
                                label = { Text(option) }
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (selectedTab == 1) "Favoritos (${filtered.size})" else "${filtered.size} ejercicios", style = MaterialTheme.typography.titleSmall)
                        if (query.isNotBlank() || selectedMuscle != null || selectedEquipment != null) {
                            androidx.compose.material3.TextButton(onClick = {
                                query = ""; selectedMuscle = null; selectedEquipment = null
                            }) { Text("Limpiar filtros") }
                        }
                    }
                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Todos") })
                        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Favoritos ${favorites.size}") })
                    }
                    favoriteError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    if (loading) {
                        Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    } else if (error != null) {
                        Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    } else if (filtered.isEmpty()) {
                        EmptyExerciseState(isFavorites = selectedTab == 1)
                    }
                }
            }
            items(filtered, key = { it.id }) { exercise ->
                ExerciseGridCard(
                    exercise = exercise,
                    favorite = exercise.id in favorites,
                    onClick = { selectedExercise = exercise },
                    onToggleFavorite = {
                        scope.launch {
                            favoriteError = null
                            runCatching { repository.toggleFavorite(accountId, exercise.id) }
                                .onSuccess { favorites = it }
                                .onFailure { favoriteError = "No se pudo guardar el favorito." }
                        }
                    }
                )
            }
        }
    }

    selectedExercise?.let { exercise ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { selectedExercise = null }, sheetState = sheetState) {
            ExerciseDetailSheet(
                exercise = exercise,
                favorite = exercise.id in favorites,
                routines = routines,
                onToggleFavorite = {
                    scope.launch {
                        favoriteError = null
                        runCatching { repository.toggleFavorite(accountId, exercise.id) }
                            .onSuccess { favorites = it }
                            .onFailure { favoriteError = "No se pudo guardar el favorito." }
                    }
                }
            )
        }
    }
    if (showCredits) AlertDialog(
        onDismissRequest = { showCredits = false },
        title = { Text("Fuentes y medios") },
        text = { Text("Biblioteca textual: exercises-dataset, Hasan Emir Yıldırım, licencia MIT. Los medios de Gym Visual necesitan una licencia independiente y están desactivados en esta entrega. Las fotos y videos publicados por el gimnasio son independientes. La guía general no modifica tus rutinas ni sustituye la orientación del entrenador.") },
        confirmButton = { TextButton(onClick = { showCredits = false }) { Text("Entendido") } }
    )
}

@Composable
private fun ExerciseGridCard(
    exercise: ExerciseCatalogItem,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(if (exercise.imagePath.isBlank() && exercise.gifPath.isBlank()) 80.dp else 132.dp)) {
                ExerciseMedia(exercise, animated = false, modifier = Modifier.fillMaxSize())
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (favorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (favorite) "Quitar ${exercise.nameEs} de favoritos" else "Guardar ${exercise.nameEs} en favoritos",
                            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (exercise.id.startsWith("reference:")) "Guía general" else "Del gimnasio", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(exercise.nameEs, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(exercise.target, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(exercise.equipment, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Ver técnica", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
internal fun ExerciseMedia(exercise: ExerciseCatalogItem, animated: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        ExerciseMediaFallback(exercise)
        com.gymvip.mobile.features.training.ExerciseImage(
            com.gymvip.mobile.features.training.ExerciseDto(
                id = exercise.id, name = exercise.nameEs, muscleGroup = exercise.muscleGroup,
                equipment = exercise.equipment, technique = exercise.steps.joinToString("\n"),
                warnings = exercise.warningText.ifBlank { null }, imageUrl = exercise.imagePath.ifBlank { null },
                videoUrl = exercise.gifPath.ifBlank { null }
            )
        )
    }
}

@Composable
private fun ExerciseMediaFallback(exercise: ExerciseCatalogItem) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Outlined.FitnessCenter, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
        Text(exercise.target, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExerciseDetailSheet(
    exercise: ExerciseCatalogItem,
    favorite: Boolean,
    routines: List<WorkoutRoutineDto>,
    onToggleFavorite: () -> Unit
) {
    val links = LocalUriHandler.current
    var videoError by remember(exercise.id) { mutableStateOf(false) }
    val matchingRoutines = remember(exercise.id, routines) {
        routines.filter { routine -> !exercise.id.startsWith("reference:") && routine.items.any { it.exerciseId == exercise.id || (it.exerciseId.isNullOrBlank() && normalizeExerciseText(it.exerciseName) == normalizeExerciseText(exercise.nameEs)) } }
            .map { it.title }.distinct()
    }
    Column(
        Modifier.fillMaxWidth().heightIn(max = 760.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (exercise.imagePath.isNotBlank() || exercise.gifPath.isNotBlank()) ExerciseMedia(exercise, animated = true, modifier = Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(18.dp)))
        else Text(if (exercise.id.startsWith("reference:")) "Guía general · instrucciones disponibles sin conexión" else "Ejercicio publicado sin imagen", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(exercise.nameEs, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (exercise.nameEn.isNotBlank()) Text(exercise.nameEn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (favorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (favorite) "Quitar de favoritos" else "Guardar en favoritos",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExerciseTag(exercise.target, withIcon = true)
            ExerciseTag(exercise.equipment)
        }
        if (exercise.secondaryMuscles.isNotEmpty()) {
            Text("Músculos secundarios", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(exercise.secondaryMuscles.distinct().size) { index ->
                    val muscle = exercise.secondaryMuscles.distinct()[index]
                    ExerciseTag(muscle)
                }
            }
        }
        Text("Pasos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (exercise.steps.isEmpty()) Text("Este ejercicio aún no tiene instrucciones publicadas. Consulta al entrenador de tu gimnasio.")
        exercise.steps.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(28.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text("${index + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
                }
                Text(step, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = WarningAmber.copy(alpha = 0.14f))) {
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = WarningAmber)
                Column {
                    Text("Consejo de seguridad", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Mantén un movimiento controlado y adapta el rango a tu movilidad. Si sientes dolor, detén el ejercicio y consulta con el personal del gimnasio.")
                }
            }
        }
        if (matchingRoutines.isNotEmpty()) {
            Text("Aparece en", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            matchingRoutines.forEach { title -> Text("• $title", style = MaterialTheme.typography.bodyMedium) }
        }
        if (exercise.warningText.isNotBlank()) Text(exercise.warningText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        if (exercise.attribution.isNotBlank()) Text(exercise.attribution, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (isExerciseMediaUrl(exercise.gifPath)) androidx.compose.material3.OutlinedButton(onClick = {
            videoError = runCatching { links.openUri(exercise.gifPath) }.isFailure
        }) { Text("Ver video publicado por el gimnasio") }
        if (videoError) Text("No se pudo abrir el video. Intenta nuevamente.", color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ExerciseTag(label: String, withIcon: Boolean = false) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(50)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (withIcon) Icon(Icons.Outlined.FitnessCenter, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun EmptyExerciseState(isFavorites: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (isFavorites) Icons.Outlined.FavoriteBorder else Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Text(if (isFavorites) "Aún no guardas ejercicios" else "No encontramos ejercicios", fontWeight = FontWeight.SemiBold)
            Text(
                if (isFavorites) "Toca el corazón de un ejercicio para tenerlo a mano." else "Prueba otra búsqueda o limpia los filtros.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
