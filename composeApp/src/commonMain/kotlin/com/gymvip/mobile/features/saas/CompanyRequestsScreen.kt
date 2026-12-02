package com.gymvip.mobile.features.saas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.gyms.companyRequestStatusLabel
import com.gymvip.mobile.presentation.screen.settings.SettingsPage
import kotlinx.coroutines.launch

/** Global platform review. The server rechecks SUPER_ADMIN and all evidence before provisioning. */
@Composable
fun CompanyRequestsScreen(api: SaasExperienceApi, accountId: String, initialRequestId: String? = null, onBack: () -> Unit) {
    // Disposing the keyed subtree cancels requests and discards every result from a previous account.
    key(accountId) { CompanyRequestsContent(api, accountId, initialRequestId, onBack) }
}

@Composable
private fun CompanyRequestsContent(api: SaasExperienceApi, accountId: String, initialRequestId: String?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<CompanyRequestDto>>(emptyList()) }
    var filter by remember { mutableStateOf<String?>(null) }
    var filtersOpen by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var detailId by remember { mutableStateOf(initialRequestId) }
    var detail by remember { mutableStateOf<CompanyRequestDto?>(null) }
    var detailError by remember { mutableStateOf<String?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    var detailAttempt by remember { mutableIntStateOf(0) }
    var action by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var trial by remember { mutableStateOf(true) }
    suspend fun refresh() {
        loading = true; error = null
        api.companyRequests(accountId, filter).onSuccess { rows = it }
            .onFailure { error = "No pudimos actualizar las solicitudes. Reintenta." }
        loading = false
    }
    LaunchedEffect(initialRequestId) { if (initialRequestId != null) detailId = initialRequestId }
    LaunchedEffect(accountId, filter) { refresh() }
    LaunchedEffect(detailId, detailAttempt) {
        val id = detailId ?: return@LaunchedEffect
        detail = null; detailError = null; detailLoading = true
        api.companyRequest(accountId, id).onSuccess { detail = it }
            .onFailure { detailError = "No pudimos cargar el detalle. El listado sigue disponible." }
        detailLoading = false
    }
    SettingsPage(title = "Afiliaciones de empresas", onBack = onBack) {
        Text("Revisa las solicitudes de afiliación a GYM VIP. La aprobación exige validación fiscal, contacto confirmado y evidencia del representante.")
        Box {
            OutlinedButton(onClick = { filtersOpen = true }, enabled = !loading && !saving) {
                Text(filter?.let(::companyRequestStatusLabel) ?: "Todos los estados")
            }
            DropdownMenu(expanded = filtersOpen, onDismissRequest = { filtersOpen = false }) {
                listOf(null, "RECIBIDA", "EN_REVISION", "OBSERVADA", "APROBADA", "INVITACION_ENVIADA", "ACTIVADA", "RECHAZADA", "ARCHIVADA").forEach { value ->
                    DropdownMenuItem(text = { Text(value?.let(::companyRequestStatusLabel) ?: "Todos los estados") }, onClick = {
                        filtersOpen = false; filter = value; rows = emptyList()
                    })
                }
            }
        }
        OutlinedButton(onClick = { scope.launch { refresh() } }, enabled = !loading && !saving) { Text("Actualizar solicitudes") }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        feedback?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (!loading && error == null && rows.isEmpty()) Text("No hay solicitudes para este filtro.")
        rows.forEach { row ->
            ListItem(
                headlineContent = { Text(row.commercialName?.takeIf { it.isNotBlank() } ?: row.businessName) },
                supportingContent = { Column {
                    Text(companyRequestStatusLabel(row.status))
                    Text(listOf(row.city, row.district).filter { it.isNotBlank() }.joinToString(" · "))
                    row.createdAtUtc?.take(10)?.let { Text("Recibida: $it") }
                } }
            )
            OutlinedButton(onClick = { detailId = row.id; detailAttempt++ }, enabled = !saving) { Text("Ver solicitud") }
            HorizontalDivider()
        }
    }
    if (detailId != null) AlertDialog(
        onDismissRequest = { if (!saving) { detailId = null; action = null } },
        title = { Text("Detalle de afiliación") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (detailLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                detailError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { detailAttempt++ }) { Text("Reintentar detalle") }
                }
                detail?.let { row ->
                    Text(row.businessName, style = MaterialTheme.typography.titleMedium)
                    Text(companyRequestStatusLabel(row.status), color = MaterialTheme.colorScheme.primary)
                    Text("RUC: ${row.ruc}")
                    Text("Ubicación: ${row.city}, ${row.district}")
                    row.address?.let { Text("Dirección: $it") }
                    Text("Sedes: ${row.branchesCount} · Socios estimados: ${row.estimatedMembers}")
                    Text("Contacto: ${row.contactName}")
                    Text(row.contactEmail); Text(row.contactPhone)
                    row.message?.let { Text("Mensaje: $it") }
                    row.reviewNotes?.let { Text("Revisión: $it") }
                    Text("Validación fiscal: ${row.fiscalStatus ?: "Pendiente"} / ${row.fiscalCondition ?: "Pendiente"}")
                    Text(if (row.verifiedContactAt != null) "Contacto confirmado" else "Contacto pendiente de confirmación")
                    Text(if (!row.representativeEvidence.isNullOrBlank()) "Evidencia del representante registrada" else "Evidencia del representante pendiente")
                    if (!row.canApprove && row.status !in setOf("APROBADA", "INVITACION_ENVIADA", "ACTIVADA", "RECHAZADA", "ARCHIVADA"))
                        Text("Completa las verificaciones en la consola web antes de aprobar.")
                    if (row.canApprove) Button(onClick = { action = "APROBADA"; notes = "" }, enabled = !saving) { Text("Aprobar empresa") }
                    if (row.status !in setOf("APROBADA", "INVITACION_ENVIADA", "ACTIVADA", "RECHAZADA", "ARCHIVADA"))
                        OutlinedButton(onClick = { action = "RECHAZADA"; notes = "" }, enabled = !saving) { Text("Rechazar solicitud") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { detailId = null }, enabled = !saving) { Text("Cerrar detalle") } }
    )
    action?.let { pendingAction ->
        val row = detail ?: return@let
        AlertDialog(
            onDismissRequest = { if (!saving) action = null },
            title = { Text(if (pendingAction == "APROBADA") "Aprobar empresa" else "Rechazar solicitud") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(row.businessName)
                if (pendingAction == "APROBADA") {
                    Text("Se creará el acceso empresarial y se enviará la invitación al contacto registrado. Las credenciales no se muestran en notificaciones.")
                    Row { Checkbox(trial, { trial = it }, enabled = !saving); Text("Iniciar período de prueba", Modifier.weight(1f)) }
                } else {
                    Text("Registra un motivo claro para la revisión. La solicitud conservará su historial.")
                    OutlinedTextField(notes, { notes = it.take(2000) }, label = { Text("Motivo del rechazo (mínimo 8 caracteres)") }, minLines = 3, enabled = !saving)
                }
                detailError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            } },
            confirmButton = { Button(enabled = !saving && (pendingAction == "APROBADA" || notes.trim().length >= 8), onClick = {
                saving = true; detailError = null
                scope.launch {
                    val result = if (pendingAction == "APROBADA") api.approveCompanyRequest(accountId, row.id, trial)
                        else api.reviewCompanyRequest(accountId, row.id, pendingAction, notes)
                    result.onSuccess {
                        action = null; detailId = null; detail = null
                        feedback = if (pendingAction == "APROBADA") "Aprobación registrada. Revisa el estado de la invitación." else "Rechazo registrado."
                        com.gymvip.mobile.notification.PushNavigation.changed()
                        refresh()
                    }.onFailure { detailError = "No pudimos registrar la decisión. Actualiza el detalle y revisa las verificaciones antes de reintentar." }
                    saving = false
                }
            }) { Text(if (saving) "Guardando…" else "Confirmar decisión") } },
            dismissButton = { TextButton(onClick = { action = null; detailError = null }, enabled = !saving) { Text("Cancelar") } }
        )
    }
}
