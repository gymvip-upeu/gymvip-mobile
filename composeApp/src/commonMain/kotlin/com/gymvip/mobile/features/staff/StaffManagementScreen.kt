package com.gymvip.mobile.features.staff

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.AccountCapabilities
import com.gymvip.mobile.domain.model.accountRoleLabel
import com.gymvip.mobile.domain.model.isValidPersonName
import com.gymvip.mobile.domain.model.isValidContactPhone
import com.gymvip.mobile.domain.model.sanitizePersonName
import com.gymvip.mobile.domain.model.sanitizeContactPhone
import kotlinx.serialization.json.*
import kotlinx.datetime.*
import kotlin.random.Random

@Composable
fun StaffManagementScreen(api:StaffApi,capabilities:AccountCapabilities,branchId:String) {
    val options=buildList {if(capabilities.permits("employees.read"))add("Personal");if(capabilities.permits("supplements.stock.read"))add("Inventario");if(capabilities.permits("reports.read"))add("Reportes")}
    var section by remember{mutableStateOf(options.firstOrNull().orEmpty())}
    if(options.isEmpty()) {
        val state=remember { StaffState(canReload=false).apply{loading=false} }
        StaffPage("Gestión no disponible","Tu cuenta todavía no tiene permisos de administración de sede",state) {
            Text("Solicita al administrador que revise los permisos asignados a tu usuario.",color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal=16.dp)){StaffSections(options,section,{section=it})}
        key(section){when(section){"Personal"->StaffTeam(api,capabilities);"Inventario"->StaffInventory(api,capabilities,branchId);"Reportes"->StaffReports(api,capabilities)}}
    }
}
@Composable
private fun StaffTeam(api:StaffApi,capabilities:AccountCapabilities) {
    val state=staffState(Unit){api.get("accounts")};val scope=rememberCoroutineScope()
    var roles by remember{mutableStateOf<List<JsonElement>>(emptyList())}
    var selected by remember{mutableStateOf<JsonElement?>(null)};var form by remember{mutableStateOf(false)}
    var teamQuery by remember{mutableStateOf("")};var selectedRole by remember{mutableStateOf("Todos")}
    var first by remember{mutableStateOf("")};var last by remember{mutableStateOf("")};var email by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")}
    var password by remember{mutableStateOf("")};var role by remember{mutableStateOf("RECEPCION")}
    LaunchedEffect(Unit){try{roles=api.get("rbac/assignable-roles").rows()}catch(e:Exception){state.error=staffError(e)}}
    StaffPage("Equipo de sede","Personal asignado y funciones autorizadas",state){
        StaffField("Buscar por nombre, correo o función",teamQuery,{teamQuery=it})
        val roleLabels=listOf("Todos")+roles.map{it.field("displayName")}.filter{it.isNotBlank()}.distinct()
        if(roleLabels.size>1)StaffSections(roleLabels,selectedRole,{selectedRole=it})
        if(capabilities.permits("employees.create"))Button(onClick={selected=null;first="";last="";email="";phone="";password="";role=roles.firstOrNull()?.field("code")?:"RECEPCION";form=true}){Text("Registrar colaborador")}
        val visibleTeam=state.data.rows().filter { member ->
            val memberRoles=(member as? JsonObject)?.get("roles")?.rows()?.map{(it as JsonPrimitive).content}.orEmpty()
            val roleFilter=roles.firstOrNull{it.field("displayName")==selectedRole}?.field("code")
            val roleNames=roles.filter{it.field("code") in memberRoles}.joinToString(" "){it.field("displayName")}
            val searchable=listOf(member.field("firstName"),member.field("lastName"),member.field("email"),roleNames).joinToString(" ")
            (teamQuery.isBlank() || searchable.contains(teamQuery.trim(),ignoreCase=true)) && (selectedRole=="Todos" || roleFilter in memberRoles)
        }
        if(!state.loading)Text("${visibleTeam.size} ${if(visibleTeam.size==1) "colaborador" else "colaboradores"}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        visibleTeam.forEach { member ->
            val memberRoles=(member as? JsonObject)?.get("roles")?.rows()?.map{(it as JsonPrimitive).content}.orEmpty()
            StaffPanel {
                Text((member.field("firstName")+" "+member.field("lastName")).trim().ifBlank{member.field("email")},style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                Text(memberRoles.accountRoleLabel(),color=MaterialTheme.colorScheme.primary);Text(member.field("email"));Text(member.field("status"))
                if(memberRoles.all{code->roles.any{it.field("code")==code}} && capabilities.permits("employees.assign_role"))OutlinedButton(onClick={selected=member;first=member.field("firstName");last=member.field("lastName");email=member.field("email");phone=member.field("phone");role=memberRoles.firstOrNull().orEmpty();form=true}){Text("Editar colaborador")}
            }
        }
        if(visibleTeam.isEmpty())StaffEmpty(state,if(teamQuery.isNotBlank() || selectedRole!="Todos")"No hay colaboradores que coincidan con esos filtros." else "No hay colaboradores asignados.")
    }
    if(form) AlertDialog(onDismissRequest={if(!state.busy)form=false},title={Text(if(selected==null)"Nuevo colaborador" else "Editar colaborador")},text={
        Column(Modifier.heightIn(max=440.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            state.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
            Column(Modifier.weight(1f,fill=false).verticalScroll(androidx.compose.foundation.rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            StaffField("Nombres",first,{first=sanitizePersonName(it)},max=100);StaffField("Apellidos",last,{last=sanitizePersonName(it)},max=100)
            StaffField("Correo",email,{email=it});StaffField("Celular (opcional)",phone,{phone=sanitizeContactPhone(it)},max=20)
            StaffChoice("Función",roles.map{it.field("code") to it.field("displayName")},role,{role=it})
            if(selected==null)OutlinedTextField(password,{password=it.take(72)},label={Text("Contraseña inicial (mínimo 12 caracteres)")},visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            Text("La cuenta se asigna a tu sede. Solo aparecen funciones que puedes delegar.",style=MaterialTheme.typography.bodySmall)
            }
        }
    },confirmButton={TextButton(enabled=!state.busy,onClick={
        if(!isValidPersonName(first)||!isValidPersonName(last)||!isValidContactPhone(phone)||roles.none{it.field("code")==role}||!email.matches(Regex("[^@ ]+@[^@ ]+[.][^@ ]+"))||selected==null && (password.length<12 || !password.any(Char::isUpperCase)|| !password.any(Char::isLowerCase)|| !password.any(Char::isDigit))) {state.error="Revisa nombres, celular, función, correo y contraseña (12 caracteres, mayúsculas, minúsculas y números).";return@TextButton}
        staffMutation(state,scope,"Cuenta de personal guardada"){
            if(selected==null)api.post("accounts",payload("firstName" to first.trim(),"lastName" to last.trim(),"email" to email.trim(),"phone" to phone,"role" to role,"password" to password))
            else {
                api.patch("accounts/${selected!!.field("id")}",payload("firstName" to first.trim(),"lastName" to last.trim(),"email" to email.trim(),"phone" to phone))
                val oldRoles=(selected as JsonObject)["roles"]!!.rows().map{(it as JsonPrimitive).content}
                if(role !in oldRoles)api.patch("accounts/${selected!!.field("id")}/role",payload("role" to role))
            }
            form=false;password=""
        }
    }){Text("Guardar cuenta")}},dismissButton={TextButton(onClick={form=false;password=""},enabled=!state.busy){Text("Cancelar")}})
}

@Composable
private fun StaffInventory(api:StaffApi,capabilities:AccountCapabilities,branchId:String) {
    val state=staffState(Unit){api.get("supplements/stock")};val scope=rememberCoroutineScope()
    var selected by remember{mutableStateOf<JsonElement?>(null)};var movement by remember{mutableStateOf("ENTRADA")}
    var quantity by remember{mutableStateOf("")};var reason by remember{mutableStateOf("")};var requestId by remember{mutableStateOf("")}
    var stockFilter by remember{mutableStateOf("Todos")}
    val products=state.data.rows()
    val outOfStock=products.count{it.field("isOutOfStock")=="true"}
    val lowStock=products.count{it.field("isLowStock")=="true" && it.field("isOutOfStock")!="true"}
    val visibleProducts=when(stockFilter){
        "Por reponer"->products.filter{it.field("isLowStock")=="true" && it.field("isOutOfStock")!="true"}
        "Agotados"->products.filter{it.field("isOutOfStock")=="true"}
        else->products
    }
    StaffPage("Inventario","Existencias y movimientos de tu sede",state){
        if(!state.loading && state.error==null) StaffPanel {
            Text("Estado del inventario",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Column { Text("${products.size}",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);Text("Productos",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                Column(horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally) { Text("$lowStock",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,color=if(lowStock>0)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary);Text("Por reponer",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                Column(horizontalAlignment=Alignment.End) { Text("$outOfStock",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,color=if(outOfStock>0)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary);Text("Agotados",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if(!state.loading && state.error==null)StaffSections(listOf("Todos","Por reponer","Agotados"),stockFilter,{stockFilter=it})
        visibleProducts.forEach { item -> StaffPanel {
            Text(item.field("name"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Text(item.field("brand")+" · "+item.field("presentation"),style=MaterialTheme.typography.bodySmall)
            Text("Stock: ${item.field("currentStock")} unidades · Mínimo: ${item.field("minStock")}",color=MaterialTheme.colorScheme.primary)
            if(item.field("isOutOfStock")=="true")Text("Sin existencias",color=MaterialTheme.colorScheme.error)
            else if(item.field("isLowStock")=="true")Text("Reposición necesaria",color=MaterialTheme.colorScheme.error)
            if(capabilities.permits("supplements.stock.adjust"))OutlinedButton(onClick={selected=item;quantity="";reason="";movement="ENTRADA";requestId=randomRequestId()}){Text("Registrar movimiento")}
        } }
        if(visibleProducts.isEmpty())StaffEmpty(state,when(stockFilter){"Por reponer"->"No hay productos que requieran reposición.";"Agotados"->"No hay productos agotados.";else->"No hay suplementos atribuidos a esta sede."})
    }
    if(selected!=null)AlertDialog(onDismissRequest={if(!state.busy)selected=null},title={Text("Movimiento de stock")},text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text(selected!!.field("name"));StaffChoice("Tipo",listOf("ENTRADA" to "Entrada","SALIDA" to "Salida"),movement,{movement=it})
        StaffField("Cantidad de unidades",quantity,{quantity=it},numeric=true,max=6);StaffField("Motivo",reason,{reason=it},max=400)
        state.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    }},confirmButton={TextButton(enabled=!state.busy && reason.isNotBlank() && (quantity.toIntOrNull()?:0) in 1..100000,onClick={staffMutation(state,scope,"Stock actualizado"){
        val product=selected!!.field("supplementId")
        if(movement=="ENTRADA")api.post("supplements/$product/stock/entries",buildJsonObject{put("branchId",branchId);put("requestId",requestId);put("quantity",quantity.toInt());put("reason",reason)})
        else api.post("supplements/$product/stock/movement",buildJsonObject{put("movementType",movement);put("quantity",quantity.toInt());put("reason",reason)})
        selected=null
    }}){Text("Confirmar movimiento")}},dismissButton={TextButton(onClick={selected=null},enabled=!state.busy){Text("Cancelar")}})
}
private fun randomRequestId():String {
    val bytes=Random.nextBytes(16);bytes[6]=((bytes[6].toInt() and 15) or 64).toByte();bytes[8]=((bytes[8].toInt() and 63) or 128).toByte()
    val hex=bytes.joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
    return listOf(hex.substring(0,8),hex.substring(8,12),hex.substring(12,16),hex.substring(16,20),hex.substring(20)).joinToString("-")
}

@Composable
private fun StaffReports(api:StaffApi,capabilities:AccountCapabilities) {
    val today=remember{Clock.System.now().toLocalDateTime(TimeZone.of("America/Lima")).date}
    var from by remember{mutableStateOf(LocalDate(today.year,today.monthNumber,1).toString())};var to by remember{mutableStateOf(today.toString())}
    var range by remember{mutableStateOf(from to to)}
    val state=staffState(range){api.get("reports?from=${range.first}&to=${range.second}")};val scope=rememberCoroutineScope()
    val saveReport=rememberReportSaver()
    val labels=mapOf("memberRegistrations" to "Altas de socios","attendance" to "Asistencias","plansAssigned" to "Planes asignados","expirations" to "Vigencias por vencer","membershipPaymentsPen" to "Cobros de membresía (S/)","supplementOrders" to "Pedidos","supplementUnits" to "Unidades vendidas","lowStock" to "Productos con stock bajo","promotions" to "Promociones","announcements" to "Avisos publicados")
    StaffPage("Reportes de sede","Consulta el período que necesitas supervisar",state){
        StaffField("Desde (AAAA-MM-DD)",from,{from=it},date=true,max=10);StaffField("Hasta (AAAA-MM-DD)",to,{to=it},date=true,max=10)
        Button(onClick={if(runCatching{val a=LocalDate.parse(from);val b=LocalDate.parse(to);require(a<=b)}.isFailure){state.error="Revisa el rango de fechas."}else{range=from to to;state.revision++}}){Text("Consultar período")}
        val metrics=(state.data as? JsonObject)?.get("metrics") as? JsonObject
        if(metrics!=null) StaffPanel {metrics.forEach{(field,value)->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(labels[field]?:field,Modifier.weight(1f));Text((value as JsonPrimitive).content,fontWeight=FontWeight.Bold)}}}
        if(capabilities.permits("reports.export") && metrics!=null)Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            listOf("pdf","xlsx").forEach { format -> OutlinedButton(enabled=!state.busy,onClick={staffMutation(state,scope,"Reporte guardado") {state.success=saveReport(api.reportFile(range.first,range.second,format),"GYMVIP-reporte-${range.first}-${range.second}.$format")}}){Text("Descargar ${format.uppercase()}")} }
        }
    }
}
