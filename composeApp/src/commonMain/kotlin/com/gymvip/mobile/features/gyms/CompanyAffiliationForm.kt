package com.gymvip.mobile.features.gyms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.saas.CompanyAffiliationRequest
import com.gymvip.mobile.features.saas.CompanyRequestStatusDto
import com.gymvip.mobile.features.saas.PublicLegalDocument
import com.gymvip.mobile.features.saas.SaasExperienceApi
import kotlinx.coroutines.launch

/** Public application only; business access is provisioned after the platform reviews it. */
@Composable
fun CompanyAffiliationForm(api: SaasExperienceApi, onClose: () -> Unit) {
    var business by remember { mutableStateOf("") }
    var commercial by remember { mutableStateOf("") }
    var ruc by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var district by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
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
            CompanyField("Razón social *", business, { business = it }, enabled = !busy)
            CompanyField("Nombre comercial", commercial, { commercial = it }, enabled = !busy)
            CompanyField("RUC (11 dígitos) *", ruc, { ruc = it.filter(Char::isDigit).take(11) }, KeyboardType.Number, !busy)
            CompanyField("Ciudad *", city, { city = it }, enabled = !busy)
            CompanyField("Distrito *", district, { district = it }, enabled = !busy)
            CompanyField("Dirección", address, { address = it }, enabled = !busy)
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
            Button(enabled = !busy && !legalLoading && accepted && terms != null && privacy != null, modifier = Modifier.fillMaxWidth(), onClick = {
                busy = true
                error = null
                scope.launch {
                    api.submitCompanyRequest(CompanyAffiliationRequest(
                        businessName = business.trim(), commercialName = commercial.trim().ifBlank { null }, ruc = ruc,
                        city = city.trim(), district = district.trim(), address = address.trim().ifBlank { null },
                        contactName = name.trim(), contactEmail = email.trim(), contactPhone = phone.trim(),
                        branchesCount = branches.toIntOrNull() ?: 0, estimatedMembers = members.toIntOrNull() ?: 0,
                        message = message.trim().ifBlank { null }, legalAccepted = accepted, legalVersion = terms?.version.orEmpty()
                    )).onSuccess { result = it }.onFailure {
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
private fun CompanyField(label: String, value: String, onChange: (String) -> Unit,
    type: KeyboardType = KeyboardType.Text, enabled: Boolean, modifier: Modifier = Modifier) {
    OutlinedTextField(value, { onChange(it.take(200)) }, label = { Text(label) }, singleLine = true,
        enabled = enabled, keyboardOptions = KeyboardOptions(keyboardType = type), modifier = modifier.fillMaxWidth())
}
