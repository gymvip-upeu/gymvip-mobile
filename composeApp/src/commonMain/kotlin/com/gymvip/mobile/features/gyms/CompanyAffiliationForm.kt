package com.gymvip.mobile.features.gyms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.saas.CompanyAffiliationRequest
import com.gymvip.mobile.features.saas.CompanyRequestStatusDto
import com.gymvip.mobile.features.saas.PublicLegalDocument
import com.gymvip.mobile.features.saas.SaasExperienceApi
import kotlinx.coroutines.launch

/** Public application only; business access is provisioned after the platform reviews it. */
@Composable
fun CompanyAffiliationForm(api: SaasExperienceApi, accountId: String, onClose: () -> Unit) {
    key(accountId, api) { CompanyAffiliationContent(api, onClose) }
}

@Composable
private fun CompanyAffiliationContent(api: SaasExperienceApi, onClose: () -> Unit) {
    var commercial by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var district by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var branches by remember { mutableStateOf("1") }
    var members by remember { mutableStateOf("100") }
    var message by remember { mutableStateOf("") }
    var accepted by remember { mutableStateOf(false) }
    var legal by remember { mutableStateOf<List<PublicLegalDocument>>(emptyList()) }
    var legalLoading by remember { mutableStateOf(true) }
    var legalAttempt by remember { mutableIntStateOf(0) }
    var legalExpanded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<CompanyRequestStatusDto?>(null) }
    val scope = rememberCoroutineScope()
    val fiscal = remember { CompanyRucLookupState(scope, api::lookupCompanyRuc) }
    DisposableEffect(fiscal) { onDispose { fiscal.close() } }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(api, legalAttempt) {
        legalLoading = true
        accepted = false
        legal = emptyList()
        error = null
        api.publicLegalDocuments().onSuccess { legal = it }.onFailure {
            error = "No pudimos cargar los términos vigentes. Reintenta antes de enviar."
        }
        legalLoading = false
    }
    val terms = legal.firstOrNull { it.documentCode == "TERMS_OF_SERVICE" }
    val privacy = legal.firstOrNull { it.documentCode == "PRIVACY_POLICY" }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Afiliar mi empresa", style = MaterialTheme.typography.headlineSmall)
        Text("Envía los datos de tu gimnasio para que la plataforma revise la afiliación. Recibirás un código para consultar el estado.")
        val sent = result
        if (sent != null) {
            Text("Solicitud recibida", style = MaterialTheme.typography.titleMedium)
            Text(sent.trackingCode, style = MaterialTheme.typography.titleSmall)
            Text("Guarda este código. Puedes consultar tu solicitud en este directorio; revisa también el correo del contacto registrado.")
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(sent.trackingCode)) }) { Text("Copiar código de seguimiento") }
            AffiliationNotifications(sent.trackingCode)
            Button(onClick = onClose) { Text("Volver al directorio") }
        } else {
            Text("Datos de la empresa", style = MaterialTheme.typography.titleMedium)
            CompanyRucField(fiscal, enabled = !busy)
            CompanyField("Razón social *", fiscal.businessName, fiscal::editBusinessName, enabled = !busy)
            CompanyField("Nombre comercial", commercial, { commercial = it }, enabled = !busy)
            CompanyField("Ciudad *", city, { city = it }, enabled = !busy)
            CompanyField("Distrito *", district, { district = it }, enabled = !busy)
            CompanyField("Dirección", fiscal.address, fiscal::editAddress, enabled = !busy)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompanyField("Sedes *", branches, { branches = it.filter(Char::isDigit).take(4) }, KeyboardType.Number, !busy, Modifier.weight(1f))
                CompanyField("Socios estimados *", members, { members = it.filter(Char::isDigit).take(7) }, KeyboardType.Number, !busy, Modifier.weight(1f))
            }
            Text("Contacto responsable", style = MaterialTheme.typography.titleMedium)
            CompanyField("Nombre completo *", name, { name = it }, enabled = !busy)
            CompanyField("Correo electrónico *", email, { email = it }, KeyboardType.Email, !busy)
            CompanyField("Teléfono con código de país *", phone, { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(16) }, KeyboardType.Phone, !busy)
            OutlinedTextField(message, { message = it.take(2000) }, label = { Text("Mensaje (opcional)") }, enabled = !busy,
                modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4)
            if (legalLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (!legalLoading && (terms == null || privacy == null)) {
                Text("Necesitamos los términos y la política de privacidad vigentes para registrar tu consentimiento.")
                OutlinedButton(onClick = { legalAttempt++ }) { Text("Reintentar términos") }
            }
            if (terms != null && privacy != null) {
                TextButton(onClick = { legalExpanded = !legalExpanded }) { Text(if (legalExpanded) "Ocultar documentos" else "Leer términos y privacidad") }
                if (legalExpanded) listOf(terms, privacy).forEach { doc ->
                    Text("${doc.title} · ${doc.version}", style = MaterialTheme.typography.titleSmall)
                    Text(doc.contentMarkdown, style = MaterialTheme.typography.bodySmall)
                }
                Row {
                    Checkbox(accepted, { accepted = it }, enabled = !busy && !legalLoading)
                    Text("Acepto los términos ${terms.version} y la política de privacidad ${privacy.version} para solicitar la afiliación.", modifier = Modifier.weight(1f))
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(enabled = !busy && fiscal.validRuc && !legalLoading && accepted && terms != null && privacy != null,
                modifier = Modifier.fillMaxWidth(), onClick = {
                if (busy) return@Button
                busy = true
                error = null
                val request = CompanyAffiliationRequest(
                    businessName = fiscal.businessName.trim(), commercialName = commercial.trim().ifBlank { null }, ruc = fiscal.ruc,
                    city = city.trim(), district = district.trim(), address = fiscal.address.trim().ifBlank { null },
                    contactName = name.trim(), contactEmail = email.trim(), contactPhone = phone.trim(),
                    branchesCount = branches.toIntOrNull() ?: 0, estimatedMembers = members.toIntOrNull() ?: 0,
                    message = message.trim().ifBlank { null }, legalAccepted = accepted, legalVersion = terms?.version.orEmpty()
                )
                scope.launch {
                    api.submitCompanyRequest(request).onSuccess {
                        fiscal.close()
                        result = it
                    }.onFailure {
                        error = if (it is IllegalArgumentException) it.message else "No pudimos enviar la solicitud. Revisa tus datos y vuelve a intentarlo."
                    }
                    busy = false
                }
            }) { Text(if (busy) "Enviando solicitud…" else "Enviar solicitud de afiliación") }
            TextButton(onClick = onClose, enabled = !busy) { Text("Volver al directorio") }
        }
    }
}

