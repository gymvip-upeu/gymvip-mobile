package com.gymvip.mobile.features.saas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.features.gyms.companyRequestStatusLabel
import com.gymvip.mobile.notification.PushNavigation
import com.gymvip.mobile.presentation.screen.settings.SettingsPage
import kotlinx.coroutines.launch
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@Composable
fun CompanyRequestsScreen(
    api: SaasExperienceApi,
    accountId: String,
    tokenStore: SecureTokenStore,
    initialRequestId: String? = null,
    onBack: () -> Unit
) {
    key(accountId, api, tokenStore) { CompanyRequestsContent(api, accountId, tokenStore, initialRequestId, onBack) }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalUuidApi::class)
@Composable
private fun CompanyRequestsContent(
    api: SaasExperienceApi,
    accountId: String,
    tokenStore: SecureTokenStore,
    initialRequestId: String?,
    onBack: () -> Unit
) {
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
    var review by remember { mutableStateOf<PendingCompanyReview?>(null) }
    var approvalTarget by remember { mutableStateOf<CompanyRequestDto?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var sessionToken by remember { mutableStateOf<String?>(null) }
    var sessionChecked by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var trial by remember { mutableStateOf(true) }
    var authorized by remember { mutableStateOf(false) }
    val approvalAttempts = remember { mutableStateMapOf<String, CompanyApprovalAttempt>() }

    fun openApproval(row: CompanyRequestDto) {
        actionError = null
        trial = approvalAttempts[row.id]?.startTrial ?: true
        authorized = false
        approvalTarget = row
    }
    fun openReview(row: CompanyRequestDto, status: String) {
        actionError = null
        notes = ""
        review = PendingCompanyReview(row, status)
    }
    suspend fun refresh() {
        loading = true; error = null
        api.companyRequests(accountId, filter).onSuccess { rows = it }
            .onFailure { error = "No pudimos actualizar las solicitudes. Reintenta." }
        loading = false
    }
    LaunchedEffect(accountId, tokenStore) {
        sessionToken = tokenStore.approvalAccessToken(accountId)
        sessionChecked = true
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
        Text("Para aprobar, autoriza al contacto y confirma la creación. La plataforma comprobará que el RUC esté activo y habido.")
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
                    Text("RUC · ${row.ruc}")
                    Text(fiscalSummary(row))
                    Text(row.contactName)
                    Text(row.contactEmail)
                    row.requestedPlanCode?.let { Text("Plan · $it") }
                    Text(listOf(row.city, row.district).filter { it.isNotBlank() }.joinToString(" · "))
                    row.createdAtUtc?.take(10)?.let { Text("Recibida el $it") }
                    row.invitationStatus?.let { invitationSummary(it)?.let { summary -> Text(summary) } }
                } }
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    detail = null
                    detailId = row.id
                    detailAttempt++
                }, enabled = !saving) { Text("Revisar") }
                if (row.canApprove) {
                    Button(onClick = { openApproval(row) }, enabled = !saving) { Text("Aprobar y crear") }
                    TextButton(onClick = { openReview(row, "OBSERVADA") }, enabled = !saving) { Text("Observar") }
                    TextButton(onClick = { openReview(row, "RECHAZADA") }, enabled = !saving) { Text("Rechazar") }
                }
            }
            HorizontalDivider()
        }
    }
    if (detailId != null && approvalTarget == null && review == null) AlertDialog(
        onDismissRequest = { if (!saving) detailId = null },
        title = { Text("Detalle de afiliación") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (detailLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                detailError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { detailAttempt++ }) { Text("Reintentar detalle") }
                }
                detail?.takeIf { it.id == detailId }?.let { row ->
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
                    Text(fiscalSummary(row))
                    row.verifiedBusinessName?.let { Text("Razón social fiscal · $it") }
                    Text(if (row.verifiedContactAt != null) "Contacto confirmado" else "Contacto pendiente de confirmación")
                    Text(if (!row.representativeEvidence.isNullOrBlank()) "Evidencia del representante registrada" else "Evidencia del representante pendiente")
                    row.invitationStatus?.let { invitationSummary(it)?.let { summary -> Text(summary) } }
                    if (row.canApprove) {
                        Button(onClick = { openApproval(row) }, enabled = !saving) { Text("Aprobar y crear") }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { openReview(row, "OBSERVADA") }, enabled = !saving) { Text("Observar") }
                            TextButton(onClick = { openReview(row, "RECHAZADA") }, enabled = !saving) { Text("Rechazar") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { detailId = null }, enabled = !saving) { Text("Cerrar detalle") } }
    )
    approvalTarget?.let { row ->
        val token = sessionToken
        AlertDialog(
            onDismissRequest = { if (!saving) approvalTarget = null },
            title = { Text("Aprobar y crear empresa") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(row.verifiedBusinessName?.takeIf(String::isNotBlank) ?: row.businessName, style = MaterialTheme.typography.titleMedium)
                    Text("RUC · ${row.ruc}")
                    Text(fiscalSummary(row))
                    Text("${row.contactName}\n${row.contactEmail}")
                    row.requestedPlanCode?.let { Text("Plan · $it") }
                    Text("El contacto deberá activar su acceso desde el enlace de la invitación.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(trial, { trial = it }, enabled = !saving && row.id !in approvalAttempts)
                        Text("Iniciar período de prueba", Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(authorized, { authorized = it }, enabled = !saving)
                        Text("Autorizo a este contacto a administrar esta empresa", Modifier.weight(1f))
                    }
                    val sessionMessage = when {
                        !sessionChecked -> "Verificando la sesión…"
                        token == null -> "Vuelve a abrir las solicitudes con una sesión activa."
                        else -> null
                    }
                    (actionError ?: sessionMessage)?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = authorized && !saving && token != null, onClick = {
                    if (saving || !authorized) return@Button
                    val expectedToken = token ?: return@Button
                    val attempt = approvalAttempts.getOrPut(row.id) { CompanyApprovalAttempt(Uuid.random().toString(), trial) }
                    saving = true
                    actionError = null
                    scope.launch {
                        try {
                            val result = api.approveCompanyRequest(
                                accountId, row.id, attempt.startTrial,
                                ApproveCompanyRequest(attempt.requestId, contactAuthorized = true),
                                expectedToken
                            )
                            if (tokenStore.approvalAccessToken(accountId) != expectedToken) {
                                actionError = "La sesión cambió. Vuelve a abrir las solicitudes."
                                sessionToken = null
                                return@launch
                            }
                            result.onSuccess { approved ->
                                approvalAttempts.remove(row.id)
                                approvalTarget = null
                                detailId = null
                                feedback = approvalSummary(row, approved)
                                PushNavigation.changed()
                                refresh()
                            }.onFailure { actionError = approvalFailureMessage(it) }
                        } finally {
                            saving = false
                        }
                    }
                }) { Text(if (saving) "Confirmando…" else if (actionError != null) "Reintentar aprobación" else "Confirmar aprobación") }
            },
            dismissButton = { TextButton(onClick = { approvalTarget = null }, enabled = !saving) { Text("Cancelar") } }
        )
    }
    review?.let { pending ->
        val rejecting = pending.status == "RECHAZADA"
        AlertDialog(
            onDismissRequest = { if (!saving) review = null },
            title = { Text(if (rejecting) "Rechazar solicitud" else "Observar solicitud") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(pending.row.businessName)
                OutlinedTextField(notes, { notes = it.take(2000) }, label = { Text("Motivo (mínimo 8 caracteres)") }, minLines = 3, enabled = !saving)
                actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            } },
            confirmButton = { Button(enabled = !saving && sessionToken != null && notes.trim().length >= 8, onClick = {
                if (saving) return@Button
                val expectedToken = sessionToken ?: return@Button
                saving = true
                actionError = null
                scope.launch {
                    try {
                        val result = api.reviewCompanyRequest(accountId, pending.row.id, pending.status, notes, expectedToken)
                        if (tokenStore.approvalAccessToken(accountId) != expectedToken) {
                            actionError = "La sesión cambió. Vuelve a abrir las solicitudes."
                            sessionToken = null
                            return@launch
                        }
                        result.onSuccess {
                            review = null
                            detailId = null
                            feedback = if (rejecting) "Rechazo registrado." else "Observación registrada."
                            PushNavigation.changed()
                            refresh()
                        }.onFailure { actionError = "No pudimos registrar la decisión. Actualiza la solicitud y reintenta." }
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (saving) "Guardando…" else "Confirmar decisión") } },
            dismissButton = { TextButton(onClick = { review = null }, enabled = !saving) { Text("Cancelar") } }
        )
    }
}

