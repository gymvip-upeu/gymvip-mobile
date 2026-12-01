package com.gymvip.mobile.features.staff

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.AccountCapabilities
import com.gymvip.mobile.domain.model.isValidPersonName
import com.gymvip.mobile.domain.model.isValidContactPhone
import com.gymvip.mobile.domain.model.sanitizePersonName
import com.gymvip.mobile.domain.model.sanitizeContactPhone
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import io.ktor.http.encodeURLParameter

@Composable
fun StaffMembersScreen(api: StaffApi, capabilities: AccountCapabilities) {
    var query by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var page by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    var create by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    val state=staffState(search to page){api.get("clients?query=${search.encodeURLParameter()}&page=$page&size=20")}
    if(create) {
        StaffMemberForm(api,null,onDone={create=false;state.revision++},onCancel={create=false});return
    }
    selected?.let { id ->
        StaffMemberDetail(api,id,capabilities,onBack={selected=null;state.revision++});return
    }
    StaffPage("Socios","Atención y seguimiento en tu sede",state) {
        StaffField("Nombre, documento o código",query,{query=it})
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Button(onClick={search=query.trim();page=0;state.revision++},modifier=Modifier.weight(1f)) { Text("Buscar") }
            if(capabilities.permits("members.create")) OutlinedButton(onClick={create=true}) { Text("Registrar socio") }
        }
        state.data.rows().forEach { member ->
            OutlinedCard(onClick={selected=member.field("id")},modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Text(member.field("fullName").ifBlank{member.field("firstName")+" "+member.field("lastName")},style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                    Text(member.field("memberCode")+" · "+member.field("status"),color=MaterialTheme.colorScheme.primary)
                    Text(member.field("email").ifBlank{"Sin correo registrado"},style=MaterialTheme.typography.bodySmall)
                    Text("Ver ficha y membresía",style=MaterialTheme.typography.labelLarge)
                }
            }
        }
        if(state.data.rows().isEmpty()) StaffEmpty(state,"No se encontraron socios para esta búsqueda.")
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            TextButton(onClick={page--},enabled=page>0 && !state.loading) { Text("Anterior") }
            Text("Página ${page+1}",Modifier.padding(top=12.dp))
            TextButton(onClick={page++},enabled=state.data.rows().size==20 && !state.loading) { Text("Siguiente") }
        }
    }
}

