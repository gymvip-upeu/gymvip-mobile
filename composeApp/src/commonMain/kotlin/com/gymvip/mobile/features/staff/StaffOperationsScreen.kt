package com.gymvip.mobile.features.staff

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.AccountCapabilities
import kotlinx.coroutines.delay
import kotlinx.serialization.json.*
import io.ktor.http.encodeURLParameter

@Composable
fun StaffOperationsScreen(api:StaffApi,capabilities:AccountCapabilities,initialSection:String?=null,onInitialSectionConsumed:()->Unit={}) {
    val options=buildList {
        if(capabilities.permits("attendance.manage"))add("Asistencia")
        if(capabilities.permits("orders.dispatch"))add("Pedidos")
        if(capabilities.permits("memberships.create"))add("Solicitudes")
        if(capabilities.permits("incidents.read"))add("Incidencias")
        if(capabilities.permits("communications.drafts"))add("Avisos")
        if(capabilities.permits("facilities.update_status"))add("Áreas")
    }
    var section by remember { mutableStateOf(initialSection?.takeIf{it in options} ?: options.firstOrNull().orEmpty()) }
    LaunchedEffect(initialSection) {
        if(initialSection!=null) {
            section=initialSection.takeIf{it in options} ?: options.firstOrNull().orEmpty()
            onInitialSectionConsumed()
        }
    }
    if(options.isEmpty()) {
        val state=remember { StaffState(canReload=false).apply{loading=false} }
        StaffPage("Operación no disponible","Tu cuenta todavía no tiene permisos para estas tareas",state) {
            Text("Solicita al responsable de sede que revise los permisos asignados a tu usuario.",color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal=16.dp)) { StaffSections(options,section,{section=it}) }
        key(section) { when(section) {
            "Asistencia" -> StaffAttendance(api)
            "Pedidos" -> StaffOrders(api,capabilities)
            "Solicitudes" -> StaffPlanRequests(api)
            "Incidencias" -> StaffIncidents(api)
            "Avisos" -> StaffAnnouncements(api,capabilities)
            "Áreas" -> StaffFacilities(api)
        } }
    }
}