private data class PendingCompanyReview(val row: CompanyRequestDto, val status: String)
private data class CompanyApprovalAttempt(val requestId: String, val startTrial: Boolean)

private suspend fun SecureTokenStore.approvalAccessToken(accountId: String): String? {
    if (getAccountId() != accountId) return null
    val token = getAccessToken()?.takeIf(String::isNotBlank)
    return token?.takeIf { getAccountId() == accountId }
}

private fun fiscalSummary(row: CompanyRequestDto): String = when {
    row.fiscalStatus == "ACTIVO" && row.fiscalCondition == "HABIDO" -> "Estado fiscal · Activo y habido"
    row.fiscalStatus.isNullOrBlank() || row.fiscalCondition.isNullOrBlank() -> "Validación fiscal pendiente"
    else -> "Estado fiscal · Requiere revisión"
}

private fun invitationSummary(status: String): String? = when (status) {
    "SENT", "ENVIADA" -> "Invitación enviada."
    "PENDING", "PENDIENTE" -> "Envío de invitación pendiente."
    "FAILED", "FALLIDO", "ERROR" -> "El envío de la invitación falló. Revisa su estado en la consola web."
    else -> null
}

private fun approvalSummary(row: CompanyRequestDto, result: CompanyApprovalResult): String {
    val company = result.organizationName?.takeIf(String::isNotBlank) ?: row.businessName
    val activation = if (result.contactActivatedAt != null || result.status == "ACTIVADA") null else "Activación del contacto pendiente."
    val email = result.emailStatus?.let(::invitationSummary) ?: "Revisa el estado de la invitación en la consola web."
    return listOfNotNull("Empresa creada · $company.", activation, email).joinToString(" ")
}

private fun approvalFailureMessage(error: Throwable): String = when (error) {
    is AppError.Unauthorized, is AppError.Forbidden -> "Verifica tu sesión y vuelve a abrir las solicitudes."
    is AppError.Conflict -> when (error.code) {
        "FISCAL_NOT_ELIGIBLE" -> "El RUC debe estar activo y habido. Revisa los datos fiscales antes de aprobar."
        "COMPANY_ALREADY_EXISTS" -> "El RUC ya está asociado a una empresa. Revisa el listado de empresas."
        "CONTACT_ACCOUNT_CONFLICT" -> "El contacto ya está asociado a otra cuenta. Revisa el correo registrado."
        "COMMAND_PAYLOAD_CONFLICT" -> "La decisión cambió. Actualiza las solicitudes antes de continuar."
        else -> "Actualiza la solicitud y revisa su estado antes de reintentar."
    }
    is AppError.Validation -> "Revisa el RUC y la autorización del contacto antes de reintentar."
    else -> "No pudimos confirmar la aprobación. Reintenta para consultar el resultado de la misma decisión."
}