@Composable
private fun StaffMemberForm(api: StaffApi, initial: JsonElement?,onDone:()->Unit,onCancel:()->Unit) {
    val scope=rememberCoroutineScope()
    val state=remember { StaffState(canReload=false).apply{loading=false} }
    val documents=(initial as? JsonObject)?.get("documents")?.rows().orEmpty()
    val document=documents.firstOrNull { it.field("isPrimary")=="true" } ?: documents.firstOrNull()
    var first by remember { mutableStateOf(initial?.field("firstName").orEmpty()) }
    var last by remember { mutableStateOf(initial?.field("lastName").orEmpty()) }
    var birth by remember { mutableStateOf("") }
    var docType by remember { mutableStateOf(document?.field("documentType") ?: "DNI") }
    var doc by remember { mutableStateOf(document?.field("documentNumber").orEmpty()) }
    var email by remember { mutableStateOf(initial?.field("email").orEmpty()) }
    var phone by remember { mutableStateOf(initial?.field("phone").orEmpty()) }
    StaffPage(if(initial==null) "Registrar socio" else "Actualizar ficha","Completa los datos del titular",state) {
        StaffField("Nombres",first,{first=sanitizePersonName(it)},max=100)
        StaffField("Apellidos",last,{last=sanitizePersonName(it)},max=100)
        if(initial==null) StaffField("Nacimiento (AAAA-MM-DD)",birth,{birth=it},date=true,max=10)
        StaffChoice("Documento",listOf("DNI" to "DNI","CARNET_EXTRANJERIA" to "Carné de extranjería","PASAPORTE" to "Pasaporte"),docType,{docType=it;doc=""})
        StaffField("Número de documento",doc,{doc=it},numeric=docType=="DNI",max=if(docType=="DNI")8 else 30)
        StaffField("Correo electrónico (opcional)",email,{email=it},max=150)
        StaffField("Celular (opcional)",phone,{phone=sanitizeContactPhone(it)},max=20)
        Button(enabled=!state.busy,onClick={
            val nameValid=isValidPersonName(first) && isValidPersonName(last)
            val today=Clock.System.now().toLocalDateTime(TimeZone.of("America/Lima")).date
            val birthValid=initial!=null || runCatching{LocalDate.parse(birth).also{require(it<=today)}}.isSuccess
            val docValid=if(docType=="DNI")doc.matches(Regex("[0-9]{8}")) else doc.matches(Regex("[A-Za-z0-9-]{4,30}"))
            val emailValid=email.isBlank() || email.matches(Regex("[^@ ]+@[^@ ]+[.][^@ ]+"))
            if(!nameValid || !birthValid || !docValid || !emailValid || !isValidContactPhone(phone)) {state.error="Revisa nombres, documento, correo y celular. La fecha debe ser válida y no futura; el DNI debe tener 8 números.";return@Button}
            staffMutation(state,scope,"Ficha guardada") {
                val body=buildJsonObject {
                    put("firstName",first.trim());put("lastName",last.trim());put("countryCode",document?.field("countryCode")?.ifBlank{"PE"} ?: "PE")
                    put("documentType",docType);put("documentNumber",doc.trim());put("email",email.trim().takeIf{it.isNotBlank()}?.let(::JsonPrimitive) ?: JsonNull)
                    put("phone",phone.takeIf{it.isNotBlank()}?.let(::JsonPrimitive) ?: JsonNull)
                    if(initial==null)put("birthDate",birth) else put("version",initial.number("version"))
                }
                if(initial==null)api.post("clients",body) else api.put("clients/${initial.field("id")}",body)
                onDone()
            }
        },modifier=Modifier.fillMaxWidth()) { Text(if(state.busy)"Guardando…" else "Guardar ficha") }
        TextButton(onClick=onCancel,enabled=!state.busy) { Text("Volver a socios") }
    }
}

