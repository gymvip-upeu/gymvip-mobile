package com.gymvip.mobile.features.staff

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymvip.mobile.domain.model.AccountCapabilities
import com.gymvip.mobile.domain.model.accountRoleLabel
import com.gymvip.mobile.presentation.navigation.MainTab
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

internal class StaffState(val canReload: Boolean = true) {
    var data by mutableStateOf<JsonElement>(JsonNull)
    var loading by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var success by mutableStateOf<String?>(null)
    var revision by mutableIntStateOf(0)
}
@Composable
internal fun staffState(key: Any?, load: suspend () -> JsonElement): StaffState {
    val state=remember { StaffState() }
    LaunchedEffect(key,state.revision) {
        state.loading=true; state.error=null
        try { state.data=load() } catch(e: Exception) { state.error=staffError(e) }
        finally { state.loading=false }
    }
    return state
}
@Composable
internal fun StaffPage(title: String, subtitle: String, state: StaffState, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                Text(subtitle,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(state.canReload)IconButton(onClick={state.revision++},enabled=!state.loading && !state.busy) { Icon(Icons.Outlined.Refresh,"Actualizar") }
        }
        state.success?.let { Surface(color=MaterialTheme.colorScheme.secondaryContainer,shape=MaterialTheme.shapes.medium) { Text(it,Modifier.fillMaxWidth().padding(14.dp)) } }
        state.error?.let { Text(it,color=MaterialTheme.colorScheme.error); if(state.canReload)TextButton(onClick={state.revision++}) { Text("Reintentar") } }
        if(state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        content()
        Spacer(Modifier.height(16.dp))
    }
}
@Composable
internal fun StaffPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}
@Composable
internal fun StaffField(label: String,value: String,onChange: (String)->Unit,numeric: Boolean=false,max: Int=150) {
    OutlinedTextField(value,{onChange((if(numeric) it.filter(Char::isDigit) else it).take(max))},
        label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true,
        keyboardOptions=KeyboardOptions(keyboardType=if(numeric) KeyboardType.Number else if(label.contains("correo",ignoreCase=true)) KeyboardType.Email else KeyboardType.Text,autoCorrectEnabled=false))
}
@Composable
internal fun StaffChoice(label: String, options: List<Pair<String,String>>,value: String,onChange:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()) {
            Text("$label: ${options.firstOrNull { it.first==value }?.second ?: "Seleccionar"}",Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore,null)
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}) { options.forEach { (id,name) -> DropdownMenuItem(text={Text(name)},onClick={onChange(id);open=false}) } }
    }
}
@Composable
internal fun StaffSections(options: List<String>, selected: String,onSelect:(String)->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        options.forEach { label -> FilterChip(selected==label,{onSelect(label)},label={Text(label)}) }
    }
}
@Composable
internal fun StaffEmpty(state: StaffState, text: String) {
    if(!state.loading && state.error==null) Text(text,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(vertical=20.dp))
}
internal fun staffMutation(state: StaffState, scope: kotlinx.coroutines.CoroutineScope, message: String, action: suspend () -> Unit) {
    if(state.busy) return
    state.busy=true;state.error=null;state.success=null
    scope.launch {
        try { action(); state.success=state.success ?: message;state.revision++ }
        catch(e:Exception){state.error=staffError(e)} finally {state.busy=false}
    }
}
@Composable
fun StaffHomeScreen(api: StaffApi, capabilities: AccountCapabilities, roles: List<String>, onSelect:(MainTab)->Unit) {
    val state=staffState(Unit){api.get("dashboard/metrics")}
    StaffPage(if(roles.contains("GERENTE_SEDE")) "Tu sede, al día" else "Tu espacio de trabajo",roles.accountRoleLabel()+" · Operación de tu sede asignada",state) {
        Text("Resumen de hoy",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        StaffPanel {
            listOf("Socios registrados" to "totalClients","Accesos de hoy" to "todayAttendance","Pedidos pendientes" to "pendingOrders","Alertas de vigencia" to "totalAlerts").forEach { (label,field) ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(label); Text(if(state.loading) "—" else state.data.field(field).ifBlank{"0"},fontWeight=FontWeight.Bold) }
            }
        }
        Text("Atender ahora",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        Button(onClick={onSelect(MainTab.STAFF_MEMBERS)},modifier=Modifier.fillMaxWidth()) { Icon(Icons.Outlined.PersonSearch,null);Spacer(Modifier.width(8.dp));Text("Buscar o registrar un socio") }
        OutlinedButton(onClick={onSelect(MainTab.STAFF_OPERATIONS)},modifier=Modifier.fillMaxWidth()) { Text("Asistencia, pedidos y solicitudes") }
        if(capabilities.canManageBranch) OutlinedButton(onClick={onSelect(MainTab.STAFF_MANAGEMENT)},modifier=Modifier.fillMaxWidth()) { Text("Personal, inventario y reportes") }
        if(capabilities.permits("reports.read")) {
            val finance=(state.data as? JsonObject)?.get("financialSummary")
            StaffPanel {
                Text("Cobros de la sede",style=MaterialTheme.typography.titleMedium)
                Text("Hoy: S/ ${finance?.field("todayRevenuePen").orEmpty().ifBlank{"0.00"}}")
                Text("Este mes: S/ ${finance?.field("monthlyRevenuePen").orEmpty().ifBlank{"0.00"}}")
            }
        }
        Text("Cada operación queda sujeta a tus permisos y a la sede asignada a tu cuenta.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
