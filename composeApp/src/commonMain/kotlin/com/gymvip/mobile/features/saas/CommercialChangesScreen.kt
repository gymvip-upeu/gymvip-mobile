package com.gymvip.mobile.features.saas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.presentation.screen.settings.SettingsPage
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@Serializable
data class CommercialChangeDto(
    val id: String,
    val organizationId: String,
    val version: Int,
    val status: String,
    val motive: String,
    val termsText: String,
    val percentageRate: Double,
    val maxBranches: Int,
    val maxUsers: Int,
    val effectiveAt: String,
    val createdAt: String,
    val acceptedAt: String? = null,
    val consultationText: String? = null
)

@Serializable
data class AcceptCommercialChangeRequest(val version: Int, val termsAccepted: Boolean)

@Serializable
data class CommercialQuestionRequest(val message: String)

@Composable
fun CommercialChangesNotice(api: SaasExperienceApi, accountId: String, onOpen: () -> Unit) {
    var pendingCount by remember(accountId) { mutableStateOf(0) }
    var failed by remember(accountId) { mutableStateOf(false) }
    LaunchedEffect(accountId) {
        api.listCommercialChanges()
            .onSuccess { pendingCount = it.count { change -> change.status == "PROPOSED" || change.status == "QUESTIONED" } }
            .onFailure { failed = true }
    }
    if (pendingCount > 0 || failed) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (failed) "Condiciones de tu empresa" else "Reajuste comercial pendiente",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    if (failed) "No se pudieron consultar los avisos comerciales. Abre tus condiciones para reintentar."
                    else "Tienes " + pendingCount + " propuesta(s) para revisar. Puedes aceptar sus condiciones o enviar una consulta."
                )
                Button(onClick = onOpen) { Text("Revisar condiciones") }
            }
        }
    }
}

@Composable
fun CommercialChangesScreen(api: SaasExperienceApi, accountId: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var changes by remember(accountId) { mutableStateOf<List<CommercialChangeDto>>(emptyList()) }
    var loading by remember(accountId) { mutableStateOf(true) }
    var saving by remember(accountId) { mutableStateOf(false) }
    var error by remember(accountId) { mutableStateOf<String?>(null) }
    var feedback by remember(accountId) { mutableStateOf<String?>(null) }
    var selected by remember(accountId) { mutableStateOf<CommercialChangeDto?>(null) }
    val questions = remember(accountId) { mutableStateMapOf<String, String>() }
    suspend fun refresh() {
        loading = true
        error = null
        api.listCommercialChanges().onSuccess { changes = it }
            .onFailure { error = "No se pudieron consultar las condiciones de tu empresa. Reintenta." }
        loading = false
    }
    LaunchedEffect(accountId) { refresh() }
    SettingsPage(title = "Condiciones de mi empresa", onBack = onBack) {
        Text("Revisa el motivo, los límites y la comisión antes de aceptar una propuesta. También puedes enviar una consulta.")
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { scope.launch { refresh() } }, enabled = !loading) { Text("Reintentar") }
        }
        feedback?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (!loading && error == null && changes.isEmpty()) Text("No hay reajustes comerciales para tu empresa.")
        changes.forEach { change ->
            val question = questions[change.id].orEmpty()
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Propuesta v" + change.version, style = MaterialTheme.typography.titleMedium)
                    Text(commercialStatusLabel(change.status), color = MaterialTheme.colorScheme.primary)
                    Text(change.motive)
                    Text("Comisión por membresía cobrada: " + (kotlin.math.round(change.percentageRate * 10000) / 100) + " %")
                    Text("Sedes: " + change.maxBranches + " · Cuentas de personal: " + change.maxUsers)
                    Text("Vigencia propuesta: " + commercialDateLabel(change.effectiveAt))
                    Text(change.termsText, style = MaterialTheme.typography.bodyMedium)
                    change.consultationText?.let { Text("Consulta enviada: " + it) }
                    if (change.status == "PROPOSED" || change.status == "QUESTIONED") {
                        Button(onClick = { selected = change }, enabled = !saving) { Text("Revisar y aceptar") }
                        OutlinedTextField(
                            value = question,
                            onValueChange = { questions[change.id] = it },
                            label = { Text("Consulta sobre esta propuesta") },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !saving,
                            minLines = 2
                        )
                        OutlinedButton(
                            enabled = !saving && question.trim().length >= 8 && question.length <= 2000,
                            onClick = {
                                saving = true
                                error = null
                                scope.launch {
                                    api.questionCommercialChange(change.id, question.trim())
                                        .onSuccess { questions.remove(change.id); feedback = "Tu consulta fue enviada. La propuesta queda pendiente."; refresh() }
                                        .onFailure { error = "No se pudo enviar la consulta. Reintenta." }
                                    saving = false
                                }
                            }
                        ) { Text("Enviar consulta") }
                    }
                }
            }
        }
    }
    selected?.let { change ->
        var accepted by remember(change.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!saving) selected = null },
            title = { Text("Aceptar condiciones v" + change.version) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(change.termsText)
                    Text("El reajuste se aplica según la vigencia informada y no modifica cobros anteriores.")
                    Row {
                        Checkbox(checked = accepted, onCheckedChange = { accepted = it }, enabled = !saving)
                        Text("He leído y acepto esta versión de las condiciones de mi empresa.")
                    }
                }
            },
            confirmButton = {
                Button(enabled = accepted && !saving, onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        api.acceptCommercialChange(change.id, change.version)
                            .onSuccess { selected = null; feedback = "Aceptación registrada."; refresh() }
                            .onFailure { error = "La propuesta pudo cambiar o tu cuenta no puede aceptarla. Actualiza y revisa su versión."; selected = null }
                        saving = false
                    }
                }) { Text("Confirmar aceptación") }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }, enabled = !saving) { Text("Volver") }
            }
        )
    }
}

internal fun commercialStatusLabel(status: String): String = when (status) {
    "PROPOSED" -> "Pendiente de tu revisión"
    "QUESTIONED" -> "Consulta pendiente"
    "ACCEPTED" -> "Aceptada"
    "APPLIED" -> "Vigente"
    "SUPERSEDED" -> "Reemplazada"
    else -> "Estado por confirmar"
}

internal fun commercialDateLabel(value: String): String = runCatching {
    val local = Instant.parse(value).toLocalDateTime(TimeZone.of("America/Lima"))
    local.date.toString() + " " + local.hour.toString().padStart(2, '0') + ":" +
        local.minute.toString().padStart(2, '0') + " · Lima"
}.getOrDefault("Fecha pendiente de confirmar")