@Composable
private fun StaffMemberDetail(api:StaffApi,id:String,capabilities:AccountCapabilities,onBack:()->Unit) {
    val state=staffState(id){api.get("clients/$id")}
    var editing by remember { mutableStateOf(false) }
    var membership by remember { mutableStateOf(false) }
    if(editing) { StaffMemberForm(api,state.data,{editing=false;state.revision++},{editing=false});return }
    if(membership) { StaffMembershipSale(api,id,onBack={membership=false});return }
    StaffPage("Ficha del socio",state.data.field("memberCode"),state) {
        TextButton(onClick=onBack){Text("Volver a socios")}
        if(!state.loading && state.data!=JsonNull) StaffPanel {
            Text(state.data.field("fullName"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            Text("Estado: ${state.data.field("status")}")
            Text(state.data.field("email").ifBlank{"Correo no registrado"})
            Text(state.data.field("phone").ifBlank{"Celular no registrado"})
            (state.data as? JsonObject)?.get("documents")?.rows()?.forEach{Text(it.field("documentType")+": "+it.field("documentNumber"))}
            if(capabilities.permits("members.update")) OutlinedButton(onClick={editing=true}){Text("Editar datos del titular")}
            if(capabilities.permits("payments.create")) Button(onClick={membership=true}){Text("Membresía y cobro presencial")}
        }
        StaffMembershipHistory(api,id)
    }
}

@Composable
private fun StaffMembershipHistory(api:StaffApi,id:String) {
    val state=staffState(id){api.get("memberships/clients/$id/history")}
    Text("Historial de membresías",style=MaterialTheme.typography.titleMedium)
    if(state.loading)LinearProgressIndicator(Modifier.fillMaxWidth())
    state.error?.let {Text(it,color=MaterialTheme.colorScheme.error);TextButton(onClick={state.revision++}){Text("Reintentar historial")}}
    state.data.rows().forEach { sale -> StaffPanel {
        Text(sale.field("planName").ifBlank{"Membresía registrada"},fontWeight=FontWeight.Bold)
        Text("S/ ${sale.field("amountPen").ifBlank{sale.field("paidAmountPen")}} · ${sale.field("paymentMethod")}")
        Text("${sale.field("startDate")} — ${sale.field("lastIncludedDate")}")
    } }
    if(state.data.rows().isEmpty()) StaffEmpty(state,"Aún no hay ventas de membresía registradas.")
}

@Composable
private fun StaffMembershipSale(api:StaffApi,clientId:String,onBack:()->Unit) {
    val state=staffState(clientId){api.get("plans?status=ACTIVO")}
    val scope=rememberCoroutineScope()
    var plan by remember { mutableStateOf("") }
    var operation by remember { mutableStateOf("ENROLL") }
    var method by remember { mutableStateOf("EFECTIVO") }
    var reference by remember { mutableStateOf("") }
    var methods by remember { mutableStateOf(listOf("EFECTIVO")) }
    var quote by remember { mutableStateOf<JsonElement?>(null) }
    var confirmation by remember { mutableStateOf(false) }
    LaunchedEffect(Unit){try{methods=api.get("memberships/payment-methods").rows().mapNotNull{(it as? JsonPrimitive)?.content}}catch(e:Exception){state.error=staffError(e)}}
    StaffPage("Membresía y cobro","La vigencia y el importe los calcula el gimnasio",state) {
        TextButton(onClick=onBack,enabled=!state.busy){Text("Volver a la ficha")}
        StaffChoice("Plan",state.data.rows().map{it.field("id") to (it.field("name")+" · S/ "+it.field("pricePen"))},plan,{plan=it;quote=null})
        StaffChoice("Operación",listOf("ENROLL" to "Nueva membresía","RENEW" to "Renovación"),operation,{operation=it;quote=null})
        Button(enabled=plan.isNotBlank() && !state.busy,onClick={staffMutation(state,scope,"Cotización actualizada") {quote=api.post("memberships/quote",payload("clientId" to clientId,"planId" to plan,"operation" to operation))}}) {Text("Consultar importe y vigencia")}
        quote?.let { q -> StaffPanel {
            Text(q.field("planName"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Text("Importe a cobrar: S/ ${q.field("pricePen")}")
            Text("Desde ${q.field("startDate")} hasta ${q.field("lastIncludedDate")}")
            Text(q.field("benefits"),style=MaterialTheme.typography.bodySmall)
            StaffChoice("Medio de pago",methods.map{it to it},method,{method=it})
            StaffField("Referencia (opcional)",reference,{reference=it},max=100)
            Button(onClick={confirmation=true},enabled=!state.busy){Text("Confirmar cobro presencial")}
        } }
    }
    if(confirmation && quote!=null) AlertDialog(onDismissRequest={if(!state.busy)confirmation=false},title={Text("Registrar cobro")},
        text={Text("Confirma que recibiste S/ ${quote!!.field("pricePen")} por ${quote!!.field("planName")}. Esta acción registra la venta y su vigencia.")},
        confirmButton={TextButton(enabled=!state.busy,onClick={staffMutation(state,scope,"Cobro registrado correctamente") {
            val q=quote!!
            api.post("memberships/sales",buildJsonObject{put("clientId",clientId);put("planId",plan);put("operation",operation);put("quoteFingerprint",q.field("fingerprint"));put("amountPen",q.field("pricePen"));put("paymentMethod",method);put("reference",reference)})
            confirmation=false;quote=null;onBack()
        }}){Text("Registrar venta")}},dismissButton={TextButton(onClick={confirmation=false},enabled=!state.busy){Text("Cancelar")}})
}
