package com.gymvip.mobile.features.gyms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.saas.DirectoryMembershipIntentDto
import com.gymvip.mobile.features.saas.SaasExperienceApi
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.coroutines.launch

/** Recupera el intento en el servidor también después de cerrar la aplicación. */
@Composable
fun CurrentDirectoryMembership(
    api: SaasExperienceApi,
    onPendingChanged: (Boolean) -> Unit,
    onMembershipActivated: () -> Unit
) {
    var payment by remember { mutableStateOf<DirectoryMembershipIntentDto?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val links = LocalUriHandler.current

    suspend fun refresh() {
        loading = true
        onPendingChanged(true)
        api.getCurrentMembershipIntent()
            .onSuccess {
                payment = it
                error = null
                onPendingChanged(it != null && !it.membershipActivated && it.status !in setOf("EXPIRED", "FAILED", "CANCELLED"))
            }
            .onFailure { error = "No pudimos consultar tu solicitud de membresía. Reintenta antes de preparar otro pago." }
        loading = false
    }

    LaunchedEffect(api) { refresh() }
    if (payment == null && !loading && error == null) return

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Mi solicitud de membresía", style = MaterialTheme.typography.titleMedium)
            if (loading) Text("Consultando el estado de tu solicitud…")
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            payment?.let { item ->
                Text("Importe: S/ ${membershipMoney(item.amountPen)}")
                Text(when {
                    item.membershipActivated -> "Pago confirmado. Tu membresía está activa."
                    item.status == "REVIEW" -> "Tu pago requiere conciliación. Conserva el comprobante; la empresa verificará el resultado."
                    item.status == "EXPIRED" -> "El enlace venció. Puedes elegir tu plan nuevamente."
                    item.status in setOf("FAILED", "CANCELLED") -> "La solicitud no se completó. Puedes elegir tu plan nuevamente."
                    else -> "Tu solicitud sigue registrada. Puedes continuar el pago o consultar su confirmación."
                })
                if (item.membershipActivated) {
                    Button(onClick = onMembershipActivated) { Text("Entrar a mi membresía") }
                } else if (item.status == "PENDING" && item.paymentUrl != null) {
                    Button(enabled = !loading, onClick = {
                        val uri = runCatching { Url(item.paymentUrl) }.getOrNull()
                        if (uri?.protocol == URLProtocol.HTTPS && uri.host.isNotBlank() &&
                            uri.user.isNullOrEmpty() && uri.password.isNullOrEmpty()) {
                            runCatching { links.openUri(item.paymentUrl) }
                                .onFailure { error = "No pudimos abrir el pago seguro. Vuelve a intentarlo." }
                        } else error = "El enlace de pago no está disponible. Consulta el estado de tu solicitud."
                    }) { Text("Continuar pago seguro") }
                }
            }
            OutlinedButton(enabled = !loading, onClick = { scope.launch { refresh() } }) {
                Text("Consultar estado")
            }
        }
    }
}
