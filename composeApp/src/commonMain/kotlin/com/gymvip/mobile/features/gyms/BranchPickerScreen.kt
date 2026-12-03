package com.gymvip.mobile.features.gyms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.data.sync.NetworkConnectionState
import com.gymvip.mobile.presentation.navigation.AppBackHandler
import com.gymvip.mobile.features.training.PublishedBranchDto
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BranchPickerScreen(accountId: String, assignedBranchId: String?, repository: BranchSelectionRepository,
    onSelected: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val online by NetworkConnectionState.online.collectAsState()
    var branches by remember(accountId) { mutableStateOf<List<PublishedBranchDto>>(emptyList()) }
    var selected by remember(accountId) { mutableStateOf<String?>(null) }
    var loading by remember(accountId) { mutableStateOf(true) }
    var saving by remember(accountId) { mutableStateOf<String?>(null) }
    var cached by remember(accountId) { mutableStateOf(false) }
    var error by remember(accountId) { mutableStateOf<String?>(null) }
    suspend fun load() {
        loading = true; error = null; cached = false
        selected = repository.preferredId(accountId)
        repository.load(accountId).onSuccess { branches = it.branches; cached = it.cached }
            .onFailure { branches = emptyList(); error = it.message ?: "No pudimos consultar tus sedes." }
        loading = false
    }
    LaunchedEffect(accountId, online) { load() }
    AppBackHandler(enabled = true, onBack = onBack)
    Scaffold(topBar = { TopAppBar(title = { Text("Elegir sede") }, navigationIcon = {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver") }
    }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Tus sedes", style = MaterialTheme.typography.headlineSmall)
                Text("Sedes disponibles para tu cuenta. Elegir una sede preferida no modifica tu membresía ni tus permisos de ingreso.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (cached) item { Text("Información guardada. Conéctate para confirmar un cambio.", color = MaterialTheme.colorScheme.primary) }
            if (error != null) item {
                Card { Column(Modifier.padding(16.dp)) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { scope.launch { load() } }, enabled = !loading) { Text("Reintentar") }
                } }
            }
            if (!loading && error == null && branches.isEmpty()) item {
                Card { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.LocationOn, null)
                    Text("No hay sedes disponibles para esta cuenta", style = MaterialTheme.typography.titleMedium)
                    Text("Solicita a recepción que revise la sede asignada y su estado. Esta consulta no depende de la publicación en el directorio.")
                    OutlinedButton(onClick = { scope.launch { load() } }) { Text("Actualizar sedes") }
                } }
            }
            items(branches, key = { it.id }) { branch ->
                val current = selected == branch.id
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(if (current) Icons.Outlined.CheckCircle else Icons.Outlined.LocationOn, null)
                            Text(branch.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        }
                        listOf(branch.address, listOf(branch.district, branch.city).filter(String::isNotBlank).joinToString(" · "),
                            branch.scheduleSummary.orEmpty()).filter(String::isNotBlank).forEach {
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        if (current) Text("Sede preferida actual", style = MaterialTheme.typography.labelMedium)
                        else {
                            if (branch.id == assignedBranchId) Text("Sede asignada a tu cuenta", style = MaterialTheme.typography.labelMedium)
                            Button(enabled = saving == null && online != false && !cached && !loading, onClick = {
                            saving = branch.id; error = null
                            scope.launch {
                                try { repository.select(accountId, branch.id).onSuccess { selected = it.id; onSelected() }
                                    .onFailure { error = it.message ?: "No se pudo confirmar el cambio." } }
                                finally { saving = null }
                            }
                            }, modifier = Modifier.fillMaxWidth()) { Text(if (saving == branch.id) "Guardando…" else "Elegir esta sede") }
                        }
                    }
                }
            }
        }
    }
}