@Composable
private fun CompanyRucField(fiscal: CompanyRucLookupState, enabled: Boolean) {
    val focus = LocalFocusManager.current
    var wasFocused by remember { mutableStateOf(false) }
    val invalid = fiscal.ruc.length >= 11 && !fiscal.validRuc
    OutlinedTextField(
        value = fiscal.ruc,
        onValueChange = fiscal::updateRuc,
        modifier = Modifier.fillMaxWidth().onFocusChanged { state ->
            if (wasFocused && !state.isFocused && enabled) fiscal.consult()
            wasFocused = state.isFocused
        },
        enabled = enabled,
        isError = invalid,
        label = { Text("RUC (11 dígitos) *") },
        supportingText = if (invalid) ({ Text("Ingresa un RUC válido de 11 dígitos.") }) else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            fiscal.consult()
            focus.clearFocus()
        })
    )
    val status = fiscal.status
    if (status == CompanyRucStatus.Idle || status is CompanyRucStatus.Unavailable && status.retryable) {
        OutlinedButton(onClick = { fiscal.consult(explicitRetry = true) }, enabled = enabled && fiscal.canConsult) {
            Text(if (status is CompanyRucStatus.Unavailable) "Reintentar consulta" else "Consultar RUC")
        }
    }
    val announcement = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when (status) {
        CompanyRucStatus.Idle -> Unit
        CompanyRucStatus.Loading -> {
            Text("Consultando el RUC…", modifier = announcement)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        is CompanyRucStatus.Found -> {
            val lookup = status.lookup
            val source = when (lookup.source) {
                "SUNAT" -> "SUNAT"
                "APIPERUDEV" -> "API Perú"
                else -> "el registro fiscal"
            }
            val statusLabel = lookup.fiscalStatus?.takeIf { it in setOf("ACTIVO", "BAJA DEFINITIVA", "BAJA PROVISIONAL", "SUSPENSION TEMPORAL", "INACTIVO") }
            val conditionLabel = lookup.fiscalCondition?.takeIf { it in setOf("HABIDO", "NO HABIDO", "NO HALLADO") }
            Text("Datos consultados en $source.", modifier = announcement, style = MaterialTheme.typography.bodySmall)
            if (statusLabel != null || conditionLabel != null) {
                Text(listOfNotNull(statusLabel, conditionLabel).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
        }
        is CompanyRucStatus.Unavailable -> {
            val reason = when (status.code) {
                "INVALID_RUC" -> "Revisa el RUC ingresado."
                "DOCUMENT_NOT_FOUND" -> "No encontramos información para este RUC."
                "RATE_LIMITED" -> "Se alcanzó el límite de consultas. Reintenta más tarde."
                "PROVIDER_QUOTA_EXCEEDED" -> "El servicio fiscal agotó temporalmente sus consultas."
                else -> "No pudimos consultar el RUC en este momento."
            }
            Text("$reason Puedes enviar tus datos declarados.", modifier = announcement, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CompanyField(label: String, value: String, onChange: (String) -> Unit,
    type: KeyboardType = KeyboardType.Text, enabled: Boolean, modifier: Modifier = Modifier) {
    OutlinedTextField(value, { onChange(it.take(200)) }, label = { Text(label) }, singleLine = true,
        enabled = enabled, keyboardOptions = KeyboardOptions(keyboardType = type), modifier = modifier.fillMaxWidth())
}