@Composable
private fun StaffAttendance(api:StaffApi) {
    val state=staffState(Unit){api.get("attendance/terminals")}
    val scope=rememberCoroutineScope()
    var terminal by remember { mutableStateOf("") }
    var qr by remember { mutableStateOf<JsonElement?>(null) }
    var feed by remember { mutableStateOf<List<JsonElement>>(emptyList()) }
    LaunchedEffect(state.revision) {
        try { feed=api.get("attendance/feed?limit=15").rows() }
        catch(e:Exception) {state.error=staffError(e)}
    }
    LaunchedEffect(terminal,state.revision) {
        qr=null
        while(terminal.isNotBlank()) {
            try {qr=api.get("attendance/terminals/$terminal/challenge-qr");feed=api.get("attendance/feed?limit=15").rows()}
            catch(e:Exception){state.error=staffError(e);qr=null;break}
            delay(((qr?.number("refreshIntervalSeconds")?:20).coerceIn(5,60))*1000L)
        }
    }
    StaffPage("Control de acceso","El socio escanea el QR desde su aplicación",state) {
        state.data.rows().forEach { t -> StaffPanel {
            Text(t.field("name"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Text("Estado: ${t.field("status")}")
            if(terminal==t.field("id")) {
                qr?.let { data ->
                    val rows=(data as? JsonObject)?.get("matrix")?.rows()?.map{(it as JsonPrimitive).content}.orEmpty()
                    if(rows.isNotEmpty()) Canvas(Modifier.fillMaxWidth().height(250.dp)) {
                        val side=minOf(size.width,size.height); val cell=side/rows.size;val left=(size.width-side)/2
                        drawRect(Color.White,Offset(left,0f),Size(side,side))
                        rows.forEachIndexed { y,row -> row.forEachIndexed{x,v -> if(v=='1')drawRect(Color.Black,Offset(left+x*cell,y*cell),Size(cell+0.1f,cell+0.1f))} }
                    }
                    Text("El código se renueva automáticamente.",style=MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick={terminal="";qr=null}){Text("Ocultar QR")}
            } else Button(enabled=!state.busy,onClick={staffMutation(state,scope,"Terminal activada") {api.post("attendance/terminals/${t.field("id")}/activate");terminal=t.field("id")}}){Text("Activar y mostrar QR")}
        } }
        if(state.data.rows().isEmpty())StaffEmpty(state,"No hay terminales de recepción registradas para esta sede.")
        Text("Últimos accesos",style=MaterialTheme.typography.titleMedium)
        feed.forEach { item -> StaffPanel {
            Text(item.field("memberName").ifBlank{item.field("member_name")}.ifBlank{item.field("name")}.ifBlank{"Acceso registrado"},fontWeight=FontWeight.Bold)
            Text(item.field("status"));Text(item.field("checkedAtUtc").ifBlank{item.field("checked_at_utc")},style=MaterialTheme.typography.bodySmall)
        } }
    }
}

@Composable
private fun StaffPlanRequests(api:StaffApi) {
    val state=staffState(Unit){api.get("membership-plan-requests")}
    val scope=rememberCoroutineScope()
    var selected by remember { mutableStateOf<JsonElement?>(null) }
    var result by remember { mutableStateOf("ATENDIDA") }
    var note by remember { mutableStateOf("") }
    StaffPage("Solicitudes de planes","Atiende la consulta y registra el resultado",state) {
        state.data.rows().forEach { request -> StaffPanel {
            Text(request.field("firstName")+" "+request.field("lastName"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Text(request.field("planName")+" · S/ "+request.field("pricePen"))
            Text(request.field("status"),color=MaterialTheme.colorScheme.primary)
            Text(request.field("memberCode"),style=MaterialTheme.typography.bodySmall)
            if(request.field("status")=="PENDIENTE") OutlinedButton(onClick={selected=request;note="";result="ATENDIDA"}) {Text("Registrar atención")}
            else request.field("reviewNote").takeIf{it.isNotBlank()}?.let{Text(it)}
        } }
        if(state.data.rows().isEmpty()) StaffEmpty(state,"No hay solicitudes de planes en tu sede.")
        Text("Atender una solicitud no cobra ni activa una membresía. Registra la venta desde la ficha del socio cuando corresponda.",style=MaterialTheme.typography.bodySmall)
    }
    if(selected!=null) AlertDialog(onDismissRequest={if(!state.busy)selected=null},title={Text("Atención de solicitud")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        StaffChoice("Resultado",listOf("ATENDIDA" to "Atendida","RECHAZADA" to "Rechazada"),result,{result=it})
        StaffField("Detalle de la atención",note,{note=it},max=500)
        state.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    }},confirmButton={TextButton(enabled=note.isNotBlank() && !state.busy,onClick={staffMutation(state,scope,"Resultado registrado") {api.patch("membership-plan-requests/${selected!!.field("id")}",payload("status" to result,"note" to note));selected=null}}){Text("Guardar resultado")}},dismissButton={TextButton(enabled=!state.busy,onClick={selected=null}){Text("Cancelar")}})
}

@Composable
private fun StaffOrders(api:StaffApi,capabilities:AccountCapabilities) {
    val state=staffState(Unit){api.get("admin/orders")}
    val scope=rememberCoroutineScope()
    var selected by remember { mutableStateOf<JsonElement?>(null) }
    var action by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val pickup=remember { PickupTicketSelection() }
    StaffPage("Pedidos de suplementos","Verificación, preparación y entrega en sede",state) {
        StaffPanel {
            Text("Entrega con ticket",style=MaterialTheme.typography.titleMedium)
            StaffField("Código del ticket de retiro",pickup.code,pickup::editCode,max=300)
            OutlinedButton(enabled=pickup.code.isNotBlank() && !state.busy,onClick={
                val code=pickup.code.trim()
                staffMutation(state,scope,"Ticket consultado") {pickup.acceptTicket(code,api.get("admin/orders/pickup/${code.encodeURLParameter()}"))}
            }){Text("Verificar ticket")}
            pickup.ticket?.let { t ->
                Text(t.field("clientName"),fontWeight=FontWeight.Bold);Text(t.field("orderNumber"));Text(t.field("fulfillmentStatus"))
                if(t.field("isConsumed")!="true" && t.field("fulfillmentStatus")=="LISTO")Button(onClick={selected=t;action="deliver";note=""},enabled=!state.busy){Text("Confirmar entrega al titular")}
            }
        }
        state.data.rows().forEach { order -> StaffPanel {
            Text(order.field("orderNumber"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Text(order.field("clientName"));Text("S/ ${order.field("totalPen")} · ${order.field("paymentMethod")}")
            Text("${order.field("paymentStatus")} · ${order.field("fulfillmentStatus")}",color=MaterialTheme.colorScheme.primary)
            (order as? JsonObject)?.get("items")?.rows()?.forEach{Text("${it.field("quantity")} × ${it.field("productName")}",style=MaterialTheme.typography.bodySmall)}
            if(order.field("paymentStatus") in listOf("PENDIENTE","EVIDENCIA_SUBIDA") && order.field("orderStatus") !in listOf("EXPIRADO","CANCELADO") && order.field("paymentMethod") != "TARJETA_PASARELA") {
                if(capabilities.canManageBranch || order.field("paymentMethod")=="EFECTIVO_MOSTRADOR") OutlinedButton(enabled=!state.busy,onClick={selected=order;action="approve-payment";amount=order.field("totalPen");note=""}){Text("Verificar pago recibido")}
                if(capabilities.canManageBranch)TextButton(onClick={selected=order;action="reject-payment";note=""},enabled=!state.busy){Text("Rechazar comprobante")}
            }
            if(order.field("paymentStatus")=="VERIFICADO" && order.field("fulfillmentStatus") !in listOf("LISTO","ENTREGADO")) Button(enabled=!state.busy,onClick={selected=order;action="ready-for-pickup";note=""}){Text("Marcar listo para recoger")}
        } }
        if(state.data.rows().isEmpty())StaffEmpty(state,"No hay pedidos registrados en tu sede.")
    }
    if(selected!=null) AlertDialog(onDismissRequest={if(!state.busy)selected=null},title={Text(when(action){"approve-payment"->"Verificar pago";"reject-payment"->"Rechazar comprobante";"deliver"->"Entregar pedido";else->"Pedido listo"})},
        text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(selected!!.field("orderNumber")+" · "+selected!!.field("clientName"))
            if(action=="approve-payment") StaffField("Monto recibido (S/)",amount,{amount=it.filter{ch->ch.isDigit()||ch=='.'||ch==','}},max=12)
            if(action!="ready-for-pickup") StaffField("Observación o motivo",note,{note=it},max=500)
            if(action=="deliver")Text("Verifica la identidad del titular y los productos antes de confirmar.")
            state.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
        }},confirmButton={TextButton(enabled=!state.busy && (action!="reject-payment" || note.isNotBlank()),onClick={
            if(action=="approve-payment" && (amount.replace(',','.').toDoubleOrNull()?:0.0)<=0){state.error="Ingresa un importe válido.";return@TextButton}
            staffMutation(state,scope,"Pedido actualizado"){
                val path=if(action=="deliver")"admin/orders/pickup/${selected!!.field("pickupToken").encodeURLParameter()}/deliver" else "admin/orders/${selected!!.field("id")}/$action"
                val body=when(action){"approve-payment"->payload("verifiedAmountPen" to amount.replace(',','.'),"notes" to note);"reject-payment"->payload("reason" to note);"deliver"->payload("verificationNotes" to note);else->JsonObject(emptyMap())}
                api.post(path,body);selected=null;pickup.editCode("")
            }
        }){Text("Confirmar")}},dismissButton={TextButton(enabled=!state.busy,onClick={selected=null}){Text("Cancelar")}})
}

@Composable
private fun StaffIncidents(api:StaffApi) {
    val state=staffState(Unit){api.get("incidents")};val scope=rememberCoroutineScope()
    var title by remember {mutableStateOf("")};var description by remember {mutableStateOf("")}
    var selected by remember {mutableStateOf<String?>(null)};var reason by remember {mutableStateOf("")}
    StaffPage("Incidencias","Registra y da seguimiento a la operación de tu sede",state){
        StaffPanel {
            StaffField("Asunto",title,{title=it},max=160);StaffField("Descripción",description,{description=it},max=2000)
            Button(enabled=title.isNotBlank() && description.isNotBlank() && !state.busy,onClick={staffMutation(state,scope,"Incidencia registrada"){api.post("incidents",payload("title" to title,"description" to description));title="";description=""}}){Text("Registrar incidencia")}
        }
        state.data.rows().forEach { item -> StaffPanel {
            Text(item.field("title"),fontWeight=FontWeight.Bold);Text(item.field("description"));Text(item.field("status"),color=MaterialTheme.colorScheme.primary)
            if(item.field("status")=="ABIERTA")TextButton(onClick={selected=item.field("id");reason=""}){Text("Cerrar con motivo")}
            else Text(item.field("closeReason"))
        } }
        if(state.data.rows().isEmpty())StaffEmpty(state,"No hay incidencias registradas.")
    }
    if(selected!=null) AlertDialog(onDismissRequest={if(!state.busy)selected=null},title={Text("Cerrar incidencia")},text={Column{StaffField("Motivo de cierre",reason,{reason=it},max=1000);state.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}}},confirmButton={TextButton(enabled=reason.isNotBlank() && !state.busy,onClick={staffMutation(state,scope,"Incidencia cerrada"){api.patch("incidents/$selected/close",payload("reason" to reason));selected=null}}){Text("Confirmar cierre")}},dismissButton={TextButton(onClick={selected=null},enabled=!state.busy){Text("Cancelar")}})
}

@Composable
private fun StaffAnnouncements(api:StaffApi,capabilities:AccountCapabilities) {
    val state=staffState(Unit){api.get("announcements/drafts")};val scope=rememberCoroutineScope()
    var title by remember {mutableStateOf("")};var message by remember {mutableStateOf("")};var publish by remember {mutableStateOf(false)}
    StaffPage("Comunicados de sede","Prepara información clara para los socios",state){
        StaffPanel {
            StaffField("Título",title,{title=it},max=200)
            OutlinedTextField(message,{message=it.take(2000)},label={Text("Mensaje")},modifier=Modifier.fillMaxWidth(),minLines=3,maxLines=6)
            Button(enabled=title.isNotBlank() && message.isNotBlank() && !state.busy,onClick={staffMutation(state,scope,"Borrador guardado para revisión") {api.post("announcements/drafts",payload("title" to title,"message" to message));title="";message=""}}){Text("Guardar borrador")}
            if(capabilities.permits("communications.configure"))OutlinedButton(enabled=title.isNotBlank() && message.isNotBlank() && !state.busy,onClick={publish=true}){Text("Publicar comunicado de sede")}
        }
        Text("Borradores pendientes",style=MaterialTheme.typography.titleMedium)
        state.data.rows().forEach { item -> StaffPanel {Text(item.field("title"),fontWeight=FontWeight.Bold);Text(item.field("message"))} }
        if(state.data.rows().isEmpty())StaffEmpty(state,"No hay borradores pendientes.")
    }
    if(publish)AlertDialog(onDismissRequest={if(!state.busy)publish=false},title={Text("Publicar comunicado")},text={Column{Text("El mensaje aparecerá en los avisos de los socios de tu sede.");state.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}}},confirmButton={TextButton(enabled=!state.busy,onClick={staffMutation(state,scope,"Comunicado publicado") {api.post("announcements",buildJsonObject{put("title",title);put("message",message);put("category","COMUNICADO");put("targetAudience","TODOS");put("sendPush",false)});publish=false;title="";message=""}}){Text("Publicar")}},dismissButton={TextButton(onClick={publish=false},enabled=!state.busy){Text("Cancelar")}})
}

@Composable
private fun StaffFacilities(api:StaffApi) {
    val state=staffState(Unit){api.get("facilities")};val scope=rememberCoroutineScope()
    var selected by remember {mutableStateOf<JsonElement?>(null)};var status by remember {mutableStateOf("DISPONIBLE")};var reason by remember {mutableStateOf("")}
    StaffPage("Estado de áreas","Actualiza su disponibilidad operativa",state){
        state.data.rows().forEach { item -> StaffPanel {
            Text(item.field("name"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold);Text(item.field("status"));Text(item.field("schedule"))
            OutlinedButton(onClick={selected=item;status=item.field("status");reason=""}){Text("Cambiar disponibilidad")}
        } }
        if(state.data.rows().isEmpty())StaffEmpty(state,"No hay áreas registradas para esta sede.")
    }
    if(selected!=null) AlertDialog(onDismissRequest={if(!state.busy)selected=null},title={Text(selected!!.field("name"))},text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        StaffChoice("Disponibilidad",listOf("DISPONIBLE" to "Disponible","MANTENIMIENTO" to "Mantenimiento","FUERA_DE_SERVICIO" to "Fuera de servicio"),status,{status=it})
        StaffField("Motivo del cambio",reason,{reason=it},max=500);state.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    }},confirmButton={TextButton(enabled=reason.isNotBlank() && !state.busy,onClick={staffMutation(state,scope,"Disponibilidad actualizada"){api.patch("facilities/${selected!!.field("id")}/status",buildJsonObject{put("status",status);put("reason",reason);put("notifyMembers",false)});selected=null}}){Text("Guardar cambio")}},dismissButton={TextButton(onClick={selected=null},enabled=!state.busy){Text("Cancelar")}})
}
