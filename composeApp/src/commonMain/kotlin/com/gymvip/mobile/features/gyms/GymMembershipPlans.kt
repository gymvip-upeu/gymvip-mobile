package com.gymvip.mobile.features.gyms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.features.saas.CreateMembershipIntentRequest
import com.gymvip.mobile.features.saas.DirectoryMembershipIntentDto
import com.gymvip.mobile.features.saas.DirectoryMembershipPlanDto
import com.gymvip.mobile.features.saas.SaasExperienceApi
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.coroutines.launch
import kotlin.math.roundToLong
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
@Composable
fun GymMembershipPlans(
    branchId: String,
    api: SaasExperienceApi,
    canPurchase: Boolean,
    onMembershipActivated: () -> Unit
) {
    var expanded by rememberSaveable(branchId) { mutableStateOf(false) }
    var plans by remember(branchId) { mutableStateOf<List<DirectoryMembershipPlanDto>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedPlanId by rememberSaveable(branchId) { mutableStateOf<String?>(null) }
    var selectedPlanVersionId by rememberSaveable(branchId) { mutableStateOf<String?>(null) }
    var requestId by rememberSaveable(branchId) { mutableStateOf(Uuid.random().toString()) }
    var intentId by rememberSaveable(branchId) { mutableStateOf<String?>(null) }
    var intent by remember(branchId) { mutableStateOf<DirectoryMembershipIntentDto?>(null) }
    var consent by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val links = LocalUriHandler.current

    LaunchedEffect(expanded, branchId) {
        if (expanded && plans.isEmpty()) {
            busy = true
            api.listMembershipPlans(branchId)
                .onSuccess { plans = it; error = null }
                .onFailure { error = "No pudimos cargar los planes de esta sede. Vuelve a intentarlo." }
            busy = false
        }
    }
    OutlinedButton(enabled = !busy, onClick = {
        expanded = !expanded
    }) { Text(if (busy) "Consultando…" else if (expanded) "Ocultar planes" else "Ver planes de esta sede") }
    if (!expanded) return

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (!busy && error == null && plans.isEmpty()) Text("Esta sede aún no tiene planes disponibles para inscripción digital.")
        if (intentId == null) {
            plans.forEach { plan ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(plan.name, style = MaterialTheme.typography.titleMedium)
                        Text("S/ ${membershipMoney(plan.pricePen)} · ${plan.durationDays} días")
                        if (!plan.benefits.isNullOrBlank()) Text(plan.benefits, style = MaterialTheme.typography.bodyMedium)
                        if (!plan.conditions.isNullOrBlank()) Text("Condiciones: ${plan.conditions}", style = MaterialTheme.typography.bodySmall)
                        if (canPurchase) {
                            OutlinedButton(enabled = !busy, onClick = {
                                if (selectedPlanId != plan.id) {
                                    selectedPlanId = plan.id
                                    selectedPlanVersionId = plan.planVersionId
                                    requestId = Uuid.random().toString()
                                    consent = false
                                    error = null
                                }
                            }) { Text(if (selectedPlanId == plan.id) "Plan seleccionado" else "Elegir plan") }
                        }
                    }
                }
            }
            if (!canPurchase && plans.isNotEmpty()) {
                Text("La inscripción requiere una cuenta verificada y no tener un pago pendiente. Si ya eres socio, renueva desde Membresía.", style = MaterialTheme.typography.bodySmall)
            }
            if (canPurchase && selectedPlanId != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = consent, enabled = !busy, onCheckedChange = { consent = it })
                    Text("Acepto las condiciones de contratación del plan seleccionado.", modifier = Modifier.weight(1f))
                }
                TextButton(onClick = {
                    runCatching { links.openUri("https://gymvip.vercel.app/terminos") }
                        .onFailure { error = "No pudimos abrir los términos. Vuelve a intentarlo antes de continuar." }
                }) { Text("Leer términos y condiciones") }
                Button(enabled = !busy && consent, onClick = {
                    val planId = selectedPlanId ?: return@Button
                    val planVersionId = selectedPlanVersionId ?: return@Button
                    busy = true
                    error = null
                    scope.launch {
                        api.createMembershipIntent(CreateMembershipIntentRequest(requestId, branchId, planId, planVersionId, true))
                            .onSuccess { intent = it; intentId = it.id }
                            .onFailure { error = "No pudimos confirmar la solicitud. Puedes reintentar sin duplicar la operación o volver a consultar los planes si cambiaron sus condiciones." }
                        busy = false
                    }
                }) { Text(if (busy) "Preparando pago…" else "Continuar al pago seguro") }
                if (error != null) {
                    TextButton(enabled = !busy, onClick = {
                        expanded = false
                        plans = emptyList()
                        selectedPlanId = null
                        selectedPlanVersionId = null
                        consent = false
                        error = null
                    }) { Text("Volver a consultar los planes") }
                }
            }
        }
        if (intentId != null) {
            Text("Tu membresía se habilita después de confirmar el pago.", style = MaterialTheme.typography.titleSmall)
            intent?.let { payment ->
                Text("Importe: S/ ${membershipMoney(payment.amountPen)}")
                Text(when {
                    payment.membershipActivated -> "Pago confirmado. Tu membresía está activa."
                    payment.status == "REVIEW" -> "El pago requiere conciliación. Conserva tu comprobante y consulta nuevamente."
                    payment.status == "EXPIRED" -> "El enlace venció. Puedes preparar una nueva solicitud."
                    payment.status == "FAILED" || payment.status == "CANCELLED" -> "La solicitud no se completó. Puedes volver a elegir tu plan."
                    else -> "Pendiente de pago o de confirmación."
                })
                payment.expiresAt?.let { Text("Vencimiento del enlace: $it", style = MaterialTheme.typography.bodySmall) }
                val paymentUrl = payment.paymentUrl
                if (!payment.membershipActivated && payment.status == "PENDING" && paymentUrl != null) {
                    Button(enabled = !busy, onClick = {
                        val validUrl = runCatching { Url(paymentUrl) }.getOrNull()
                        if (validUrl?.protocol == URLProtocol.HTTPS && validUrl.host.isNotBlank() && validUrl.user.isNullOrEmpty() && validUrl.password.isNullOrEmpty()) {
                            runCatching { links.openUri(paymentUrl) }.onFailure { error = "No pudimos abrir el pago seguro en este dispositivo." }
                        } else error = "El enlace de pago no está disponible. Consulta el estado o contacta al gimnasio."
                    }) { Text("Abrir pago seguro") }
                }
                if (payment.membershipActivated) {
                    Button(onClick = onMembershipActivated) { Text("Entrar a mi membresía") }
                } else if (payment.status in setOf("EXPIRED", "FAILED", "CANCELLED")) {
                    OutlinedButton(enabled = !busy, onClick = {
                        intentId = null
                        intent = null
                        requestId = Uuid.random().toString()
                        consent = false
                        error = null
                    }) { Text("Elegir un plan nuevamente") }
                }
            }
            if (intent?.membershipActivated != true) {
                OutlinedButton(enabled = !busy, onClick = {
                    val id = intentId ?: return@OutlinedButton
                    busy = true
                    error = null
                    scope.launch {
                        api.getMembershipIntent(id)
                            .onSuccess { intent = it }
                            .onFailure { error = "No pudimos verificar el pago. Tu solicitud sigue registrada; vuelve a consultar." }
                        busy = false
                    }
                }) { Text(if (busy) "Verificando…" else "Consultar estado del pago") }
            }
        }
    }
}

internal fun membershipMoney(amount: Double): String {
    val cents = (amount * 100).roundToLong()
    return "${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
}
