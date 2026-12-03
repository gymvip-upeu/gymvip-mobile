package com.gymvip.mobile.features.gyms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.saas.CompanyRequestStatusDto
import com.gymvip.mobile.features.saas.SaasExperienceApi
import kotlinx.coroutines.launch

@Composable
fun CompanyRequestTracking(api: SaasExperienceApi, initialCode: String? = null) {
    var expanded by remember(initialCode) { mutableStateOf(initialCode != null) }
    var code by remember(initialCode) { mutableStateOf(initialCode.orEmpty()) }
    var loading by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<CompanyRequestStatusDto?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(initialCode) {
        if (initialCode != null) {
            loading = true; error = null
            api.trackCompanyRequest(initialCode).onSuccess { request = it }
                .onFailure { error = "No pudimos consultar la solicitud. Revisa el código o inténtalo nuevamente." }
            loading = false
        }
    }

    OutlinedButton(onClick = { expanded = !expanded }) {
        Text(if (expanded) "Ocultar seguimiento" else "Consultar mi solicitud de empresa")
    }
    if (!expanded) return

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Seguimiento de afiliación", style = MaterialTheme.typography.titleMedium)
            Text("Ingresa el código recibido al enviar tu solicitud.")
            OutlinedTextField(
                value = code,
                onValueChange = {
                    code = it
                    request = null
                    error = null
                },
                label = { Text("Código de seguimiento") },
                singleLine = true,
                enabled = !loading,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                enabled = !loading && code.isNotBlank(),
                onClick = {
                    loading = true
                    error = null
                    request = null
                    scope.launch {
                        api.trackCompanyRequest(code)
                            .onSuccess { request = it }
                            .onFailure {
                                error = "No pudimos consultar la solicitud. Revisa el código o inténtalo nuevamente."
                            }
                        loading = false
                    }
                }
            ) {
                Text(if (loading) "Consultando…" else "Consultar solicitud")
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            request?.let {
                Text(companyRequestStatusLabel(it.status), style = MaterialTheme.typography.titleSmall)
                AffiliationNotifications(it.trackingCode)
                if (it.status == "OBSERVADA") {
                    Text("La plataforma necesita información adicional. Revisa el canal de contacto de tu solicitud.")
                }
                when (it.status) {
                    "APROBADA" -> Text("El contacto podrá activar su acceso cuando reciba el enlace por correo.")
                    "INVITACION_ENVIADA" -> Text("Abre el enlace de activación desde el correo del contacto registrado.")
                    else -> Unit
                }
            }
        }
    }
}

internal fun companyRequestStatusLabel(status: String): String = when (status) {
    "RECIBIDA" -> "Solicitud recibida"
    "EN_REVISION" -> "Solicitud en revisión"
    "OBSERVADA" -> "Información adicional requerida"
    "APROBADA" -> "Empresa aprobada"
    "INVITACION_ENVIADA" -> "Invitación de activación enviada"
    "ACTIVADA" -> "Cuenta empresarial activada"
    "RECHAZADA" -> "Solicitud rechazada"
    "ARCHIVADA" -> "Solicitud archivada"
    else -> "Estado pendiente de actualización"
}
